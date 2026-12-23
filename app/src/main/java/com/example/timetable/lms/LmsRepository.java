package com.example.timetable.lms;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;

import okhttp3.HttpUrl;
import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * LMS 연결·해제·상태 확인과 과제·공지·학습 목록 받기. 파일·키스토어·통신은 모두 배경 스레드 하나에서 차례로 하고,
 * 결과는 메인 실행기로 돌려준다.
 */
public final class LmsRepository {

    public static final String PRODUCTION_BASE_URL = LmsUrls.PRODUCTION_BASE;

    private static final long FRESH_MILLIS = 30 * 60 * 1000L;

    public interface TokenStore {
        void save(String token) throws IOException;

        /** 저장된 토큰. 없거나 읽지 못하면 예외. */
        String token() throws IOException;

        LmsTokenStore.State state();

        /** 하나라도 남으면 false. */
        boolean clear();
    }

    public enum Status {
        /** 아직 읽는 중. 화면에서만 쓰고 loadStatus는 돌려주지 않는다. */
        CHECKING,
        NOT_CONNECTED,
        NEEDS_RECONNECT,
        CONNECTED,
        /** 휴대폰의 보안 저장소를 지금만 못 읽음 */
        STORAGE_ERROR
    }

    public interface StatusCallback {
        void onStatus(Status status);
    }

    public interface ConnectCallback {
        void onSuccess();

        void onFailure(LmsError.Kind kind);

        /** 확인하는 사이에 해제됨. 오류가 아니다. */
        void onCancelled();
    }

    public interface DisconnectCallback {
        /** @param allDeleted 하나라도 지우지 못했으면 false */
        void onFinished(boolean allDeleted);
    }

    public interface CachedAssignmentsCallback {
        /** @param saved 저장된 자료가 없으면 null */
        void onLoaded(LmsModels.AssignmentData saved);
    }

    public interface RefreshCallback {
        void onFinished(RefreshResult result);

        /** 받는 사이에 연결이 바뀜. 오류가 아니다. */
        void onCancelled();
    }

    public interface CachedNoticesCallback {
        /** @param saved 저장된 자료가 없으면 null */
        void onLoaded(LmsModels.NoticeData saved);
    }

    public interface NoticeRefreshCallback {
        void onFinished(FetchResult<LmsModels.NoticeData> result);

        /** 받는 사이에 연결이 바뀜. 오류가 아니다. */
        void onCancelled();
    }

    public interface CachedModulesCallback {
        /** @param saved 저장된 자료가 없으면 null */
        void onLoaded(LmsModels.CourseModules saved);
    }

    public interface ModulesRefreshCallback {
        void onFinished(FetchResult<LmsModels.CourseModules> result);

        /** 받는 사이에 연결이 바뀜. 오류가 아니다. */
        void onCancelled();
    }

    /**
     * 과목마다 받아 저장하는 자료 한 종류. 과제와 공지는 이 부분만 다르고,
     * 받는 순서와 실패했을 때의 규칙은 똑같다.
     */
    private interface CourseSource<C extends LmsModels.CourseInfo,
            D extends LmsModels.FetchedCourses<C>> {
        /** 없으면 null. */
        D readSaved();

        boolean save(D data);

        D dataOf(long fetchedAt, List<C> courses);

        C receive(LmsModels.Course course, long startNumber) throws Exception;

        /** @param previous 예전에 받은 자료. 없으면 null */
        C withoutNew(LmsModels.Course course, C previous);
    }

    private final HttpUrl baseUrl;
    private final LmsUrls urls;
    private final TokenStore tokens;
    private final LmsCacheStore cache;
    private final Executor background;
    private final Executor main;

