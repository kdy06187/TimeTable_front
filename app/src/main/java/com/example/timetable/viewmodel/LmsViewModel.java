package com.example.timetable.viewmodel;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.ServiceLocator;
import com.example.timetable.lms.AssignmentRules;
import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsModels;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.utils.CalendarDate;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** LMS 연결 상태와 과제·공지·학습 목록 자료를 과제 탭, 공지 탭, 상세 화면, 연결 화면, 자료함이 함께 본다. 토큰은 저장소로 넘기기만 하고 여기에 두지 않는다. */
public class LmsViewModel extends ViewModel {

    public enum Work { NONE, CONNECTING, DISCONNECTING }

    public static final String DISCONNECT_INCOMPLETE = "일부를 지우지 못했습니다. 다시 시도해 주세요.";
    static final String TOKEN_STILL_IN_LMS =
            "LMS에 만든 토큰은 남아 있습니다. LMS 설정에서도 삭제해 주세요.";

    private static final long AUTO_REFRESH_PAUSE_MILLIS = 5 * 60 * 1000L;

    private final LmsRepository repository;
    private final Consumer<LmsModels.AssignmentData> onAssignmentsReceived;
    private final MutableLiveData<LmsRepository.Status> status =
            new MutableLiveData<>(LmsRepository.Status.CHECKING);
    private final MutableLiveData<Work> work = new MutableLiveData<>(Work.NONE);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<String> notice = new MutableLiveData<>();
    // 다 지우지 못했어도 상태는 미연결로 읽힐 수 있어, 해제 버튼을 계속 보일지 따로 기억한다.
    private final MutableLiveData<Boolean> disconnectIncomplete = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Boolean>> connectedEvent = new MutableLiveData<>();

    private final MutableLiveData<AssignmentsState> assignments =
            new MutableLiveData<>(AssignmentsState.NOT_LOADED);
    private final MutableLiveData<Boolean> onlyMissing = new MutableLiveData<>(true);
    private final MutableLiveData<Set<Long>> collapsedCourseIds =
            new MutableLiveData<>(Collections.emptySet());
    private final MutableLiveData<Integer> upcomingMissingCount = new MutableLiveData<>(0);
    private final MutableLiveData<NoticesState> notices =
            new MutableLiveData<>(NoticesState.NOT_LOADED);
    private final MutableLiveData<Set<Long>> collapsedNoticeCourseIds =
            new MutableLiveData<>(Collections.emptySet());
    private final MutableLiveData<ModulesState> modules =
            new MutableLiveData<>(ModulesState.NOT_OPENED);
    // 연결이나 해제로 자료를 비울 때마다 1 오른다. 그 전에 부른 결과가 늦게 와서 되살리지 않게 한다.
    private int dataVersion;
    // LMS가 요청을 받지 못한다고 답한 시각. 쉬지 않아도 되면 null.
    // 한쪽이 성공해도 다른 쪽의 쉼이 풀리지 않게 따로 기억한다.
    private Long assignmentsPausedAt;
    private Long noticesPausedAt;
    private Long modulesPausedAt;

    public LmsViewModel(LmsRepository repository) {
        this(repository, data -> { });
    }

    /** @param onAssignmentsReceived 과제 자료를 새로 받을 때마다 알릴 곳 */
    public LmsViewModel(LmsRepository repository,
                        Consumer<LmsModels.AssignmentData> onAssignmentsReceived) {
        this.repository = repository;
        this.onAssignmentsReceived = onAssignmentsReceived;
        loadSaved();
    }

    // 자료를 먼저 읽어야 상태가 왔을 때 새로 받을지 정할 수 있다.
    private void loadSaved() {
        loadCachedAssignments();
        repository.loadStatus(this::onStatusLoaded);
        loadCachedNotices();
        if (isModulesScreenOpen()) loadCachedModules();
    }

    private void onStatusLoaded(LmsRepository.Status newStatus) {
        status.setValue(newStatus);
        refreshIfStale();
        if (isNoticeScreenOpen()) refreshNoticesIfStale();
        if (isModulesScreenOpen()) refreshModulesIfStale();
    }

    public LiveData<LmsRepository.Status> getStatus() {
        return status;
    }

