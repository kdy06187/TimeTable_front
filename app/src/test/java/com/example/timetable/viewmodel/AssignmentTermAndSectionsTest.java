package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.lms.LmsCacheStore;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.CourseSection;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.lms.LmsTime;
import com.example.timetable.lms.LmsTokenStore;
import com.example.timetable.utils.AssignmentText;
import com.example.timetable.viewmodel.AssignmentScreen.Action;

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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AssignmentTermAndSectionsTest {

    private static final Executor DIRECT = Runnable::run;
    private static final List<String> UPLOAD = Collections.singletonList("online_upload");

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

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

    @Test
    public void allView_ordersSectionsByNearestUpcomingDueAndSortsWithinSection()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-28T00:00:00Z"));

        // 제출한 과제도 마감이 안 지났으면 섹션 순서 기준에 포함한다.
        Course creativeDesign = course(1L, "창의설계", current, now,
                missing(105L, null),
                missing(103L, now - 5_000L),
                submitted(101L, now + 2_000L),
                missing(102L, now),
                missing(104L, now - 1_000L));
        Course algorithms = course(2L, "알고리즘", current, now,
                missing(202L, now + 5_000L),
                missing(201L, now + 1_000L));
        Course dataStructures = course(3L, "자료구조", current, now,
                missing(301L, now + 2_000L));
        // 마감 시각이 지금과 같으면 지난 과제이므로 마감 남은 과제가 없는 과목으로 본다.
        Course operatingSystems = course(4L, "운영체제", current, now,
                missing(401L, now),
                missing(402L, null));
        Course networks = course(5L, "네트워크", current, now,
                missing(501L, now - 3_000L));

        AssignmentData data = new AssignmentData(now, Arrays.asList(
                creativeDesign, operatingSystems, dataStructures, networks, algorithms));
        AssignmentsState state = loadedState(data, Collections.emptyList());

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, state, false, false, now);

        assertEquals(Arrays.asList(2L, 3L, 1L, 5L, 4L), sectionCourseIds(screen.sections()));

        CourseSection creativeSection = screen.sections().get(2);
        assertEquals("창의설계", creativeSection.courseName());
        assertEquals("5개", AssignmentText.sectionCount(creativeSection));
        assertEquals("창의설계, 과제 5개", AssignmentText.spokenSection(creativeSection));
        assertEquals(Arrays.asList(101L, 102L, 104L, 103L, 105L),
                assignmentIds(creativeSection.assignments()));
        assertTrue(AssignmentText.spoken(creativeSection.assignments().get(0), now)
                .contains("창의설계"));

        // 전체 목록의 줄 순서는 섹션 순서와 각 섹션 안 순서를 그대로 따른다.
        assertEquals(Arrays.asList(201L, 202L, 301L, 101L, 102L, 104L, 103L, 105L, 501L, 401L, 402L),
                assignmentIds(screen.rows()));
    }

    @Test
    public void sameNamedCourses_doNotMergeAndBreakTiesByCourseId() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-28T00:00:00Z"));

        Course tiedHigherId = course(20L, "캡스톤디자인", current, now,
                missing(201L, now + 3_000L));
        Course tiedLowerId = course(10L, "캡스톤디자인", current, now,
                missing(101L, now + 3_000L));
        AssignmentData tiedData = new AssignmentData(now, Arrays.asList(tiedHigherId, tiedLowerId));

        AssignmentScreen tiedScreen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(tiedData, Collections.emptyList()), false, false, now);

        assertEquals(Arrays.asList(10L, 20L), sectionCourseIds(tiedScreen.sections()));
        assertEquals(Collections.singletonList(101L),
                assignmentIds(tiedScreen.sections().get(0).assignments()));
        assertEquals(Collections.singletonList(201L),
                assignmentIds(tiedScreen.sections().get(1).assignments()));

        // 마감 남은 과제가 없는 같은 이름 두 과목도 번호순으로 따로 나온다.
        Course noUpcomingHigher = course(40L, "캡스톤디자인", current, now,
                missing(401L, now - 1_000L));
        Course noUpcomingLower = course(30L, "캡스톤디자인", current, now,
                missing(301L, null));
        AssignmentData noUpcomingData = new AssignmentData(now,
                Arrays.asList(noUpcomingHigher, noUpcomingLower));

        AssignmentScreen noUpcomingScreen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(noUpcomingData, Collections.emptyList()),
                false, false, now);

        assertEquals(Arrays.asList(30L, 40L), sectionCourseIds(noUpcomingScreen.sections()));

        // 번호가 더 큰 과목이 마감이 더 이르면 먼저 나온다.
        Course earlierHigherId = course(20L, "캡스톤디자인", current, now,
                missing(201L, now + 1_000L));
        Course laterLowerId = course(10L, "캡스톤디자인", current, now,
                missing(101L, now + 9_000L));
        AssignmentData orderedData = new AssignmentData(now,
                Arrays.asList(laterLowerId, earlierHigherId));

        AssignmentScreen orderedScreen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(orderedData, Collections.emptyList()),
                false, false, now);

        assertEquals(Arrays.asList(20L, 10L), sectionCourseIds(orderedScreen.sections()));
    }

    @Test
    public void allView_hidesCoursesWithoutAssignments() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-28T00:00:00Z"));

        AssignmentData data = new AssignmentData(now, Arrays.asList(
                course(1L, "과제 없는 과목", current, now),
                course(2L, "과제 있는 과목", current, now, missing(201L, now + 3_600_000L)),
                Course.neverReceived(3L, "못 받은 과목").withTerm(current)
        ));

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), false, false, now);

        assertEquals(Collections.singletonList(2L), sectionCourseIds(screen.sections()));
        assertEquals(Collections.singletonList(201L), assignmentIds(screen.rows()));
    }

    @Test
    public void missingOnlyView_hasNoSectionsAndSortsAcrossCoursesByDueDate() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-28T00:00:00Z"));

        AssignmentData data = new AssignmentData(now, Arrays.asList(
                course(1L, "자료구조", current, now,
                        missing(101L, now + 5_000L),
                        submitted(102L, now + 500L),
                        missing(103L, now + 1_000L)),
                course(2L, "창의설계", current, now,
                        missing(201L, now + 2_000L))
        ));

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), true, false, now);

        assertTrue(screen.sections().isEmpty());
        assertEquals(Arrays.asList(103L, 201L, 101L), assignmentIds(screen.rows()));
    }

    @Test
    public void tabCountAndList_followSameTermRuleAsDeadlinePasses() throws Exception {
        long start = parse("2026-10-15T00:00:00Z");
        AtomicLong clock = new AtomicLong(start);
        seedConnected(101L);

        Term past = term(1L, "지난 학기", parse("2026-03-02T00:00:00Z"),
                parse("2026-06-20T00:00:00Z"));
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-20T00:00:00Z"));
        Term future = term(3L, "다음 학기", parse("2027-03-02T00:00:00Z"),
                parse("2027-06-20T00:00:00Z"));

        long pastDeadline = start + 10 * 60_000L;
        AssignmentData cached = new AssignmentData(start, Arrays.asList(
                course(1L, "지난 과목", past, start,
                        missing(11L, pastDeadline),
                        missing(12L, start - 60_000L),
                        missing(13L, null),
                        submitted(14L, start + 3_600_000L)),
                course(2L, "현재 과목", current, start,
                        missing(21L, start + 3_600_000L),
                        missing(22L, start - 60_000L),
                        submitted(23L, start + 7_200_000L)),
                course(3L, "학기 모름 과목", Term.UNKNOWN, start,
                        missing(31L, start + 3_600_000L)),
                course(4L, "예정 과목", future, start,
                        missing(41L, start + 3_600_000L))
        ));
        assertTrue(cacheStore.saveAssignments(cached));

        LmsViewModel viewModel = new LmsViewModel(createRepository(clock::get));
        assertEquals(0, server.getRequestCount());
        assertEquals(Integer.valueOf(4), viewModel.getUpcomingMissingCount().getValue());

        AssignmentScreen allAtStart = AssignmentScreen.of(
                viewModel.getStatus().getValue(), viewModel.getAssignments().getValue(),
                false, false, clock.get());
        assertEquals(Arrays.asList(1L, 4L, 3L, 2L), sectionCourseIds(allAtStart.sections()));
        // 지난 과목에는 마감 남은 미제출 과제 1건만 보인다.
        assertEquals(Collections.singletonList(11L),
                assignmentIds(allAtStart.sections().get(0).assignments()));

        AssignmentScreen missingAtStart = AssignmentScreen.of(
                viewModel.getStatus().getValue(), viewModel.getAssignments().getValue(),
                true, false, clock.get());
        assertEquals(Arrays.asList(11L, 41L, 31L, 21L, 22L), assignmentIds(missingAtStart.rows()));

        // 지난 과목의 미제출 과제 마감이 되는 순간 탭 숫자와 목록에서 함께 사라진다.
        clock.set(pastDeadline);
        viewModel.refreshIfStale();
        assertEquals(0, server.getRequestCount());
        assertEquals(Integer.valueOf(3), viewModel.getUpcomingMissingCount().getValue());

        AssignmentScreen allAfterDeadline = AssignmentScreen.of(
                viewModel.getStatus().getValue(), viewModel.getAssignments().getValue(),
                false, false, clock.get());
        assertFalse(sectionCourseIds(allAfterDeadline.sections()).contains(1L));
        assertEquals(Arrays.asList(4L, 3L, 2L), sectionCourseIds(allAfterDeadline.sections()));

        AssignmentScreen missingAfterDeadline = AssignmentScreen.of(
                viewModel.getStatus().getValue(), viewModel.getAssignments().getValue(),
                true, false, clock.get());
        assertEquals(Arrays.asList(41L, 31L, 21L, 22L), assignmentIds(missingAfterDeadline.rows()));
    }

    @Test
    public void whenOnlyPastTermCourseHasFinishedAssignments_showsEmptyMessage() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term past = term(1L, "지난 학기", parse("2026-03-02T00:00:00Z"),
                parse("2026-06-20T00:00:00Z"));
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-28T00:00:00Z"));

        AssignmentData data = new AssignmentData(now, Arrays.asList(
                course(1L, "현재 과목", current, now),
                course(2L, "지난 과목", past, now,
                        submitted(201L, now + 3_600_000L),
                        missing(202L, now - 1_000L),
                        missing(203L, null))
        ));
        AssignmentsState state = loadedState(data, Collections.emptyList());

        AssignmentScreen allScreen = AssignmentScreen.of(
                Status.CONNECTED, state, false, false, now);
        assertTrue(allScreen.listVisible());
        assertTrue(allScreen.filterVisible());
        assertTrue(allScreen.sections().isEmpty());
        assertTrue(allScreen.rows().isEmpty());
        assertEquals("과제가 없습니다", allScreen.emptyMessage());

        AssignmentScreen missingScreen = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);
        assertTrue(missingScreen.listVisible());
        assertTrue(missingScreen.filterVisible());
        assertTrue(missingScreen.rows().isEmpty());
        assertEquals("안 낸 과제가 없습니다", missingScreen.emptyMessage());
    }

    @Test
    public void failedCourseNotice_keepsPastCoursesWhoseNewAssignmentsAreUnknown()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term past = term(1L, "지난 학기", parse("2026-03-02T00:00:00Z"),
                parse("2026-06-20T00:00:00Z"));
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-28T00:00:00Z"));

        // 한 번도 받지 못한 지난 학기 과목은 실패 안내에 남기고 빈 문구는 보이지 않는다.
        AssignmentData withNeverReceivedPast = new AssignmentData(now, Arrays.asList(
                course(1L, "현재 과목", current, now),
                Course.neverReceived(2L, "못 받은 지난 과목").withTerm(past)
        ));
        AssignmentScreen unreceivedScreen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(withNeverReceivedPast, Collections.emptyList()),
                false, false, now);
        assertEquals("1개 과목을 불러오지 못했습니다: 못 받은 지난 과목",
                unreceivedScreen.noticeMessage());
        assertEquals(Action.REFRESH, unreceivedScreen.noticeAction());
        assertNull(unreceivedScreen.emptyMessage());

        // 숨긴 지난 학기 과목도 새로고침에 실패하면 새 과제가 생겼는지 알 수 없어 안내에 남긴다.
        AssignmentData withHiddenPast = new AssignmentData(now, Arrays.asList(
                course(1L, "현재 과목", current, now),
                course(3L, "숨긴 지난 과목", past, now - 3_600_000L,
                        submitted(301L, now - 7_200_000L))
        ));
        AssignmentScreen hiddenPastFailedScreen = AssignmentScreen.of(
                Status.CONNECTED,
                loadedState(withHiddenPast, Collections.singletonList("숨긴 지난 과목")),
                false, false, now);
        assertEquals("1개 과목을 불러오지 못했습니다: 숨긴 지난 과목",
                hiddenPastFailedScreen.noticeMessage());
        assertNull(hiddenPastFailedScreen.emptyMessage());
    }

    @Test
    public void receivedText_usesOldestFetchedTimeAmongVisibleCoursesOnly() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        long hiddenPastFetch = parse("2026-12-19T23:00:00Z");
        long visiblePastFetch = parse("2026-12-21T01:15:00Z");
        long currentFetch = parse("2026-12-22T00:30:00Z");

        Term past = term(1L, "지난 학기", parse("2026-03-02T00:00:00Z"),
                parse("2026-06-20T00:00:00Z"));
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-28T00:00:00Z"));

        // 숨겨진 지난 학기 과목의 더 오래된 시각은 받은 시각 계산에서 제외한다.
        AssignmentData hiddenPastData = new AssignmentData(currentFetch, Arrays.asList(
                course(1L, "숨긴 지난 과목", past, hiddenPastFetch,
                        submitted(101L, now - 10_000L)),
                course(2L, "현재 과목", current, currentFetch,
                        missing(201L, now + 3_600_000L))
        ));
        AssignmentScreen hiddenPastScreen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(hiddenPastData, Collections.emptyList()),
                false, false, now);
        assertEquals("12월 22일 09:30에 LMS에서 받음", hiddenPastScreen.receivedText());

        // 마감 남은 미제출 과제가 있어 보이는 지난 학기 과목의 시각은 포함한다.
        AssignmentData visiblePastData = new AssignmentData(currentFetch, Arrays.asList(
                course(1L, "보이는 지난 과목", past, visiblePastFetch,
                        missing(101L, now + 3_600_000L)),
                course(2L, "현재 과목", current, currentFetch,
                        missing(201L, now + 7_200_000L))
        ));
        AssignmentScreen visiblePastScreen = AssignmentScreen.of(
                Status.CONNECTED, loadedState(visiblePastData, Collections.emptyList()),
                false, false, now);
        assertEquals("12월 21일 10:15에 LMS에서 받음", visiblePastScreen.receivedText());
    }

    @Test
    public void cacheStore_roundTripsCourseTermsAndTreatsVersionOneAsMissing() throws Exception {
        long startFall = parse("2026-09-01T00:00:00Z");
        long endFall = parse("2026-12-20T00:00:00Z");
        long startSpring = parse("2026-03-02T00:00:00Z");
        long fetchedAt = parse("2026-12-22T00:30:00Z");

        AssignmentData original = new AssignmentData(fetchedAt, Arrays.asList(
                course(10L, "자료구조", term(202L, "2026-2", startFall, endFall), fetchedAt),
                course(20L, "이산수학", term(201L, "2026-1", startSpring, null), fetchedAt),
                course(30L, "특강", Term.UNKNOWN, fetchedAt)
        ));

        assertTrue(cacheStore.saveAssignments(original));
        AssignmentData loaded = cacheStore.readAssignments();
        assertNotNull(loaded);

        Term loadedFall = loaded.findCourse(10L).term();
        assertEquals(Long.valueOf(202L), loadedFall.id());
        assertEquals("2026-2", loadedFall.name());
        assertEquals(Long.valueOf(startFall), loadedFall.startAt());
        assertEquals(Long.valueOf(endFall), loadedFall.endAt());

        Term loadedSpring = loaded.findCourse(20L).term();
        assertEquals(Long.valueOf(201L), loadedSpring.id());
        assertEquals("2026-1", loadedSpring.name());
        assertEquals(Long.valueOf(startSpring), loadedSpring.startAt());
        assertNull(loadedSpring.endAt());

        Term loadedUnknown = loaded.findCourse(30L).term();
        assertNull(loadedUnknown.id());
        assertNull(loadedUnknown.name());
        assertNull(loadedUnknown.startAt());
        assertNull(loadedUnknown.endAt());

        // 버전 1 파일은 저장된 자료가 없는 것으로 보고 null을 돌려준다.
        File assignmentsFile = new File(cacheFolder, "assignments.json");
        writeText(assignmentsFile, "{\"version\":1,\"fetchedAt\":1000,\"courses\":[]}");
        assertNull(cacheStore.readAssignments());

        // 버전 2 파일에서 term 항목이 빠져도 학기 모름으로 읽는다.
        writeText(assignmentsFile, "{\"version\":2,\"fetchedAt\":1000,\"courses\":["
                + "{\"id\":99,\"name\":\"학기없는과목\",\"fetchedAt\":1000,\"assignments\":[]}]}");
        AssignmentData withoutTermField = cacheStore.readAssignments();
        assertNotNull(withoutTermField);
        Term fallbackTerm = withoutTermField.findCourse(99L).term();
        assertNull(fallbackTerm.id());
        assertNull(fallbackTerm.name());
        assertNull(fallbackTerm.startAt());
        assertNull(fallbackTerm.endAt());
    }

    @Test
    public void refresh_doesNotFailCourseWhenTermIsMissingOrHasNullOrUnreadableDates()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        seedConnected(101L);

        server.enqueue(jsonOk("["
                + "{\"id\":1,\"name\":\"정상 학기\","
                + "\"term\":{\"id\":10,\"name\":\"  2026-2  \","
                + "\"start_at\":\"2026-09-01T00:00:00Z\",\"end_at\":\"2026-12-20T00:00:00Z\"}},"
                + "{\"id\":2,\"name\":\"term 없음\"},"
                + "{\"id\":3,\"name\":\"term null\",\"term\":null},"
                + "{\"id\":4,\"name\":\"날짜 null\","
                + "\"term\":{\"id\":40,\"name\":\"상시\",\"start_at\":null,\"end_at\":null}},"
                + "{\"id\":5,\"name\":\"읽을 수 없는 날짜\","
                + "\"term\":{\"id\":50,\"name\":\"   \","
                + "\"start_at\":\"not-a-timestamp\",\"end_at\":\"2026-99-99T00:00:00Z\"}}"
                + "]"));
        for (int id = 1; id <= 5; id++) {
            server.enqueue(jsonOk("[{\"id\":" + (id * 100)
                    + ",\"name\":\"과제 " + id + "\",\"submission_types\":[\"online_upload\"]}]"));
        }

        LmsViewModel viewModel = new LmsViewModel(createRepository(() -> now));

        RecordedRequest courseRequest = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(courseRequest);
        assertTrue(courseRequest.getPath().contains("include[]=term"));

        AssignmentsState state = viewModel.getAssignments().getValue();
        assertEquals(Status.CONNECTED, viewModel.getStatus().getValue());
        assertNull(state.errorMessage());
        assertTrue(state.failedCourseNames().isEmpty());
        assertNotNull(state.data());
        assertEquals(5, state.data().courses().size());

        Term validTerm = state.data().findCourse(1L).term();
        assertEquals(Long.valueOf(10L), validTerm.id());
        assertEquals("2026-2", validTerm.name());
        assertEquals(Long.valueOf(parse("2026-09-01T00:00:00Z")), validTerm.startAt());
        assertEquals(Long.valueOf(parse("2026-12-20T00:00:00Z")), validTerm.endAt());

        for (long missingId : Arrays.asList(2L, 3L)) {
            Course course = state.data().findCourse(missingId);
            assertEquals(1, course.assignments().size());
            assertNull(course.term().id());
            assertNull(course.term().name());
            assertNull(course.term().startAt());
            assertNull(course.term().endAt());
        }

        Term nullDateTerm = state.data().findCourse(4L).term();
        assertEquals(Long.valueOf(40L), nullDateTerm.id());
        assertEquals("상시", nullDateTerm.name());
        assertNull(nullDateTerm.startAt());
        assertNull(nullDateTerm.endAt());

        Term unreadableDateTerm = state.data().findCourse(5L).term();
        assertEquals(Long.valueOf(50L), unreadableDateTerm.id());
        assertNull(unreadableDateTerm.name());
        assertNull(unreadableDateTerm.startAt());
        assertNull(unreadableDateTerm.endAt());
        assertEquals(1, state.data().findCourse(5L).assignments().size());
    }

    @Test
    public void refresh_updatesCourseTermEvenWhenFetchingItsAssignmentsFails() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        long oldFetchedAt = now - 60 * 60_000L;
        long oldStart = parse("2026-03-02T00:00:00Z");
        long newStart = parse("2026-09-01T00:00:00Z");
        long newEnd = parse("2026-12-20T00:00:00Z");

        seedConnected(101L);
        AssignmentData cached = new AssignmentData(oldFetchedAt, Arrays.asList(
                course(10L, "알고리즘", term(1L, "이전 학기", oldStart, null), oldFetchedAt,
                        missing(101L, now + 3_600_000L)),
                course(20L, "자료구조", Term.UNKNOWN, oldFetchedAt,
                        missing(201L, now + 3_600_000L))
        ));
        assertTrue(cacheStore.saveAssignments(cached));

        String newTermJson = "{\"id\":2,\"name\":\"새 학기\","
                + "\"start_at\":\"2026-09-01T00:00:00Z\",\"end_at\":\"2026-12-20T00:00:00Z\"}";
        server.enqueue(jsonOk("["
                + "{\"id\":10,\"name\":\"알고리즘\",\"term\":" + newTermJson + "},"
                + "{\"id\":20,\"name\":\"자료구조\",\"term\":" + newTermJson + "}"
                + "]"));
        server.enqueue(new MockResponse().setResponseCode(500).setBody("server error"));
        server.enqueue(jsonOk("[{\"id\":202,\"name\":\"새 과제\","
                + "\"due_at\":\"2026-12-24T14:59:00Z\","
                + "\"submission_types\":[\"online_upload\"]}]"));

        LmsViewModel viewModel = new LmsViewModel(createRepository(() -> now));

        AssignmentsState state = viewModel.getAssignments().getValue();
        assertEquals(Status.CONNECTED, viewModel.getStatus().getValue());
        assertNull(state.errorMessage());
        assertEquals(Collections.singletonList("알고리즘"), state.failedCourseNames());

        Course failedInMemory = state.data().findCourse(10L);
        assertNotNull(failedInMemory);
        assertEquals(oldFetchedAt, failedInMemory.fetchedAt());
        assertEquals(Collections.singletonList(101L),
                courseAssignmentIds(failedInMemory.assignments()));
        assertEquals(Long.valueOf(2L), failedInMemory.term().id());
        assertEquals("새 학기", failedInMemory.term().name());
        assertEquals(Long.valueOf(newStart), failedInMemory.term().startAt());
        assertEquals(Long.valueOf(newEnd), failedInMemory.term().endAt());

        AssignmentData persisted = cacheStore.readAssignments();
        assertNotNull(persisted);
        Course failedPersisted = persisted.findCourse(10L);
        assertNotNull(failedPersisted);
        assertEquals(oldFetchedAt, failedPersisted.fetchedAt());
        assertEquals(Long.valueOf(2L), failedPersisted.term().id());
        assertEquals("새 학기", failedPersisted.term().name());
        assertEquals(Long.valueOf(newStart), failedPersisted.term().startAt());
        assertEquals(Long.valueOf(newEnd), failedPersisted.term().endAt());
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

    private static Term term(long id, String name, Long startAt, Long endAt) {
        return new Term(id, name, startAt, endAt);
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
                new Submission("submitted", dueAt - 1000L, false, false));
    }

    private static List<Long> sectionCourseIds(List<CourseSection> sections) {
        List<Long> ids = new ArrayList<>();
        for (CourseSection section : sections) {
            ids.add(section.courseId());
        }
        return ids;
    }

    private static List<Long> assignmentIds(List<CourseAssignment> items) {
        List<Long> ids = new ArrayList<>();
        for (CourseAssignment item : items) {
            ids.add(item.assignment().id());
        }
        return ids;
    }

    private static List<Long> courseAssignmentIds(List<Assignment> items) {
        List<Long> ids = new ArrayList<>();
        for (Assignment item : items) {
            ids.add(item.id());
        }
        return ids;
    }

    private static MockResponse jsonOk(String body) {
        return new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .setBody(body);
    }

    private static void writeText(File file, String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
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
