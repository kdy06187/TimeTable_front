package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.Observer;

import com.example.timetable.lms.LmsCacheStore;
import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.Notice;
import com.example.timetable.lms.LmsModels.NoticeCourse;
import com.example.timetable.lms.LmsModels.NoticeData;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.lms.LmsTime;
import com.example.timetable.lms.LmsTokenStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.util.ArrayDeque;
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
import okhttp3.mockwebserver.SocketPolicy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LmsViewModelNoticesTest {

    private static final Executor DIRECT = Runnable::run;
    private static final long THIRTY_MINUTES = 30 * 60 * 1000L;
    private static final long FIVE_MINUTES = 5 * 60 * 1000L;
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
    public void initAndRefreshIfStale_whenNoticeTabClosed_sendsNoNoticeRequest() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);

        AtomicInteger noticeRequests = new AtomicInteger();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                String path = request.getPath();
                if (path != null && path.contains("/discussion_topics")) {
                    noticeRequests.incrementAndGet();
                    return jsonOk(singleNoticeJson(100L, "받으면 안 되는 공지"));
                }
                if (path != null && path.startsWith("/api/v1/courses?")) {
                    return jsonOk(singleCourseJson(1L, "자료구조"));
                }
                if (path != null && path.contains("/assignments")) {
                    return jsonOk("[]");
                }
                return new MockResponse().setResponseCode(404);
            }
        });

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        viewModel.refreshIfStale();

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertEquals(2, server.getRequestCount());
        assertEquals(0, noticeRequests.get());
        assertTrue(viewModel.getNoticesState().getValue().loaded());
        assertNull(viewModel.getNoticesState().getValue().data());
    }

    @Test
    public void refreshNoticesIfStale_fetchesAndRespectsThirtyMinuteBoundaryAndClockRollback()
            throws Exception {
        long start = LmsTime.parse("2026-12-22T00:30:00Z");
        AtomicLong clock = new AtomicLong(start);
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshAssignmentsCache(start)));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, clock::get));
        assertEquals(0, server.getRequestCount());

        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk(singleNoticeJson(10L, "첫 공지")));
        viewModel.refreshNoticesIfStale();

        assertEquals(2, server.getRequestCount());
        NoticesState first = viewModel.getNoticesState().getValue();
        assertTrue(first.loaded());
        assertFalse(first.refreshing());
        assertEquals(1, first.data().allNotices().size());
        assertEquals("첫 공지", first.data().allNotices().get(0).notice().title());

        // 30분 전에는 요청하지 않는다.
        clock.set(start + THIRTY_MINUTES - 1000L);
        viewModel.refreshNoticesIfStale();
        assertEquals(2, server.getRequestCount());

        // 정확히 30분이 지나면 새로 받는다.
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk(singleNoticeJson(20L, "새 공지")));
        clock.set(start + THIRTY_MINUTES);
        viewModel.refreshNoticesIfStale();
        assertEquals(4, server.getRequestCount());
        assertEquals(20L, viewModel.getNoticesState().getValue().data().allNotices()
                .get(0).notice().id());

        // 시계를 되돌리면 오래된 것으로 보고 다시 받는다.
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk(singleNoticeJson(30L, "시계 되돌림 뒤 공지")));
        clock.set(start + THIRTY_MINUTES - 5_000L);
        viewModel.refreshNoticesIfStale();
        assertEquals(6, server.getRequestCount());
        assertEquals(30L, viewModel.getNoticesState().getValue().data().allNotices()
                .get(0).notice().id());
    }

    @Test
    public void connect_whenNoticeTabOpen_fetchesNoticesAlongWithAssignments() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        AtomicInteger noticeRequests = new AtomicInteger();
        server.setDispatcher(connectDispatcher(noticeRequests));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        Observer<NoticesState> observer = state -> { };
        viewModel.getNoticesState().observeForever(observer);
        try {
            viewModel.connect("fake-good-token");

            assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
            assertEquals(1, noticeRequests.get());
            assertNotNull(viewModel.getAssignments().getValue().data());
            NoticesState noticesState = viewModel.getNoticesState().getValue();
            assertNotNull(noticesState.data());
            assertEquals("연결 직후 공지", noticesState.data().allNotices().get(0).notice().title());
        } finally {
            viewModel.getNoticesState().removeObserver(observer);
        }
    }

    @Test
    public void connect_whenNoticeTabClosed_doesNotFetchNotices() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        AtomicInteger noticeRequests = new AtomicInteger();
        server.setDispatcher(connectDispatcher(noticeRequests));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        viewModel.connect("fake-good-token");

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertNotNull(viewModel.getAssignments().getValue().data());
        assertEquals(0, noticeRequests.get());
        assertNull(viewModel.getNoticesState().getValue().data());
    }

    @Test
    public void autoRefreshPause_fromNoticeError_pausesBothNotClearedByAssignmentSuccessAndButtonWorks()
            throws Exception {
        long start = LmsTime.parse("2026-12-22T00:30:00Z");
        AtomicLong clock = new AtomicLong(start);
        seedConnected(10L);
        // 26분 전 과제 자료: 시작 시점에는 신선하고, 4분 59초 뒤에는 30분이 넘어 오래된 자료가 된다.
        assertTrue(cacheStore.saveAssignments(assignmentsCacheAt(start - 26 * 60_000L)));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, clock::get));
        assertEquals(0, server.getRequestCount());

        // 공지 받기 429 오류로 5분 쉼 시작.
        server.enqueue(new MockResponse().setResponseCode(429));
        viewModel.refreshNoticesIfStale();
        assertEquals(1, server.getRequestCount());
        assertEquals(LmsError.Kind.TOO_MANY.message(),
                viewModel.getNoticesState().getValue().errorMessage());

        // 5분 안에는 과제가 오래되었어도 과제·공지 모두 자동 재요청하지 않는다.
        clock.set(start + FIVE_MINUTES - 1L);
        viewModel.refreshIfStale();
        viewModel.refreshNoticesIfStale();
        assertEquals(1, server.getRequestCount());

        // 과제 새로고침 버튼은 쉬는 중에도 되고, 성공해도 공지 쪽 쉼은 풀리지 않는다.
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk("[]"));
        viewModel.refreshAssignments();
        assertEquals(3, server.getRequestCount());

        viewModel.refreshNoticesIfStale();
        assertEquals(3, server.getRequestCount());

        // 공지 새로고침 버튼도 쉬는 중에 바로 동작한다.
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk(singleNoticeJson(10L, "버튼으로 받은 공지")));
        viewModel.refreshNotices();
        assertEquals(5, server.getRequestCount());
        assertEquals("버튼으로 받은 공지",
                viewModel.getNoticesState().getValue().data().allNotices().get(0).notice().title());
    }

    @Test
    public void autoRefreshPause_fromAssignmentError_pausesNoticesAndNotClearedByNoticeSuccess()
            throws Exception {
        long start = LmsTime.parse("2026-12-22T00:30:00Z");
        AtomicLong clock = new AtomicLong(start);
        seedConnected(10L);
        server.enqueue(new MockResponse().setResponseCode(500));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, clock::get));
        assertEquals(1, server.getRequestCount());

        // 과제 500 오류 뒤 5분 안에는 공지도 자동 요청하지 않는다.
        clock.set(start + FIVE_MINUTES - 1L);
        viewModel.refreshNoticesIfStale();
        assertEquals(1, server.getRequestCount());

        // 공지 새로고침 버튼으로 성공해도 과제 쪽 쉼은 풀리지 않는다.
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk(singleNoticeJson(10L, "공지")));
        viewModel.refreshNotices();
        assertEquals(3, server.getRequestCount());

        viewModel.refreshIfStale();
        assertEquals(3, server.getRequestCount());

        // 정확히 5분이 지나면 자동 받기가 다시 동작한다.
        clock.set(start + FIVE_MINUTES);
        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk("[]"));
        viewModel.refreshIfStale();
        assertEquals(5, server.getRequestCount());
    }

    @Test
    public void afterError_observersDoNotRepeatAutoRefresh() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshAssignmentsCache(now)));

        AtomicInteger serverHits = new AtomicInteger();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                if (serverHits.incrementAndGet() > 5) return jsonOk("[]");
                return new MockResponse().setResponseCode(500);
            }
        });

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        AtomicInteger refreshStarts = new AtomicInteger();
        Observer<NoticesState> stateObserver = state -> {
            if (state.refreshing()) refreshStarts.incrementAndGet();
            if (state.errorMessage() != null) {
                viewModel.refreshNoticesIfStale();
            }
        };
        Observer<LmsRepository.Status> statusObserver = s -> {
            if (s == LmsRepository.Status.CONNECTED) {
                viewModel.refreshNoticesIfStale();
            }
        };

        viewModel.getNoticesState().observeForever(stateObserver);
        viewModel.getStatus().observeForever(statusObserver);
        try {
            assertEquals(1, refreshStarts.get());
            assertEquals(1, serverHits.get());
            assertEquals(LmsError.Kind.SERVER.message(),
                    viewModel.getNoticesState().getValue().errorMessage());
        } finally {
            viewModel.getNoticesState().removeObserver(stateObserver);
            viewModel.getStatus().removeObserver(statusObserver);
        }

        // 통신 끊김(OFFLINE) 때도 status가 다시 CONNECTED를 내보내지 않아 반복되지 않는다.
        AtomicInteger offlineHits = new AtomicInteger();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                if (offlineHits.incrementAndGet() > 5) return jsonOk("[]");
                return new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST);
            }
        });
        LmsViewModel offlineVm = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        AtomicInteger offlineRefreshStarts = new AtomicInteger();
        AtomicInteger offlineStatusCalls = new AtomicInteger();
        Observer<NoticesState> offlineStateObserver = state -> {
            if (state.refreshing()) offlineRefreshStarts.incrementAndGet();
        };
        Observer<LmsRepository.Status> offlineStatusObserver = s -> {
            offlineStatusCalls.incrementAndGet();
            if (s == LmsRepository.Status.CONNECTED) {
                offlineVm.refreshNoticesIfStale();
            }
        };
        offlineVm.getNoticesState().observeForever(offlineStateObserver);
        offlineVm.getStatus().observeForever(offlineStatusObserver);
        try {
            assertEquals(1, offlineStatusCalls.get());
            assertEquals(1, offlineRefreshStarts.get());
            assertEquals(LmsError.Kind.OFFLINE.message(),
                    offlineVm.getNoticesState().getValue().errorMessage());
        } finally {
            offlineVm.getNoticesState().removeObserver(offlineStateObserver);
            offlineVm.getStatus().removeObserver(offlineStatusObserver);
        }
    }

    @Test
    public void disconnect_clearsNoticesImmediatelyAndBlocksRefreshWhenIncomplete()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshAssignmentsCache(now)));
        assertTrue(cacheStore.saveNotices(freshNoticesCache(now)));
        tokenStore.setClearBehavior(false, LmsTokenStore.State.OK);

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        assertNotNull(viewModel.getNoticesState().getValue().data());

        viewModel.disconnect();

        NoticesState afterDisconnect = viewModel.getNoticesState().getValue();
        assertTrue(afterDisconnect.loaded());
        assertNull(afterDisconnect.data());
        assertFalse(afterDisconnect.refreshing());
        assertNull(afterDisconnect.errorMessage());
        assertTrue(afterDisconnect.failedCourseNames().isEmpty());
        assertEquals(Boolean.TRUE, viewModel.getDisconnectIncomplete().getValue());

        viewModel.refreshNotices();
        viewModel.refreshNoticesIfStale();
        assertEquals(0, server.getRequestCount());
    }

    @Test
    public void disconnect_whileNoticeRefreshInFlight_ignoresLateResult() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshAssignmentsCache(now)));
        assertTrue(cacheStore.saveNotices(freshNoticesCache(now)));

        CountDownLatch requestArrived = new CountDownLatch(1);
        CountDownLatch allowResponse = new CountDownLatch(1);
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                String path = request.getPath();
                if (path != null && path.startsWith("/api/v1/courses?")) {
                    return jsonOk(singleCourseJson(1L, "자료구조"));
                }
                requestArrived.countDown();
                allowResponse.await(5, TimeUnit.SECONDS);
                return jsonOk(singleNoticeJson(99L, "늦은 공지"));
            }
        });

        ExecutorService background = Executors.newSingleThreadExecutor();
        BlockingMainExecutor main = new BlockingMainExecutor();
        try {
            LmsViewModel viewModel = new LmsViewModel(
                    createRepository(background, main, () -> now));
            // 초기 과제 캐시, 상태, 공지 캐시 세 콜백을 먼저 처리한다.
            assertTrue(main.runNext(5, TimeUnit.SECONDS));
            assertTrue(main.runNext(5, TimeUnit.SECONDS));
            assertTrue(main.runNext(5, TimeUnit.SECONDS));
            assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
            assertNotNull(viewModel.getNoticesState().getValue().data());

            viewModel.refreshNotices();
            assertTrue(viewModel.getNoticesState().getValue().refreshing());
            assertTrue(requestArrived.await(5, TimeUnit.SECONDS));

            viewModel.disconnect();
            assertNull(viewModel.getNoticesState().getValue().data());
            assertFalse(viewModel.getNoticesState().getValue().refreshing());

            allowResponse.countDown();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (viewModel.getWork().getValue() != LmsViewModel.Work.NONE) {
                long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
                assertTrue("해제 완료 대기 시간 초과", remainingMs > 0);
                assertTrue(main.runNext(remainingMs, TimeUnit.MILLISECONDS));
            }
            background.shutdown();
            assertTrue(background.awaitTermination(5, TimeUnit.SECONDS));
            main.runAvailable();

            assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
            assertNull(viewModel.getNoticesState().getValue().data());
            assertFalse(viewModel.getNoticesState().getValue().refreshing());
        } finally {
            allowResponse.countDown();
            background.shutdownNow();
        }
    }

    @Test
    public void disconnect_whenNoticeResultAlreadyQueuedOnMain_ignoresLateResult() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(freshAssignmentsCache(now)));
        assertTrue(cacheStore.saveNotices(freshNoticesCache(now)));

        server.enqueue(jsonOk(singleCourseJson(1L, "자료구조")));
        server.enqueue(jsonOk(singleNoticeJson(50L, "늦게 도착한 공지")));

        ManualExecutor main = new ManualExecutor();
        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, main, () -> now));
        main.runAll();
        assertNotNull(viewModel.getNoticesState().getValue().data());

        viewModel.refreshNotices();
        // 배경 받기가 끝나 메인 전달만 남은 상태에서 해제한다.
        viewModel.disconnect();

        assertNull(viewModel.getNoticesState().getValue().data());
        main.runAll();

        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
        assertNull(viewModel.getNoticesState().getValue().data());
        assertFalse(viewModel.getNoticesState().getValue().refreshing());
    }

    // ============================ 도우미 ============================

    private void seedConnected(long userId) {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(userId, false)));
    }

    private LmsRepository createRepository(Executor background, Executor main, LongSupplier clock) {
        return new LmsRepository(server.url("/"), tokenStore, cacheStore, background, main, clock);
    }

    private static Dispatcher connectDispatcher(AtomicInteger noticeRequests) {
        return new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                String path = request.getPath();
                if ("/api/v1/users/self".equals(path)) {
                    return jsonOk("{\"id\":101}");
                }
                if (path != null && path.startsWith("/api/v1/courses?")) {
                    return jsonOk(singleCourseJson(1L, "자료구조"));
                }
                if (path != null && path.contains("/assignments")) {
                    return jsonOk("[]");
                }
                if (path != null && path.contains("/discussion_topics")) {
                    noticeRequests.incrementAndGet();
                    return jsonOk(singleNoticeJson(100L, "연결 직후 공지"));
                }
                return new MockResponse().setResponseCode(404);
            }
        };
    }

    private static AssignmentData freshAssignmentsCache(long now) {
        return assignmentsCacheAt(now - 5 * 60_000L);
    }

    private static AssignmentData assignmentsCacheAt(long fetchedAt) {
        Assignment item = new Assignment(10L, "과제", fetchedAt + 3_600_000L, null, UPLOAD,
                Submission.NONE);
        return new AssignmentData(fetchedAt, Collections.singletonList(
                new Course(1L, "자료구조", fetchedAt, Collections.singletonList(item))));
    }

    private static NoticeData freshNoticesCache(long now) {
        long fetchedAt = now - 5 * 60_000L;
        Notice item = new Notice(1L, "예전 공지", fetchedAt, "<p>본문</p>", false, null);
        return new NoticeData(fetchedAt, Collections.singletonList(
                new NoticeCourse(1L, "자료구조", Term.UNKNOWN, fetchedAt,
                        Collections.singletonList(item))));
    }

    private static String singleCourseJson(long id, String name) {
        return "[{\"id\":" + id + ",\"name\":\"" + name
                + "\",\"access_restricted_by_date\":false}]";
    }

    private static String singleNoticeJson(long id, String title) {
        return "[{\"id\":" + id + ",\"title\":\"" + title
                + "\",\"posted_at\":\"2026-12-21T13:10:00Z\",\"message\":\"<p>내용</p>\"}]";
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
