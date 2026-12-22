package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.lms.LmsCacheStore;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.lms.LmsTime;
import com.example.timetable.lms.LmsTokenStore;
import com.example.timetable.utils.AssignmentText;
import com.example.timetable.viewmodel.AssignmentLine.Type;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AssignmentCollapseTest {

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
    public void collapsingCourse_hidesOnlyItsAssignmentsAndKeepsHeaderAndCount() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        AssignmentData data = new AssignmentData(now, Arrays.asList(
                course(10L, "자료구조", current, now,
                        missing(101L, now + 1_000L),
                        submitted(102L, now + 4_000L)),
                course(20L, "알고리즘", current, now,
                        missing(201L, now + 2_000L))
        ));
        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), false, false, now);

        List<AssignmentLine> lines = AssignmentLine.of(screen, Collections.singleton(10L));

        assertEquals(Arrays.asList(Type.SECTION, Type.SECTION, Type.ASSIGNMENT, Type.RECEIVED),
                lineTypes(lines));

        AssignmentLine collapsedHeader = lines.get(0);
        assertTrue(collapsedHeader.collapsed());
        assertEquals(10L, collapsedHeader.section().courseId());
        assertEquals("자료구조", collapsedHeader.section().courseName());
        assertEquals(2, collapsedHeader.section().assignments().size());
        assertEquals("2개", AssignmentText.sectionCount(collapsedHeader.section()));

        AssignmentLine expandedHeader = lines.get(1);
        assertFalse(expandedHeader.collapsed());
        assertEquals(20L, expandedHeader.section().courseId());
        assertEquals("알고리즘", expandedHeader.section().courseName());
        assertEquals("1개", AssignmentText.sectionCount(expandedHeader.section()));

        assertEquals(Collections.singletonList(201L), assignmentIds(lines));
    }

    @Test
    public void togglingCollapsedCourseAgain_expandsItsAssignments() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        long fetchedAt = now - 5 * 60_000L;
        seedConnected(101L);
        Term current = currentTerm();
        AssignmentData cached = new AssignmentData(fetchedAt, Arrays.asList(
                course(10L, "자료구조", current, fetchedAt,
                        missing(101L, now + 1_000L),
                        missing(102L, now + 3_000L)),
                course(20L, "알고리즘", current, fetchedAt,
                        missing(201L, now + 2_000L))
        ));
        assertTrue(cacheStore.saveAssignments(cached));

        LmsViewModel viewModel = new LmsViewModel(createRepository(() -> now));
        AssignmentScreen screen = AssignmentScreen.of(
                viewModel.getStatus().getValue(), viewModel.getAssignments().getValue(),
                false, false, now);

        viewModel.toggleCourseCollapsed(10L);
        assertEquals(Collections.singleton(10L), viewModel.getCollapsedCourseIds().getValue());
        List<AssignmentLine> collapsed = AssignmentLine.of(
                screen, viewModel.getCollapsedCourseIds().getValue());
        assertEquals(Collections.singletonList(201L), assignmentIds(collapsed));
        assertTrue(collapsed.get(0).collapsed());

        viewModel.toggleCourseCollapsed(10L);
        assertTrue(viewModel.getCollapsedCourseIds().getValue().isEmpty());
        List<AssignmentLine> expanded = AssignmentLine.of(
                screen, viewModel.getCollapsedCourseIds().getValue());
        assertEquals(Arrays.asList(
                Type.SECTION, Type.ASSIGNMENT, Type.ASSIGNMENT,
                Type.SECTION, Type.ASSIGNMENT, Type.RECEIVED),
                lineTypes(expanded));
        assertFalse(expanded.get(0).collapsed());
        assertFalse(expanded.get(3).collapsed());
        assertEquals(Arrays.asList(101L, 102L, 201L), assignmentIds(expanded));
    }

    @Test
    public void collapsingAllCourses_keepsNoticeHeadersAndReceivedInOrderWithoutEmptyMessage()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        AssignmentData data = new AssignmentData(now, Arrays.asList(
                course(10L, "자료구조", current, now,
                        missing(101L, now + 1_000L),
                        submitted(102L, now + 4_000L)),
                course(20L, "알고리즘", current, now,
                        missing(201L, now + 2_000L))
        ));
        AssignmentsState state = loadedState(data, Collections.singletonList("운영체제"));
        AssignmentScreen screen = AssignmentScreen.of(Status.CONNECTED, state, false, false, now);

        List<AssignmentLine> lines = AssignmentLine.of(screen, setOf(10L, 20L));

        assertNull(screen.emptyMessage());
        assertEquals(Arrays.asList(Type.NOTICE, Type.SECTION, Type.SECTION, Type.RECEIVED),
                lineTypes(lines));

        assertEquals("1개 과목을 불러오지 못했습니다: 운영체제", lines.get(0).text());
        assertFalse(lines.get(0).collapsed());

        assertEquals(10L, lines.get(1).section().courseId());
        assertTrue(lines.get(1).collapsed());
        assertEquals("2개", AssignmentText.sectionCount(lines.get(1).section()));

        assertEquals(20L, lines.get(2).section().courseId());
        assertTrue(lines.get(2).collapsed());
        assertEquals("1개", AssignmentText.sectionCount(lines.get(2).section()));

        assertNotNull(screen.receivedText());
        assertEquals(screen.receivedText(), lines.get(3).text());
        assertFalse(lines.get(3).collapsed());
        assertFalse(lineTypes(lines).contains(Type.EMPTY));
        assertFalse(lineTypes(lines).contains(Type.ASSIGNMENT));
    }

    @Test
    public void sameNamedCourses_collapseIndependentlyByCourseId() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        AssignmentData data = new AssignmentData(now, Arrays.asList(
                course(20L, "세미나", current, now,
                        missing(201L, now + 2_000L),
                        missing(202L, now + 5_000L)),
                course(10L, "세미나", current, now,
                        missing(101L, now + 2_000L))
        ));
        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), false, false, now);

        List<AssignmentLine> firstCollapsed = AssignmentLine.of(screen, Collections.singleton(10L));
        assertEquals(Arrays.asList(
                Type.SECTION, Type.SECTION, Type.ASSIGNMENT, Type.ASSIGNMENT, Type.RECEIVED),
                lineTypes(firstCollapsed));
        assertEquals(10L, firstCollapsed.get(0).section().courseId());
        assertTrue(firstCollapsed.get(0).collapsed());
        assertEquals(20L, firstCollapsed.get(1).section().courseId());
        assertFalse(firstCollapsed.get(1).collapsed());
        assertEquals(Arrays.asList(201L, 202L), assignmentIds(firstCollapsed));

        List<AssignmentLine> secondCollapsed = AssignmentLine.of(
                screen, Collections.singleton(20L));
        assertEquals(Arrays.asList(
                Type.SECTION, Type.ASSIGNMENT, Type.SECTION, Type.RECEIVED),
                lineTypes(secondCollapsed));
        assertEquals(10L, secondCollapsed.get(0).section().courseId());
        assertFalse(secondCollapsed.get(0).collapsed());
        assertEquals(20L, secondCollapsed.get(2).section().courseId());
        assertTrue(secondCollapsed.get(2).collapsed());
        assertEquals(Collections.singletonList(101L), assignmentIds(secondCollapsed));
    }

    @Test
    public void missingOnlyView_isNotAffectedByCollapsedCourseIds() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        AssignmentData data = new AssignmentData(now, Arrays.asList(
                course(10L, "자료구조", current, now,
                        missing(101L, now + 3_000L),
                        submitted(102L, now + 500L)),
                course(20L, "알고리즘", current, now,
                        missing(201L, now + 1_000L),
                        missing(202L, now + 5_000L))
        ));
        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), true, false, now);
        assertTrue(screen.sections().isEmpty());

        List<AssignmentLine> withoutCollapsed = AssignmentLine.of(screen, Collections.emptySet());
        List<AssignmentLine> withCollapsed = AssignmentLine.of(screen, setOf(10L, 20L));

        assertEquals(Arrays.asList(Type.ASSIGNMENT, Type.ASSIGNMENT, Type.ASSIGNMENT, Type.RECEIVED),
                lineTypes(withCollapsed));
        assertEquals(lineTypes(withoutCollapsed), lineTypes(withCollapsed));
        assertEquals(Arrays.asList(201L, 101L, 202L), assignmentIds(withCollapsed));
        assertEquals(assignmentIds(withoutCollapsed), assignmentIds(withCollapsed));
        for (AssignmentLine line : withCollapsed) {
            assertFalse(line.collapsed());
        }
    }

    @Test
    public void unknownCourseIdInCollapsedSet_doesNotAffectVisibleCourses() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        AssignmentData data = new AssignmentData(now, Arrays.asList(
                course(10L, "자료구조", current, now, missing(101L, now + 1_000L)),
                course(20L, "알고리즘", current, now, missing(201L, now + 2_000L))
        ));
        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), false, false, now);

        List<AssignmentLine> baseline = AssignmentLine.of(screen, Collections.emptySet());
        List<AssignmentLine> withUnknownOnly = AssignmentLine.of(screen, setOf(999L, 888L));
        assertEquals(lineTypes(baseline), lineTypes(withUnknownOnly));
        assertEquals(assignmentIds(baseline), assignmentIds(withUnknownOnly));
        for (AssignmentLine line : withUnknownOnly) {
            assertFalse(line.collapsed());
        }

        List<AssignmentLine> withKnownAndUnknown = AssignmentLine.of(screen, setOf(10L, 999L));
        assertEquals(Arrays.asList(Type.SECTION, Type.SECTION, Type.ASSIGNMENT, Type.RECEIVED),
                lineTypes(withKnownAndUnknown));
        assertTrue(withKnownAndUnknown.get(0).collapsed());
        assertEquals(10L, withKnownAndUnknown.get(0).section().courseId());
        assertFalse(withKnownAndUnknown.get(1).collapsed());
        assertEquals(20L, withKnownAndUnknown.get(1).section().courseId());
        assertEquals(Collections.singletonList(201L), assignmentIds(withKnownAndUnknown));
    }

    @Test
    public void collapsedState_persistsAcrossFilterToggleAndRefresh() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        long fetchedAt = now - 5 * 60_000L;
        seedConnected(101L);
        Term current = currentTerm();
        AssignmentData cached = new AssignmentData(fetchedAt, Arrays.asList(
                course(10L, "자료구조", current, fetchedAt, missing(101L, now + 1_000L)),
                course(20L, "알고리즘", current, fetchedAt, missing(201L, now + 2_000L))
        ));
        assertTrue(cacheStore.saveAssignments(cached));

        LmsViewModel viewModel = new LmsViewModel(createRepository(() -> now));
        assertEquals(0, server.getRequestCount());

        viewModel.setOnlyMissing(false);
        viewModel.toggleCourseCollapsed(10L);
        assertEquals(Collections.singleton(10L), viewModel.getCollapsedCourseIds().getValue());

        viewModel.setOnlyMissing(true);
        assertEquals(Collections.singleton(10L), viewModel.getCollapsedCourseIds().getValue());
        viewModel.setOnlyMissing(false);
        assertEquals(Collections.singleton(10L), viewModel.getCollapsedCourseIds().getValue());

        String termJson = "{\"id\":2,\"name\":\"현재 학기\","
                + "\"start_at\":\"2026-09-01T00:00:00Z\",\"end_at\":\"2026-12-28T00:00:00Z\"}";
        server.enqueue(jsonOk("["
                + "{\"id\":10,\"name\":\"자료구조\",\"term\":" + termJson + "},"
                + "{\"id\":20,\"name\":\"알고리즘\",\"term\":" + termJson + "}"
                + "]"));
        server.enqueue(jsonOk("[{\"id\":109,\"name\":\"새 과제 109\","
                + "\"due_at\":\"2026-12-23T14:59:00Z\",\"submission_types\":[\"online_upload\"]}]"));
        server.enqueue(jsonOk("[{\"id\":209,\"name\":\"새 과제 209\","
                + "\"due_at\":\"2026-12-25T14:59:00Z\",\"submission_types\":[\"online_upload\"]}]"));

        viewModel.refreshAssignments();

        assertEquals(3, server.getRequestCount());
        assertEquals(Status.CONNECTED, viewModel.getStatus().getValue());
        assertNotNull(viewModel.getAssignments().getValue().data().find(10L, 109L));
        assertEquals(Collections.singleton(10L), viewModel.getCollapsedCourseIds().getValue());

        AssignmentScreen afterRefresh = AssignmentScreen.of(
                viewModel.getStatus().getValue(), viewModel.getAssignments().getValue(),
                Boolean.TRUE.equals(viewModel.getOnlyMissing().getValue()), false, now);
        List<AssignmentLine> lines = AssignmentLine.of(
                afterRefresh, viewModel.getCollapsedCourseIds().getValue());
        assertEquals(Arrays.asList(Type.SECTION, Type.SECTION, Type.ASSIGNMENT, Type.RECEIVED),
                lineTypes(lines));
        assertTrue(lines.get(0).collapsed());
        assertEquals(10L, lines.get(0).section().courseId());
        assertFalse(lines.get(1).collapsed());
        assertEquals(20L, lines.get(1).section().courseId());
        assertEquals(Collections.singletonList(209L), assignmentIds(lines));
    }

    @Test
    public void collapsingCourses_doesNotChangeUpcomingMissingTabCount() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        long fetchedAt = now - 5 * 60_000L;
        seedConnected(101L);
        Term current = currentTerm();
        AssignmentData cached = new AssignmentData(fetchedAt, Arrays.asList(
                course(10L, "자료구조", current, fetchedAt,
                        missing(101L, now + 1_000L),
                        missing(102L, now + 3_000L),
                        submitted(103L, now + 4_000L)),
                course(20L, "알고리즘", current, fetchedAt,
                        missing(201L, now + 2_000L))
        ));
        assertTrue(cacheStore.saveAssignments(cached));

        LmsViewModel viewModel = new LmsViewModel(createRepository(() -> now));
        assertEquals(Integer.valueOf(3), viewModel.getUpcomingMissingCount().getValue());

        viewModel.setOnlyMissing(false);
        viewModel.toggleCourseCollapsed(10L);
        assertEquals(Integer.valueOf(3), viewModel.getUpcomingMissingCount().getValue());

        viewModel.toggleCourseCollapsed(20L);
        assertEquals(Integer.valueOf(3), viewModel.getUpcomingMissingCount().getValue());

        viewModel.toggleCourseCollapsed(10L);
        assertEquals(Integer.valueOf(3), viewModel.getUpcomingMissingCount().getValue());
    }

    @Test
    public void disconnect_clearsCollapsedCourseIds() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        long fetchedAt = now - 5 * 60_000L;
        seedConnected(101L);
        Term current = currentTerm();
        AssignmentData cached = new AssignmentData(fetchedAt, Arrays.asList(
                course(10L, "자료구조", current, fetchedAt, missing(101L, now + 1_000L)),
                course(20L, "알고리즘", current, fetchedAt, missing(201L, now + 2_000L))
        ));
        assertTrue(cacheStore.saveAssignments(cached));

        LmsViewModel viewModel = new LmsViewModel(createRepository(() -> now));
        viewModel.toggleCourseCollapsed(10L);
        viewModel.toggleCourseCollapsed(20L);
        assertEquals(setOf(10L, 20L), viewModel.getCollapsedCourseIds().getValue());

        viewModel.disconnect();

        assertEquals(Status.NOT_CONNECTED, viewModel.getStatus().getValue());
        assertTrue(viewModel.getCollapsedCourseIds().getValue().isEmpty());
    }

    @Test
    public void newViewModel_startsWithAllCoursesExpanded() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        long fetchedAt = now - 5 * 60_000L;
        seedConnected(101L);
        Term current = currentTerm();
        AssignmentData cached = new AssignmentData(fetchedAt, Arrays.asList(
                course(10L, "자료구조", current, fetchedAt, missing(101L, now + 1_000L)),
                course(20L, "알고리즘", current, fetchedAt, missing(201L, now + 2_000L))
        ));
        assertTrue(cacheStore.saveAssignments(cached));

        LmsViewModel first = new LmsViewModel(createRepository(() -> now));
        assertTrue(first.getCollapsedCourseIds().getValue().isEmpty());
        first.toggleCourseCollapsed(10L);
        first.toggleCourseCollapsed(20L);
        assertEquals(setOf(10L, 20L), first.getCollapsedCourseIds().getValue());

        LmsViewModel second = new LmsViewModel(createRepository(() -> now));
        assertEquals(0, server.getRequestCount());
        assertTrue(second.getCollapsedCourseIds().getValue().isEmpty());

        AssignmentScreen screen = AssignmentScreen.of(
                second.getStatus().getValue(), second.getAssignments().getValue(),
                false, false, now);
        List<AssignmentLine> lines = AssignmentLine.of(
                screen, second.getCollapsedCourseIds().getValue());
        assertEquals(Arrays.asList(
                Type.SECTION, Type.ASSIGNMENT, Type.SECTION, Type.ASSIGNMENT, Type.RECEIVED),
                lineTypes(lines));
        assertFalse(lines.get(0).collapsed());
        assertFalse(lines.get(2).collapsed());
        assertEquals(Arrays.asList(101L, 201L), assignmentIds(lines));
    }

    private void seedConnected(long userId) {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(userId, false)));
    }

    private LmsRepository createRepository(LongSupplier clock) {
        return new LmsRepository(server.url("/"), tokenStore, cacheStore, DIRECT, DIRECT, clock);
    }

    private static AssignmentsState loadedState(AssignmentData data, List<String> failed) {
        return new AssignmentsState(true, data, false, null, failed);
    }

    private static Term currentTerm() throws Exception {
        return new Term(2L, "현재 학기",
                parse("2026-09-01T00:00:00Z"), parse("2026-12-28T00:00:00Z"));
    }

    private static Course course(long id, String name, Term term, long fetchedAt,
                                 Assignment... assignments) {
        return new Course(id, name, fetchedAt, Arrays.asList(assignments)).withTerm(term);
    }

    private static Assignment missing(long id, Long dueAt) {
        return new Assignment(id, "과제 " + id, dueAt, null, UPLOAD, Submission.NONE);
    }

    private static Assignment submitted(long id, Long dueAt) {
        return new Assignment(id, "제출 과제 " + id, dueAt, null, UPLOAD,
                new Submission("submitted", dueAt - 1_000L, false, false));
    }

    private static Set<Long> setOf(Long... ids) {
        return new HashSet<>(Arrays.asList(ids));
    }

    private static List<Type> lineTypes(List<AssignmentLine> lines) {
        List<Type> types = new ArrayList<>();
        for (AssignmentLine line : lines) {
            types.add(line.type());
        }
        return types;
    }

    private static List<Long> assignmentIds(List<AssignmentLine> lines) {
        List<Long> ids = new ArrayList<>();
        for (AssignmentLine line : lines) {
            if (line.type() == Type.ASSIGNMENT) {
                ids.add(line.assignment().assignment().id());
            }
        }
        return ids;
    }

    private static MockResponse jsonOk(String body) {
        return new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .setBody(body);
    }

    private static long parse(String text) throws Exception {
        return LmsTime.parse(text);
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
            this.savedToken = null;
            this.currentState = LmsTokenStore.State.NONE;
            return true;
        }
    }
}
