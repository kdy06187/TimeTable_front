package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.lms.LmsCacheStore;
import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.lms.LmsTime;
import com.example.timetable.lms.LmsTokenStore;
import com.example.timetable.utils.CalendarDate;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class LmsViewModelDeadlinesTest {

    private static final Executor DIRECT = Runnable::run;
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
    public void deadlinesByDate_withoutData_returnsEmptyMap() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");

        LmsViewModel disconnected = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        assertTrue(disconnected.deadlinesByDate().isEmpty());

        seedConnected(10L);
        ManualExecutor background = new ManualExecutor();
        LmsViewModel beforeLoad = new LmsViewModel(createRepository(background, DIRECT, () -> now));
        assertTrue(beforeLoad.deadlinesByDate().isEmpty());
    }

    @Test
    public void deadlinesByDate_withCachedData_groupsAssignmentsByKoreanDate() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        long fetchedAt = now - 5 * 60_000L;
        seedConnected(10L);

        Assignment day23Submitted = new Assignment(10L, "제출 과제",
                LmsTime.parse("2026-12-23T05:00:00Z"), null, UPLOAD,
                new Submission("submitted", now - 10_000L, false, false));
        Assignment day23Missing = missingAssignment(11L, LmsTime.parse("2026-12-23T14:59:00Z"));
        Assignment day24Midnight = missingAssignment(12L, LmsTime.parse("2026-12-23T15:00:00Z"));
        Assignment noDue = missingAssignment(13L, null);

        AssignmentData cached = new AssignmentData(fetchedAt, Collections.singletonList(
                new Course(1L, "자료구조", fetchedAt,
                        Arrays.asList(day23Submitted, day23Missing, day24Midnight, noDue))));
        assertTrue(cacheStore.saveAssignments(cached));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        Map<CalendarDate, List<CourseAssignment>> deadlines = viewModel.deadlinesByDate();

        assertEquals(0, server.getRequestCount());
        assertEquals(2, deadlines.size());
        assertEquals(Arrays.asList(11L, 10L), idsOf(deadlines.get(new CalendarDate(2026, 12, 23))));
        assertEquals(Collections.singletonList(12L),
                idsOf(deadlines.get(new CalendarDate(2026, 12, 24))));
    }

    @Test
    public void deadlinesByDate_excludesPastTermFinishedAssignmentsButKeepsUpcomingMissing()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        long fetchedAt = now - 5 * 60_000L;
        seedConnected(10L);

        Term currentTerm = new Term(2L, "2026-2",
                LmsTime.parse("2026-09-01T00:00:00Z"), LmsTime.parse("2026-12-31T14:59:00Z"));
        Term pastTerm = new Term(1L, "2026-1",
                LmsTime.parse("2026-03-01T00:00:00Z"), LmsTime.parse("2026-06-30T14:59:00Z"));

        Course currentCourse = new Course(1L, "자료구조", fetchedAt, Arrays.asList(
                new Assignment(10L, "이번 학기 제출", LmsTime.parse("2026-12-20T14:59:00Z"), null,
                        UPLOAD, new Submission("submitted", now - 86_400_000L, false, false)),
                missingAssignment(11L, LmsTime.parse("2026-12-24T14:59:00Z"))
        )).withTerm(currentTerm);

        Course pastCourse = new Course(2L, "이산수학", fetchedAt, Arrays.asList(
                missingAssignment(20L, LmsTime.parse("2026-05-10T14:59:00Z")),
                new Assignment(21L, "지난 학기 제출", LmsTime.parse("2026-05-11T14:59:00Z"), null,
                        UPLOAD, new Submission("submitted", now - 86_400_000L, false, false)),
                new Assignment(22L, "지난 학기 미리 제출", LmsTime.parse("2026-12-25T14:59:00Z"), null,
                        UPLOAD, new Submission("submitted", now - 10_000L, false, false)),
                new Assignment(23L, "지난 학기 제출 없음", LmsTime.parse("2026-12-25T14:59:00Z"), null,
                        Collections.singletonList("none"), Submission.NONE),
                missingAssignment(24L, LmsTime.parse("2026-12-26T14:59:00Z"))
        )).withTerm(pastTerm);

        assertTrue(cacheStore.saveAssignments(
                new AssignmentData(fetchedAt, Arrays.asList(currentCourse, pastCourse))));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        Map<CalendarDate, List<CourseAssignment>> deadlines = viewModel.deadlinesByDate();

        assertEquals(3, deadlines.size());
        assertEquals(Collections.singletonList(10L),
                idsOf(deadlines.get(new CalendarDate(2026, 12, 20))));
        assertEquals(Collections.singletonList(11L),
                idsOf(deadlines.get(new CalendarDate(2026, 12, 24))));
        assertEquals(Collections.singletonList(24L),
                idsOf(deadlines.get(new CalendarDate(2026, 12, 26))));
    }

    @Test
    public void deadlinesByDate_afterDisconnect_clearsImmediately() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(
                freshSingleCourseCache(now, LmsTime.parse("2026-12-24T14:59:00Z"))));

        ManualExecutor background = new ManualExecutor();
        LmsViewModel viewModel = new LmsViewModel(createRepository(background, DIRECT, () -> now));
        background.runAll();

        assertEquals(1, viewModel.deadlinesByDate().size());

        viewModel.disconnect();

        // 배경 삭제가 끝나기 전에도 캘린더 마감은 즉시 비어야 한다.
        assertEquals(LmsViewModel.Work.DISCONNECTING, viewModel.getWork().getValue());
        assertTrue(viewModel.deadlinesByDate().isEmpty());

        background.runAll();

        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
        assertTrue(viewModel.deadlinesByDate().isEmpty());
    }

    @Test
    public void deadlinesByDate_whenRefreshFails_keepsPreviousDeadlines() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(
                freshSingleCourseCache(now, LmsTime.parse("2026-12-24T14:59:00Z"))));
        server.enqueue(new MockResponse().setResponseCode(500));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        viewModel.refreshAssignments();

        assertEquals(1, server.getRequestCount());
        assertEquals(LmsError.Kind.SERVER.message(),
                viewModel.getAssignments().getValue().errorMessage());

        Map<CalendarDate, List<CourseAssignment>> deadlines = viewModel.deadlinesByDate();
        assertEquals(1, deadlines.size());
        assertEquals(Collections.singletonList(10L),
                idsOf(deadlines.get(new CalendarDate(2026, 12, 24))));
    }

    @Test
    public void deadlinesByDate_whenRefreshReturnsUnauthorized_keepsPreviousDeadlines()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        seedConnected(10L);
        assertTrue(cacheStore.saveAssignments(
                freshSingleCourseCache(now, LmsTime.parse("2026-12-24T14:59:00Z"))));
        server.enqueue(new MockResponse().setResponseCode(401)
                .setHeader("WWW-Authenticate", "Bearer realm=\"canvas-lms\""));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT, DIRECT, () -> now));
        viewModel.refreshAssignments();

        assertEquals(LmsRepository.Status.NEEDS_RECONNECT, viewModel.getStatus().getValue());
        Map<CalendarDate, List<CourseAssignment>> deadlines = viewModel.deadlinesByDate();
        assertEquals(1, deadlines.size());
        assertEquals(Collections.singletonList(10L),
                idsOf(deadlines.get(new CalendarDate(2026, 12, 24))));
    }

    private void seedConnected(long userId) {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(userId, false)));
    }

    private LmsRepository createRepository(Executor background, Executor main, LongSupplier clock) {
        return new LmsRepository(server.url("/"), tokenStore, cacheStore, background, main, clock);
    }

    private static AssignmentData freshSingleCourseCache(long now, long dueAt) {
        long fetchedAt = now - 5 * 60_000L;
        return new AssignmentData(fetchedAt, Collections.singletonList(
                new Course(1L, "자료구조", fetchedAt, Collections.singletonList(
                        missingAssignment(10L, dueAt)))));
    }

    private static Assignment missingAssignment(long id, Long dueAt) {
        return new Assignment(id, "과제 " + id, dueAt, null, UPLOAD, Submission.NONE);
    }

    private static List<Long> idsOf(List<CourseAssignment> items) {
        assertNotNull(items);
        List<Long> ids = new ArrayList<>();
        for (CourseAssignment item : items) {
            ids.add(item.assignment().id());
        }
        return ids;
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

    private static final class FakeTokenStore implements LmsRepository.TokenStore {
        private String savedToken;
        private LmsTokenStore.State currentState = LmsTokenStore.State.NONE;

        synchronized void seed(String token, LmsTokenStore.State state) {
            this.savedToken = token;
            this.currentState = state;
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
            savedToken = null;
            currentState = LmsTokenStore.State.NONE;
            return true;
        }
    }
}
