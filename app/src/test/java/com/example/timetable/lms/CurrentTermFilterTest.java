package com.example.timetable.lms;

import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsModels.Term;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CurrentTermFilterTest {

    private static final List<String> UPLOAD = Collections.singletonList("online_upload");

    @Test
    public void latestStartedTermIsCurrent_andEarlierStartedTermsAreHidden() throws Exception {
        long now = parse("2026-10-15T00:00:00Z");
        Term winter = term(1L, "이전 겨울", parse("2025-12-20T00:00:00Z"),
                parse("2026-02-20T00:00:00Z"));
        Term spring = term(2L, "이전 봄", parse("2026-03-02T00:00:00Z"),
                parse("2026-06-20T00:00:00Z"));
        Term fall = term(3L, "현재 가을", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-20T00:00:00Z"));

        Course winterCourse = receivedCourse(1L, "선형대수", winter, now - 1000L,
                submitted(10L, now - 50_000L));
        Course springCourse = receivedCourse(2L, "이산수학", spring, now - 1000L,
                missing(20L, now - 10_000L));
        Course fallCourse = receivedCourse(3L, "자료구조", fall, now,
                submitted(30L, now - 5_000L),
                missing(31L, now - 1_000L),
                missing(32L, null),
                missing(33L, now + 3_600_000L));
        Course emptyFallCourse = receivedCourse(4L, "창의설계", fall, now);

        AssignmentData input = new AssignmentData(now,
                Arrays.asList(winterCourse, springCourse, fallCourse, emptyFallCourse));

        AssignmentData visible = CurrentTermFilter.visible(input, now);

        assertEquals(now, visible.fetchedAt());
        assertEquals(Arrays.asList(3L, 4L), courseIds(visible));
        assertEquals(Arrays.asList(30L, 31L, 32L, 33L),
                assignmentIds(visible.findCourse(3L)));
        assertTrue(visible.findCourse(4L).assignments().isEmpty());
    }

    @Test
    public void termStartingAtExactNow_becomesCurrentTermAndHidesEarlierTerm() throws Exception {
        long now = parse("2026-09-01T00:00:00Z");
        Term previous = term(1L, "이전 학기", parse("2026-03-02T00:00:00Z"),
                parse("2026-06-20T00:00:00Z"));
        Term startingNow = term(2L, "새 학기", now, parse("2026-12-20T00:00:00Z"));

        AssignmentData data = new AssignmentData(now, Arrays.asList(
                receivedCourse(1L, "지난 과목", previous, now, submitted(10L, now - 1000L)),
                receivedCourse(2L, "시작 과목", startingNow, now, submitted(20L, now + 1000L))
        ));

        AssignmentData visible = CurrentTermFilter.visible(data, now);

        assertEquals(Collections.singletonList(2L), courseIds(visible));
        assertEquals(Collections.singletonList(20L), assignmentIds(visible.findCourse(2L)));
    }

    @Test
    public void termStartingOneMillisecondLater_keepsPreviousTermCurrentAndShowsBoth()
            throws Exception {
        long now = parse("2026-09-01T00:00:00Z") - 1L;
        Term previous = term(1L, "이전 학기", parse("2026-03-02T00:00:00Z"),
                parse("2026-06-20T00:00:00Z"));
        Term next = term(2L, "다음 학기", now + 1L, parse("2026-12-20T00:00:00Z"));

        AssignmentData data = new AssignmentData(now, Arrays.asList(
                receivedCourse(1L, "이전 과목", previous, now, submitted(10L, now - 1000L)),
                receivedCourse(2L, "곧 시작할 과목", next, now, submitted(20L, now + 10_000L))
        ));

        AssignmentData visible = CurrentTermFilter.visible(data, now);

        assertEquals(Arrays.asList(1L, 2L), courseIds(visible));
        assertEquals(Collections.singletonList(10L), assignmentIds(visible.findCourse(1L)));
        assertEquals(Collections.singletonList(20L), assignmentIds(visible.findCourse(2L)));
    }

    @Test
    public void endedTermStaysCurrentAfterEndDate_untilNewTermStarts() throws Exception {
        long springStart = parse("2026-03-02T00:00:00Z");
        long springEnd = parse("2026-06-20T00:00:00Z");
        long fallStart = parse("2026-09-01T00:00:00Z");
        long fallEnd = parse("2026-12-20T00:00:00Z");

        Term spring = term(1L, "봄 학기", springStart, springEnd);
        Term fall = term(2L, "가을 학기", fallStart, fallEnd);

        AssignmentData data = new AssignmentData(springEnd + 86_400_000L, Arrays.asList(
                receivedCourse(1L, "자료구조", spring, springEnd,
                        submitted(10L, springEnd - 1000L)),
                receivedCourse(2L, "운영체제", fall, springEnd,
                        missing(20L, fallStart + 86_400_000L))
        ));

        // 종료일이 지난 방학 중에는 봄 학기가 여전히 현재 학기다.
        long duringBreak = parse("2026-07-15T00:00:00Z");
        AssignmentData breakVisible = CurrentTermFilter.visible(data, duringBreak);
        assertEquals(Arrays.asList(1L, 2L), courseIds(breakVisible));
        assertEquals(Collections.singletonList(10L), assignmentIds(breakVisible.findCourse(1L)));

        // 새 학기가 시작되는 순간부터 봄 학기가 지난 학기로 바뀐다.
        AssignmentData fallStartVisible = CurrentTermFilter.visible(data, fallStart);
        assertEquals(Collections.singletonList(2L), courseIds(fallStartVisible));
        assertNull(fallStartVisible.findCourse(1L));
    }

    @Test
    public void pastTermWithoutEndDate_isHiddenOnceNewerTermStarts() throws Exception {
        long now = parse("2026-10-01T00:00:00Z");
        Term pastNoEnd = term(1L, "종료일 없는 지난 학기", parse("2026-03-02T00:00:00Z"), null);
        Term currentNoEnd = term(2L, "종료일 없는 현재 학기", parse("2026-09-01T00:00:00Z"), null);

        AssignmentData data = new AssignmentData(now, Arrays.asList(
                receivedCourse(1L, "지난 과목", pastNoEnd, now,
                        submitted(10L, now - 1000L),
                        missing(11L, now - 500L)),
                receivedCourse(2L, "현재 과목", currentNoEnd, now,
                        submitted(20L, now - 1000L))
        ));

        AssignmentData visible = CurrentTermFilter.visible(data, now);

        assertEquals(Collections.singletonList(2L), courseIds(visible));
    }

    @Test
    public void unknownTermAndTermWithoutStartDate_stayVisibleWithAllAssignments()
            throws Exception {
        long now = parse("2026-10-01T00:00:00Z");
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-20T00:00:00Z"));
        Term noStartPastEnd = term(9L, "시작일 없는 학기", null, parse("2026-06-20T00:00:00Z"));

        AssignmentData data = new AssignmentData(now, Arrays.asList(
                receivedCourse(1L, "현재 과목", current, now),
                receivedCourse(2L, "학기 모름 과목", Term.UNKNOWN, now,
                        submitted(20L, now - 10_000L),
                        missing(21L, now - 5_000L)),
                receivedCourse(3L, "시작일 없음 과목", noStartPastEnd, now,
                        submitted(30L, now - 10_000L),
                        missing(31L, null))
        ));

        AssignmentData visible = CurrentTermFilter.visible(data, now);

        assertEquals(Arrays.asList(1L, 2L, 3L), courseIds(visible));
        assertEquals(Arrays.asList(20L, 21L), assignmentIds(visible.findCourse(2L)));
        assertEquals(Arrays.asList(30L, 31L), assignmentIds(visible.findCourse(3L)));
    }

    @Test
    public void whenNoTermHasStarted_allCoursesAndAssignmentsStayVisible() throws Exception {
        long now = parse("2026-02-01T00:00:00Z");
        Term spring = term(1L, "예정 봄 학기", parse("2026-03-02T00:00:00Z"),
                parse("2026-06-20T00:00:00Z"));
        Term fall = term(2L, "예정 가을 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-20T00:00:00Z"));

        AssignmentData data = new AssignmentData(now, Arrays.asList(
                receivedCourse(1L, "봄 과목", spring, now, submitted(10L, now - 1000L)),
                receivedCourse(2L, "가을 과목", fall, now, missing(20L, now - 1000L)),
                receivedCourse(3L, "학기 모름", Term.UNKNOWN, now, missing(30L, null))
        ));

        AssignmentData visible = CurrentTermFilter.visible(data, now);

        assertEquals(Arrays.asList(1L, 2L, 3L), courseIds(visible));
        assertEquals(Collections.singletonList(10L), assignmentIds(visible.findCourse(1L)));
        assertEquals(Collections.singletonList(20L), assignmentIds(visible.findCourse(2L)));
        assertEquals(Collections.singletonList(30L), assignmentIds(visible.findCourse(3L)));

        AssignmentData empty = new AssignmentData(now, Collections.emptyList());
        AssignmentData emptyVisible = CurrentTermFilter.visible(empty, now);
        assertTrue(emptyVisible.courses().isEmpty());
        assertEquals(now, emptyVisible.fetchedAt());
    }

    @Test
    public void notYetStartedTerm_staysVisibleAlongsideCurrentTerm() throws Exception {
        long now = parse("2026-10-01T00:00:00Z");
        Term current = term(1L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-20T00:00:00Z"));
        Term future = term(2L, "다음 학기", parse("2027-03-02T00:00:00Z"),
                parse("2027-06-20T00:00:00Z"));

        AssignmentData data = new AssignmentData(now, Arrays.asList(
                receivedCourse(1L, "현재 과목", current, now),
                receivedCourse(2L, "미리 열린 과목", future, now,
                        submitted(20L, now - 1000L),
                        missing(21L, null))
        ));

        AssignmentData visible = CurrentTermFilter.visible(data, now);

        assertEquals(Arrays.asList(1L, 2L), courseIds(visible));
        assertEquals(Arrays.asList(20L, 21L), assignmentIds(visible.findCourse(2L)));
    }

    @Test
    public void pastTermCourse_keepsOnlyUpcomingMissingAssignments_andHidesDueAtNow()
            throws Exception {
        long now = parse("2026-10-01T00:00:00Z");
        long pastFetchedAt = now - 600_000L;
        Term past = term(1L, "지난 학기", parse("2026-03-02T00:00:00Z"),
                parse("2026-06-20T00:00:00Z"));
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-20T00:00:00Z"));

        Course pastWithRemaining = receivedCourse(1L, "남은 과제 있는 지난 과목", past, pastFetchedAt,
                missing(101L, now + 1L),
                missing(102L, now + 86_400_000L),
                missing(103L, now),
                missing(104L, now - 1L),
                missing(105L, null),
                submitted(106L, now + 3_600_000L),
                assignment(107L, now + 3_600_000L, UPLOAD,
                        new Submission("submitted", now - 100L, true, false)),
                assignment(108L, now + 3_600_000L, UPLOAD,
                        new Submission("graded", now - 100L, false, false)),
                assignment(109L, now + 3_600_000L, UPLOAD,
                        new Submission("unsubmitted", null, false, true)),
                assignment(110L, now + 3_600_000L,
                        Collections.singletonList("none"), Submission.NONE),
                assignment(111L, now + 3_600_000L,
                        Collections.singletonList("not_graded"), Submission.NONE));

        Course pastOnlyFinishedOrDueNow = receivedCourse(2L, "끝난 지난 과목", past, pastFetchedAt,
                missing(201L, now),
                missing(202L, now - 1000L),
                missing(203L, null),
                submitted(204L, now + 3_600_000L));

        Course currentCourse = receivedCourse(3L, "현재 과목", current, now);

        AssignmentData data = new AssignmentData(now,
                Arrays.asList(pastWithRemaining, pastOnlyFinishedOrDueNow, currentCourse));

        AssignmentData visible = CurrentTermFilter.visible(data, now);

        assertEquals(Arrays.asList(1L, 3L), courseIds(visible));
        assertNull(visible.findCourse(2L));

        Course keptPast = visible.findCourse(1L);
        assertNotNull(keptPast);
        assertEquals("남은 과제 있는 지난 과목", keptPast.name());
        assertEquals(Long.valueOf(1L), keptPast.term().id());
        assertEquals(pastFetchedAt, keptPast.fetchedAt());
        assertEquals(Arrays.asList(101L, 102L), assignmentIds(keptPast));
    }

    @Test
    public void neverReceivedPastTermCourse_staysVisibleForFailureNotice() throws Exception {
        long now = parse("2026-10-01T00:00:00Z");
        Term past = term(1L, "지난 학기", parse("2026-03-02T00:00:00Z"),
                parse("2026-06-20T00:00:00Z"));
        Term current = term(2L, "현재 학기", parse("2026-09-01T00:00:00Z"),
                parse("2026-12-20T00:00:00Z"));

        Course unreceivedPast = Course.neverReceived(1L, "못 받은 지난 과목").withTerm(past);
        Course receivedPast = receivedCourse(2L, "받은 지난 과목", past, now,
                submitted(20L, now - 1000L));
        Course unreceivedCurrent = Course.neverReceived(3L, "못 받은 현재 과목").withTerm(current);

        AssignmentData data = new AssignmentData(now,
                Arrays.asList(unreceivedPast, receivedPast, unreceivedCurrent));

        AssignmentData visible = CurrentTermFilter.visible(data, now);

        assertEquals(Arrays.asList(1L, 3L), courseIds(visible));
        assertNull(visible.findCourse(2L));
        assertFalse(visible.findCourse(1L).isReceived());
        assertEquals(Arrays.asList("못 받은 지난 과목", "못 받은 현재 과목"),
                visible.neverReceivedNames());
    }

    private static Term term(long id, String name, Long startAt, Long endAt) {
        return new Term(id, name, startAt, endAt);
    }

    private static Course receivedCourse(long id, String name, Term term, long fetchedAt,
                                         Assignment... assignments) {
        return new Course(id, name, fetchedAt, Arrays.asList(assignments)).withTerm(term);
    }

    private static Assignment missing(long id, Long dueAt) {
        return assignment(id, dueAt, UPLOAD, Submission.NONE);
    }

    private static Assignment submitted(long id, Long dueAt) {
        return assignment(id, dueAt, UPLOAD,
                new Submission("submitted", dueAt == null ? 1000L : dueAt - 1000L, false, false));
    }

    private static Assignment assignment(long id, Long dueAt, List<String> types,
                                         Submission submission) {
        return new Assignment(id, "과제 " + id, dueAt, null, types, submission);
    }

    private static List<Long> courseIds(AssignmentData data) {
        List<Long> ids = new ArrayList<>();
        for (Course course : data.courses()) {
            ids.add(course.id());
        }
        return ids;
    }

    private static List<Long> assignmentIds(Course course) {
        List<Long> ids = new ArrayList<>();
        for (Assignment assignment : course.assignments()) {
            ids.add(assignment.id());
        }
        return ids;
    }

    private static long parse(String text) throws Exception {
        return LmsTime.parse(text);
    }
}