    public LiveData<Work> getWork() {
        return work;
    }

    /** 보일 오류가 없으면 null. */
    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    /** 오류가 아닌 안내. 없으면 null. */
    public LiveData<String> getNotice() {
        return notice;
    }

    public LiveData<Boolean> getDisconnectIncomplete() {
        return disconnectIncomplete;
    }

    public LiveData<Event<Boolean>> getConnectedEvent() {
        return connectedEvent;
    }

    public LiveData<AssignmentsState> getAssignments() {
        return assignments;
    }

    /** 공지 탭의 자료. 안내 문구인 getNotice와는 다르다. */
    public LiveData<NoticesState> getNoticesState() {
        return notices;
    }

    /** true이면 미제출만, false이면 전체를 보인다. */
    public LiveData<Boolean> getOnlyMissing() {
        return onlyMissing;
    }

    /** 과제 탭의 과목별 보기에서 접은 과목의 번호. 저장하지 않으므로 앱을 새로 켜면 모두 펼쳐진다. */
    public LiveData<Set<Long>> getCollapsedCourseIds() {
        return collapsedCourseIds;
    }

    /** 공지 탭에서 접은 과목의 번호. 과제 탭과 따로 접히고, 똑같이 저장하지 않는다. */
    public LiveData<Set<Long>> getCollapsedNoticeCourseIds() {
        return collapsedNoticeCourseIds;
    }

    /** 과제 탭에 붙일 숫자. */
    public LiveData<Integer> getUpcomingMissingCount() {
        return upcomingMissingCount;
    }

    /** 지금 연 과목의 학습 목록. */
    public LiveData<ModulesState> getModules() {
        return modules;
    }

    /** 자료함에 보일 LMS 쪽 정보. 상태나 과제 자료가 바뀌면 다시 구해야 한다. */
    public LmsLinks libraryLinks() {
        return LmsLinks.of(status.getValue(), disconnectIncomplete.getValue(),
                assignments.getValue(), now());
    }

    /** 지금 보일 과제의 마감을 한국 날짜별로 묶은 것. 자료가 없으면 비어 있다. */
    public Map<CalendarDate, List<LmsModels.CourseAssignment>> deadlinesByDate() {
        LmsModels.AssignmentData data = assignments.getValue().onlyVisible(now()).data();
        if (data == null) return Collections.emptyMap();
        return AssignmentRules.byDueDate(data.allAssignments());
    }

    public long now() {
        return repository.now();
    }

    public void refreshStatus() {
        if (isWorking() || status.getValue() == LmsRepository.Status.CHECKING) return;
        clearMessages();
        clearPauses();
        assignments.setValue(assignments.getValue().withoutError());
        notices.setValue(notices.getValue().withoutError());
        status.setValue(LmsRepository.Status.CHECKING);
        repository.loadStatus(this::onStatusLoaded);
    }

    public void connect(String token) {
        if (isWorking()) return;
        startWork(Work.CONNECTING);
        repository.connect(token, new LmsRepository.ConnectCallback() {
            @Override
            public void onSuccess() {
                // 다른 사람의 토큰일 수 있어 메모리의 자료를 버리고 저장된 것을 다시 읽는다.
                resetData(AssignmentsState.NOT_LOADED, NoticesState.NOT_LOADED);
                loadCachedAssignments();
                loadCachedNotices();
                finishWork(() -> {
                    disconnectIncomplete.setValue(false);
                    connectedEvent.setValue(new Event<>(true));
                    refreshAssignments();
                    // 공지 탭 위에 연결 화면을 연 것이면 탭을 여는 신호가 다시 오지 않는다.
                    if (isNoticeScreenOpen()) refreshNotices();
                });
            }

            @Override
            public void onFailure(LmsError.Kind kind) {
                // 저장하다 실패하면 예전 사용자의 자료가 이미 지워졌을 수 있다.
                if (kind == LmsError.Kind.SAVE_FAILED) {
                    loadCachedAssignments();
                    loadCachedNotices();
                }
                finishWork(() -> errorMessage.setValue(kind.message()));
            }

            @Override
            public void onCancelled() {
                finishWork(() -> { });
            }
        });
    }