    private final LongSupplier clock;
    private final LmsCallGuard guard = new LmsCallGuard();
    // 만드는 데 시간이 걸려 처음 받을 때 만든다. 첨부를 받는 스레드도 함께 쓴다.
    private volatile LmsClient client;
    // 배경 스레드에서만 쓴다.
    private LmsAssignmentLoader assignmentLoader;
    // 지금 받는 중인 첨부만 들어 있다. 받는 스레드가 넣고 빼며, 해제할 때 모두 취소한다.
    private final Set<AttachmentDownload> activeDownloads = ConcurrentHashMap.newKeySet();
    private final List<Runnable> disconnectListeners = new CopyOnWriteArrayList<>();
    private final AssignmentSource assignmentSource = new AssignmentSource();
    private final NoticeSource noticeSource = new NoticeSource();

    /**
     * @param background 스레드가 하나인 실행기. 둘 이상이면 저장과 삭제가 섞인다.
     * @param clock      1970년부터 센 밀리초를 주는 시계
     */
    public LmsRepository(HttpUrl baseUrl, TokenStore tokens, LmsCacheStore cache,
                         Executor background, Executor main, LongSupplier clock) {
        this.baseUrl = baseUrl;
        this.urls = new LmsUrls(baseUrl);
        this.tokens = tokens;
        this.cache = cache;
        this.background = background;
        this.main = main;
        this.clock = clock;
    }

    public long now() {
        return clock.getAsLong();
    }

    // ============================ 상태 ============================

    public void loadStatus(StatusCallback callback) {
        background.execute(() -> {
            Status status = readStatusSafely();
            main.execute(() -> callback.onStatus(status));
        });
    }

    private Status readStatusSafely() {
        try {
            return readStatus();
        } catch (RuntimeException e) {
            return Status.STORAGE_ERROR;
        }
    }

    private Status readStatus() {
        LmsTokenStore.State token = tokens.state();
        if (token == LmsTokenStore.State.TEMPORARY) return Status.STORAGE_ERROR;
        if (token == LmsTokenStore.State.OK && isTokenAccepted()) return Status.CONNECTED;
        if (token == LmsTokenStore.State.NONE && !cache.hasOtherFiles()) {
            return Status.NOT_CONNECTED;
        }
        return Status.NEEDS_RECONNECT;
    }

    private boolean isTokenAccepted() {
        LmsCacheStore.Settings settings = cache.readSettings().settings();
        return settings != null && !settings.tokenRejected();
    }

    // ============================ 연결 ============================

    /** 토큰을 LMS에 확인한 뒤에만 저장한다. */
    public void connect(String rawToken, ConnectCallback callback) {
        String token = LmsAuthInterceptor.cleanToken(rawToken);
        if (token == null) {
            main.execute(() -> callback.onFailure(LmsError.Kind.BAD_TOKEN));
            return;
        }
        // 배경 순서를 기다리는 동안 해제될 수도 있어 부른 순간의 번호를 기억한다.
        long startNumber = guard.currentNumber();
        background.execute(() -> {
            ConnectResult result = checkAndSave(token, startNumber);
            main.execute(() -> result.deliverTo(callback));
        });
    }

    private ConnectResult checkAndSave(String token, long startNumber) {
        long userId;
        try {
            userId = requestUserId(token, startNumber);
        } catch (Exception e) {
            // 해제하면서 요청을 끊어도 통신 오류로 보이므로 번호부터 확인한다.
            if (!guard.isCurrent(startNumber)) return ConnectResult.CANCELLED;
            return ConnectResult.failed(LmsError.ofException(e));
        }

        if (!guard.advanceFrom(startNumber)) return ConnectResult.CANCELLED;
        return saveSafely(token, userId)
                ? ConnectResult.SUCCESS
                : ConnectResult.failed(LmsError.Kind.SAVE_FAILED);
    }

    private long requestUserId(String token, long startNumber) throws IOException {
        // 아직 저장하지 않은 토큰이라, 이 토큰만 아는 통신 객체를 만들어 쓰고 버린다.
        LmsClient client = new LmsClient(urls, () -> token);
        try {
            Call<LmsDtos.User> call = createApi(client).self();
            LmsDtos.User user = LmsResponses.bodyOf(guard.execute(call, startNumber), true);
            if (user.id == null) {
                throw new LmsResponses.RejectedException(LmsError.Kind.BAD_RESPONSE);
            }
            return user.id;
        } finally {
            client.api().connectionPool().evictAll();
        }
    }

