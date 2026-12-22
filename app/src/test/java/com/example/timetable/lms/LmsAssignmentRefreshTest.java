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
import java.nio.file.Files;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LmsAssignmentRefreshTest {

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

    // ============================ 여러 쪽 받기 ============================

    @Test
    public void refresh_followsThreePagesDeduplicatesShiftedIdsAndMapsFields() throws Exception {
        seedConnected(1001L, "fake-valid-token");
        String coursePage2 = server.url("/api/v1/courses?enrollment_state=active&per_page=50&page=2").toString();
        String assignPage2 = server.url("/api/v1/courses/10/assignments?include[]=submission&per_page=50&page=2").toString();
        String assignPage3 = server.url("/api/v1/courses/10/assignments?include[]=submission&per_page=50&page=3").toString();
        String validHtmlUrl = server.url("/courses/10/assignments/101").toString();

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]")
                .addHeader("Link", "<" + coursePage2 + ">; rel=\"next\""));
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"중복 과목\"},{\"id\":20,\"name\":\"   \"}]"));

        server.enqueue(jsonOk("[{"
                + "\"id\":101,"
                + "\"name\":\"  연결 리스트  \","
                + "\"due_at\":\"2026-12-25T14:59:59Z\","
                + "\"html_url\":\"" + validHtmlUrl + "\","
                + "\"submission_types\":[\"online_upload\",null,\"online_text_entry\"],"
                + "\"submission\":{"
                + "\"workflow_state\":\"graded\","
                + "\"submitted_at\":\"2026-12-24T10:30:00Z\","
                + "\"late\":false,"
                + "\"excused\":true"
                + "}}]")
                .addHeader("Link", "<" + assignPage2 + ">; rel=\"next\", <" + assignPage3 + ">; rel=\"last\""));
        server.enqueue(jsonOk("[{"
                + "\"id\":101,\"name\":\"쪽 이동 중복\""
                + "},{"
                + "\"id\":102,\"name\":\"\",\"due_at\":null,\"submission_types\":[\"none\"]"
                + "}]")
                .addHeader("Link", "<" + assignPage3 + ">; rel=\"next\""));
        server.enqueue(jsonOk("[{"
                + "\"id\":103,\"name\":\"트리 구현\",\"due_at\":\"2026-12-28T00:00:00Z\","
                + "\"submission\":{\"workflow_state\":\"submitted\",\"submitted_at\":\"2026-12-27T23:00:00Z\",\"late\":true}"
                + "}]"));

        server.enqueue(jsonOk("[]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
        assertNull(outcome.result.error());
        assertTrue(outcome.result.failedCourseNames().isEmpty());
        assertEquals(6, server.getRequestCount());

        RecordedRequest firstReq = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(firstReq);
        assertEquals("/api/v1/courses?enrollment_state=active&include[]=term&per_page=50", firstReq.getPath());
        assertEquals("Bearer fake-valid-token", firstReq.getHeader("Authorization"));

        LmsModels.AssignmentData data = outcome.result.data();
        assertNotNull(data);
        assertEquals(BASE_TIME, data.fetchedAt());
        assertEquals(2, data.courses().size());

        LmsModels.Course course10 = data.findCourse(10L);
        assertNotNull(course10);
        assertEquals("자료구조", course10.name());
        assertEquals(3, course10.assignments().size());

        LmsModels.Assignment a101 = course10.assignments().get(0);
        assertEquals(101L, a101.id());
        assertEquals("연결 리스트", a101.name());
        assertEquals(Long.valueOf(utcMillis(2026, 12, 25, 14, 59, 59)), a101.dueAt());
        assertEquals(validHtmlUrl, a101.htmlUrl());
        assertEquals(Arrays.asList("online_upload", "online_text_entry"), a101.submissionTypes());
        assertEquals("graded", a101.submission().workflowState());
        assertEquals(Long.valueOf(utcMillis(2026, 12, 24, 10, 30, 0)), a101.submission().submittedAt());
        assertFalse(a101.submission().late());
        assertTrue(a101.submission().excused());

        LmsModels.Assignment a102 = course10.assignments().get(1);
        assertEquals(102L, a102.id());
        assertEquals("이름 없는 과제", a102.name());
        assertNull(a102.dueAt());
        assertNull(a102.submission().workflowState());
        assertNull(a102.submission().submittedAt());
        assertFalse(a102.submission().late());
        assertFalse(a102.submission().excused());

        LmsModels.Assignment a103 = course10.assignments().get(2);
        assertEquals(103L, a103.id());
        assertTrue(a103.submission().late());

        LmsModels.Course course20 = data.findCourse(20L);
        assertNotNull(course20);
        assertEquals("이름 없는 과목", course20.name());
        assertTrue(course20.isReceived());
        assertTrue(course20.assignments().isEmpty());

        LmsModels.AssignmentData persisted = cacheStore.readAssignments();
        assertNotNull(persisted);
        assertEquals(3, persisted.findCourse(10L).assignments().size());
    }

    @Test
    public void refresh_continuesAfterEmptyPageWhenNextLinkExists() {
        seedConnected(1001L, "fake-token");
        String page2 = server.url("/api/v1/courses/10/assignments?page=2").toString();
        String page3 = server.url("/api/v1/courses/10/assignments?page=3").toString();

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"운영체제\"}]"));
        server.enqueue(jsonOk("[{\"id\":101,\"name\":\"과제 1\"}]")
                .addHeader("Link", "<" + page2 + ">; rel=\"next\""));
        server.enqueue(jsonOk("[]")
                .addHeader("Link", "<" + page3 + ">; rel=\"next\""));
        server.enqueue(jsonOk("[{\"id\":102,\"name\":\"과제 2\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        assertEquals(4, server.getRequestCount());
        List<LmsModels.Assignment> assignments = outcome.result.data().findCourse(10L).assignments();
        assertEquals(2, assignments.size());
        assertEquals(101L, assignments.get(0).id());
        assertEquals(102L, assignments.get(1).id());
    }

    @Test
    public void refresh_whenNextPageRepeatsVisitedUrl_failsCourseAndKeepsPreviousData() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime, courseWithAssignment(10L, "알고리즘", oldTime, 900L, "예전 과제"));

        String page2 = server.url("/api/v1/courses/10/assignments?page=2").toString();
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"알고리즘\"}]"));
        server.enqueue(jsonOk("[{\"id\":101,\"name\":\"새 과제 1\"}]")
                .addHeader("Link", "<" + page2 + ">; rel=\"next\""));
        server.enqueue(jsonOk("[{\"id\":102,\"name\":\"새 과제 2\"}]")
                .addHeader("Link", "<" + page2 + ">; rel=\"next\""));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        assertEquals(Collections.singletonList("알고리즘"), outcome.result.failedCourseNames());
        assertEquals(3, server.getRequestCount());

        LmsModels.Course course = outcome.result.data().findCourse(10L);
        assertEquals(1, course.assignments().size());
        assertEquals(900L, course.assignments().get(0).id());
        assertEquals("예전 과제", course.assignments().get(0).name());
        assertEquals(oldTime, course.fetchedAt());
    }

    @Test
    public void refresh_allowsExactlyTwentyPagesAndFailsWhenExceedingTwenty() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime,
                courseWithAssignment(10L, "정확히 스무쪽", oldTime, 1L, "예전 10"),
                courseWithAssignment(20L, "스물한쪽 초과", oldTime, 2L, "예전 20"));

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"정확히 스무쪽\"},{\"id\":20,\"name\":\"스물한쪽 초과\"}]"));
        for (int p = 1; p <= 20; p++) {
            MockResponse page = jsonOk("[{\"id\":" + (1000 + p) + ",\"name\":\"과제 " + p + "\"}]");
            if (p < 20) {
                page.addHeader("Link", "<" + server.url("/api/v1/courses/10/assignments?page=" + (p + 1)) + ">; rel=\"next\"");
            }
            server.enqueue(page);
        }
        for (int p = 1; p <= 20; p++) {
            MockResponse page = jsonOk("[{\"id\":" + (2000 + p) + ",\"name\":\"초과 과제 " + p + "\"}]");
            page.addHeader("Link", "<" + server.url("/api/v1/courses/20/assignments?page=" + (p + 1)) + ">; rel=\"next\"");
            server.enqueue(page);
        }

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        assertEquals(Collections.singletonList("스물한쪽 초과"), outcome.result.failedCourseNames());
        // 과목 1건 + 10번 20쪽 + 20번 20쪽(21번째는 요청 전에 차단)
        assertEquals(41, server.getRequestCount());

        assertEquals(20, outcome.result.data().findCourse(10L).assignments().size());
        LmsModels.Course course20 = outcome.result.data().findCourse(20L);
        assertEquals(1, course20.assignments().size());
        assertEquals(2L, course20.assignments().get(0).id());
        assertEquals("예전 20", course20.assignments().get(0).name());
    }

    @Test
    public void refresh_whenNextPagePointsToOtherHost_sendsNoRequestToOtherHostAndKeepsPreviousData() throws Exception {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime, courseWithAssignment(10L, "컴퓨터네트워크", oldTime, 500L, "예전 과제"));

        MockWebServer otherServer = new MockWebServer();
        otherServer.start();
        try {
            String foreignNext = otherServer.url("/api/v1/courses/10/assignments?page=2").toString();
            server.enqueue(jsonOk("[{\"id\":10,\"name\":\"컴퓨터네트워크\"}]"));
            server.enqueue(jsonOk("[{\"id\":101,\"name\":\"반쪽 새 과제\"}]")
                    .addHeader("Link", "<" + foreignNext + ">; rel=\"next\""));

            LmsRepository repository = createRepository(DIRECT);
            RefreshOutcome outcome = refreshSync(repository, false);

            assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
            assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
            assertEquals(0, otherServer.getRequestCount());
            assertEquals(2, server.getRequestCount());

            assertNull(outcome.result.error());
            assertEquals(Collections.singletonList("컴퓨터네트워크"),
                    outcome.result.failedCourseNames());

            LmsModels.Course course = cacheStore.readAssignments().findCourse(10L);
            assertEquals(1, course.assignments().size());
            assertEquals(500L, course.assignments().get(0).id());
            assertEquals("예전 과제", course.assignments().get(0).name());
        } finally {
            otherServer.shutdown();
        }
    }

    @Test
    public void refresh_whenSecondPageFails_failsWholeCourseAndKeepsPreviousData() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime, courseWithAssignment(10L, "데이터베이스", oldTime, 700L, "예전 과제"));

        String page2 = server.url("/api/v1/courses/10/assignments?page=2").toString();
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"데이터베이스\"}]"));
        server.enqueue(jsonOk("[{\"id\":101,\"name\":\"첫 쪽 새 과제\"}]")
                .addHeader("Link", "<" + page2 + ">; rel=\"next\""));
        server.enqueue(new MockResponse().setResponseCode(500).setBody("server error"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        assertEquals(Collections.singletonList("데이터베이스"), outcome.result.failedCourseNames());

        LmsModels.Course course = outcome.result.data().findCourse(10L);
        assertEquals(1, course.assignments().size());
        assertEquals(700L, course.assignments().get(0).id());
        assertEquals("예전 과제", course.assignments().get(0).name());
        assertEquals(oldTime, course.fetchedAt());
        assertEquals(700L, cacheStore.readAssignments().findCourse(10L).assignments().get(0).id());
    }

    // ============================ 부분 실패와 중단 오류 ============================

    @Test
    public void refresh_whenOneCourseReturns500_savesOtherCoursesAndUpdatesOverallFetchedAt() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime,
                courseWithAssignment(10L, "소프트웨어공학", oldTime, 11L, "예전 과제"),
                courseWithAssignment(20L, "컴파일러", oldTime, 21L, "예전 컴파일러 과제"));

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"소프트웨어공학\"},{\"id\":20,\"name\":\"컴파일러\"}]"));
        server.enqueue(new MockResponse().setResponseCode(500).setBody("internal error"));
        server.enqueue(jsonOk("[{\"id\":22,\"name\":\"새 컴파일러 과제\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
        assertNull(outcome.result.error());
        assertEquals(Collections.singletonList("소프트웨어공학"), outcome.result.failedCourseNames());

        LmsModels.AssignmentData data = cacheStore.readAssignments();
        assertNotNull(data);
        assertEquals(BASE_TIME, data.fetchedAt());
        assertEquals(11L, data.findCourse(10L).assignments().get(0).id());
        assertEquals(oldTime, data.findCourse(10L).fetchedAt());
        assertEquals(22L, data.findCourse(20L).assignments().get(0).id());
        assertEquals(BASE_TIME, data.findCourse(20L).fetchedAt());
    }

    @Test
    public void refresh_whenCourseReturnsPermission401_failsOnlyThatCourseAndStaysConnected() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime, courseWithAssignment(10L, "권한제한과목", oldTime, 10L, "예전 자료"));

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"권한제한과목\"},{\"id\":20,\"name\":\"정상과목\"}]"));
        server.enqueue(new MockResponse()
                .setResponseCode(401)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .setBody("{\"status\":\"unauthorized\",\"errors\":[{\"message\":\"user not authorized to perform that action\"}]}"));
        server.enqueue(jsonOk("[{\"id\":201,\"name\":\"정상 과제\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
        assertNull(outcome.result.error());
        assertEquals(Collections.singletonList("권한제한과목"), outcome.result.failedCourseNames());

        assertFalse(cacheStore.readSettings().settings().tokenRejected());
        assertEquals(LmsRepository.Status.CONNECTED, loadStatusSync(repository));
        assertEquals("fake-token", tokenStore.savedToken());

        LmsModels.AssignmentData saved = cacheStore.readAssignments();
        assertEquals(10L, saved.findCourse(10L).assignments().get(0).id());
        assertEquals(201L, saved.findCourse(20L).assignments().get(0).id());
    }

    @Test
    public void refresh_whenExpired401OccursMidway_stopsMarksReconnectAndPreservesTokenAndData() {
        seedConnected(1001L, "fake-expired-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime,
                courseWithAssignment(10L, "과목1", oldTime, 10L, "예전1"),
                courseWithAssignment(20L, "과목2", oldTime, 20L, "예전2"),
                courseWithAssignment(30L, "과목3", oldTime, 30L, "예전3"));

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"과목1\"},{\"id\":20,\"name\":\"과목2\"},{\"id\":30,\"name\":\"과목3\"}]"));
        server.enqueue(jsonOk("[{\"id\":101,\"name\":\"새 과제1\"}]"));
        server.enqueue(expired401Response());
        server.enqueue(jsonOk("[{\"id\":301,\"name\":\"요청되면 안 됨\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, outcome.result.status());
        assertEquals(LmsError.Kind.TOKEN_EXPIRED, outcome.result.error());
        assertTrue(outcome.result.failedCourseNames().isEmpty());
        assertEquals(3, server.getRequestCount());

        assertEquals("fake-expired-token", tokenStore.savedToken());
        assertEquals(LmsTokenStore.State.OK, tokenStore.state());
        assertTrue(cacheStore.readSettings().settings().tokenRejected());
        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, loadStatusSync(repository));

        LmsModels.AssignmentData saved = cacheStore.readAssignments();
        assertNotNull(saved);
        assertEquals(oldTime, saved.fetchedAt());
        assertEquals(101L, saved.findCourse(10L).assignments().get(0).id());
        assertEquals(20L, saved.findCourse(20L).assignments().get(0).id());
        assertEquals(30L, saved.findCourse(30L).assignments().get(0).id());
    }

    @Test
    public void refresh_when429StopsMidway_savesOnlyReceivedCoursesAndKeepsOverallFetchedAt() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime,
                courseWithAssignment(10L, "과목1", oldTime, 10L, "예전1"),
                courseWithAssignment(20L, "과목2", oldTime, 20L, "예전2"),
                courseWithAssignment(30L, "과목3", oldTime, 30L, "예전3"));

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"과목1\"},{\"id\":20,\"name\":\"과목2\"},{\"id\":30,\"name\":\"과목3\"}]"));
        server.enqueue(jsonOk("[{\"id\":101,\"name\":\"새 과제1\"}]"));
        server.enqueue(new MockResponse()
                .setResponseCode(429)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"errors\":[{\"message\":\"Rate Limit Exceeded\"}]}"));
        server.enqueue(jsonOk("[{\"id\":301,\"name\":\"요청되면 안 됨\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
        assertEquals(LmsError.Kind.TOO_MANY, outcome.result.error());
        assertTrue(outcome.result.failedCourseNames().isEmpty());
        assertEquals(3, server.getRequestCount());

        LmsModels.AssignmentData saved = cacheStore.readAssignments();
        assertNotNull(saved);
        assertEquals(oldTime, saved.fetchedAt());
        assertTrue(repository.isStale(saved));
        assertEquals(101L, saved.findCourse(10L).assignments().get(0).id());
        assertEquals(BASE_TIME, saved.findCourse(10L).fetchedAt());
        assertEquals(20L, saved.findCourse(20L).assignments().get(0).id());
        assertEquals(oldTime, saved.findCourse(20L).fetchedAt());
        assertEquals(30L, saved.findCourse(30L).assignments().get(0).id());
        assertEquals(oldTime, saved.findCourse(30L).fetchedAt());
    }

    @Test
    public void refresh_whenOfflineStopsMidway_savesOnlyReceivedCoursesAndKeepsOverallFetchedAt() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime,
                courseWithAssignment(10L, "과목1", oldTime, 10L, "예전1"),
                courseWithAssignment(20L, "과목2", oldTime, 20L, "예전2"),
                courseWithAssignment(30L, "과목3", oldTime, 30L, "예전3"));

        AtomicInteger course30Requests = new AtomicInteger();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                String path = request.getPath();
                if (path != null && path.startsWith("/api/v1/courses?")) {
                    return jsonOk("[{\"id\":10,\"name\":\"과목1\"},{\"id\":20,\"name\":\"과목2\"},{\"id\":30,\"name\":\"과목3\"}]");
                }
                if (path != null && path.startsWith("/api/v1/courses/10/assignments")) {
                    return jsonOk("[{\"id\":101,\"name\":\"새 과제1\"}]")
                            .addHeader("Connection", "close");
                }
                if (path != null && path.startsWith("/api/v1/courses/20/assignments")) {
                    return new MockResponse()
                            .setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST);
                }
                if (path != null && path.startsWith("/api/v1/courses/30/assignments")) {
                    course30Requests.incrementAndGet();
                    return jsonOk("[]");
                }
                return new MockResponse().setResponseCode(404);
            }
        });

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
        assertEquals(LmsError.Kind.OFFLINE, outcome.result.error());
        assertTrue(outcome.result.failedCourseNames().isEmpty());
        assertEquals(0, course30Requests.get());

        LmsModels.AssignmentData saved = cacheStore.readAssignments();
        assertNotNull(saved);
        assertEquals(oldTime, saved.fetchedAt());
        assertTrue(repository.isStale(saved));
        assertEquals(101L, saved.findCourse(10L).assignments().get(0).id());
        assertEquals(BASE_TIME, saved.findCourse(10L).fetchedAt());
        assertEquals(20L, saved.findCourse(20L).assignments().get(0).id());
        assertEquals(oldTime, saved.findCourse(20L).fetchedAt());
        assertEquals(30L, saved.findCourse(30L).assignments().get(0).id());
        assertEquals(oldTime, saved.findCourse(30L).fetchedAt());
    }

    @Test
    public void refresh_whenCourseListFails_leavesCachedFileUntouchedAndRemapsCourseSpecificErrors() throws Exception {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime, courseWithAssignment(10L, "기존 과목", oldTime, 1L, "기존 과제"));
        File file = new File(cacheFolder, "assignments.json");
        byte[] beforeBytes = Files.readAllBytes(file.toPath());

        LmsRepository repository = createRepository(DIRECT);

        server.enqueue(new MockResponse().setResponseCode(500).setBody("err"));
        RefreshOutcome serverErr = refreshSync(repository, false);
        assertEquals(LmsError.Kind.SERVER, serverErr.result.error());
        assertEquals(LmsRepository.Status.CONNECTED, serverErr.result.status());
        assertArrayEquals(beforeBytes, Files.readAllBytes(file.toPath()));

        server.enqueue(new MockResponse().setResponseCode(404).setBody("not found"));
        RefreshOutcome notFound = refreshSync(repository, false);
        assertEquals(LmsError.Kind.BAD_RESPONSE, notFound.result.error());
        assertArrayEquals(beforeBytes, Files.readAllBytes(file.toPath()));

        server.enqueue(new MockResponse()
                .setResponseCode(403)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"errors\":[{\"message\":\"forbidden\"}]}"));
        RefreshOutcome forbidden = refreshSync(repository, false);
        assertEquals(LmsError.Kind.BAD_RESPONSE, forbidden.result.error());
        assertArrayEquals(beforeBytes, Files.readAllBytes(file.toPath()));

        server.enqueue(expired401Response());
        RefreshOutcome expired = refreshSync(repository, false);
        assertEquals(LmsError.Kind.TOKEN_EXPIRED, expired.result.error());
        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, expired.result.status());
        assertTrue(cacheStore.readSettings().settings().tokenRejected());
        assertArrayEquals(beforeBytes, Files.readAllBytes(file.toPath()));
        assertEquals(4, server.getRequestCount());
    }

    @Test
    public void refresh_whenSavingAssignmentsFails_reportsSaveFailedAndStillReturnsFetchedData() throws Exception {
        seedConnected(1001L, "fake-token");
        // 비어 있지 않은 폴더를 같은 이름으로 두어 교체 저장이 실패하게 만든다.
        File blockingDir = new File(cacheFolder, "assignments.json");
        assertTrue(blockingDir.mkdirs());
        writeText(new File(blockingDir, "keep"), "x");

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"확률과통계\"}]"));
        server.enqueue(jsonOk("[{\"id\":101,\"name\":\"새 과제\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, true);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertEquals(LmsRepository.Status.CONNECTED, outcome.result.status());
        assertEquals(LmsError.Kind.SAVE_FAILED, outcome.result.error());
        assertNotNull(outcome.result.data());
        assertEquals(101L, outcome.result.data().findCourse(10L).assignments().get(0).id());
    }

    // ============================ 30분 규칙·시계·상태 ============================

    @Test
    public void refresh_skipsRequestsJustBeforeThirtyMinutesAndFetchesAtExactlyThirtyMinutes() {
        seedConnected(1001L, "fake-token");
        seedCachedData(BASE_TIME, courseWithAssignment(10L, "자료구조", BASE_TIME, 1L, "예전 과제"));

        LmsRepository repository = createRepository(DIRECT);

        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS - 1L);
        RefreshOutcome justBefore = refreshSync(repository, false);
        assertEquals(RefreshOutcome.Type.FINISHED, justBefore.type);
        assertNull(justBefore.result.error());
        assertEquals(0, server.getRequestCount());
        assertEquals(1L, justBefore.result.data().findCourse(10L).assignments().get(0).id());

        fakeClock.set(BASE_TIME + THIRTY_MINUTES_MS);
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]"));
        server.enqueue(jsonOk("[{\"id\":2,\"name\":\"새 과제\"}]"));
        RefreshOutcome exactlyAt = refreshSync(repository, false);
        assertEquals(RefreshOutcome.Type.FINISHED, exactlyAt.type);
        assertNull(exactlyAt.result.error());
        assertEquals(2, server.getRequestCount());
        assertEquals(BASE_TIME + THIRTY_MINUTES_MS, exactlyAt.result.data().fetchedAt());
        assertEquals(2L, exactlyAt.result.data().findCourse(10L).assignments().get(0).id());
    }

    @Test
    public void refresh_whenClockMovesBackwards_treatsCacheAsStaleAndFetches() {
        seedConnected(1001L, "fake-token");
        seedCachedData(BASE_TIME, courseWithAssignment(10L, "자료구조", BASE_TIME, 1L, "예전 과제"));

        fakeClock.set(BASE_TIME - 1L);
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]"));
        server.enqueue(jsonOk("[{\"id\":2,\"name\":\"되돌린 뒤 과제\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertEquals(2, server.getRequestCount());
        assertEquals(2L, outcome.result.data().findCourse(10L).assignments().get(0).id());
        assertEquals(BASE_TIME - 1L, outcome.result.data().fetchedAt());
    }

    @Test
    public void refresh_withForceTrue_fetchesEvenWithinThirtyMinutes() {
        seedConnected(1001L, "fake-token");
        seedCachedData(BASE_TIME, courseWithAssignment(10L, "자료구조", BASE_TIME, 1L, "예전 과제"));

        fakeClock.set(BASE_TIME + 1000L);
        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]"));
        server.enqueue(jsonOk("[{\"id\":2,\"name\":\"강제 갱신 과제\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, true);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertEquals(2, server.getRequestCount());
        assertEquals(2L, outcome.result.data().findCourse(10L).assignments().get(0).id());
        assertEquals(BASE_TIME + 1000L, outcome.result.data().fetchedAt());
    }

    @Test
    public void refresh_whenNotConnectedOrRejectedOrStorageError_sendsZeroRequestsEvenWithForce() {
        LmsRepository repository = createRepository(DIRECT);

        // 미연결
        RefreshOutcome notConnected = refreshSync(repository, true);
        assertEquals(RefreshOutcome.Type.FINISHED, notConnected.type);
        assertEquals(LmsRepository.Status.NOT_CONNECTED, notConnected.result.status());
        assertNull(notConnected.result.data());
        assertNull(notConnected.result.error());

        // 토큰은 있으나 거절된 상태(NEEDS_RECONNECT)
        tokenStore.seed("fake-rejected-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(1001L, true)));
        seedCachedData(BASE_TIME - THIRTY_MINUTES_MS,
                courseWithAssignment(10L, "보관 과목", BASE_TIME - THIRTY_MINUTES_MS, 5L, "보관 과제"));

        RefreshOutcome rejected = refreshSync(repository, true);
        assertEquals(RefreshOutcome.Type.FINISHED, rejected.type);
        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, rejected.result.status());
        assertNull(rejected.result.error());
        assertNotNull(rejected.result.data());
        assertEquals(5L, rejected.result.data().findCourse(10L).assignments().get(0).id());

        // 보안 저장소 일시 오류(STORAGE_ERROR)
        tokenStore.seed("fake-token", LmsTokenStore.State.TEMPORARY);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(1001L, false)));
        RefreshOutcome storageErr = refreshSync(repository, true);
        assertEquals(RefreshOutcome.Type.FINISHED, storageErr.type);
        assertEquals(LmsRepository.Status.STORAGE_ERROR, storageErr.result.status());
        assertNull(storageErr.result.error());

        assertEquals(0, server.getRequestCount());
    }

    // ============================ 과목 필터링·값 검증 ============================

    @Test
    public void refresh_whenActiveCoursesEmpty_savesEmptyListAsValidReceivedData() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime, courseWithAssignment(10L, "지난 학기 과목", oldTime, 1L, "과제"));

        server.enqueue(jsonOk("[]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        assertTrue(outcome.result.failedCourseNames().isEmpty());
        assertEquals(1, server.getRequestCount());

        LmsModels.AssignmentData data = cacheStore.readAssignments();
        assertNotNull(data);
        assertTrue(data.courses().isEmpty());
        assertTrue(data.hasReceived());
        assertEquals(BASE_TIME, data.fetchedAt());
        assertEquals(BASE_TIME, data.oldestFetchedAt());
    }

    @Test
    public void refresh_removesCoursesMissingFromActiveCourseList() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime,
                courseWithAssignment(10L, "빠질 과목", oldTime, 1L, "옛 과제"),
                courseWithAssignment(20L, "남을 과목", oldTime, 2L, "기존 과제"));

        server.enqueue(jsonOk("[{\"id\":20,\"name\":\"남을 과목\"}]"));
        server.enqueue(jsonOk("[{\"id\":202,\"name\":\"새 과제\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        LmsModels.AssignmentData saved = cacheStore.readAssignments();
        assertEquals(1, saved.courses().size());
        assertNull(saved.findCourse(10L));
        assertNotNull(saved.findCourse(20L));
        assertEquals(202L, saved.findCourse(20L).assignments().get(0).id());
    }

    @Test
    public void refresh_excludesCoursesWithAccessRestrictedByDateTrue() {
        seedConnected(1001L, "fake-token");

        server.enqueue(jsonOk("["
                + "{\"id\":10,\"name\":\"열린 과목\"},"
                + "{\"id\":11,\"access_restricted_by_date\":true},"
                + "{\"id\":12,\"name\":\"명시 허용 과목\",\"access_restricted_by_date\":false}"
                + "]"));
        server.enqueue(jsonOk("[{\"id\":101,\"name\":\"과제 10\"}]"));
        server.enqueue(jsonOk("[{\"id\":121,\"name\":\"과제 12\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, true);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        assertEquals(3, server.getRequestCount());

        LmsModels.AssignmentData data = outcome.result.data();
        assertEquals(2, data.courses().size());
        assertNotNull(data.findCourse(10L));
        assertNull(data.findCourse(11L));
        assertNotNull(data.findCourse(12L));
    }

    @Test
    public void refresh_whenDueAtIsUnreadableOrIdMissing_failsOnlyThatCourseAndKeepsPreviousData() {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime,
                courseWithAssignment(10L, "잘못된 마감 과목", oldTime, 10L, "예전 10"),
                courseWithAssignment(20L, "번호 빠진 과목", oldTime, 20L, "예전 20"));

        server.enqueue(jsonOk("["
                + "{\"id\":10,\"name\":\"잘못된 마감 과목\"},"
                + "{\"id\":20,\"name\":\"번호 빠진 과목\"},"
                + "{\"id\":30,\"name\":\"정상 과목\"}"
                + "]"));
        server.enqueue(jsonOk("[{\"id\":101,\"name\":\"이상한 날짜\",\"due_at\":\"not-a-timestamp\"}]"));
        server.enqueue(jsonOk("[{\"name\":\"번호 없음\"}]"));
        server.enqueue(jsonOk("[{\"id\":301,\"name\":\"정상 과제\",\"due_at\":\"2026-12-30T09:00:00Z\"}]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, false);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        assertEquals(Arrays.asList("잘못된 마감 과목", "번호 빠진 과목"), outcome.result.failedCourseNames());

        LmsModels.AssignmentData saved = cacheStore.readAssignments();
        assertEquals(10L, saved.findCourse(10L).assignments().get(0).id());
        assertEquals(20L, saved.findCourse(20L).assignments().get(0).id());
        assertEquals(301L, saved.findCourse(30L).assignments().get(0).id());
    }

    @Test
    public void refresh_nullifiesHtmlUrlOutsideLmsHostAndKeepsLmsHostUrl() {
        seedConnected(1001L, "fake-token");
        String lmsUrl = server.url("/courses/10/assignments/1").toString();

        server.enqueue(jsonOk("[{\"id\":10,\"name\":\"보안실습\"}]"));
        server.enqueue(jsonOk("["
                + "{\"id\":1,\"name\":\"LMS 주소\",\"html_url\":\"" + lmsUrl + "\"},"
                + "{\"id\":2,\"name\":\"다른 호스트\",\"html_url\":\"https://other.example/courses/10/assignments/2\"},"
                + "{\"id\":3,\"name\":\"다른 스킴\",\"html_url\":\"" + lmsUrl.replace("http://", "https://") + "\"},"
                + "{\"id\":4,\"name\":\"위험 스킴\",\"html_url\":\"javascript:alert(1)\"},"
                + "{\"id\":5,\"name\":\"주소 없음\",\"html_url\":null}"
                + "]"));

        LmsRepository repository = createRepository(DIRECT);
        RefreshOutcome outcome = refreshSync(repository, true);

        assertEquals(RefreshOutcome.Type.FINISHED, outcome.type);
        assertNull(outcome.result.error());
        assertTrue(outcome.result.failedCourseNames().isEmpty());

        List<LmsModels.Assignment> assignments = outcome.result.data().findCourse(10L).assignments();
        assertEquals(5, assignments.size());
        assertEquals(lmsUrl, assignments.get(0).htmlUrl());
        assertNull(assignments.get(1).htmlUrl());
        assertNull(assignments.get(2).htmlUrl());
        assertNull(assignments.get(3).htmlUrl());
        assertNull(assignments.get(4).htmlUrl());
    }

    // ============================ 해제 및 동시성 ============================

    @Test
    public void disconnect_whileRefreshingAssignments_cancelsRefreshAndLeavesNoFiles() throws Exception {
        seedConnected(1001L, "fake-token");
        long oldTime = BASE_TIME - THIRTY_MINUTES_MS - 1000L;
        seedCachedData(oldTime, courseWithAssignment(10L, "자료구조", oldTime, 1L, "예전 과제"));

        ExecutorService singleThread = Executors.newSingleThreadExecutor();
        CountDownLatch assignmentRequestArrived = new CountDownLatch(1);
        CountDownLatch releaseServer = new CountDownLatch(1);
        CountDownLatch refreshDone = new CountDownLatch(1);
        CountDownLatch disconnectDone = new CountDownLatch(1);
        AtomicReference<RefreshOutcome> refreshOutcome = new AtomicReference<>();
        AtomicReference<Boolean> disconnectOutcome = new AtomicReference<>();

        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                String path = request.getPath();
                if (path != null && path.startsWith("/api/v1/courses?")) {
                    return jsonOk("[{\"id\":10,\"name\":\"자료구조\"}]");
                }
                if (path != null && path.startsWith("/api/v1/courses/10/assignments")) {
                    assignmentRequestArrived.countDown();
                    releaseServer.await(5, TimeUnit.SECONDS);
                    return jsonOk("[{\"id\":101,\"name\":\"저장되면 안 됨\"}]");
                }
                return new MockResponse().setResponseCode(404);
            }
        });

        try {
            LmsRepository repository = createRepository(singleThread);
            repository.refreshAssignments(true, recordingRefreshCallback(refreshOutcome, refreshDone));

            assertTrue(assignmentRequestArrived.await(5, TimeUnit.SECONDS));

            repository.disconnect(allDeleted -> {
                disconnectOutcome.set(allDeleted);
                disconnectDone.countDown();
            });

            // 서버 응답이 풀리기 전에 요청 취소와 해제가 끝나야 한다.
            assertTrue(refreshDone.await(5, TimeUnit.SECONDS));
            assertTrue(disconnectDone.await(5, TimeUnit.SECONDS));

            assertEquals(RefreshOutcome.Type.CANCELLED, refreshOutcome.get().type);
            assertEquals(Boolean.TRUE, disconnectOutcome.get());
            assertNull(tokenStore.savedToken());
            assertEquals(LmsTokenStore.State.NONE, tokenStore.state());
            assertFalse(new File(cacheFolder, "assignments.json").exists());
            assertFalse(cacheStore.hasOtherFiles());
            assertNull(cacheStore.readAssignments());
        } finally {
            releaseServer.countDown();
            singleThread.shutdownNow();
        }
    }

    @Test
    public void connect_rightAfterDisconnectDuringRefresh_lateExpired401DoesNotBreakNewConnection() throws Exception {
        seedConnected(101L, "fake-old-token");

        ExecutorService singleThread = Executors.newSingleThreadExecutor();
        CountDownLatch oldRequestArrived = new CountDownLatch(1);
        CountDownLatch releaseOldResponse = new CountDownLatch(1);
        CountDownLatch refreshDone = new CountDownLatch(1);
        CountDownLatch disconnectDone = new CountDownLatch(1);
        CountDownLatch connectDone = new CountDownLatch(1);
        AtomicReference<RefreshOutcome> refreshOutcome = new AtomicReference<>();
        AtomicReference<Boolean> disconnectOutcome = new AtomicReference<>();
        AtomicReference<ConnectOutcome> connectOutcome = new AtomicReference<>();

        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                String auth = request.getHeader("Authorization");
                String path = request.getPath();
                if ("Bearer fake-old-token".equals(auth)) {
                    if (path != null && path.startsWith("/api/v1/courses?")) {
                        return jsonOk("[{\"id\":10,\"name\":\"예전 과목\"}]");
                    }
                    oldRequestArrived.countDown();
                    releaseOldResponse.await(5, TimeUnit.SECONDS);
                    return expired401Response();
                }
                if ("Bearer fake-new-token".equals(auth) && "/api/v1/users/self".equals(path)) {
                    return jsonOk("{\"id\":202}");
                }
                return new MockResponse().setResponseCode(404);
            }
        });

        try {
            LmsRepository repository = createRepository(singleThread);
            repository.refreshAssignments(true, recordingRefreshCallback(refreshOutcome, refreshDone));

            assertTrue(oldRequestArrived.await(5, TimeUnit.SECONDS));

            repository.disconnect(allDeleted -> {
                disconnectOutcome.set(allDeleted);
                disconnectDone.countDown();
            });
            repository.connect("fake-new-token", recordingConnectCallback(connectOutcome, connectDone));
            releaseOldResponse.countDown();

            assertTrue(refreshDone.await(5, TimeUnit.SECONDS));
            assertTrue(disconnectDone.await(5, TimeUnit.SECONDS));
            assertTrue(connectDone.await(5, TimeUnit.SECONDS));

            assertEquals(RefreshOutcome.Type.CANCELLED, refreshOutcome.get().type);
            assertEquals(Boolean.TRUE, disconnectOutcome.get());
            assertEquals(ConnectOutcome.Type.SUCCESS, connectOutcome.get().type);

            assertEquals("fake-new-token", tokenStore.savedToken());
            LmsCacheStore.SettingsResult settings = cacheStore.readSettings();
            assertEquals(LmsCacheStore.SettingsState.OK, settings.state());
            assertEquals(202L, settings.settings().userId());
            assertFalse(settings.settings().tokenRejected());
            assertNull(cacheStore.readAssignments());

            CountDownLatch statusDone = new CountDownLatch(1);
            AtomicReference<LmsRepository.Status> status = new AtomicReference<>();
            repository.loadStatus(result -> {
                status.set(result);
                statusDone.countDown();
            });
            assertTrue(statusDone.await(5, TimeUnit.SECONDS));
            assertEquals(LmsRepository.Status.CONNECTED, status.get());
        } finally {
            releaseOldResponse.countDown();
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

    private void seedCachedData(long fetchedAt, LmsModels.Course... courses) {
        assertTrue(cacheStore.saveAssignments(
                new LmsModels.AssignmentData(fetchedAt, Arrays.asList(courses))));
    }

    private static LmsModels.Course courseWithAssignment(long courseId, String courseName,
                                                         long fetchedAt, long assignmentId,
                                                         String assignmentName) {
        LmsModels.Assignment assignment = new LmsModels.Assignment(
                assignmentId, assignmentName, null, null,
                Collections.emptyList(), LmsModels.Submission.NONE);
        return new LmsModels.Course(courseId, courseName, fetchedAt,
                Collections.singletonList(assignment));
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

    private static LmsRepository.Status loadStatusSync(LmsRepository repository) {
        AtomicReference<LmsRepository.Status> result = new AtomicReference<>();
        repository.loadStatus(result::set);
        assertNotNull(result.get());
        return result.get();
    }

    private static RefreshOutcome refreshSync(LmsRepository repository, boolean force) {
        AtomicReference<RefreshOutcome> result = new AtomicReference<>();
        repository.refreshAssignments(force, recordingRefreshCallback(result, null));
        assertNotNull(result.get());
        return result.get();
    }

    private static LmsRepository.RefreshCallback recordingRefreshCallback(
            AtomicReference<RefreshOutcome> sink, CountDownLatch latch) {
        return new LmsRepository.RefreshCallback() {
            @Override
            public void onFinished(LmsRepository.RefreshResult result) {
                sink.set(new RefreshOutcome(RefreshOutcome.Type.FINISHED, result));
                if (latch != null) latch.countDown();
            }

            @Override
            public void onCancelled() {
                sink.set(new RefreshOutcome(RefreshOutcome.Type.CANCELLED, null));
                if (latch != null) latch.countDown();
            }
        };
    }

    private static LmsRepository.ConnectCallback recordingConnectCallback(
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

    private static final class RefreshOutcome {
        enum Type { FINISHED, CANCELLED }

        final Type type;
        final LmsRepository.RefreshResult result;

        RefreshOutcome(Type type, LmsRepository.RefreshResult result) {
            this.type = type;
            this.result = result;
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