    public void disconnect() {
        if (isWorking()) return;
        startWork(Work.DISCONNECTING);
        resetData(AssignmentsState.EMPTY, NoticesState.EMPTY);
        collapsedCourseIds.setValue(Collections.emptySet());
        collapsedNoticeCourseIds.setValue(Collections.emptySet());
        repository.disconnect(allDeleted -> finishWork(() -> {
            disconnectIncomplete.setValue(!allDeleted);
            if (allDeleted) {
                notice.setValue(TOKEN_STILL_IN_LMS);
            } else {
                errorMessage.setValue(DISCONNECT_INCOMPLETE);
            }
        }));
    }

    // ============================ 과제 ============================

    public void setOnlyMissing(boolean value) {
        if (onlyMissing.getValue() != value) onlyMissing.setValue(value);
    }

    /** 펼친 과목은 접고, 접은 과목은 펼친다. */
    public void toggleCourseCollapsed(long courseId) {
        collapsedCourseIds.setValue(toggled(collapsedCourseIds.getValue(), courseId));
    }

    private static Set<Long> toggled(Set<Long> courseIds, long courseId) {
        Set<Long> next = new HashSet<>(courseIds);
        if (!next.remove(courseId)) next.add(courseId);
        return Collections.unmodifiableSet(next);
    }

    /** 앱이나 탭을 열 때 부른다. 받은 지 30분이 지났고, LMS 오류로 쉬는 중이 아닐 때만 받는다. */
    public void refreshIfStale() {
        // 새로 받지 않아도 그 사이에 마감이 지났을 수 있다.
        updateMissingCount();
        if (isAutoRefreshPaused()) return;
        LmsModels.AssignmentData data = assignments.getValue().data();
        if (canRefreshAssignments() && (data == null || repository.isStale(data))) {
            startRefresh(false);
        }
    }

    private boolean isAutoRefreshPaused() {
        return isPaused(assignmentsPausedAt) || isPaused(noticesPausedAt)
                || isPaused(modulesPausedAt);
    }

    private boolean isPaused(Long pausedAt) {
        if (pausedAt == null) return false;
        long elapsed = now() - pausedAt;
        // 휴대폰 시계를 되돌리면 음수가 된다. 그때는 쉬지 않아야 오래 막히지 않는다.
        return elapsed >= 0 && elapsed < AUTO_REFRESH_PAUSE_MILLIS;
    }

    // 바로 다시 요청하면 LMS에 부담만 주는 오류들이다.
    private static boolean needsPause(LmsError.Kind error) {
        return error == LmsError.Kind.TOO_MANY
                || error == LmsError.Kind.SERVER
                || error == LmsError.Kind.BAD_RESPONSE;
    }

    /** 새로고침 버튼. 쉬는 중에도 받는다. */
    public void refreshAssignments() {
        if (canRefreshAssignments()) startRefresh(true);
    }

    private boolean canRefreshAssignments() {
        return canRequest() && !assignments.getValue().refreshing();
    }

    private boolean canRequest() {
        // 해제하다 일부가 남으면 "연결됨"으로 읽힐 수 있지만, 사용자는 이미 끊으려 했으므로 받지 않는다.
        return status.getValue() == LmsRepository.Status.CONNECTED
                && !isWorking()
                && !Boolean.TRUE.equals(disconnectIncomplete.getValue());
    }

    private void startRefresh(boolean force) {
        int startVersion = dataVersion;
        assignments.setValue(assignments.getValue().startRefresh());
        repository.refreshAssignments(force, new LmsRepository.RefreshCallback() {
            @Override
            public void onFinished(LmsRepository.RefreshResult result) {
                if (startVersion == dataVersion) showResult(result);
            }

            @Override
            public void onCancelled() {
                reloadAfterCancel(startVersion);
            }
        });
    }

    private void reloadAfterCancel(int startVersion) {
        if (startVersion != dataVersion) return;
        // 이 화면이 모르는 사이에 연결이 바뀐 것이므로 처음부터 다시 읽는다.
        resetData(AssignmentsState.NOT_LOADED, NoticesState.NOT_LOADED);
        loadSaved();
    }