    private LmsApiService createApi(LmsClient client) {
        return new Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client.api())
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(LmsApiService.class);
    }

    private boolean saveSafely(String token, long userId) {
        try {
            return saveConnection(token, userId);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // 어느 줄에서 앱이 꺼져도 "다시 연결 필요"로 읽히는 순서다. 바꾸면 남의 자료가 새 계정 것으로 보일 수 있다.
    private boolean saveConnection(String token, long userId) {
        LmsCacheStore.Settings before = cache.readSettings().settings();
        if (!markRejected(before) || !saveToken(token)) {
            restore(before);
            return false;
        }

        // 예전 사용자를 알 수 없을 때도 남의 자료일 수 있으므로 지운다.
        boolean sameUser = before != null && before.userId() == userId;
        if (!sameUser && !cache.deleteOtherFiles()) return false;

        return cache.saveSettings(new LmsCacheStore.Settings(userId, false));
    }

    private boolean markRejected(LmsCacheStore.Settings before) {
        if (before == null) return true;
        return cache.saveSettings(new LmsCacheStore.Settings(before.userId(), true));
    }

    private boolean saveToken(String token) {
        try {
            tokens.save(token);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    // 새 토큰을 저장하지 못했으면 예전 토큰이 그대로 있으므로 예전 연결을 계속 쓰게 한다.
    private void restore(LmsCacheStore.Settings before) {
        if (before != null) cache.saveSettings(before);
    }

    // ============================ 과제와 공지 ============================

    /** 연결 상태와 상관없이 휴대폰에 저장된 자료를 준다. */
    public void loadCachedAssignments(CachedAssignmentsCallback callback) {
        loadCached(assignmentSource, callback::onLoaded);
    }

    /** 연결 상태와 상관없이 휴대폰에 저장된 자료를 준다. */
    public void loadCachedNotices(CachedNoticesCallback callback) {
        loadCached(noticeSource, callback::onLoaded);
    }

    private <D extends LmsModels.FetchedCourses<?>> void loadCached(
            CourseSource<?, D> source, Consumer<D> onLoaded) {
        long startNumber = guard.currentNumber();
        background.execute(() -> {
            D saved = readSavedSafely(source);
            // 읽은 뒤에 해제되었으면 이미 지운 자료이므로 돌려주지 않는다.
            main.execute(() -> onLoaded.accept(guard.isCurrent(startNumber) ? saved : null));
        });
    }

    private static <D extends LmsModels.FetchedCourses<?>> D readSavedSafely(
            CourseSource<?, D> source) {
        try {
            return source.readSaved();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 받은 지 30분이 지났는지. 휴대폰 시계를 되돌려 받은 시각이 미래가 된 것도 오래된 것으로 본다. */
    public boolean isStale(LmsModels.FetchedCourses<?> data) {
        return isStale(data.fetchedAt());
    }

    public boolean isStale(LmsModels.CourseModules modules) {
        return isStale(modules.fetchedAt());
    }

    private boolean isStale(long fetchedAt) {
        if (fetchedAt == LmsModels.NEVER) return true;
        long age = now() - fetchedAt;
        return age < 0 || age >= FRESH_MILLIS;
    }

    /** @param force false이면 받은 지 30분이 지났을 때만 받는다 */
    public void refreshAssignments(boolean force, RefreshCallback callback) {
        refreshInBackground(assignmentSource, force,
                result -> callback.onFinished(new RefreshResult(result)), callback::onCancelled);
    }

    /** @param force false이면 받은 지 30분이 지났을 때만 받는다 */
    public void refreshNotices(boolean force, NoticeRefreshCallback callback) {
        refreshInBackground(noticeSource, force, callback::onFinished, callback::onCancelled);
    }

    private <C extends LmsModels.CourseInfo, D extends LmsModels.FetchedCourses<C>>
            void refreshInBackground(CourseSource<C, D> source, boolean force,
                                     Consumer<FetchResult<D>> onFinished, Runnable onCancelled) {
        runRefresh(startNumber -> refreshSafely(source, force, startNumber),
                onFinished, onCancelled);
    }

    /** @param refresh 연결 번호를 받아 배경 스레드에서 받는다. 취소되었으면 null을 준다 */
    private <D> void runRefresh(LongFunction<FetchResult<D>> refresh,
                                Consumer<FetchResult<D>> onFinished, Runnable onCancelled) {
        long startNumber = guard.currentNumber();
        background.execute(() -> {
            FetchResult<D> result = refresh.apply(startNumber);
            main.execute(() -> {
                // 다 받은 뒤 화면에 전하기 직전에 해제될 수도 있다.
                if (result == null || !guard.isCurrent(startNumber)) {
                    onCancelled.run();
                } else {
                    onFinished.accept(result);
                }
            });
        });
    }

    /** 취소되었으면 null. */
    private <C extends LmsModels.CourseInfo, D extends LmsModels.FetchedCourses<C>>
            FetchResult<D> refreshSafely(CourseSource<C, D> source, boolean force,
                                         long startNumber) {
        try {
            return refresh(source, force, startNumber);
        } catch (LmsCallGuard.CancelledException e) {
            return null;
        } catch (RuntimeException e) {
            // 콜백이 오지 않으면 화면이 "받는 중"에 갇히므로 예상 못 한 오류도 결과로 바꾼다.
            return new FetchResult<>(readStatusSafely(), readSavedSafely(source),
                    Collections.emptyList(), LmsError.Kind.BAD_RESPONSE);
        }
    }

    private <C extends LmsModels.CourseInfo, D extends LmsModels.FetchedCourses<C>>
            FetchResult<D> refresh(CourseSource<C, D> source, boolean force, long startNumber)
            throws LmsCallGuard.CancelledException {
        guard.check(startNumber);
        D saved = source.readSaved();
        Status status = readStatus();
        if (status != Status.CONNECTED) {
            return new FetchResult<>(status, saved, Collections.emptyList(), null);
        }
        if (!force && saved != null && !isStale(saved)) {
            return new FetchResult<>(status, saved, saved.neverReceivedNames(), null);
        }

        List<LmsModels.Course> courses;
        try {
            courses = assignmentLoader().loadCourses(startNumber);
        } catch (Exception e) {
            LmsError.Kind error = courseListError(errorOrCancel(e, startNumber));
            rejectTokenIfExpired(error, startNumber);
            return new FetchResult<>(statusAfter(error), saved, Collections.emptyList(), error);
        }
        return refreshCourses(source, courses, saved, startNumber);
    }

    private <C extends LmsModels.CourseInfo, D extends LmsModels.FetchedCourses<C>>
            FetchResult<D> refreshCourses(CourseSource<C, D> source,
                                          List<LmsModels.Course> courses, D saved,
                                          long startNumber)
            throws LmsCallGuard.CancelledException {
        // 활성 과목만 새로 담으므로, 빠진 과목의 예전 자료는 여기서 사라진다.
        List<C> merged = new ArrayList<>();
        List<String> failedNames = new ArrayList<>();
        LmsError.Kind stopError = null;

        for (LmsModels.Course course : courses) {
            C received = null;
            if (stopError == null) {
                try {
                    received = source.receive(course, startNumber);
                } catch (Exception e) {
                    LmsError.Kind error = errorOrCancel(e, startNumber);
                    if (stopsEverything(error)) {
                        stopError = error;
                    } else {
                        failedNames.add(course.name());
                    }
                }
            }
            if (received == null) {
                C previous = saved == null ? null : saved.findCourse(course.id());
                received = source.withoutNew(course, previous);
            }
            merged.add(received);
        }

        long lastFinished = saved == null ? LmsModels.NEVER : saved.fetchedAt();
        // 중간에 멈췄으면 시각을 그대로 두어, 다음에 열 때 나머지를 다시 받게 한다.
        long fetchedAt = stopError == null ? now() : lastFinished;
        D data = source.dataOf(fetchedAt, merged);

        guard.check(startNumber);
        boolean stored = source.save(data);
        rejectTokenIfExpired(stopError, startNumber);
        LmsError.Kind error =
                stopError == null && !stored ? LmsError.Kind.SAVE_FAILED : stopError;
        return new FetchResult<>(statusAfter(error), data, failedNames, error);
    }

    // 두 withoutNew 모두, 예전 자료도 없으면 "없음"이 아니라 "받지 못함"으로 보이게 빈 채로 남긴다.
    // 학기는 방금 받은 과목 목록에 들어 있으므로 새 값을 쓴다.
    private final class AssignmentSource
            implements CourseSource<LmsModels.Course, LmsModels.AssignmentData> {
        @Override
        public LmsModels.AssignmentData readSaved() {
            return cache.readAssignments();
        }

        @Override
        public boolean save(LmsModels.AssignmentData data) {
            return cache.saveAssignments(data);
        }

        @Override
        public LmsModels.AssignmentData dataOf(long fetchedAt, List<LmsModels.Course> courses) {
            return new LmsModels.AssignmentData(fetchedAt, courses);
        }

        @Override
        public LmsModels.Course receive(LmsModels.Course course, long startNumber)
                throws Exception {
            List<LmsModels.Assignment> assignments =
                    assignmentLoader().loadAssignments(course.id(), startNumber);
            return course.withAssignments(now(), assignments);
        }

        @Override
        public LmsModels.Course withoutNew(LmsModels.Course course, LmsModels.Course previous) {
            return previous != null ? previous.withTerm(course.term()) : course;
        }
    }

    private final class NoticeSource
            implements CourseSource<LmsModels.NoticeCourse, LmsModels.NoticeData> {
        @Override
        public LmsModels.NoticeData readSaved() {
            return cache.readNotices();
        }

        @Override
        public boolean save(LmsModels.NoticeData data) {
            return cache.saveNotices(data);
        }

        @Override
        public LmsModels.NoticeData dataOf(long fetchedAt, List<LmsModels.NoticeCourse> courses) {
            return new LmsModels.NoticeData(fetchedAt, courses);
        }

        @Override
        public LmsModels.NoticeCourse receive(LmsModels.Course course, long startNumber)
                throws Exception {
            List<LmsModels.Notice> notices =
                    assignmentLoader().loadNotices(course.id(), startNumber);
            return new LmsModels.NoticeCourse(course.id(), course.name(), course.term(),
                    now(), notices);
        }

        @Override
        public LmsModels.NoticeCourse withoutNew(LmsModels.Course course,
                                                 LmsModels.NoticeCourse previous) {
            if (previous != null) return previous.withTerm(course.term());
            return new LmsModels.NoticeCourse(course.id(), course.name(), course.term(),
                    LmsModels.NEVER, Collections.emptyList());
        }
    }

    private LmsAssignmentLoader assignmentLoader() {
        if (assignmentLoader == null) {
            assignmentLoader = new LmsAssignmentLoader(createApi(client()), urls, guard);
        }
        return assignmentLoader;
    }

    private synchronized LmsClient client() {
        if (client == null) client = new LmsClient(urls, tokens::token);
        return client;
    }

    // 해제하면서 끊긴 요청은 통신 오류로 보이므로 번호부터 확인한다.
    private LmsError.Kind errorOrCancel(Exception e, long startNumber)
            throws LmsCallGuard.CancelledException {
        guard.check(startNumber);
        return LmsError.ofException(e);
    }

    // "이 과목은 볼 수 없습니다" 같은 문구는 과목 목록에는 맞지 않는다.
    private static LmsError.Kind courseListError(LmsError.Kind error) {
        boolean aboutOneCourse = error == LmsError.Kind.NO_PERMISSION
                || error == LmsError.Kind.NOT_FOUND;
        return aboutOneCourse ? LmsError.Kind.BAD_RESPONSE : error;
    }

    /** 다음 과목을 요청해도 똑같이 실패할 오류인지. */
    private static boolean stopsEverything(LmsError.Kind error) {
        switch (error) {
            case TOKEN_EXPIRED:
            case TOO_MANY:
            case OFFLINE:
            case UNSAFE_CONNECTION:
            case STORAGE:
                return true;
            default:
                return false;
        }
    }

    // 토큰과 받은 자료는 남긴다. 같은 사용자가 다시 연결하면 이어서 쓴다.
    private void rejectTokenIfExpired(LmsError.Kind error, long startNumber)
            throws LmsCallGuard.CancelledException {
        if (error != LmsError.Kind.TOKEN_EXPIRED) return;
        guard.check(startNumber);
        markRejected(cache.readSettings().settings());
    }

    private static Status statusAfter(LmsError.Kind error) {
        if (error == LmsError.Kind.TOKEN_EXPIRED) return Status.NEEDS_RECONNECT;
        if (error == LmsError.Kind.STORAGE) return Status.STORAGE_ERROR;
        return Status.CONNECTED;
    }

    // ============================ 학습 목록 ============================

    /** 연결 상태와 상관없이 휴대폰에 저장된 자료를 준다. */
    public void loadCachedModules(long courseId, CachedModulesCallback callback) {
        long startNumber = guard.currentNumber();
        background.execute(() -> {
            LmsModels.CourseModules saved = readModulesSafely(courseId);
            // 읽은 뒤에 해제되었으면 이미 지운 자료이므로 돌려주지 않는다.
            main.execute(() -> callback.onLoaded(guard.isCurrent(startNumber) ? saved : null));
        });
    }

    private LmsModels.CourseModules readModulesSafely(long courseId) {
        try {
            return cache.readModules(courseId);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** @param force false이면 받은 지 30분이 지났을 때만 받는다 */
    public void refreshModules(long courseId, boolean force, ModulesRefreshCallback callback) {
        runRefresh(startNumber -> refreshModulesSafely(courseId, force, startNumber),
                callback::onFinished, callback::onCancelled);
    }

    /** 취소되었으면 null. */
    private FetchResult<LmsModels.CourseModules> refreshModulesSafely(
            long courseId, boolean force, long startNumber) {
        try {
            return refreshModules(courseId, force, startNumber);
        } catch (LmsCallGuard.CancelledException e) {
            return null;
        } catch (RuntimeException e) {
            // 콜백이 오지 않으면 화면이 "받는 중"에 갇히므로 예상 못 한 오류도 결과로 바꾼다.
            return modulesResult(readStatusSafely(), readModulesSafely(courseId),
                    LmsError.Kind.BAD_RESPONSE);
        }
    }

    private FetchResult<LmsModels.CourseModules> refreshModules(
            long courseId, boolean force, long startNumber)
            throws LmsCallGuard.CancelledException {
        guard.check(startNumber);
        LmsModels.CourseModules saved = cache.readModules(courseId);
        Status status = readStatus();
        boolean fresh = !force && saved != null && !isStale(saved);
        if (status != Status.CONNECTED || fresh) return modulesResult(status, saved, null);

        LmsModels.CourseModules received;
        try {
            received = new LmsModels.CourseModules(courseId, now(),
                    assignmentLoader().loadModules(courseId, startNumber));
        } catch (Exception e) {
            LmsError.Kind error = errorOrCancel(e, startNumber);
            rejectTokenIfExpired(error, startNumber);
            return modulesResult(statusAfter(error), saved, error);
        }
        guard.check(startNumber);
        boolean stored = cache.saveModules(received);
        return modulesResult(Status.CONNECTED, received,
                stored ? null : LmsError.Kind.SAVE_FAILED);
    }

    private static FetchResult<LmsModels.CourseModules> modulesResult(
            Status status, LmsModels.CourseModules modules, LmsError.Kind error) {
        return new FetchResult<>(status, modules, Collections.emptyList(), error);
    }

    /** 브라우저로 열 학습 목록 페이지의 주소. */
    public String modulesPageUrl(long courseId) {
        return urls.modulesPage(courseId).toString();
    }

    // ============================ 공지 첨부 ============================

    /** 받을 준비만 한다. 실제 통신은 open()을 부른 스레드에서 한다. */
    public AttachmentDownload downloadOf(LmsModels.Attachment attachment) {
        return new AttachmentDownload(
                attachment, urls, this::client, guard, activeDownloads);
    }

    // ============================ 해제 ============================

    /** 연결을 해제하는 순간, disconnect를 부른 스레드에서 알린다. 더는 필요 없으면 꼭 뺀다. */
    public void addDisconnectListener(Runnable listener) {
        disconnectListeners.add(listener);
    }

    public void removeDisconnectListener(Runnable listener) {
        disconnectListeners.remove(listener);
    }

    public void disconnect(DisconnectCallback callback) {
        // 배경 스레드가 LMS 응답을 기다리는 중일 수 있어, 번호와 취소는 지금 바로 한다.
        guard.cancelAll();
        LmsClient current = client;
        if (current != null) current.cancelAll();
        // 본문을 받는 중인 요청은 위에서 빠지므로 따로 끊는다.
        for (AttachmentDownload download : activeDownloads) download.cancel();
        for (Runnable listener : disconnectListeners) listener.run();

        background.execute(() -> {
            boolean tokenGone = clearToken();
            boolean othersGone = deleteOtherFiles();
            main.execute(() -> callback.onFinished(tokenGone && othersGone));
        });
    }

    private boolean clearToken() {
        try {
            return tokens.clear();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean deleteOtherFiles() {
        try {
            return cache.deleteOtherFiles();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static final class ConnectResult {
        static final ConnectResult SUCCESS = new ConnectResult(null);
        static final ConnectResult CANCELLED = new ConnectResult(null);

        private final LmsError.Kind error;

        private ConnectResult(LmsError.Kind error) {
            this.error = error;
        }

        static ConnectResult failed(LmsError.Kind error) {
            return new ConnectResult(error);
        }

        void deliverTo(ConnectCallback callback) {
            if (this == SUCCESS) {
                callback.onSuccess();
            } else if (this == CANCELLED) {
                callback.onCancelled();
            } else {
                callback.onFailure(error);
            }
        }
    }

    /** 과제를 받은 결과. */
    public static final class RefreshResult extends FetchResult<LmsModels.AssignmentData> {
        private RefreshResult(FetchResult<LmsModels.AssignmentData> result) {
            super(result.status(), result.data(), result.failedCourseNames(), result.error());
        }
    }

    /** 과목을 돌며 받은 결과. */
    public static class FetchResult<D> {
        private final Status status;
        private final D data;
        private final List<String> failedCourseNames;
        private final LmsError.Kind error;

        private FetchResult(Status status, D data, List<String> failedCourseNames,
                            LmsError.Kind error) {
            this.status = status;
            this.data = data;
            this.failedCourseNames = Collections.unmodifiableList(failedCourseNames);
            this.error = error;
        }

        /** 받기가 끝난 뒤의 연결 상태. 토큰이 거절되었으면 NEEDS_RECONNECT. */
        public Status status() {
            return status;
        }

        /** 새로 받은 과목과 예전 자료를 합친 것. 보여 줄 자료가 전혀 없으면 null. */
        public D data() {
            return data;
        }

        /** 하나씩 따로 실패한 과목. 멈춘 오류 때문에 받지 못한 과목은 넣지 않는다. */
        public List<String> failedCourseNames() {
            return failedCourseNames;
        }

        /** 받기를 멈추게 했거나 저장하지 못한 오류. 없으면 null. */
        public LmsError.Kind error() {
            return error;
        }
    }
}
