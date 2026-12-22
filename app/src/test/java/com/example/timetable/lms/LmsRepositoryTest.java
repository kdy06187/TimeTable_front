package com.example.timetable.lms;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.HttpUrl;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LmsRepositoryTest {

    private static final Executor DIRECT = Runnable::run;

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private MockWebServer server;
    private File cacheFolder;
    private LmsCacheStore cacheStore;
    private FakeTokenStore tokenStore;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        cacheFolder = tempFolder.newFolder("lms");
        cacheStore = new LmsCacheStore(cacheFolder);
        tokenStore = new FakeTokenStore();
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    // ============================ 연결 ============================

    @Test
    public void connect_withValidToken_sendsExpectedRequestSavesAndBecomesConnected() throws Exception {
        server.enqueue(jsonOk("{\"id\":1001}"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-valid-token-123");

        assertEquals(ConnectOutcome.Type.SUCCESS, outcome.type);
        assertEquals(1, server.getRequestCount());
        RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("GET", request.getMethod());
        assertEquals("/api/v1/users/self", request.getPath());
        assertEquals("Bearer fake-valid-token-123", request.getHeader("Authorization"));

        assertEquals("fake-valid-token-123", tokenStore.savedToken());
        LmsCacheStore.SettingsResult settings = cacheStore.readSettings();
        assertEquals(LmsCacheStore.SettingsState.OK, settings.state());
        assertEquals(1001L, settings.settings().userId());
        assertFalse(settings.settings().tokenRejected());
        assertEquals(LmsRepository.Status.CONNECTED, loadStatusSync(repository));
    }

    @Test
    public void connect_trimsLeadingAndTrailingWhitespaceBeforeSendingAndSaving() throws Exception {
        server.enqueue(jsonOk("{\"id\":2002}"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "  \t fake-trimmed-token \n ");

        assertEquals(ConnectOutcome.Type.SUCCESS, outcome.type);
        RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("Bearer fake-trimmed-token", request.getHeader("Authorization"));
        assertEquals("fake-trimmed-token", tokenStore.savedToken());
    }

    @Test
    public void connect_with401Response_failsWithBadTokenAndDoesNotSave() {
        server.enqueue(new MockResponse()
                .setResponseCode(401)
                .addHeader("WWW-Authenticate", "Bearer realm=\"canvas\"")
                .setBody("{\"errors\":[{\"message\":\"Invalid access token.\"}]}"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-wrong-token");

        assertEquals(ConnectOutcome.Type.FAILURE, outcome.type);
        assertEquals(LmsError.Kind.BAD_TOKEN, outcome.error);
        assertNull(tokenStore.savedToken());
        assertEquals(LmsTokenStore.State.NONE, tokenStore.state());
        assertEquals(LmsCacheStore.SettingsState.MISSING, cacheStore.readSettings().state());
    }

    @Test
    public void connect_with401TruncatedBody_failsWithOfflineAndDoesNotSave() {
        StringBuilder longBody = new StringBuilder(65536);
        for (int i = 0; i < 4096; i++) {
            longBody.append("0123456789abcdef");
        }
        server.enqueue(new MockResponse()
                .setResponseCode(401)
                .addHeader("WWW-Authenticate", "Bearer realm=\"canvas\"")
                .setBody(longBody.toString())
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-truncated-401-token");

        assertEquals(ConnectOutcome.Type.FAILURE, outcome.type);
        assertEquals(LmsError.Kind.OFFLINE, outcome.error);
        assertNull(tokenStore.savedToken());
        assertEquals(LmsTokenStore.State.NONE, tokenStore.state());
        assertEquals(LmsCacheStore.SettingsState.MISSING, cacheStore.readSettings().state());
    }

    @Test
    public void connect_with403Response_failsWithBadTokenAndDoesNotSave() {
        server.enqueue(new MockResponse()
                .setResponseCode(403)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"errors\":[{\"message\":\"user not authorized\"}]}"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-forbidden-token");

        assertEquals(ConnectOutcome.Type.FAILURE, outcome.type);
        assertEquals(LmsError.Kind.BAD_TOKEN, outcome.error);
        assertNull(tokenStore.savedToken());
        assertEquals(LmsTokenStore.State.NONE, tokenStore.state());
        assertEquals(LmsCacheStore.SettingsState.MISSING, cacheStore.readSettings().state());
    }

    @Test
    public void connect_withBlankOrKoreanToken_failsWithBadTokenAndSendsNoRequest() {
        LmsRepository repository = createRepository(DIRECT);
        String[] invalidTokens = new String[]{null, "", "   ", "\t\n", "한글토큰", "fake-토큰-123"};

        for (String invalid : invalidTokens) {
            ConnectOutcome outcome = connectSync(repository, invalid);
            assertEquals(ConnectOutcome.Type.FAILURE, outcome.type);
            assertEquals(LmsError.Kind.BAD_TOKEN, outcome.error);
        }

        assertEquals(0, server.getRequestCount());
        assertNull(tokenStore.savedToken());
    }

    @Test
    public void connect_with500Response_failsWithServerError() {
        server.enqueue(new MockResponse().setResponseCode(500).setBody("internal error"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-token-500");

        assertEquals(ConnectOutcome.Type.FAILURE, outcome.type);
        assertEquals(LmsError.Kind.SERVER, outcome.error);
        assertNull(tokenStore.savedToken());
    }

    @Test
    public void connect_withHtml200Response_failsWithBadResponse() {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "text/html; charset=utf-8")
                .setBody("<html><body>점검 중</body></html>"));
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "text/html; charset=utf-8")
                .setBody("{\"id\":1}"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome htmlBodyOutcome = connectSync(repository, "fake-token-html-1");
        ConnectOutcome htmlHeaderOutcome = connectSync(repository, "fake-token-html-2");

        assertEquals(ConnectOutcome.Type.FAILURE, htmlBodyOutcome.type);
        assertEquals(LmsError.Kind.BAD_RESPONSE, htmlBodyOutcome.error);
        assertEquals(ConnectOutcome.Type.FAILURE, htmlHeaderOutcome.type);
        assertEquals(LmsError.Kind.BAD_RESPONSE, htmlHeaderOutcome.error);
        assertNull(tokenStore.savedToken());
    }

    @Test
    public void connect_withBrokenJsonResponse_failsWithBadResponse() {
        server.enqueue(jsonOk("{\"id\":123"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-token-broken-json");

        assertEquals(ConnectOutcome.Type.FAILURE, outcome.type);
        assertEquals(LmsError.Kind.BAD_RESPONSE, outcome.error);
        assertNull(tokenStore.savedToken());
    }

    @Test
    public void connect_withMissingUserId_failsWithBadResponse() {
        server.enqueue(jsonOk("{}"));
        server.enqueue(jsonOk("{\"name\":\"student\"}"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome emptyObjOutcome = connectSync(repository, "fake-token-no-id-1");
        ConnectOutcome otherFieldOutcome = connectSync(repository, "fake-token-no-id-2");

        assertEquals(ConnectOutcome.Type.FAILURE, emptyObjOutcome.type);
        assertEquals(LmsError.Kind.BAD_RESPONSE, emptyObjOutcome.error);
        assertEquals(ConnectOutcome.Type.FAILURE, otherFieldOutcome.type);
        assertEquals(LmsError.Kind.BAD_RESPONSE, otherFieldOutcome.error);
        assertNull(tokenStore.savedToken());
    }

    @Test
    public void connect_with302Redirect_doesNotFollowRedirectAndFailsWithBadResponse() throws Exception {
        MockWebServer otherServer = new MockWebServer();
        otherServer.start();
        try {
            server.enqueue(new MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", otherServer.url("/steal").toString()));
            LmsRepository repository = createRepository(DIRECT);

            ConnectOutcome outcome = connectSync(repository, "fake-token-redirect");

            assertEquals(ConnectOutcome.Type.FAILURE, outcome.type);
            assertEquals(LmsError.Kind.BAD_RESPONSE, outcome.error);
            assertEquals(1, server.getRequestCount());
            assertEquals(0, otherServer.getRequestCount());
            assertNull(tokenStore.savedToken());
        } finally {
            otherServer.shutdown();
        }
    }

    @Test
    public void connect_whenServerIsUnreachable_failsWithOffline() throws Exception {
        MockWebServer closedServer = new MockWebServer();
        closedServer.start();
        HttpUrl closedUrl = closedServer.url("/");
        closedServer.shutdown();

        LmsRepository repository = new LmsRepository(closedUrl, tokenStore, cacheStore, DIRECT, DIRECT,
                System::currentTimeMillis);

        ConnectOutcome outcome = connectSync(repository, "fake-token-offline");

        assertEquals(ConnectOutcome.Type.FAILURE, outcome.type);
        assertEquals(LmsError.Kind.OFFLINE, outcome.error);
        assertNull(tokenStore.savedToken());
    }

    // ============================ 저장 ============================

    @Test
    public void connect_whenTokenSaveFails_failsWithSaveFailedAndKeepsPreviousSettings() throws Exception {
        tokenStore.seed("fake-old-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        File cachedData = new File(cacheFolder, "assignments.json");
        writeText(cachedData, "[{\"id\":1}]");

        tokenStore.setFailSaveWithIo(true);
        server.enqueue(jsonOk("{\"id\":20}"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-new-token");

        assertEquals(ConnectOutcome.Type.FAILURE, outcome.type);
        assertEquals(LmsError.Kind.SAVE_FAILED, outcome.error);
        assertEquals("fake-old-token", tokenStore.savedToken());
        LmsCacheStore.SettingsResult settings = cacheStore.readSettings();
        assertEquals(LmsCacheStore.SettingsState.OK, settings.state());
        assertEquals(10L, settings.settings().userId());
        assertFalse(settings.settings().tokenRejected());
        assertTrue(cachedData.exists());
        assertEquals(LmsRepository.Status.CONNECTED, loadStatusSync(repository));
    }

    @Test
    public void connect_withDifferentUser_deletesOldCachedFiles() throws Exception {
        tokenStore.seed("fake-user10-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        File cachedData = new File(cacheFolder, "assignments.json");
        File nestedDir = new File(cacheFolder, "notices");
        File nestedFile = new File(nestedDir, "list.json");
        assertTrue(nestedDir.mkdirs());
        writeText(cachedData, "[]");
        writeText(nestedFile, "[]");

        server.enqueue(jsonOk("{\"id\":20}"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-user20-token");

        assertEquals(ConnectOutcome.Type.SUCCESS, outcome.type);
        assertFalse(cachedData.exists());
        assertFalse(nestedDir.exists());
        assertEquals("fake-user20-token", tokenStore.savedToken());
        assertEquals(20L, cacheStore.readSettings().settings().userId());
        assertFalse(cacheStore.readSettings().settings().tokenRejected());
    }

    @Test
    public void connect_withSameUser_preservesOldCachedFiles() throws Exception {
        tokenStore.seed("fake-old-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, true)));
        File cachedData = new File(cacheFolder, "assignments.json");
        writeText(cachedData, "[{\"id\":1}]");

        server.enqueue(jsonOk("{\"id\":10}"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-refreshed-token");

        assertEquals(ConnectOutcome.Type.SUCCESS, outcome.type);
        assertTrue(cachedData.exists());
        assertEquals("fake-refreshed-token", tokenStore.savedToken());
        assertEquals(10L, cacheStore.readSettings().settings().userId());
        assertFalse(cacheStore.readSettings().settings().tokenRejected());
        assertEquals(LmsRepository.Status.CONNECTED, loadStatusSync(repository));
    }

    @Test
    public void connect_whenPreviousSettingsAreBroken_deletesOldCachedFiles() throws Exception {
        tokenStore.seed("fake-old-token", LmsTokenStore.State.OK);
        writeText(new File(cacheFolder, "settings.json"), "{broken");
        File cachedData = new File(cacheFolder, "assignments.json");
        writeText(cachedData, "[{\"id\":1}]");

        server.enqueue(jsonOk("{\"id\":10}"));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-new-token");

        assertEquals(ConnectOutcome.Type.SUCCESS, outcome.type);
        assertFalse(cachedData.exists());
        LmsCacheStore.SettingsResult settings = cacheStore.readSettings();
        assertEquals(LmsCacheStore.SettingsState.OK, settings.state());
        assertEquals(10L, settings.settings().userId());
        assertFalse(settings.settings().tokenRejected());
    }

    @Test
    public void connect_when401WhileAlreadyConnected_keepsPreviousConnectionIntact() throws Exception {
        tokenStore.seed("fake-good-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        File cachedData = new File(cacheFolder, "assignments.json");
        writeText(cachedData, "[{\"id\":1}]");

        server.enqueue(new MockResponse().setResponseCode(401));
        LmsRepository repository = createRepository(DIRECT);

        ConnectOutcome outcome = connectSync(repository, "fake-bad-token");

        assertEquals(ConnectOutcome.Type.FAILURE, outcome.type);
        assertEquals(LmsError.Kind.BAD_TOKEN, outcome.error);
        assertEquals("fake-good-token", tokenStore.savedToken());
        assertEquals(10L, cacheStore.readSettings().settings().userId());
        assertFalse(cacheStore.readSettings().settings().tokenRejected());
        assertTrue(cachedData.exists());
        assertEquals(LmsRepository.Status.CONNECTED, loadStatusSync(repository));
    }

    // ============================ 상태 ============================

    @Test
    public void loadStatus_returnsStorageErrorWhenTokenStateIsTemporary() {
        tokenStore.seed("fake-token", LmsTokenStore.State.TEMPORARY);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        LmsRepository repository = createRepository(DIRECT);

        assertEquals(LmsRepository.Status.STORAGE_ERROR, loadStatusSync(repository));
    }

    @Test
    public void loadStatus_returnsConnectedWhenTokenOkAndSettingsValidAndNotRejected() {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        LmsRepository repository = createRepository(DIRECT);

        assertEquals(LmsRepository.Status.CONNECTED, loadStatusSync(repository));
    }

    @Test
    public void loadStatus_returnsNotConnectedWhenTokenNoneAndNoOtherFiles() throws Exception {
        writeText(new File(cacheFolder, "token.bin"), "ignored");
        LmsRepository repository = createRepository(DIRECT);

        assertEquals(LmsRepository.Status.NOT_CONNECTED, loadStatusSync(repository));
    }

    @Test
    public void loadStatus_returnsNeedsReconnectWhenTokenStateIsLost() {
        tokenStore.seed(null, LmsTokenStore.State.LOST);
        LmsRepository repository = createRepository(DIRECT);

        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, loadStatusSync(repository));
    }

    @Test
    public void loadStatus_returnsNeedsReconnectWhenOnlyTokenExists() {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        LmsRepository repository = createRepository(DIRECT);

        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, loadStatusSync(repository));
    }

    @Test
    public void loadStatus_returnsNeedsReconnectWhenOnlySettingsOrOtherFilesExist() throws Exception {
        LmsRepository repository = createRepository(DIRECT);

        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, loadStatusSync(repository));

        assertTrue(cacheStore.deleteOtherFiles());
        writeText(new File(cacheFolder, "assignments.json"), "[]");
        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, loadStatusSync(repository));
    }

    @Test
    public void loadStatus_returnsNeedsReconnectWhenTokenIsRejected() {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, true)));
        LmsRepository repository = createRepository(DIRECT);

        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, loadStatusSync(repository));
    }

    @Test
    public void loadStatus_returnsNeedsReconnectWhenSettingsAreBroken() throws Exception {
        writeText(new File(cacheFolder, "settings.json"), "{broken");
        LmsRepository repository = createRepository(DIRECT);

        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, loadStatusSync(repository));

        tokenStore.seed(null, LmsTokenStore.State.NONE);
        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, loadStatusSync(repository));
    }

    // ============================ 해제 및 동시성 ============================

    @Test
    public void disconnect_clearsTokenAndDeletesCacheAndBecomesNotConnected() throws Exception {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        File cachedData = new File(cacheFolder, "assignments.json");
        writeText(cachedData, "[]");
        LmsRepository repository = createRepository(DIRECT);

        boolean allDeleted = disconnectSync(repository);

        assertTrue(allDeleted);
        assertNull(tokenStore.savedToken());
        assertEquals(LmsTokenStore.State.NONE, tokenStore.state());
        assertFalse(cachedData.exists());
        assertFalse(cacheStore.hasOtherFiles());
        assertEquals(LmsRepository.Status.NOT_CONNECTED, loadStatusSync(repository));
    }

    @Test
    public void disconnect_whenTokenClearReturnsFalse_stillDeletesCacheAndReportsFalse() throws Exception {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        tokenStore.setClearReturnValue(false);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        File cachedData = new File(cacheFolder, "assignments.json");
        writeText(cachedData, "[]");
        LmsRepository repository = createRepository(DIRECT);

        boolean allDeleted = disconnectSync(repository);

        assertFalse(allDeleted);
        assertFalse(cachedData.exists());
        assertFalse(cacheStore.hasOtherFiles());
    }

    @Test
    public void disconnect_worksWhenTokenStateIsTemporary() throws Exception {
        tokenStore.seed("fake-token", LmsTokenStore.State.TEMPORARY);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        File cachedData = new File(cacheFolder, "assignments.json");
        writeText(cachedData, "[]");
        LmsRepository repository = createRepository(DIRECT);

        assertEquals(LmsRepository.Status.STORAGE_ERROR, loadStatusSync(repository));
        assertTrue(disconnectSync(repository));
        assertEquals(LmsTokenStore.State.NONE, tokenStore.state());
        assertFalse(cacheStore.hasOtherFiles());
        assertEquals(LmsRepository.Status.NOT_CONNECTED, loadStatusSync(repository));
    }

    @Test
    public void disconnect_whileWaitingForConnectResponse_cancelsConnectAndSavesNothing() throws Exception {
        ExecutorService singleThread = Executors.newSingleThreadExecutor();
        CountDownLatch requestArrived = new CountDownLatch(1);
        CountDownLatch releaseServer = new CountDownLatch(1);
        CountDownLatch connectDone = new CountDownLatch(1);
        CountDownLatch disconnectDone = new CountDownLatch(1);
        AtomicReference<ConnectOutcome> connectOutcome = new AtomicReference<>();
        AtomicReference<Boolean> disconnectOutcome = new AtomicReference<>();

        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                requestArrived.countDown();
                releaseServer.await(5, TimeUnit.SECONDS);
                return jsonOk("{\"id\":42}");
            }
        });

        try {
            LmsRepository repository = createRepository(singleThread);
            repository.connect("fake-inflight-token", recordingCallback(connectOutcome, connectDone));

            assertTrue(requestArrived.await(5, TimeUnit.SECONDS));

            repository.disconnect(allDeleted -> {
                disconnectOutcome.set(allDeleted);
                disconnectDone.countDown();
            });

            assertTrue(connectDone.await(5, TimeUnit.SECONDS));
            assertTrue(disconnectDone.await(5, TimeUnit.SECONDS));

            assertEquals(ConnectOutcome.Type.CANCELLED, connectOutcome.get().type);
            assertEquals(Boolean.TRUE, disconnectOutcome.get());
            assertNull(tokenStore.savedToken());
            assertTrue(tokenStore.savedHistory().isEmpty());
            assertEquals(LmsCacheStore.SettingsState.MISSING, cacheStore.readSettings().state());
        } finally {
            releaseServer.countDown();
            singleThread.shutdownNow();
        }
    }

    @Test
    public void connect_rightAfterDisconnect_doesNotSaveStaleResponseFromCancelledConnect() throws Exception {
        ExecutorService singleThread = Executors.newSingleThreadExecutor();
        CountDownLatch firstRequestArrived = new CountDownLatch(1);
        CountDownLatch releaseFirstResponse = new CountDownLatch(1);
        CountDownLatch firstConnectDone = new CountDownLatch(1);
        CountDownLatch disconnectDone = new CountDownLatch(1);
        CountDownLatch secondConnectDone = new CountDownLatch(1);
        AtomicReference<ConnectOutcome> firstOutcome = new AtomicReference<>();
        AtomicReference<Boolean> disconnectOutcome = new AtomicReference<>();
        AtomicReference<ConnectOutcome> secondOutcome = new AtomicReference<>();

        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                String auth = request.getHeader("Authorization");
                if ("Bearer fake-old-token".equals(auth)) {
                    firstRequestArrived.countDown();
                    releaseFirstResponse.await(5, TimeUnit.SECONDS);
                    return jsonOk("{\"id\":101}");
                }
                if ("Bearer fake-new-token".equals(auth)) {
                    return jsonOk("{\"id\":202}");
                }
                return new MockResponse().setResponseCode(401);
            }
        });

        try {
            LmsRepository repository = createRepository(singleThread);
            repository.connect("fake-old-token", recordingCallback(firstOutcome, firstConnectDone));

            assertTrue(firstRequestArrived.await(5, TimeUnit.SECONDS));

            repository.disconnect(allDeleted -> {
                disconnectOutcome.set(allDeleted);
                disconnectDone.countDown();
            });
            repository.connect("fake-new-token", recordingCallback(secondOutcome, secondConnectDone));
            releaseFirstResponse.countDown();

            assertTrue(firstConnectDone.await(5, TimeUnit.SECONDS));
            assertTrue(disconnectDone.await(5, TimeUnit.SECONDS));
            assertTrue(secondConnectDone.await(5, TimeUnit.SECONDS));

            assertEquals(ConnectOutcome.Type.CANCELLED, firstOutcome.get().type);
            assertEquals(Boolean.TRUE, disconnectOutcome.get());
            assertEquals(ConnectOutcome.Type.SUCCESS, secondOutcome.get().type);
            assertEquals(Collections.singletonList("fake-new-token"), tokenStore.savedHistory());
            assertEquals("fake-new-token", tokenStore.savedToken());
            LmsCacheStore.SettingsResult settings = cacheStore.readSettings();
            assertEquals(LmsCacheStore.SettingsState.OK, settings.state());
            assertEquals(202L, settings.settings().userId());
            assertFalse(settings.settings().tokenRejected());

            CountDownLatch statusDone = new CountDownLatch(1);
            AtomicReference<LmsRepository.Status> status = new AtomicReference<>();
            repository.loadStatus(result -> {
                status.set(result);
                statusDone.countDown();
            });
            assertTrue(statusDone.await(5, TimeUnit.SECONDS));
            assertEquals(LmsRepository.Status.CONNECTED, status.get());
        } finally {
            releaseFirstResponse.countDown();
            singleThread.shutdownNow();
        }
    }

    @Test
    public void callbacksAreDeliveredWhenTokenStoreThrowsRuntimeException() throws Exception {
        LmsRepository repository = createRepository(DIRECT);

        tokenStore.setFailStateWithRuntime(true);
        assertEquals(LmsRepository.Status.STORAGE_ERROR, loadStatusSync(repository));
        tokenStore.setFailStateWithRuntime(false);

        tokenStore.setFailSaveWithRuntime(true);
        server.enqueue(jsonOk("{\"id\":55}"));
        ConnectOutcome connectOutcome = connectSync(repository, "fake-token-runtime");
        assertEquals(ConnectOutcome.Type.FAILURE, connectOutcome.type);
        assertEquals(LmsError.Kind.SAVE_FAILED, connectOutcome.error);
        tokenStore.setFailSaveWithRuntime(false);

        File cachedData = new File(cacheFolder, "assignments.json");
        writeText(cachedData, "[]");
        tokenStore.setFailClearWithRuntime(true);
        AtomicBoolean disconnectCallbackCalled = new AtomicBoolean(false);
        AtomicReference<Boolean> disconnectResult = new AtomicReference<>();
        repository.disconnect(allDeleted -> {
            disconnectCallbackCalled.set(true);
            disconnectResult.set(allDeleted);
        });
        assertTrue(disconnectCallbackCalled.get());
        assertEquals(Boolean.FALSE, disconnectResult.get());
        assertFalse(cachedData.exists());
    }

    // ============================ 도우미 ============================

    private LmsRepository createRepository(Executor background) {
        return new LmsRepository(server.url("/"), tokenStore, cacheStore, background, DIRECT,
                System::currentTimeMillis);
    }

    private static MockResponse jsonOk(String body) {
        return new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .setBody(body);
    }

    private static LmsRepository.Status loadStatusSync(LmsRepository repository) {
        AtomicReference<LmsRepository.Status> result = new AtomicReference<>();
        repository.loadStatus(result::set);
        assertNotNull(result.get());
        return result.get();
    }

    private static ConnectOutcome connectSync(LmsRepository repository, String rawToken) {
        AtomicReference<ConnectOutcome> result = new AtomicReference<>();
        repository.connect(rawToken, recordingCallback(result, null));
        assertNotNull(result.get());
        return result.get();
    }

    private static boolean disconnectSync(LmsRepository repository) {
        AtomicReference<Boolean> result = new AtomicReference<>();
        repository.disconnect(result::set);
        assertNotNull(result.get());
        return result.get();
    }

    private static LmsRepository.ConnectCallback recordingCallback(
            AtomicReference<ConnectOutcome> sink, CountDownLatch latch) {
        return new LmsRepository.ConnectCallback() {
            @Override
            public void onSuccess() {
                sink.set(new ConnectOutcome(ConnectOutcome.Type.SUCCESS, null));
                if (latch != null) latch.countDown();
            }

            @Override
            public void onFailure(LmsError.Kind kind) {
                sink.set(new ConnectOutcome(ConnectOutcome.Type.FAILURE, kind));
                if (latch != null) latch.countDown();
            }

            @Override
            public void onCancelled() {
                sink.set(new ConnectOutcome(ConnectOutcome.Type.CANCELLED, null));
                if (latch != null) latch.countDown();
            }
        };
    }

    private static void writeText(File file, String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static final class ConnectOutcome {
        enum Type { SUCCESS, FAILURE, CANCELLED }

        final Type type;
        final LmsError.Kind error;

        ConnectOutcome(Type type, LmsError.Kind error) {
            this.type = type;
            this.error = error;
        }
    }

    private static final class FakeTokenStore implements LmsRepository.TokenStore {
        private String savedToken;
        private LmsTokenStore.State currentState = LmsTokenStore.State.NONE;
        private boolean failSaveWithIo;
        private boolean failSaveWithRuntime;
        private boolean failStateWithRuntime;
        private boolean clearReturnValue = true;
        private boolean failClearWithRuntime;
        private final List<String> savedHistory = new ArrayList<>();

        synchronized void seed(String token, LmsTokenStore.State state) {
            this.savedToken = token;
            this.currentState = state;
        }

        synchronized void setFailSaveWithIo(boolean fail) {
            this.failSaveWithIo = fail;
        }

        synchronized void setFailSaveWithRuntime(boolean fail) {
            this.failSaveWithRuntime = fail;
        }

        synchronized void setFailStateWithRuntime(boolean fail) {
            this.failStateWithRuntime = fail;
        }

        synchronized void setClearReturnValue(boolean value) {
            this.clearReturnValue = value;
        }

        synchronized void setFailClearWithRuntime(boolean fail) {
            this.failClearWithRuntime = fail;
        }

        synchronized String savedToken() {
            return savedToken;
        }

        synchronized List<String> savedHistory() {
            return new ArrayList<>(savedHistory);
        }

        @Override
        public synchronized void save(String token) throws IOException {
            if (failSaveWithRuntime) throw new RuntimeException("fake save runtime error");
            if (failSaveWithIo) throw new IOException("fake save io error");
            savedToken = token;
            currentState = LmsTokenStore.State.OK;
            savedHistory.add(token);
        }

        @Override
        public synchronized String token() throws IOException {
            if (savedToken == null) throw new IOException("fake token missing");
            return savedToken;
        }

        @Override
        public synchronized LmsTokenStore.State state() {
            if (failStateWithRuntime) throw new RuntimeException("fake state runtime error");
            return currentState;
        }

        @Override
        public synchronized boolean clear() {
            if (failClearWithRuntime) throw new RuntimeException("fake clear runtime error");
            if (!clearReturnValue) return false;
            savedToken = null;
            currentState = LmsTokenStore.State.NONE;
            return true;
        }
    }
}