    private void showResult(LmsRepository.RefreshResult result) {
        if (status.getValue() != result.status()) status.setValue(result.status());
        assignmentsPausedAt = needsPause(result.error()) ? (Long) now() : null;
        setAssignments(new AssignmentsState(true, result.data(), false,
                messageOf(result.error()), result.failedCourseNames()));
        if (result.data() != null) onAssignmentsReceived.accept(result.data());
    }

    /** 오류가 없으면 null. */
    private static String messageOf(LmsError.Kind error) {
        return error == null ? null : error.message();
    }

    private void loadCachedAssignments() {
        int startVersion = dataVersion;
        repository.loadCachedAssignments(cached -> {
            if (startVersion == dataVersion) {
                setAssignments(assignments.getValue().withCached(cached));
            }
        });
    }

    private void resetData(AssignmentsState assignmentsState, NoticesState noticesState) {
        dataVersion++;
        clearPauses();
        setAssignments(assignmentsState);
        notices.setValue(noticesState);
        modules.setValue(ModulesState.notLoaded(modules.getValue().courseId()));
    }

    private void clearPauses() {
        assignmentsPausedAt = null;
        noticesPausedAt = null;
        modulesPausedAt = null;
    }

    private void setAssignments(AssignmentsState state) {
        assignments.setValue(state);
        updateMissingCount();
    }

    private void updateMissingCount() {
        long now = now();
        LmsModels.AssignmentData data = assignments.getValue().onlyVisible(now).data();
        int count = data == null ? 0
                : AssignmentRules.countUpcomingMissing(data.allAssignments(), now);
        if (upcomingMissingCount.getValue() != count) upcomingMissingCount.setValue(count);
    }

    // ============================ 공지 ============================

    /** 펼친 과목은 접고, 접은 과목은 펼친다. */
    public void toggleNoticeCourseCollapsed(long courseId) {
        collapsedNoticeCourseIds.setValue(toggled(collapsedNoticeCourseIds.getValue(), courseId));
    }

    /** 공지 탭을 열 때 부른다. 받은 지 30분이 지났고, LMS 오류로 쉬는 중이 아닐 때만 받는다. */
    public void refreshNoticesIfStale() {
        if (isAutoRefreshPaused()) return;
        LmsModels.NoticeData data = notices.getValue().data();
        if (canRefreshNotices() && (data == null || repository.isStale(data))) {
            startNoticeRefresh(false);
        }
    }

    /** 새로고침 버튼. 쉬는 중에도 받는다. */
    public void refreshNotices() {
        if (canRefreshNotices()) startNoticeRefresh(true);
    }

    private boolean canRefreshNotices() {
        return canRequest() && !notices.getValue().refreshing();
    }

    // LiveData는 화면에 떠 있는 구독자만 active로 센다. 다른 탭에 있을 때는 공지를 받지 않기 위해 본다.
    private boolean isNoticeScreenOpen() {
        return notices.hasActiveObservers();
    }

    private void startNoticeRefresh(boolean force) {
        int startVersion = dataVersion;
        notices.setValue(notices.getValue().startRefresh());
        repository.refreshNotices(force, new LmsRepository.NoticeRefreshCallback() {
            @Override
            public void onFinished(LmsRepository.FetchResult<LmsModels.NoticeData> result) {
                if (startVersion == dataVersion) showNoticeResult(result);
            }

            @Override
            public void onCancelled() {
                reloadAfterCancel(startVersion);
            }
        });
    }

    private void showNoticeResult(LmsRepository.FetchResult<LmsModels.NoticeData> result) {
        if (status.getValue() != result.status()) status.setValue(result.status());
        noticesPausedAt = needsPause(result.error()) ? (Long) now() : null;
        notices.setValue(new NoticesState(true, result.data(), false,
                messageOf(result.error()), result.failedCourseNames()));
    }

    private void loadCachedNotices() {
        int startVersion = dataVersion;
        repository.loadCachedNotices(cached -> {
            if (startVersion == dataVersion) {
                notices.setValue(notices.getValue().withCached(cached));
            }
        });
    }

    // ============================ 학습 목록 ============================

