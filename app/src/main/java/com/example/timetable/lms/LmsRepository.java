package com.example.timetable.lms;

import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.HttpUrl;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * LMS 연결·해제·상태 확인. 파일·키스토어·통신은 모두 배경 스레드 하나에서 차례로 하고,
 * 결과는 메인 실행기로 돌려준다.
 */
public final class LmsRepository {

    public static final String PRODUCTION_BASE_URL = LmsUrls.PRODUCTION_BASE;

    public interface TokenStore {
        void save(String token) throws IOException;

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

    private final HttpUrl baseUrl;
    private final TokenStore tokens;
    private final LmsCacheStore cache;
    private final Executor background;
    private final Executor main;

    // 연결하거나 해제할 때마다 1 오른다. 시작할 때와 다르면 늦게 온 결과이므로 버린다.
    private final AtomicLong connectionNumber = new AtomicLong();
    // 해제가 다른 스레드에서 바로 취소할 수 있게 둔다. 토큰을 아는 객체와 이어져 있어 끝나면 비운다.
    private volatile Call<LmsDtos.User> pendingCheck;

    /** @param background 스레드가 하나인 실행기. 둘 이상이면 저장과 삭제가 섞인다. */
    public LmsRepository(HttpUrl baseUrl, TokenStore tokens, LmsCacheStore cache,
                         Executor background, Executor main) {
        this.baseUrl = baseUrl;
        this.tokens = tokens;
        this.cache = cache;
        this.background = background;
        this.main = main;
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
        long startNumber = connectionNumber.get();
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
            if (connectionNumber.get() != startNumber) return ConnectResult.CANCELLED;
            return ConnectResult.failed(kindOf(e));
        }

        // 확인과 번호 올리기를 한 번에 해야 그 사이에 끼어든 해제를 놓치지 않는다.
        if (!connectionNumber.compareAndSet(startNumber, startNumber + 1)) {
            return ConnectResult.CANCELLED;
        }
        return saveSafely(token, userId)
                ? ConnectResult.SUCCESS
                : ConnectResult.failed(LmsError.Kind.SAVE_FAILED);
    }

    private long requestUserId(String token, long startNumber) throws IOException {
        // 아직 저장하지 않은 토큰이라, 이 토큰만 아는 통신 객체를 만들어 쓰고 버린다.
        LmsClient client = new LmsClient(new LmsUrls(baseUrl), () -> token);
        try {
            Call<LmsDtos.User> call = createApi(client).self();
            // 취소할 수 있게 먼저 내놓고 번호를 본다. 순서가 바뀌면 그 틈의 해제를 놓친다.
            pendingCheck = call;
            if (connectionNumber.get() != startNumber) {
                throw new IOException("그 사이에 해제되었습니다");
            }
            return readUserId(call.execute());
        } finally {
            pendingCheck = null;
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

    private static long readUserId(Response<LmsDtos.User> response) throws IOException {
        LmsError.Kind error = LmsError.ofResponse(response.code(),
                response.headers().get("WWW-Authenticate"),
                response.headers().get("Content-Type"),
                readErrorBody(response), true);
        if (error != null) throw new RejectedResponseException(error);

        LmsDtos.User user = response.body();
        if (user == null || user.id == null) {
            throw new RejectedResponseException(LmsError.Kind.BAD_RESPONSE);
        }
        return user.id;
    }

    // 본문을 읽다 끊겨도 응답 코드는 이미 받았으므로, 코드만으로 분류하게 null을 준다.
    private static String readErrorBody(Response<?> response) throws IOException {
        ResponseBody body = response.errorBody();
        return body == null ? null : body.string();
    }

    private static LmsError.Kind kindOf(Exception error) {
        if (error instanceof RejectedResponseException) {
            return ((RejectedResponseException) error).kind;
        }
        return LmsError.ofException(error);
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

    // ============================ 해제 ============================

    public void disconnect(DisconnectCallback callback) {
        // 배경 스레드가 토큰 확인 응답을 기다리는 중일 수 있어, 번호와 취소는 지금 바로 한다.
        connectionNumber.incrementAndGet();
        Call<LmsDtos.User> check = pendingCheck;
        if (check != null) check.cancel();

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

    /** 응답은 왔지만 연결할 수 없음. 응답 내용은 담지 않는다. */
    private static final class RejectedResponseException extends IOException {
        private final LmsError.Kind kind;

        RejectedResponseException(LmsError.Kind kind) {
            super("LMS가 요청을 받아들이지 않았습니다");
            this.kind = kind;
        }
    }
}
