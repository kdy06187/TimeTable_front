package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.lms.LmsCacheStore;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.Notice;
import com.example.timetable.lms.LmsModels.NoticeCourse;
import com.example.timetable.lms.LmsModels.NoticeData;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.lms.LmsTime;
import com.example.timetable.lms.LmsTokenStore;
import com.example.timetable.utils.NoticeText;
import com.example.timetable.viewmodel.NoticeLine.Type;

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
import static org.junit.Assert.assertTrue;

public class LmsViewModelNoticeCollapseTest {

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
    public void newViewModel_startsWithAllNoticeCoursesExpanded() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        seedConnectedWithFreshCaches(now);

        LmsViewModel first = new LmsViewModel(createRepository(() -> now));
        assertTrue(first.getCollapsedNoticeCourseIds().getValue().isEmpty());
        first.toggleNoticeCourseCollapsed(10L);
        first.toggleNoticeCourseCollapsed(20L);
        assertEquals(setOf(10L, 20L), first.getCollapsedNoticeCourseIds().getValue());

        LmsViewModel second = new LmsViewModel(createRepository(() -> now));
        assertEquals(0, server.getRequestCount());
        assertTrue(second.getCollapsedNoticeCourseIds().getValue().isEmpty());

        NoticeScreen screen = NoticeScreen.of(
                second.getStatus().getValue(), second.getNoticesState().getValue(), false, now);
        List<NoticeLine> lines = NoticeLine.of(
                screen, second.getCollapsedNoticeCourseIds().getValue());
        assertEquals(Arrays.asList(
                Type.SECTION, Type.NOTICE, Type.NOTICE,
                Type.SECTION, Type.NOTICE, Type.RECEIVED),
                lineTypes(lines));
        assertFalse(lines.get(0).collapsed());
        assertFalse(lines.get(3).collapsed());
        assertEquals(Arrays.asList(101L, 102L, 201L), noticeIds(lines));
    }

    @Test
    public void toggleNoticeCourseCollapsed_collapsesAndExpandsCourse() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        seedConnectedWithFreshCaches(now);

        LmsViewModel viewModel = new LmsViewModel(createRepository(() -> now));
        NoticeScreen screen = NoticeScreen.of(
                viewModel.getStatus().getValue(), viewModel.getNoticesState().getValue(),
                false, now);

        viewModel.toggleNoticeCourseCollapsed(10L);
        assertEquals(Collections.singleton(10L),
                viewModel.getCollapsedNoticeCourseIds().getValue());
        List<NoticeLine> collapsed = NoticeLine.of(
                screen, viewModel.getCollapsedNoticeCourseIds().getValue());
        assertEquals(Arrays.asList(Type.SECTION, Type.SECTION, Type.NOTICE, Type.RECEIVED),
                lineTypes(collapsed));
        assertTrue(collapsed.get(0).collapsed());
        assertFalse(collapsed.get(1).collapsed());
        assertEquals(Collections.singletonList(201L), noticeIds(collapsed));

        viewModel.toggleNoticeCourseCollapsed(10L);
        assertTrue(viewModel.getCollapsedNoticeCourseIds().getValue().isEmpty());
        List<NoticeLine> expanded = NoticeLine.of(
                screen, viewModel.getCollapsedNoticeCourseIds().getValue());
        assertEquals(Arrays.asList(
                Type.SECTION, Type.NOTICE, Type.NOTICE,
                Type.SECTION, Type.NOTICE, Type.RECEIVED),
                lineTypes(expanded));
        assertFalse(expanded.get(0).collapsed());
        assertFalse(expanded.get(3).collapsed());
        assertEquals(Arrays.asList(101L, 102L, 201L), noticeIds(expanded));
    }

    @Test
    public void noticeAndAssignmentCollapseStates_doNotAffectEachOther() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        seedConnectedWithFreshCaches(now);

        LmsViewModel viewModel = new LmsViewModel(createRepository(() -> now));
        assertTrue(viewModel.getCollapsedNoticeCourseIds().getValue().isEmpty());
        assertTrue(viewModel.getCollapsedCourseIds().getValue().isEmpty());

        viewModel.toggleNoticeCourseCollapsed(10L);
        assertEquals(Collections.singleton(10L),
                viewModel.getCollapsedNoticeCourseIds().getValue());
        assertTrue(viewModel.getCollapsedCourseIds().getValue().isEmpty());

        viewModel.toggleCourseCollapsed(20L);
        assertEquals(Collections.singleton(20L), viewModel.getCollapsedCourseIds().getValue());
        assertEquals(Collections.singleton(10L),
                viewModel.getCollapsedNoticeCourseIds().getValue());

        // 같은 과목 번호를 과제 쪽에서 접고 펴도 공지 쪽 접힘은 바뀌지 않는다.
        viewModel.toggleCourseCollapsed(10L);
        assertEquals(setOf(10L, 20L), viewModel.getCollapsedCourseIds().getValue());
        assertEquals(Collections.singleton(10L),
                viewModel.getCollapsedNoticeCourseIds().getValue());

        viewModel.toggleCourseCollapsed(10L);
        assertEquals(Collections.singleton(20L), viewModel.getCollapsedCourseIds().getValue());
        assertEquals(Collections.singleton(10L),
                viewModel.getCollapsedNoticeCourseIds().getValue());

        viewModel.toggleNoticeCourseCollapsed(20L);
        assertEquals(setOf(10L, 20L), viewModel.getCollapsedNoticeCourseIds().getValue());
        assertEquals(Collections.singleton(20L), viewModel.getCollapsedCourseIds().getValue());

        viewModel.toggleNoticeCourseCollapsed(20L);
        assertEquals(Collections.singleton(10L),
                viewModel.getCollapsedNoticeCourseIds().getValue());
        assertEquals(Collections.singleton(20L), viewModel.getCollapsedCourseIds().getValue());
    }

    @Test
    public void disconnect_clearsCollapsedNoticeCourseIds() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        seedConnectedWithFreshCaches(now);

        LmsViewModel viewModel = new LmsViewModel(createRepository(() -> now));
        viewModel.toggleNoticeCourseCollapsed(10L);
        viewModel.toggleNoticeCourseCollapsed(20L);
        assertEquals(setOf(10L, 20L), viewModel.getCollapsedNoticeCourseIds().getValue());

        viewModel.disconnect();

        assertEquals(Status.NOT_CONNECTED, viewModel.getStatus().getValue());
        assertTrue(viewModel.getCollapsedNoticeCourseIds().getValue().isEmpty());
    }

    @Test
    public void refreshNotices_keepsCollapsedStateAndReflectsNewNoticeCount() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        seedConnectedWithFreshCaches(now);

        LmsViewModel viewModel = new LmsViewModel(createRepository(() -> now));
        assertEquals(0, server.getRequestCount());

        viewModel.toggleNoticeCourseCollapsed(10L);
        assertEquals(Collections.singleton(10L),
                viewModel.getCollapsedNoticeCourseIds().getValue());

        String termJson = "{\"id\":2,\"name\":\"현재 학기\","
                + "\"start_at\":\"2026-09-01T00:00:00Z\",\"end_at\":\"2026-12-28T00:00:00Z\"}";
        server.enqueue(jsonOk("["
                + "{\"id\":10,\"name\":\"자료구조\",\"access_restricted_by_date\":false,\"term\":"
                + termJson + "},"
                + "{\"id\":20,\"name\":\"알고리즘\",\"access_restricted_by_date\":false,\"term\":"
                + termJson + "}"
                + "]"));
        server.enqueue(jsonOk("["
                + "{\"id\":109,\"title\":\"새 공지 109\","
                + "\"posted_at\":\"2026-12-22T00:20:00Z\",\"message\":\"<p>내용</p>\"},"
                + "{\"id\":101,\"title\":\"기존 공지 101\","
                + "\"posted_at\":\"2026-12-21T00:00:00Z\",\"message\":\"<p>내용</p>\"},"
                + "{\"id\":102,\"title\":\"기존 공지 102\","
                + "\"posted_at\":\"2026-12-20T00:00:00Z\",\"message\":\"<p>내용</p>\"}"
                + "]"));
        server.enqueue(jsonOk("["
                + "{\"id\":209,\"title\":\"새 공지 209\","
                + "\"posted_at\":\"2026-12-21T12:00:00Z\",\"message\":\"<p>내용</p>\"}"
                + "]"));

        viewModel.refreshNotices();

        assertEquals(3, server.getRequestCount());
        assertEquals(Status.CONNECTED, viewModel.getStatus().getValue());
        assertNotNull(viewModel.getNoticesState().getValue().data().find(10L, 109L));
        assertEquals(Collections.singleton(10L),
                viewModel.getCollapsedNoticeCourseIds().getValue());

        NoticeScreen afterRefresh = NoticeScreen.of(
                viewModel.getStatus().getValue(), viewModel.getNoticesState().getValue(),
                false, now);
        List<NoticeLine> lines = NoticeLine.of(
                afterRefresh, viewModel.getCollapsedNoticeCourseIds().getValue());
        assertEquals(Arrays.asList(Type.SECTION, Type.SECTION, Type.NOTICE, Type.RECEIVED),
                lineTypes(lines));
        assertTrue(lines.get(0).collapsed());
        assertEquals(10L, lines.get(0).section().courseId());
        assertEquals("3개", NoticeText.sectionCount(lines.get(0).section()));
        assertFalse(lines.get(1).collapsed());
        assertEquals(20L, lines.get(1).section().courseId());
        assertEquals(Collections.singletonList(209L), noticeIds(lines));
    }

    private void seedConnectedWithFreshCaches(long now) throws Exception {
        long fetchedAt = now - 5 * 60_000L;
        Term current = currentTerm();
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(101L, false)));

        AssignmentData assignments = new AssignmentData(fetchedAt, Collections.singletonList(
                new Course(10L, "자료구조", fetchedAt, Collections.singletonList(
                        new Assignment(1L, "과제 1", now + 3_600_000L, null, UPLOAD,
                                Submission.NONE)))
                        .withTerm(current)));
        assertTrue(cacheStore.saveAssignments(assignments));

        NoticeData notices = new NoticeData(fetchedAt, Arrays.asList(
                new NoticeCourse(10L, "자료구조", current, fetchedAt, Arrays.asList(
                        new Notice(101L, "공지 101", parse("2026-12-22T00:00:00Z"), "",
                                false, null),
                        new Notice(102L, "공지 102", parse("2026-12-20T00:00:00Z"), "",
                                false, null))),
                new NoticeCourse(20L, "알고리즘", current, fetchedAt, Collections.singletonList(
                        new Notice(201L, "공지 201", parse("2026-12-21T00:00:00Z"), "",
                                false, null)))
        ));
        assertTrue(cacheStore.saveNotices(notices));
    }

    private LmsRepository createRepository(LongSupplier clock) {
        return new LmsRepository(server.url("/"), tokenStore, cacheStore, DIRECT, DIRECT, clock);
    }

    private static Term currentTerm() throws Exception {
        return new Term(2L, "현재 학기",
                parse("2026-09-01T00:00:00Z"), parse("2026-12-28T00:00:00Z"));
    }

    private static Set<Long> setOf(Long... ids) {
        return new HashSet<>(Arrays.asList(ids));
    }

    private static List<Type> lineTypes(List<NoticeLine> lines) {
        List<Type> types = new ArrayList<>();
        for (NoticeLine line : lines) {
            types.add(line.type());
        }
        return types;
    }

    private static List<Long> noticeIds(List<NoticeLine> lines) {
        List<Long> ids = new ArrayList<>();
        for (NoticeLine line : lines) {
            if (line.type() == Type.NOTICE) {
                ids.add(line.notice().notice().id());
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