    /**
     * 학습 목록 화면을 열 때 부른다. 저장된 것을 먼저 보이고, 오래되었을 때만 새로 받는다.
     * 화면을 돌려 다시 부르면 이미 열려 있으므로 아무 일도 하지 않는다.
     */
    public void openModules(long courseId) {
        Long openedId = modules.getValue().courseId();
        if (openedId != null && openedId == courseId) return;
        modules.setValue(ModulesState.notLoaded(courseId));
        loadCachedModules();
    }

    /** 화면을 아주 닫을 때 부른다. 다음에 열면 다시 받을지 새로 정한다. */
    public void closeModules() {
        modules.setValue(ModulesState.NOT_OPENED);
    }

    /** [다시 시도]. 쉬는 중에도 받는다. */
    public void refreshModules() {
        if (canRefreshModules()) startModulesRefresh(true);
    }

    /** 브라우저로 열 학습 목록 페이지의 주소. */
    public String modulesPageUrl(long courseId) {
        return repository.modulesPageUrl(courseId);
    }

    private void loadCachedModules() {
        int startVersion = dataVersion;
        Long courseId = modules.getValue().courseId();
        if (courseId == null) return;
        repository.loadCachedModules(courseId, cached -> {
            if (!isSameModules(startVersion, courseId)) return;
            modules.setValue(modules.getValue().withCached(cached));
            refreshModulesIfStale();
        });
    }

    private void refreshModulesIfStale() {
        if (isAutoRefreshPaused() || !canRefreshModules()) return;
        LmsModels.CourseModules data = modules.getValue().data();
        if (data == null || repository.isStale(data)) startModulesRefresh(false);
    }

    private boolean canRefreshModules() {
        ModulesState current = modules.getValue();
        return canRequest() && current.loaded() && !current.refreshing();
    }

    private boolean isModulesScreenOpen() {
        return modules.getValue().courseId() != null;
    }

    // 기다리는 사이에 연결이 바뀌거나 다른 과목을 열었으면 그 결과는 버린다.
    private boolean isSameModules(int startVersion, Long courseId) {
        return startVersion == dataVersion && courseId.equals(modules.getValue().courseId());
    }

    private void startModulesRefresh(boolean force) {
        int startVersion = dataVersion;
        Long courseId = modules.getValue().courseId();
        modules.setValue(modules.getValue().startRefresh());
        repository.refreshModules(courseId, force, new LmsRepository.ModulesRefreshCallback() {
            @Override
            public void onFinished(LmsRepository.FetchResult<LmsModels.CourseModules> result) {
                if (startVersion != dataVersion) return;
                // 연결 상태와 쉬어야 하는지는 과목과 상관없이 알아야 한다.
                if (status.getValue() != result.status()) status.setValue(result.status());
                modulesPausedAt = needsPause(result.error()) ? (Long) now() : null;
                if (isSameModules(startVersion, courseId)) {
                    modules.setValue(modules.getValue()
                            .finished(result.data(), messageOf(result.error())));
                }
            }

            @Override
            public void onCancelled() {
                reloadAfterCancel(startVersion);
            }
        });
    }

    // ============================ 문구와 작업 상태 ============================

    public void showNotice(String message) {
        notice.setValue(message);
    }

    /** 지난번 오류와 안내 문구를 지운다. */
    public void clearMessages() {
        errorMessage.setValue(null);
        notice.setValue(null);
    }

    private boolean isWorking() {
        return work.getValue() != Work.NONE;
    }

    private void startWork(Work next) {
        clearMessages();
        work.setValue(next);
    }

    // 새 상태를 읽은 뒤에 잠금을 푼다. 먼저 풀면 예전 상태의 버튼이 잠깐 눌린다.
    private void finishWork(Runnable showResult) {
        repository.loadStatus(newStatus -> {
            status.setValue(newStatus);
            work.setValue(Work.NONE);
            showResult.run();
        });
    }

    /** 어느 화면이 먼저 만들어져도 같은 방법으로 만들어지도록 LMS 화면은 모두 이것을 쓴다. */
    public static final class Factory implements ViewModelProvider.Factory {
        private final Context context;

        public Factory(Context context) {
            this.context = context.getApplicationContext();
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            return modelClass.cast(new LmsViewModel(ServiceLocator.lmsRepository(context),
                    data -> ServiceLocator.libraryRepository(context).syncCourses(data)));
        }
    }
}
