package com.example.timetable.lms;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.HttpUrl;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LmsModulesTest {

    private static final Executor DIRECT = Runnable::run;
    private static final long THIRTY_MINUTES_MS = 30 * 60 * 1000L;
    private static final long BASE_TIME = 1798000000000L;

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private MockWebServer server;
    private File cacheFolder;
    private LmsCacheStore cacheStore;
    private FakeTokenStore tokenStore;
    private AtomicLong fakeClock;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        cacheFolder = tempFolder.newFolder("lms");
        cacheStore = new LmsCacheStore(cacheFolder);
        tokenStore = new FakeTokenStore();
        fakeClock = new AtomicLong(BASE_TIME);
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void refreshModules_sendsExpectedRequestUrlAndMapsNamesWithFallback() throws Exception {
        seedConnected(1001L, "fake-valid-token");
        server.enqueue(jsonOk("["
                + "{\"id\":101,\"name\":\"  1주차 오리엔테이션  \"},"
                + "{\"id\":102,\"name\":\"   \"},"
                + "{\"id\":103,\"name\":null}"
                + "]"));

        LmsRepository repository = createRepository(DIRECT);
        ModulesOutcome outcome = refreshModulesSync(repository, 10L, false);

        assertEquals(ModulesOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
        assertNull(outcome.result.error());
        assertEquals(1, server.getRequestCount());

        RecordedRequest req = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(req);
        assertEquals("GET", req.getMethod());
        assertEquals("Bearer fake-valid-token", req.getHeader("Authorization"));
        HttpUrl url = req.getRequestUrl();
        assertNotNull(url);
        assertEquals("/api/v1/courses/10/modules", url.encodedPath());
        assertEquals("50", url.queryParameter("per_page"));
        assertEquals(1, url.querySize());

        LmsModels.CourseModules data = outcome.result.data();
        assertNotNull(data);
        assertEquals(10L, data.courseId());
        assertEquals(BASE_TIME, data.fetchedAt());
        List<LmsModels.Module> modules = data.modules();
        assertEquals(3, modules.size());
        assertEquals(101L, modules.get(0).id());
        assertEquals("1주차 오리엔테이션", modules.get(0).name());
        assertEquals(102L, modules.get(1).id());
        assertEquals("이름 없는 목록", modules.get(1).name());
        assertEquals(103L, modules.get(2).id());
        assertEquals("이름 없는 목록", modules.get(2).name());

        LmsModels.CourseModules persisted = cacheStore.readModules(10L);
        assertNotNull(persisted);
        assertEquals(3, persisted.modules().size());
    }

    @Test
    public void refreshModules_followsMultiplePagesIncludingEmptyPageAndDeduplicatesIds() {
        seedConnected(1001L, "fake-token");
        String page2 = server.url("/api/v1/courses/10/modules?per_page=50&page=2").toString();
        String page3 = server.url("/api/v1/courses/10/modules?per_page=50&page=3").toString();

        server.enqueue(jsonOk("[{\"id\":1,\"name\":\"1주차\"}]")
                .addHeader("Link", "<" + page2 + ">; rel=\"next\", <" + page3 + ">; rel=\"last\""));
        server.enqueue(jsonOk("[]")
                .addHeader("Link", "<" + page3 + ">; rel=\"next\""));
        server.enqueue(jsonOk("[{\"id\":1,\"name\":\"중복 1주차\"},{\"id\":2,\"name\":\"2주차\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        ModulesOutcome outcome = refreshModulesSync(repository, 10L, false);

        assertEquals(ModulesOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        assertEquals(3, server.getRequestCount());

        List<LmsModels.Module> modules = outcome.result.data().modules();
        assertEquals(2, modules.size());
        assertEquals(1L, modules.get(0).id());
        assertEquals("1주차", modules.get(0).name());
        assertEquals(2L, modules.get(1).id());
        assertEquals("2주차", modules.get(1).name());
    }

    @Test
    public void refreshModules_skipsWithinThirtyMinutesAndRefreshesAtBoundaryForceOrClockRollback() {
        seedConnected(1001L, "fake-token");
        assertTrue(cacheStore.saveModules(new LmsModels.CourseModules(
                10L, BASE_TIME, Collections.singletonList(new LmsModels.Module(1L, "예전 주차")))));

        LmsRepository repository = createRepository(DIRECT);

        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS - 1L);
        ModulesOutcome justBefore = refreshModulesSync(repository, 10L, false);
        assertEquals(0, server.getRequestCount());
        assertNull(justBefore.result.error());
        assertEquals("예전 주차", justBefore.result.data().modules().get(0).name());

        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS);
        server.enqueue(jsonOk("[{\"id\":2,\"name\":\"30분 경계 주차\"}]"));
        ModulesOutcome atBoundary = refreshModulesSync(repository, 10L, false);
        assertEquals(1, server.getRequestCount());
        assertEquals(BASE_TIME + THIRTY_MINUTES_MS, atBoundary.result.data().fetchedAt());
        assertEquals("30분 경계 주차", atBoundary.result.data().modules().get(0).name());

        // 30분 안이어도 force=true이면 새로 받는다.
        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS + 1000L);
        server.enqueue(jsonOk("[{\"id\":3,\"name\":\"강제 갱신 주차\"}]"));
        ModulesOutcome forced = refreshModulesSync(repository, 10L, true);
        assertEquals(2, server.getRequestCount());
        assertEquals("강제 갱신 주차", forced.result.data().modules().get(0).name());

        // 시계가 과거로 돌아가 fetchedAt보다 이르면 오래된 것으로 보고 새로 받는다.
        fakeClock.set(BASE_TIME);
        server.enqueue(jsonOk("[{\"id\":4,\"name\":\"시계 되돌림 주차\"}]"));
        ModulesOutcome rolledBack = refreshModulesSync(repository, 10L, false);
        assertEquals(3, server.getRequestCount());
        assertEquals("시계 되돌림 주차", rolledBack.result.data().modules().get(0).name());
    }

    @Test
    public void refreshModules_storesAndTracksFreshnessSeparatelyPerCourse() {
        seedConnected(1001L, "fake-token");
        long tenMinutes = 10 * 60 * 1000L;
        LmsRepository repository = createRepository(DIRECT);

        server.enqueue(jsonOk("[{\"id\":101,\"name\":\"자료구조 1주차\"}]"));
        refreshModulesSync(repository, 10L, false);
        assertEquals(1, server.getRequestCount());

        fakeClock.set(BASE_TIME + tenMinutes);
        server.enqueue(jsonOk("[{\"id\":201,\"name\":\"운영체제 1주차\"}]"));
        refreshModulesSync(repository, 20L, false);
        assertEquals(2, server.getRequestCount());

        assertEquals("자료구조 1주차", cacheStore.readModules(10L).modules().get(0).name());
        assertEquals("운영체제 1주차", cacheStore.readModules(20L).modules().get(0).name());
        assertNull(cacheStore.readModules(30L));

        // 30분 시점: 과목 10은 만료, 과목 20은 20분 경과로 여전히 유효하다.
        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS);
        ModulesOutcome course20Cached = refreshModulesSync(repository, 20L, false);
        assertEquals(2, server.getRequestCount());
        assertEquals("운영체제 1주차", course20Cached.result.data().modules().get(0).name());

        server.enqueue(jsonOk("[{\"id\":102,\"name\":\"자료구조 2주차\"}]"));
        ModulesOutcome course10Updated = refreshModulesSync(repository, 10L, false);
        assertEquals(3, server.getRequestCount());
        assertEquals("자료구조 2주차", course10Updated.result.data().modules().get(0).name());
        assertEquals("운영체제 1주차", cacheStore.readModules(20L).modules().get(0).name());
        assertEquals(BASE_TIME + tenMinutes, cacheStore.readModules(20L).fetchedAt());
    }

    @Test
    public void refreshModules_whenErrorOccurs_preservesPreviouslySavedModules() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        assertTrue(cacheStore.saveModules(new LmsModels.CourseModules(
                10L, oldTime, Collections.singletonList(new LmsModels.Module(1L, "예전 주차")))));

        LmsRepository repository = createRepository(DIRECT);

        // 500 서버 오류
        server.enqueue(new MockResponse().setResponseCode(500).setBody("server error"));
        ModulesOutcome serverError = refreshModulesSync(repository, 10L, false);
        assertEquals(LmsRepository.Status.CONNECTED, serverError.result.status());
        assertEquals(LmsError.Kind.SERVER, serverError.result.error());
        assertEquals("예전 주차", serverError.result.data().modules().get(0).name());
        assertEquals(oldTime, cacheStore.readModules(10L).fetchedAt());

        // 둘째 쪽 실패
        String page2 = server.url("/api/v1/courses/10/modules?page=2").toString();
        server.enqueue(jsonOk("[{\"id\":2,\"name\":\"첫 쪽\"}]")
                .addHeader("Link", "<" + page2 + ">; rel=\"next\""));
        server.enqueue(new MockResponse().setResponseCode(500).setBody("page 2 error"));
        ModulesOutcome page2Error = refreshModulesSync(repository, 10L, false);
        assertEquals(LmsError.Kind.SERVER, page2Error.result.error());
        assertEquals(1L, cacheStore.readModules(10L).modules().get(0).id());

        // 필수 값(id) 빠진 응답
        server.enqueue(jsonOk("[{\"name\":\"번호 없는 주차\"}]"));
        ModulesOutcome badBody = refreshModulesSync(repository, 10L, false);
        assertEquals(LmsError.Kind.BAD_RESPONSE, badBody.result.error());
        assertEquals(1L, cacheStore.readModules(10L).modules().get(0).id());
    }

    @Test
    public void refreshModules_handlesTokenExpired401Permission401AndOffline() throws Exception {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        assertTrue(cacheStore.saveModules(new LmsModels.CourseModules(
                10L, oldTime, Collections.singletonList(new LmsModels.Module(1L, "보관 주차")))));

        LmsRepository repository = createRepository(DIRECT);

        // 권한 없음 401(WWW-Authenticate 없음): 토큰 유지, 연결 유지
        server.enqueue(new MockResponse()
                .setResponseCode(401)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"errors\":[{\"message\":\"user not authorized\"}]}"));
        ModulesOutcome noPermission = refreshModulesSync(repository, 10L, false);
        assertEquals(LmsRepository.Status.CONNECTED, noPermission.result.status());
        assertEquals(LmsError.Kind.NO_PERMISSION, noPermission.result.error());
        assertFalse(cacheStore.readSettings().settings().tokenRejected());
        assertEquals("보관 주차", noPermission.result.data().modules().get(0).name());

        // 토큰 만료 401: 다시 연결 필요, 토큰과 저장 자료는 유지
        server.enqueue(new MockResponse()
                .setResponseCode(401)
                .addHeader("WWW-Authenticate", "Bearer realm=\"canvas\"")
                .addHeader("Content-Type", "application/json")
                .setBody("{\"errors\":[{\"message\":\"Invalid access token.\"}]}"));
        ModulesOutcome expired = refreshModulesSync(repository, 10L, false);
        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, expired.result.status());
        assertEquals(LmsError.Kind.TOKEN_EXPIRED, expired.result.error());
        assertEquals("fake-token", tokenStore.savedToken());
        assertTrue(cacheStore.readSettings().settings().tokenRejected());
        assertEquals("보관 주차", cacheStore.readModules(10L).modules().get(0).name());

        // 인터넷 없음(닫힌 포트 접속 실패)
        seedConnected(1001L, "fake-token");
        MockWebServer closedServer = new MockWebServer();
        closedServer.start(InetAddress.getByName("127.0.0.1"), 0);
        HttpUrl closedUrl = closedServer.url("/");
        closedServer.shutdown();

        LmsRepository offlineRepo = new LmsRepository(
                closedUrl, tokenStore, cacheStore, DIRECT, DIRECT, fakeClock::get);
        ModulesOutcome offline = refreshModulesSync(offlineRepo, 10L, false);
        assertEquals(LmsRepository.Status.CONNECTED, offline.result.status());
        assertEquals(LmsError.Kind.OFFLINE, offline.result.error());
        assertEquals("보관 주차", offline.result.data().modules().get(0).name());
        assertEquals(oldTime, cacheStore.readModules(10L).fetchedAt());
    }

    @Test
    public void disconnect_deletesModulesJsonAndCancelsInFlightRefreshWithoutSaving()
            throws Exception {
        seedConnected(1001L, "fake-token");
        assertTrue(cacheStore.saveModules(new LmsModels.CourseModules(
                10L, BASE_TIME, Collections.singletonList(new LmsModels.Module(1L, "예전 주차")))));
        assertTrue(cacheStore.saveModules(new LmsModels.CourseModules(
                20L, BASE_TIME, Collections.singletonList(new LmsModels.Module(2L, "다른 과목")))));

        ExecutorService singleThread = Executors.newSingleThreadExecutor();
        CountDownLatch requestArrived = new CountDownLatch(1);
        CountDownLatch releaseServer = new CountDownLatch(1);
        CountDownLatch refreshDone = new CountDownLatch(1);
        CountDownLatch disconnectDone = new CountDownLatch(1);
        AtomicReference<ModulesOutcome> refreshOutcome = new AtomicReference<>();
        AtomicReference<Boolean> disconnectOutcome = new AtomicReference<>();

        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                requestArrived.countDown();
                releaseServer.await(5, TimeUnit.SECONDS);
                return jsonOk("[{\"id\":99,\"name\":\"저장되면 안 됨\"}]");
            }
        });

        try {
            LmsRepository repository = createRepository(singleThread);
            repository.refreshModules(10L, true, recordingCallback(refreshOutcome, refreshDone));

            assertTrue(requestArrived.await(5, TimeUnit.SECONDS));

            repository.disconnect(allDeleted -> {
                disconnectOutcome.set(allDeleted);
                disconnectDone.countDown();
            });

            assertTrue(refreshDone.await(5, TimeUnit.SECONDS));
            assertTrue(disconnectDone.await(5, TimeUnit.SECONDS));

            assertEquals(ModulesOutcome.Type.CANCELLED, refreshOutcome.get().type);
            assertEquals(Boolean.TRUE, disconnectOutcome.get());
            assertNull(tokenStore.savedToken());
            assertFalse(new File(cacheFolder, "modules.json").exists());
            assertNull(cacheStore.readModules(10L));
            assertNull(cacheStore.readModules(20L));
            assertFalse(cacheStore.hasOtherFiles());
        } finally {
            releaseServer.countDown();
            singleThread.shutdownNow();
        }
    }

    @Test
    public void readAndSaveModules_handlesBrokenFilesWrongVersionMissingFieldsAndRecovery()
            throws Exception {
        assertNull(cacheStore.readModules(10L));

        File file = new File(cacheFolder, "modules.json");
        String[] invalidContents = new String[]{
                "",
                "   ",
                "{broken",
                "null",
                "[]",
                "123",
                "{\"version\":2,\"courses\":[]}",
                "{\"version\":0,\"courses\":[]}",
                "{\"courses\":[]}",
                "{\"version\":1}",
                "{\"version\":1,\"courses\":[null]}",
                "{\"version\":1,\"courses\":[{\"fetchedAt\":1000,\"modules\":[]}]}",
                "{\"version\":1,\"courses\":[{\"courseId\":10,\"modules\":[]}]}",
                "{\"version\":1,\"courses\":[{\"courseId\":10,\"fetchedAt\":1000}]}",
                "{\"version\":1,\"courses\":[{\"courseId\":10,\"fetchedAt\":1000,\"modules\":[null]}]}",
                "{\"version\":1,\"courses\":[{\"courseId\":10,\"fetchedAt\":1000,\"modules\":[{\"name\":\"1주차\"}]}]}",
                "{\"version\":1,\"courses\":[{\"courseId\":10,\"fetchedAt\":1000,\"modules\":[{\"id\":1}]}]}"
        };
        for (String content : invalidContents) {
            writeText(file, content);
            assertNull(cacheStore.readModules(10L));
        }

        // 깨진 파일이 있어도 새 저장은 정상으로 덮어쓴다.
        LmsModels.CourseModules recovered = new LmsModels.CourseModules(
                10L, BASE_TIME, Arrays.asList(
                        new LmsModels.Module(1L, "1주차"),
                        new LmsModels.Module(2L, "2주차")));
        assertTrue(cacheStore.saveModules(recovered));
        assertFalse(new File(cacheFolder, "modules.json.tmp").exists());
        assertEquals(2, cacheStore.readModules(10L).modules().size());

        // 토큰 파일은 남기고 modules.json만 삭제된다.
        File tokenFile = new File(cacheFolder, "token.bin");
        writeText(tokenFile, "encrypted");
        assertTrue(cacheStore.deleteOtherFiles());
        assertNull(cacheStore.readModules(10L));
        assertTrue(tokenFile.exists());

        // 대상 파일을 바꿀 수 없으면 false를 돌려주고 임시 파일을 지운다.
        File blockingDir = new File(cacheFolder, "modules.json");
        assertTrue(blockingDir.mkdirs());
        writeText(new File(blockingDir, "keep"), "x");
        assertFalse(cacheStore.saveModules(recovered));
        assertFalse(new File(cacheFolder, "modules.json.tmp").exists());
    }

    @Test
    public void loadCachedModules_returnsSavedDataRegardlessOfConnectionStatus() {
        assertTrue(cacheStore.saveModules(new LmsModels.CourseModules(
                10L, 5000L, Collections.singletonList(new LmsModels.Module(1L, "1주차")))));

        LmsRepository repository = createRepository(DIRECT);

        tokenStore.seed(null, LmsTokenStore.State.NONE);
        assertEquals(5000L, loadCachedSync(repository, 10L).fetchedAt());
        assertNull(loadCachedSync(repository, 99L));

        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(1001L, true)));
        assertEquals(5000L, loadCachedSync(repository, 10L).fetchedAt());

        tokenStore.seed(null, LmsTokenStore.State.TEMPORARY);
        assertEquals(5000L, loadCachedSync(repository, 10L).fetchedAt());
    }

    @Test
    public void modulesPageUrl_returnsExpectedCourseModulesWebUrl() {
        LmsRepository productionRepo = new LmsRepository(
                HttpUrl.get(LmsRepository.PRODUCTION_BASE_URL),
                tokenStore, cacheStore, DIRECT, DIRECT, fakeClock::get);
        assertEquals("https://lms.suwon.ac.kr/courses/42/modules",
                productionRepo.modulesPageUrl(42L));

        LmsRepository testRepo = createRepository(DIRECT);
        assertEquals(server.url("/courses/10/modules").toString(),
                testRepo.modulesPageUrl(10L));
    }

    // ============================ 도우미 ============================

    private LmsRepository createRepository(Executor background) {
        return new LmsRepository(server.url("/"), tokenStore, cacheStore, background, DIRECT,
                fakeClock::get);
    }

    private void seedConnected(long userId, String token) {
        tokenStore.seed(token, LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(userId, false)));
    }

    private static MockResponse jsonOk(String body) {
        return new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .setBody(body);
    }

    private static ModulesOutcome refreshModulesSync(LmsRepository repository, long courseId,
                                                     boolean force) {
        AtomicReference<ModulesOutcome> result = new AtomicReference<>();
        repository.refreshModules(courseId, force, recordingCallback(result, null));
        assertNotNull(result.get());
        return result.get();
    }

    private static LmsModels.CourseModules loadCachedSync(LmsRepository repository, long courseId) {
        AtomicReference<LmsModels.CourseModules> result = new AtomicReference<>();
        repository.loadCachedModules(courseId, result::set);
        return result.get();
    }

    private static LmsRepository.ModulesRefreshCallback recordingCallback(
            AtomicReference<ModulesOutcome> sink, CountDownLatch latch) {
        return new LmsRepository.ModulesRefreshCallback() {
            @Override
            public void onFinished(LmsRepository.FetchResult<LmsModels.CourseModules> result) {
                sink.set(new ModulesOutcome(ModulesOutcome.Type.FINISHED, result));
                if (latch != null) latch.countDown();
            }

            @Override
            public void onCancelled() {
                sink.set(new ModulesOutcome(ModulesOutcome.Type.CANCELLED, null));
                if (latch != null) latch.countDown();
            }
        };
    }

    private static void writeText(File file, String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static final class ModulesOutcome {
        enum Type { FINISHED, CANCELLED }

        final Type type;
        final LmsRepository.FetchResult<LmsModels.CourseModules> result;

        ModulesOutcome(Type type, LmsRepository.FetchResult<LmsModels.CourseModules> result) {
            this.type = type;
            this.result = result;
        }
    }

    private static final class FakeTokenStore implements LmsRepository.TokenStore {
        private String savedToken;
        private LmsTokenStore.State currentState = LmsTokenStore.State.NONE;

        synchronized void seed(String token, LmsTokenStore.State state) {
            this.savedToken = token;
            this.currentState = state;
        }

        synchronized String savedToken() {
            return savedToken;
        }

        @Override
        public synchronized void save(String token) {
            savedToken = token;
            currentState = LmsTokenStore.State.OK;
        }

        @Override
        public synchronized String token() throws IOException {
            if (savedToken == null) throw new IOException("fake token missing");
            return savedToken;
        }

        @Override
        public synchronized LmsTokenStore.State state() {
            return currentState;
        }

        @Override
        public synchronized boolean clear() {
            savedToken = null;
            currentState = LmsTokenStore.State.NONE;
            return true;
        }
    }
}
