package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.lms.LmsCacheStore;
import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.lms.LmsTime;
import com.example.timetable.lms.LmsTokenStore;
import com.example.timetable.viewmodel.AssignmentScreen.Action;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LmsViewModelAssignmentsTest {

    private static final Executor DIRECT = Runnable::run;
    private static final long THIRTY_MINUTES = 30 * 60 * 1000L;
    private static final List<String> UPLOAD = Collections.singletonList("online_upload");

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private MockWebServer server;
    private LmsCacheStore cacheStore;
    private FakeTokenStore tokenStore;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        cacheStore = new LmsCacheStore(tempFolder.newFolder("lms"));
        tokenStore = new FakeTokenStore();
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void init_withFreshCache_showsCachedDataAndTabCountWithoutNetworkRequest()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        AssignmentData cached = new AssignmentData(now - 5 * 60_000L, Collections.singletonList(
                new Course(1L, "자료구조", now - 5 * 60_000L, Arrays.asList(
                        missingAssignment(10L, now + 3_600_000L),
                        missingAssignment(11L, now - 60_000L),
                        new Assignment(12L, "제출 과제", now + 3_600_000L, null, UPLOAD,
                                new Submission("submitted", now - 1000L, false, false))))));
        assertTrue(cacheStore.saveAssignments(cached));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertEquals(0, server.getRequestCount());
        AssignmentsState state = viewModel.getAssignments().getValue();
        assertTrue(state.loaded());
        assertFalse(state.refreshing());
        assertNotNull(state.data());
        assertEquals(3, state.data().allAssignments().size());
        assertEquals(Integer.valueOf(1), viewModel.getUpcomingMissingCount().getValue());
        assertEquals(Boolean.TRUE, viewModel.getOnlyMissing().getValue());

        viewModel.setOnlyMissing(false);
        assertEquals(Boolean.FALSE, viewModel.getOnlyMissing().getValue());
        viewModel.setOnlyMissing(true);
        assertEquals(Boolean.TRUE, viewModel.getOnlyMissing().getValue());
    }

    @Test
    public void refreshIfStale_respectsThirtyMinuteBoundaryAndClockRollback() throws Exception {
        long start = LmsTime.parse("2026-12-22T00:30:00Z");
        AtomicLong clock = new AtomicLong(start);
        seedConnected(10L);
        AssignmentData cached = new AssignmentData(start, Collections.singletonList(
                new Course(1L, "자료구조", start, Collections.singletonList(
                        missingAssignment(10L, start + 10 * 60_000L)))));
        assertTrue(cacheStore.saveAssignments(cached));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, clock::get));
        assertEquals(0, server.getRequestCount());
        assertEquals(Integer.valueOf(1), viewModel.getUpcomingMissingCount().getValue());

        // 29분 59초는 아직 신선하므로 요청하지 않되, 지난 마감은 탭 숫자에 반영한다.
        clock.set(start + THIRTY_MINUTES - 1000L);
        viewModel.refreshIfStale();
        assertEquals(0, server.getRequestCount());
        assertEquals(Integer.valueOf(0), viewModel.getUpcomingMissingCount().getValue());

        // 정확히 30분이 지나면 새로 받는다.
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk(singleAssignmentJson(20L, "새 과제", "2026-12-24T14:59:00Z")));
        clock.set(start + THIRTY_MINUTES);
        viewModel.refreshIfStale();
        assertEquals(2, server.getRequestCount());
        assertEquals(Integer.valueOf(1), viewModel.getUpcomingMissingCount().getValue());

        // 휴대폰 시계가 뒤로 돌아 받은 시각이 미래가 되면 오래된 것으로 보고 다시 받는다.
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk("[]"));
        clock.set(start + THIRTY_MINUTES - 5_000L);
        viewModel.refreshIfStale();
        assertEquals(4, server.getRequestCount());
        assertEquals(Integer.valueOf(0), viewModel.getUpcomingMissingCount().getValue());
    }

    @Test
    public void refreshAssignments_calledTwiceWhileInProgress_sendsOnlyOneRefresh()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshSingleCourseCache(now)));

        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk(singleAssignmentJson(20L, "새 과제", "2026-12-24T14:59:00Z")));
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk("[]"));

        ManualExecutor background = new ManualExecutor();
        LmsViewModel viewModel = new LmsViewModel(createRepository(background, DIRECT, () -> now));
        background.runAll();
        assertEquals(0, server.getRequestCount());

        viewModel.refreshAssignments();
        assertTrue(viewModel.getAssignments().getValue().refreshing());

        viewModel.refreshAssignments();
        viewModel.refreshIfStale();

        background.runAll();

        assertEquals(2, server.getRequestCount());
        assertFalse(viewModel.getAssignments().getValue().refreshing());
        assertEquals(20L, viewModel.getAssignments().getValue().data().allAssignments()
                .get(0).assignment().id());
    }

    @Test
    public void connect_onSuccess_automaticallyForceRefreshesAssignments() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        server.enqueue(jsonOk("{\"id\":101}"));
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk(singleAssignmentJson(100L, "실습 보고서", "2026-12-24T14:59:00Z")));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());

        viewModel.connect("fake-good-token");

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertEquals(3, server.getRequestCount());
        AssignmentsState state = viewModel.getAssignments().getValue();
        assertTrue(state.loaded());
        assertFalse(state.refreshing());
        assertNotNull(state.data());
        assertEquals("실습 보고서", state.data().allAssignments().get(0).assignment().name());
        assertEquals(Integer.valueOf(1), viewModel.getUpcomingMissingCount().getValue());

        // 같은 사용자가 신선한 자료가 있는 상태에서 다시 연결해도 강제로 새로 받는다.
        server.enqueue(jsonOk("{\"id\":101}"));
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk("[]"));

        viewModel.connect("fake-renewed-token");

        assertEquals(6, server.getRequestCount());
        assertEquals(Integer.valueOf(0), viewModel.getUpcomingMissingCount().getValue());
    }

    @Test
    public void disconnect_clearsDataAndCountImmediatelyAndLateResponseDoesNotResurrect()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshSingleCourseCache(now)));

        CountDownLatch requestArrived = new CountDownLatch(1);
        CountDownLatch allowResponse = new CountDownLatch(1);
        AtomicInteger requestNumber = new AtomicInteger();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                if (requestNumber.incrementAndGet() == 1) {
                    requestArrived.countDown();
                    allowResponse.await(5, TimeUnit.SECONDS);
                    return jsonOk(singleCourseJson(1L, "자료구조"));
                }
                return jsonOk(singleAssignmentJson(99L, "늦은 과제", "2026-12-24T14:59:00Z"));
            }
        });

        ExecutorService background = Executors.newSingleThreadExecutor();
        BlockingMainExecutor main = new BlockingMainExecutor();
        try {
            LmsViewModel viewModel = new LmsViewModel(
                    createRepository(background, main, () -> now));
            // 초기 캐시 읽기와 상태 확인 두 콜백을 먼저 처리한다.
            assertTrue(main.runNext(5, TimeUnit.SECONDS));
            assertTrue(main.runNext(5, TimeUnit.SECONDS));
            assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
            assertEquals(Integer.valueOf(1), viewModel.getUpcomingMissingCount().getValue());

            viewModel.refreshAssignments();
            assertTrue(viewModel.getAssignments().getValue().refreshing());
            assertTrue(requestArrived.await(5, TimeUnit.SECONDS));

            viewModel.disconnect();

            // 해제 직후 메모리 자료와 탭 숫자가 바로 비워진다.
            assertNull(viewModel.getAssignments().getValue().data());
            assertTrue(viewModel.getAssignments().getValue().loaded());
            assertFalse(viewModel.getAssignments().getValue().refreshing());
            assertEquals(Integer.valueOf(0), viewModel.getUpcomingMissingCount().getValue());

            allowResponse.countDown();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (viewModel.getWork().getValue() != LmsViewModel.Work.NONE) {
                long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
                assertTrue("해제 완료를 기다리다 시간 초과", remainingMs > 0);
                assertTrue(main.runNext(remainingMs, TimeUnit.MILLISECONDS));
            }
            background.shutdown();
            assertTrue(background.awaitTermination(5, TimeUnit.SECONDS));
            main.runAvailable();

            assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
            assertNull(viewModel.getAssignments().getValue().data());
            assertFalse(viewModel.getAssignments().getValue().refreshing());
            assertEquals(Integer.valueOf(0), viewModel.getUpcomingMissingCount().getValue());
        } finally {
            allowResponse.countDown();
            background.shutdownNow();
        }
    }

    @Test
    public void disconnect_whenRefreshResultAlreadyQueuedOnMain_doesNotResurrectData()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshSingleCourseCache(now)));

        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk(singleAssignmentJson(50L, "늦게 도착한 과제", "2026-12-24T14:59:00Z")));

        ManualExecutor main = new ManualExecutor();
        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, main, () -> now));
        main.runAll();
        assertEquals(Integer.valueOf(1), viewModel.getUpcomingMissingCount().getValue());

        viewModel.refreshAssignments();
        // 배경 받기는 끝났고 메인 전달만 남은 상태에서 해제한다.
        viewModel.disconnect();

        assertNull(viewModel.getAssignments().getValue().data());
        assertEquals(Integer.valueOf(0), viewModel.getUpcomingMissingCount().getValue());

        main.runAll();

        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
        assertNull(viewModel.getAssignments().getValue().data());
        assertFalse(viewModel.getAssignments().getValue().refreshing());
        assertEquals(Integer.valueOf(0), viewModel.getUpcomingMissingCount().getValue());
    }

    @Test
    public void disconnect_whenPartiallyFailed_clearsMemoryAndBlocksFurtherRefresh()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshSingleCourseCache(now)));
        tokenStore.setClearBehavior(false, LmsTokenStore.State.OK);

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        assertEquals(Integer.valueOf(1), viewModel.getUpcomingMissingCount().getValue());

        viewModel.disconnect();

        assertEquals(Boolean.TRUE, viewModel.getDisconnectIncomplete().getValue());
        assertNull(viewModel.getAssignments().getValue().data());
        assertEquals(Integer.valueOf(0), viewModel.getUpcomingMissingCount().getValue());

        viewModel.refreshAssignments();
        viewModel.refreshIfStale();
        assertEquals(0, server.getRequestCount());
    }

    @Test
    public void refreshAssignments_whenTokenExpired_switchesToNeedsReconnectAndKeepsCache()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshSingleCourseCache(now)));
        server.enqueue(new MockResponse().setResponseCode(401)
                .setHeader("WWW-Authenticate", "Bearer realm=\"canvas-lms\""));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        viewModel.refreshAssignments();

        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, viewModel.getStatus().getValue());
        AssignmentsState state = viewModel.getAssignments().getValue();
        assertFalse(state.refreshing());
        assertNotNull(state.data());
        assertEquals(Integer.valueOf(1), viewModel.getUpcomingMissingCount().getValue());

        AssignmentScreen screen = AssignmentScreen.of(
                viewModel.getStatus().getValue(), state, true, false, now);
        assertTrue(screen.listVisible());
        assertEquals("LMS 연결이 끊겼습니다. 다시 연결해 주세요.", screen.noticeMessage());
        assertEquals(Action.RECONNECT, screen.noticeAction());

        // 다시 연결 필요 상태에서는 추가 요청을 보내지 않는다.
        viewModel.refreshAssignments();
        viewModel.refreshIfStale();
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void refreshAssignments_whenTokenExpiredMidCourses_savesReceivedCourseAndNeedsReconnect()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        server.enqueue(jsonOk("[{\"id\":1,\"name\":\"자료구조\",\"access_restricted_by_date\":false},"
                + "{\"id\":2,\"name\":\"창의설계\",\"access_restricted_by_date\":false}]"));
        server.enqueue(jsonOk(singleAssignmentJson(10L, "1번 과제", "2026-12-24T14:59:00Z")));
        server.enqueue(new MockResponse().setResponseCode(401)
                .setHeader("WWW-Authenticate", "Bearer realm=\"canvas-lms\""));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));

        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, viewModel.getStatus().getValue());
        AssignmentsState state = viewModel.getAssignments().getValue();
        assertFalse(state.refreshing());
        assertNotNull(state.data());
        assertEquals(1, state.data().allAssignments().size());
        assertEquals(Integer.valueOf(1), viewModel.getUpcomingMissingCount().getValue());
    }

    @Test
    public void refreshAssignments_whenOneCourseFails_keepsOtherCourseAndSeparatesConnectErrors()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        server.enqueue(jsonOk("[{\"id\":1,\"name\":\"자료구조\",\"access_restricted_by_date\":false},"
                + "{\"id\":2,\"name\":\"창의설계\",\"access_restricted_by_date\":false}]"));
        server.enqueue(jsonOk(singleAssignmentJson(10L, "실습 보고서", "2026-12-24T14:59:00Z")));
        server.enqueue(new MockResponse().setResponseCode(500));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        AssignmentsState state = viewModel.getAssignments().getValue();
        assertFalse(state.refreshing());
        assertNull(state.errorMessage());
        assertEquals(Collections.singletonList("창의설계"), state.failedCourseNames());
        assertEquals(1, state.data().allAssignments().size());
        assertEquals(Integer.valueOf(1), viewModel.getUpcomingMissingCount().getValue());
        assertNull(viewModel.getErrorMessage().getValue());
        assertNull(viewModel.getNotice().getValue());
    }

    @Test
    public void refreshAssignments_whenServerFails_keepsCachedDataAndSetsAssignmentErrorOnly()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshSingleCourseCache(now)));
        server.enqueue(new MockResponse().setResponseCode(500));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        viewModel.refreshAssignments();

        AssignmentsState state = viewModel.getAssignments().getValue();
        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertFalse(state.refreshing());
        assertNotNull(state.data());
        assertEquals(1, state.data().allAssignments().size());
        assertEquals(LmsError.Kind.SERVER.message(), state.errorMessage());
        assertNull(viewModel.getErrorMessage().getValue());
    }

    @Test
    public void init_withOnlyNeverReceivedCoursesInFreshCache_doesNotLeaveInfiniteProgress()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        AssignmentData onlyUnreceived = new AssignmentData(now - 5 * 60_000L,
                Collections.singletonList(Course.neverReceived(1L, "자료구조")));
        assertTrue(cacheStore.saveAssignments(onlyUnreceived));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));

        assertEquals(0, server.getRequestCount());
        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        AssignmentsState state = viewModel.getAssignments().getValue();
        assertFalse(state.refreshing());

        AssignmentScreen screen = AssignmentScreen.of(
                viewModel.getStatus().getValue(), state, true, false, now);
        assertFalse(screen.centerProgressVisible());
        assertEquals("1개 과목을 불러오지 못했습니다: 자료구조", screen.centerMessage());
        assertEquals(Action.REFRESH, screen.centerAction());
    }

    @Test
    public void recoveringFromStorageError_withOnlyNeverReceivedCourses_doesNotLeaveInfiniteProgress()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        AssignmentData onlyUnreceived = new AssignmentData(now - 5 * 60_000L,
                Collections.singletonList(Course.neverReceived(1L, "자료구조")));
        assertTrue(cacheStore.saveAssignments(onlyUnreceived));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());

        tokenStore.seed("fake-token", LmsTokenStore.State.TEMPORARY);
        viewModel.refreshAssignments();
        assertEquals(LmsRepository.Status.STORAGE_ERROR, viewModel.getStatus().getValue());

        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        viewModel.refreshStatus();

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        AssignmentsState state = viewModel.getAssignments().getValue();
        assertFalse(state.refreshing());

        AssignmentScreen screen = AssignmentScreen.of(
                viewModel.getStatus().getValue(), state, true, false, now);
        assertFalse(screen.centerProgressVisible());
        assertEquals("1개 과목을 불러오지 못했습니다: 자료구조", screen.centerMessage());
        assertEquals(Action.REFRESH, screen.centerAction());
    }

    @Test
    public void recoveringFromStorageError_clearsOldAssignmentErrorMessage() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshSingleCourseCache(now)));
        server.enqueue(new MockResponse().setResponseCode(500));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        viewModel.refreshAssignments();
        assertEquals(LmsError.Kind.SERVER.message(),
                viewModel.getAssignments().getValue().errorMessage());

        tokenStore.seed("fake-token", LmsTokenStore.State.TEMPORARY);
        viewModel.refreshStatus();
        assertEquals(LmsRepository.Status.STORAGE_ERROR, viewModel.getStatus().getValue());

        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        viewModel.refreshStatus();

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        AssignmentsState state = viewModel.getAssignments().getValue();
        assertNull(state.errorMessage());

        AssignmentScreen screen = AssignmentScreen.of(
                viewModel.getStatus().getValue(), state, true, false, now);
        assertNull(screen.noticeMessage());
    }

    @Test
    public void refreshIfStale_afterTooManyRequests_waitsFiveMinutesButButtonStillWorks()
            throws Exception {
        long start = LmsTime.parse("2026-12-22T00:30:00Z");
        long[] now = {start};
        seedConnected(10L);
        for (int i = 0; i < 4; i++) server.enqueue(new MockResponse().setResponseCode(429));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now[0]));
        assertEquals(1, server.getRequestCount());

        now[0] = start + 5 * 60 * 1000L - 1;
        viewModel.refreshIfStale();
        assertEquals(1, server.getRequestCount());
        assertEquals(LmsError.Kind.TOO_MANY.message(),
                viewModel.getAssignments().getValue().errorMessage());

        now[0] = start + 5 * 60 * 1000L;
        viewModel.refreshIfStale();
        assertEquals(2, server.getRequestCount());

        viewModel.refreshAssignments();
        assertEquals(3, server.getRequestCount());

        // 시계를 되돌려도 계속 막히지 않는다.
        now[0] = start - 60 * 60 * 1000L;
        viewModel.refreshIfStale();
        assertEquals(4, server.getRequestCount());
    }

    private void seedConnected(long userId) {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(userId, false)));
    }

    private LmsRepository createRepository(Executor background, Executor main, LongSupplier clock) {
        return new LmsRepository(server.url("/"), tokenStore, cacheStore, background, main, clock);
    }

    private static AssignmentData freshSingleCourseCache(long now) {
        long fetchedAt = now - 5 * 60_000L;
        return new AssignmentData(fetchedAt, Collections.singletonList(
                new Course(1L, "자료구조", fetchedAt, Collections.singletonList(
                        missingAssignment(10L, now + 3_600_000L)))));
    }

    private static Assignment missingAssignment(long id, Long dueAt) {
        return new Assignment(id, "과제 " + id, dueAt, null, UPLOAD, Submission.NONE);
    }

    private static String singleCourseJson(long id, String name) {
        return "[{\"id\":" + id + ",\"name\":\"" + name
                + "\",\"access_restricted_by_date\":false}]";
    }

    private static String singleAssignmentJson(long id, String name, String dueAt) {
        return "[{\"id\":" + id + ",\"name\":\"" + name + "\",\"due_at\":\"" + dueAt
                + "\",\"submission_types\":[\"online_upload\"]}]";
    }

    private static MockResponse jsonOk(String body) {
        return new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .setBody(body);
    }

    private static final class ManualExecutor implements Executor {
        private final Queue<Runnable> tasks = new ArrayDeque<>();

        @Override
        public void execute(Runnable command) {
            tasks.add(command);
        }

        void runAll() {
            while (!tasks.isEmpty()) {
                tasks.poll().run();
            }
        }
    }

    private static final class BlockingMainExecutor implements Executor {
        private final LinkedBlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();

        @Override
        public void execute(Runnable command) {
            tasks.add(command);
        }

        boolean runNext(long timeout, TimeUnit unit) throws InterruptedException {
            Runnable task = tasks.poll(timeout, unit);
            if (task == null) return false;
            task.run();
            return true;
        }

        void runAvailable() {
            Runnable task;
            while ((task = tasks.poll()) != null) {
                task.run();
            }
        }
    }

    private static final class FakeTokenStore implements LmsRepository.TokenStore {
        private String savedToken;
        private LmsTokenStore.State currentState = LmsTokenStore.State.NONE;
        private boolean clearReturnValue = true;
        private LmsTokenStore.State stateAfterClear = LmsTokenStore.State.NONE;

        synchronized void seed(String token, LmsTokenStore.State state) {
            this.savedToken = token;
            this.currentState = state;
        }

        synchronized void setClearBehavior(boolean returnValue,
                                           LmsTokenStore.State stateAfterClear) {
            this.clearReturnValue = returnValue;
            this.stateAfterClear = stateAfterClear;
        }

        @Override
        public synchronized void save(String token) {
            this.savedToken = token;
            this.currentState = LmsTokenStore.State.OK;
        }

        @Override
        public synchronized String token() throws IOException {
            if (savedToken == null) throw new IOException("저장된 토큰 없음");
            return savedToken;
        }

        @Override
        public synchronized LmsTokenStore.State state() {
            return currentState;
        }

        @Override
        public synchronized boolean clear() {
            if (stateAfterClear == LmsTokenStore.State.NONE) {
                savedToken = null;
            }
            currentState = stateAfterClear;
            return clearReturnValue;
        }
    }
}
