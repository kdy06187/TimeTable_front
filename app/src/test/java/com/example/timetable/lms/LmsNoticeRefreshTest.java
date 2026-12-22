package com.example.timetable.lms;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;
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

public class LmsNoticeRefreshTest {

    private static final Executor DIRECT = Runnable::run;
    private static final long THIRTY_MINUTES_MS = 30 * 60 * 1000L;
    private static final long BASE_TIME = utcMillis(2026, 12, 22, 9, 0, 0);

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
    public void refreshNotices_sendsExpectedRequestUrlAndMapsFieldsIncludingFallbacks()
            throws Exception {
        seedConnected(1001L, "fake-valid-token");
        String lmsUrl = server.url("/courses/10/discussion_topics/101").toString();

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]"));
        server.enqueue(jsonOk("["
                + "{"
                + "\"id\":101,"
                + "\"title\":\"  중간고사 안내  \","
                + "\"posted_at\":\"2026-12-21T13:10:00Z\","
                + "\"message\":\"<p>시험 범위입니다.</p>\","
                + "\"attachments\":[{\"id\":1,\"display_name\":\"guide.pdf\"}],"
                + "\"html_url\":\"" + lmsUrl + "\""
                + "},{"
                + "\"id\":102,"
                + "\"title\":\"   \","
                + "\"posted_at\":null,"
                + "\"message\":null,"
                + "\"attachments\":[],"
                + "\"html_url\":\"https://other.example/courses/10/discussion_topics/102\""
                + "},{"
                + "\"id\":103,"
                + "\"title\":null,"
                + "\"posted_at\":\"not-a-timestamp\","
                + "\"html_url\":\"" + lmsUrl.replace("http://", "https://") + "\""
                + "},{"
                + "\"id\":104,"
                + "\"title\":\"위험 주소\","
                + "\"posted_at\":\"2026-12-20T00:00:00Z\","
                + "\"message\":\"본문\","
                + "\"html_url\":\"javascript:alert(1)\""
                + "}]"));

        LmsRepository repository = createRepository(DIRECT);
        NoticeOutcome outcome = refreshNoticesSync(repository, false);

        assertEquals(NoticeOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
        assertNull(outcome.result.error());
        assertTrue(outcome.result.failedCourseNames().isEmpty());
        assertEquals(2, server.getRequestCount());

        RecordedRequest courseReq = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(courseReq);
        assertEquals("/api/v1/courses?enrollment_state=active&include[]=term&per_page=50",
                courseReq.getPath());
        assertEquals("Bearer fake-valid-token", courseReq.getHeader("Authorization"));

        RecordedRequest noticeReq = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(noticeReq);
        assertEquals("GET", noticeReq.getMethod());
        assertEquals("Bearer fake-valid-token", noticeReq.getHeader("Authorization"));
        HttpUrl noticeUrl = noticeReq.getRequestUrl();
        assertNotNull(noticeUrl);
        assertEquals("/api/v1/courses/10/discussion_topics", noticeUrl.encodedPath());
        assertEquals("true", noticeUrl.queryParameter("only_announcements"));
        assertEquals("50", noticeUrl.queryParameter("per_page"));
        assertEquals(2, noticeUrl.querySize());

        LmsModels.NoticeData data = outcome.result.data();
        assertNotNull(data);
        assertEquals(BASE_TIME, data.fetchedAt());
        List<LmsModels.Notice> notices = data.findCourse(10L).notices();
        assertEquals(4, notices.size());

        LmsModels.Notice n101 = notices.get(0);
        assertEquals(101L, n101.id());
        assertEquals("중간고사 안내", n101.title());
        assertEquals(Long.valueOf(utcMillis(2026, 12, 21, 13, 10, 0)), n101.postedAt());
        assertEquals("<p>시험 범위입니다.</p>", n101.messageHtml());
        assertTrue(n101.hasAttachment());
        assertEquals(lmsUrl, n101.htmlUrl());

        LmsModels.Notice n102 = notices.get(1);
        assertEquals(102L, n102.id());
        assertEquals("제목 없는 공지", n102.title());
        assertNull(n102.postedAt());
        assertEquals("", n102.messageHtml());
        assertFalse(n102.hasAttachment());
        assertNull(n102.htmlUrl());

        LmsModels.Notice n103 = notices.get(2);
        assertEquals(103L, n103.id());
        assertEquals("제목 없는 공지", n103.title());
        assertNull(n103.postedAt());
        assertEquals("", n103.messageHtml());
        assertFalse(n103.hasAttachment());
        assertNull(n103.htmlUrl());

        LmsModels.Notice n104 = notices.get(3);
        assertEquals(104L, n104.id());
        assertNull(n104.htmlUrl());

        LmsModels.NoticeData persisted = cacheStore.readNotices();
        assertNotNull(persisted);
        assertEquals(4, persisted.findCourse(10L).notices().size());
    }

    @Test
    public void refreshNotices_followsMultiplePagesAndDeduplicatesShiftedIds() {
        seedConnected(1001L, "fake-token");
        String page2 = server.url("/api/v1/courses/10/discussion_topics?only_announcements=true&per_page=50&page=2").toString();
        String page3 = server.url("/api/v1/courses/10/discussion_topics?only_announcements=true&per_page=50&page=3").toString();

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"운영체제\"}]"));
        server.enqueue(jsonOk("[{\"id\":101,\"title\":\"공지 1\",\"message\":\"첫째\"}]")
                .addHeader("Link", "<" + page2 + ">; rel=\"next\", <" + page3 + ">; rel=\"last\""));
        server.enqueue(jsonOk("[{\"id\":101,\"title\":\"중복 공지\"},{\"id\":102,\"title\":\"공지 2\",\"message\":\"둘째\"}]")
                .addHeader("Link", "<" + page3 + ">; rel=\"next\""));
        server.enqueue(jsonOk("[{\"id\":103,\"title\":\"공지 3\",\"message\":\"셋째\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        NoticeOutcome outcome = refreshNoticesSync(repository, false);

        assertEquals(NoticeOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        assertTrue(outcome.result.failedCourseNames().isEmpty());
        assertEquals(4, server.getRequestCount());

        List<LmsModels.Notice> notices = outcome.result.data().findCourse(10L).notices();
        assertEquals(3, notices.size());
        assertEquals(101L, notices.get(0).id());
        assertEquals("공지 1", notices.get(0).title());
        assertEquals(102L, notices.get(1).id());
        assertEquals(103L, notices.get(2).id());
    }

    @Test
    public void refreshNotices_whenOneCourseFails_keepsPreviousDataAndUpdatesOtherCourses() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedNotices(oldTime,
                courseWithNotice(10L, "소프트웨어공학", oldTime, 11L, "예전 공지 10"),
                courseWithNotice(20L, "알고리즘", oldTime, 21L, "예전 공지 20"),
                courseWithNotice(30L, "컴파일러", oldTime, 31L, "예전 공지 30"));

        String page2 = server.url("/api/v1/courses/20/discussion_topics?page=2").toString();
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"소프트웨어공학\"},"
                + "{\"id\":20,\"name\":\"알고리즘\"},"
                + "{\"id\":30,\"name\":\"컴파일러\"}]"));
        server.enqueue(new MockResponse().setResponseCode(500).setBody("server error"));
        server.enqueue(jsonOk("[{\"id\":201,\"title\":\"새 첫 쪽\"}]")
                .addHeader("Link", "<" + page2 + ">; rel=\"next\""));
        server.enqueue(new MockResponse().setResponseCode(500).setBody("page 2 error"));
        server.enqueue(jsonOk("[{\"id\":301,\"title\":\"새 컴파일러 공지\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        NoticeOutcome outcome = refreshNoticesSync(repository, false);

        assertEquals(NoticeOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
        assertNull(outcome.result.error());
        assertEquals(Arrays.asList("소프트웨어공학", "알고리즘"),
                outcome.result.failedCourseNames());

        LmsModels.NoticeData saved = cacheStore.readNotices();
        assertNotNull(saved);
        assertEquals(BASE_TIME, saved.fetchedAt());
        assertEquals(11L, saved.findCourse(10L).notices().get(0).id());
        assertEquals(oldTime, saved.findCourse(10L).fetchedAt());
        assertEquals(21L, saved.findCourse(20L).notices().get(0).id());
        assertEquals(oldTime, saved.findCourse(20L).fetchedAt());
        assertEquals(301L, saved.findCourse(30L).notices().get(0).id());
        assertEquals(BASE_TIME, saved.findCourse(30L).fetchedAt());
    }

    @Test
    public void refreshNotices_when429StopsMidway_savesReceivedCoursesAndKeepsOverallFetchedAt() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedNotices(oldTime,
                courseWithNotice(10L, "과목1", oldTime, 10L, "예전1"),
                courseWithNotice(20L, "과목2", oldTime, 20L, "예전2"),
                courseWithNotice(30L, "과목3", oldTime, 30L, "예전3"));

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"과목1\"},{\"id\":20,\"name\":\"과목2\"},{\"id\":30,\"name\":\"과목3\"}]"));
        server.enqueue(jsonOk("[{\"id\":101,\"title\":\"새 공지1\"}]"));
        server.enqueue(new MockResponse()
                .setResponseCode(429)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"errors\":[{\"message\":\"Rate Limit Exceeded\"}]}"));
        server.enqueue(jsonOk("[{\"id\":301,\"title\":\"요청되면 안 됨\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        NoticeOutcome outcome = refreshNoticesSync(repository, false);

        assertEquals(NoticeOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
        assertEquals(LmsError.Kind.TOO_MANY, outcome.result.error());
        assertTrue(outcome.result.failedCourseNames().isEmpty());
        assertEquals(3, server.getRequestCount());

        LmsModels.NoticeData saved = cacheStore.readNotices();
        assertNotNull(saved);
        assertEquals(oldTime, saved.fetchedAt());
        assertTrue(repository.isStale(saved));
        assertEquals(101L, saved.findCourse(10L).notices().get(0).id());
        assertEquals(BASE_TIME, saved.findCourse(10L).fetchedAt());
        assertEquals(20L, saved.findCourse(20L).notices().get(0).id());
        assertEquals(oldTime, saved.findCourse(20L).fetchedAt());
        assertEquals(30L, saved.findCourse(30L).notices().get(0).id());
        assertEquals(oldTime, saved.findCourse(30L).fetchedAt());
    }

    @Test
    public void refreshNotices_whenExpired401StopsMidway_marksNeedsReconnectAndPreservesTokenAndData() {
        seedConnected(1001L, "fake-expired-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedNotices(oldTime,
                courseWithNotice(10L, "과목1", oldTime, 10L, "예전1"),
                courseWithNotice(20L, "과목2", oldTime, 20L, "예전2"),
                courseWithNotice(30L, "과목3", oldTime, 30L, "예전3"));

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"과목1\"},{\"id\":20,\"name\":\"과목2\"},{\"id\":30,\"name\":\"과목3\"}]"));
        server.enqueue(jsonOk("[{\"id\":101,\"title\":\"새 공지1\"}]"));
        server.enqueue(expired401Response());
        server.enqueue(jsonOk("[{\"id\":301,\"title\":\"요청되면 안 됨\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        NoticeOutcome outcome = refreshNoticesSync(repository, false);

        assertEquals(NoticeOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, outcome.result.status());
        assertEquals(LmsError.Kind.TOKEN_EXPIRED, outcome.result.error());
        assertTrue(outcome.result.failedCourseNames().isEmpty());
        assertEquals(3, server.getRequestCount());

        assertEquals("fake-expired-token", tokenStore.savedToken());
        assertTrue(cacheStore.readSettings().settings().tokenRejected());

        LmsModels.NoticeData saved = cacheStore.readNotices();
        assertNotNull(saved);
        assertEquals(oldTime, saved.fetchedAt());
        assertEquals(101L, saved.findCourse(10L).notices().get(0).id());
        assertEquals(20L, saved.findCourse(20L).notices().get(0).id());
        assertEquals(30L, saved.findCourse(30L).notices().get(0).id());
    }

    @Test
    public void refreshNotices_skipsRequestsWithinThirtyMinutesAndFetchesAtBoundaryOrForce() {
        seedConnected(1001L, "fake-token");
        seedCachedNotices(BASE_TIME, courseWithNotice(10L, "자료구조", BASE_TIME, 1L, "예전 공지"));

        LmsRepository repository = createRepository(DIRECT);

        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS - 1L);
        NoticeOutcome justBefore = refreshNoticesSync(repository, false);
        assertEquals(NoticeOutcome.Type.FINISHED, justBefore.type);
        assertNull(justBefore.result.error());
        assertEquals(0, server.getRequestCount());
        assertEquals(1L, justBefore.result.data().findCourse(10L).notices().get(0).id());

        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS);
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]"));
        server.enqueue(jsonOk("[{\"id\":2,\"title\":\"새 공지\"}]"));
        NoticeOutcome exactlyAt = refreshNoticesSync(repository, false);
        assertEquals(2, server.getRequestCount());
        assertEquals(BASE_TIME + THIRTY_MINUTES_MS, exactlyAt.result.data().fetchedAt());
        assertEquals(2L, exactlyAt.result.data().findCourse(10L).notices().get(0).id());

        // 30분 안이어도 force=true이면 새로 받는다.
        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS + 1000L);
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]"));
        server.enqueue(jsonOk("[{\"id\":3,\"title\":\"강제 갱신 공지\"}]"));
        NoticeOutcome forced = refreshNoticesSync(repository, true);
        assertEquals(4, server.getRequestCount());
        assertEquals(3L, forced.result.data().findCourse(10L).notices().get(0).id());
    }

    @Test
    public void refresh_tracksAssignmentAndNoticeFetchedAtSeparately() {
        seedConnected(1001L, "fake-token");
        long tenMinutes = 10 * 60 * 1000L;

        LmsRepository repository = createRepository(DIRECT);

        // 0분: 과제 받기
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]"));
        server.enqueue(jsonOk("[{\"id\":100,\"name\":\"과제 1\"}]"));
        refreshAssignmentsSync(repository, false);
        assertEquals(2, server.getRequestCount());
        assertEquals(BASE_TIME, cacheStore.readAssignments().fetchedAt());
        assertNull(cacheStore.readNotices());

        // 10분: 과제가 신선해도 공지는 한 번도 받지 않아 새로 받는다.
        fakeClock.set(BASE_TIME + tenMinutes);
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]"));
        server.enqueue(jsonOk("[{\"id\":200,\"title\":\"공지 1\"}]"));
        NoticeOutcome firstNotice = refreshNoticesSync(repository, false);
        assertEquals(4, server.getRequestCount());
        assertEquals(BASE_TIME + tenMinutes, firstNotice.result.data().fetchedAt());
        assertEquals(BASE_TIME, cacheStore.readAssignments().fetchedAt());

        // 30분: 공지는 20분밖에 안 지나 요청 없음, 과제는 30분이 지나 새로 받는다.
        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS);
        refreshNoticesSync(repository, false);
        assertEquals(4, server.getRequestCount());

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]"));
        server.enqueue(jsonOk("[{\"id\":101,\"name\":\"과제 2\"}]"));
        refreshAssignmentsSync(repository, false);
        assertEquals(6, server.getRequestCount());
        assertEquals(BASE_TIME + THIRTY_MINUTES_MS, cacheStore.readAssignments().fetchedAt());
        assertEquals(BASE_TIME + tenMinutes, cacheStore.readNotices().fetchedAt());

        // 40분: 과제는 10분밖에 안 지나 요청 없음, 공지는 30분이 지나 새로 받는다.
        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS + tenMinutes);
        refreshAssignmentsSync(repository, false);
        assertEquals(6, server.getRequestCount());

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]"));
        server.enqueue(jsonOk("[{\"id\":201,\"title\":\"공지 2\"}]"));
        NoticeOutcome secondNotice = refreshNoticesSync(repository, false);
        assertEquals(8, server.getRequestCount());
        assertEquals(BASE_TIME + THIRTY_MINUTES_MS + tenMinutes,
                secondNotice.result.data().fetchedAt());
        assertEquals(201L, secondNotice.result.data().findCourse(10L).notices().get(0).id());
    }

    @Test
    public void disconnect_whileRefreshingNotices_deletesNoticesJsonAndCancelsLateResult()
            throws Exception {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedNotices(oldTime, courseWithNotice(10L, "자료구조", oldTime, 1L, "예전 공지"));

        ExecutorService singleThread = Executors.newSingleThreadExecutor();
        CountDownLatch noticeRequestArrived = new CountDownLatch(1);
        CountDownLatch releaseServer = new CountDownLatch(1);
        CountDownLatch refreshDone = new CountDownLatch(1);
        CountDownLatch disconnectDone = new CountDownLatch(1);
        AtomicReference<NoticeOutcome> refreshOutcome = new AtomicReference<>();
        AtomicReference<Boolean> disconnectOutcome = new AtomicReference<>();

        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                String path = request.getPath();
                if (path != null && path.startsWith("/api/v1/courses?")) {
                    return jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]");
                }
                if (path != null && path.startsWith("/api/v1/courses/10/discussion_topics")) {
                    noticeRequestArrived.countDown();
                    releaseServer.await(5, TimeUnit.SECONDS);
                    return jsonOk("[{\"id\":101,\"title\":\"저장되면 안 됨\"}]");
                }
                return new MockResponse().setResponseCode(404);
            }
        });

        try {
            LmsRepository repository = createRepository(singleThread);
            repository.refreshNotices(true, recordingNoticeCallback(refreshOutcome, refreshDone));

            assertTrue(noticeRequestArrived.await(5, TimeUnit.SECONDS));

            repository.disconnect(allDeleted -> {
                disconnectOutcome.set(allDeleted);
                disconnectDone.countDown();
            });

            assertTrue(refreshDone.await(5, TimeUnit.SECONDS));
            assertTrue(disconnectDone.await(5, TimeUnit.SECONDS));

            assertEquals(NoticeOutcome.Type.CANCELLED, refreshOutcome.get().type);
            assertEquals(Boolean.TRUE, disconnectOutcome.get());
            assertNull(tokenStore.savedToken());
            assertEquals(LmsTokenStore.State.NONE, tokenStore.state());
            assertFalse(new File(cacheFolder, "notices.json").exists());
            assertFalse(cacheStore.hasOtherFiles());
            assertNull(cacheStore.readNotices());
        } finally {
            releaseServer.countDown();
            singleThread.shutdownNow();
        }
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

    private void seedCachedNotices(long fetchedAt, LmsModels.NoticeCourse... courses) {
        assertTrue(cacheStore.saveNotices(
                new LmsModels.NoticeData(fetchedAt, Arrays.asList(courses))));
    }

    private static LmsModels.NoticeCourse courseWithNotice(long courseId, String courseName,
                                                           long fetchedAt, long noticeId,
                                                           String title) {
        LmsModels.Notice notice = new LmsModels.Notice(
                noticeId, title, null, "", false, null);
        return new LmsModels.NoticeCourse(courseId, courseName, LmsModels.Term.UNKNOWN,
                fetchedAt, Collections.singletonList(notice));
    }

    private static MockResponse jsonOk(String body) {
        return new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .setBody(body);
    }

    private static MockResponse expired401Response() {
        return new MockResponse()
                .setResponseCode(401)
                .addHeader("WWW-Authenticate", "Bearer realm=\"canvas\"")
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .setBody("{\"errors\":[{\"message\":\"Invalid access token.\"}]}");
    }

    private static long utcMillis(int year, int month, int day, int hour, int minute, int second) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, second);
        return calendar.getTimeInMillis();
    }

    private static NoticeOutcome refreshNoticesSync(LmsRepository repository, boolean force) {
        AtomicReference<NoticeOutcome> result = new AtomicReference<>();
        repository.refreshNotices(force, recordingNoticeCallback(result, null));
        assertNotNull(result.get());
        return result.get();
    }

    private static void refreshAssignmentsSync(LmsRepository repository, boolean force) {
        AtomicReference<LmsRepository.RefreshResult> result = new AtomicReference<>();
        repository.refreshAssignments(force, new LmsRepository.RefreshCallback() {
            @Override
            public void onFinished(LmsRepository.RefreshResult refreshResult) {
                result.set(refreshResult);
            }

            @Override
            public void onCancelled() {
                throw new AssertionError("예상치 못한 취소");
            }
        });
        assertNotNull(result.get());
    }

    private static LmsRepository.NoticeRefreshCallback recordingNoticeCallback(
            AtomicReference<NoticeOutcome> sink, CountDownLatch latch) {
        return new LmsRepository.NoticeRefreshCallback() {
            @Override
            public void onFinished(LmsRepository.FetchResult<LmsModels.NoticeData> result) {
                sink.set(new NoticeOutcome(NoticeOutcome.Type.FINISHED, result));
                if (latch != null) latch.countDown();
            }

            @Override
            public void onCancelled() {
                sink.set(new NoticeOutcome(NoticeOutcome.Type.CANCELLED, null));
                if (latch != null) latch.countDown();
            }
        };
    }

    private static final class NoticeOutcome {
        enum Type { FINISHED, CANCELLED }

        final Type type;
        final LmsRepository.FetchResult<LmsModels.NoticeData> result;

        NoticeOutcome(Type type, LmsRepository.FetchResult<LmsModels.NoticeData> result) {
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
