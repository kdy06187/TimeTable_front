package com.example.timetable.lms;

import com.example.timetable.lms.AssignmentRules.Chips;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.utils.CalendarDate;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class AssignmentCalendarTest {

    private static final long SUBMITTED_AT = 1_798_000_000_000L;
    private static final List<String> UPLOAD = Collections.singletonList("online_upload");

    @Test
    public void byDueDate_groupsByKoreanDateAcrossUtcMidnightBoundary() throws Exception {
        CourseAssignment kstEndOfDay = missingItem(1L, "자료구조", 10L,
                LmsTime.parse("2026-12-21T14:59:00Z"));
        CourseAssignment kstMidnightNextDay = missingItem(1L, "자료구조", 11L,
                LmsTime.parse("2026-12-21T15:00:00Z"));

        Map<CalendarDate, List<CourseAssignment>> grouped =
                AssignmentRules.byDueDate(Arrays.asList(kstEndOfDay, kstMidnightNextDay));

        assertEquals(2, grouped.size());
        assertEquals(Collections.singletonList(10L),
                idsOf(grouped.get(new CalendarDate(2026, 12, 21))));
        assertEquals(Collections.singletonList(11L),
                idsOf(grouped.get(new CalendarDate(2026, 12, 22))));
    }

    @Test
    public void byDueDate_ignoresDeviceDefaultTimeZone() throws Exception {
        CourseAssignment beforeMidnight = missingItem(1L, "자료구조", 10L,
                LmsTime.parse("2026-12-21T14:59:00Z"));
        CourseAssignment atMidnight = missingItem(1L, "자료구조", 11L,
                LmsTime.parse("2026-12-21T15:00:00Z"));
        List<CourseAssignment> items = Arrays.asList(beforeMidnight, atMidnight);

        TimeZone original = TimeZone.getDefault();
        try {
            for (String zoneId : new String[]{"UTC", "America/Los_Angeles", "Pacific/Kiritimati"}) {
                TimeZone.setDefault(TimeZone.getTimeZone(zoneId));
                Map<CalendarDate, List<CourseAssignment>> grouped =
                        AssignmentRules.byDueDate(items);

                assertEquals(zoneId, 2, grouped.size());
                assertEquals(zoneId, Collections.singletonList(10L),
                        idsOf(grouped.get(new CalendarDate(2026, 12, 21))));
                assertEquals(zoneId, Collections.singletonList(11L),
                        idsOf(grouped.get(new CalendarDate(2026, 12, 22))));
            }
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void byDueDate_handlesMonthEndAndYearEndBoundaries() throws Exception {
        List<CourseAssignment> items = Arrays.asList(
                missingItem(1L, "자료구조", 1L, LmsTime.parse("2026-02-28T14:59:00Z")),
                missingItem(1L, "자료구조", 2L, LmsTime.parse("2026-02-28T15:00:00Z")),
                missingItem(1L, "자료구조", 3L, LmsTime.parse("2026-04-30T14:59:00Z")),
                missingItem(1L, "자료구조", 4L, LmsTime.parse("2026-04-30T15:00:00Z")),
                missingItem(1L, "자료구조", 5L, LmsTime.parse("2026-12-31T14:59:00Z")),
                missingItem(1L, "자료구조", 6L, LmsTime.parse("2026-12-31T15:00:00Z"))
        );

        Map<CalendarDate, List<CourseAssignment>> grouped = AssignmentRules.byDueDate(items);

        assertEquals(6, grouped.size());
        assertEquals(Collections.singletonList(1L),
                idsOf(grouped.get(new CalendarDate(2026, 2, 28))));
        assertEquals(Collections.singletonList(2L),
                idsOf(grouped.get(new CalendarDate(2026, 3, 1))));
        assertEquals(Collections.singletonList(3L),
                idsOf(grouped.get(new CalendarDate(2026, 4, 30))));
        assertEquals(Collections.singletonList(4L),
                idsOf(grouped.get(new CalendarDate(2026, 5, 1))));
        assertEquals(Collections.singletonList(5L),
                idsOf(grouped.get(new CalendarDate(2026, 12, 31))));
        assertEquals(Collections.singletonList(6L),
                idsOf(grouped.get(new CalendarDate(2027, 1, 1))));
    }

    @Test
    public void byDueDate_excludesAssignmentsWithoutDueDateAndReturnsEmptyForEmptyList()
            throws Exception {
        assertTrue(AssignmentRules.byDueDate(Collections.emptyList()).isEmpty());

        CourseAssignment noDueOnly = missingItem(1L, "자료구조", 1L, null);
        assertTrue(AssignmentRules.byDueDate(Collections.singletonList(noDueOnly)).isEmpty());

        CourseAssignment withDue = missingItem(1L, "자료구조", 2L,
                LmsTime.parse("2026-12-22T10:00:00Z"));
        Map<CalendarDate, List<CourseAssignment>> grouped =
                AssignmentRules.byDueDate(Arrays.asList(noDueOnly, withDue));

        assertEquals(1, grouped.size());
        assertEquals(Collections.singletonList(2L),
                idsOf(grouped.get(new CalendarDate(2026, 12, 22))));
    }

    @Test
    public void byDueDate_ordersWithinDayByMissingFirstThenDueTimeCourseNameAndId()
            throws Exception {
        long earlier = LmsTime.parse("2026-12-22T01:00:00Z");
        long later = LmsTime.parse("2026-12-22T14:59:00Z");

        CourseAssignment missingEarlierCourseB = missingItem(2L, "창의설계", 10L, earlier);
        CourseAssignment missingEarlierCourseAId2 = missingItem(1L, "자료구조", 12L, earlier);
        CourseAssignment missingEarlierCourseAId1 = missingItem(1L, "자료구조", 11L, earlier);
        CourseAssignment missingLater = missingItem(1L, "자료구조", 13L, later);

        CourseAssignment submittedEarlierCourseB = item(2L, "창의설계", 20L, earlier, UPLOAD,
                new Submission("submitted", SUBMITTED_AT, false, false));
        CourseAssignment gradedEarlierCourseAId2 = item(1L, "자료구조", 22L, earlier, UPLOAD,
                new Submission("graded", SUBMITTED_AT, false, false));
        CourseAssignment noSubmissionEarlierCourseAId1 = item(1L, "자료구조", 21L, earlier,
                Collections.singletonList("none"), Submission.NONE);
        CourseAssignment excusedLater = item(1L, "자료구조", 23L, later, UPLOAD,
                new Submission("unsubmitted", null, false, true));

        List<CourseAssignment> shuffled = Arrays.asList(
                excusedLater,
                submittedEarlierCourseB,
                gradedEarlierCourseAId2,
                noSubmissionEarlierCourseAId1,
                missingLater,
                missingEarlierCourseB,
                missingEarlierCourseAId2,
                missingEarlierCourseAId1
        );

        Map<CalendarDate, List<CourseAssignment>> grouped = AssignmentRules.byDueDate(shuffled);
        List<CourseAssignment> sameDay = grouped.get(new CalendarDate(2026, 12, 22));

        assertNotNull(sameDay);
        assertEquals(Arrays.asList(11L, 12L, 10L, 13L, 21L, 22L, 20L, 23L), idsOf(sameDay));
    }

    @Test
    public void isDone_returnsTrueForSubmittedLateGradedAndExcused() {
        Assignment submitted = new Assignment(1L, "제출", SUBMITTED_AT, null, UPLOAD,
                new Submission("submitted", SUBMITTED_AT, false, false));
        Assignment late = new Assignment(2L, "지각", SUBMITTED_AT, null, UPLOAD,
                new Submission("submitted", SUBMITTED_AT, true, false));
        Assignment graded = new Assignment(3L, "채점됨", SUBMITTED_AT, null, UPLOAD,
                new Submission("graded", SUBMITTED_AT, false, false));
        Assignment excused = new Assignment(4L, "면제", SUBMITTED_AT, null, UPLOAD,
                new Submission("unsubmitted", null, false, true));

        assertTrue(AssignmentRules.isDone(submitted));
        assertTrue(AssignmentRules.isDone(late));
        assertTrue(AssignmentRules.isDone(graded));
        assertTrue(AssignmentRules.isDone(excused));
    }

    @Test
    public void isDone_returnsFalseForMissingAndNoSubmissionAssignments() {
        Assignment missing = new Assignment(1L, "미제출", SUBMITTED_AT, null, UPLOAD,
                Submission.NONE);
        Assignment noneType = new Assignment(2L, "제출 없음", SUBMITTED_AT, null,
                Collections.singletonList("none"), Submission.NONE);
        Assignment notGradedType = new Assignment(3L, "미채점", SUBMITTED_AT, null,
                Collections.singletonList("not_graded"), Submission.NONE);
        Assignment bothNoSubmissionTypes = new Assignment(4L, "둘 다", SUBMITTED_AT, null,
                Arrays.asList("none", "not_graded"), Submission.NONE);

        assertFalse(AssignmentRules.isDone(missing));
        assertFalse(AssignmentRules.isDone(noneType));
        assertFalse(AssignmentRules.isDone(notGradedType));
        assertFalse(AssignmentRules.isDone(bothNoSubmissionTypes));
    }

    @Test
    public void chipsForDay_showsAllSeparateWhenSpaceIsEnoughOrExact() {
        Chips plenty = AssignmentRules.chipsForDay(2, 0, 4);
        assertEquals(2, plenty.separateCount());
        assertEquals(0, plenty.combinedCount());
        assertEquals(0, plenty.firstLevel());
        assertFalse(plenty.coversBar());

        Chips exact = AssignmentRules.chipsForDay(2, 1, 3);
        assertEquals(2, exact.separateCount());
        assertEquals(0, exact.combinedCount());
        assertEquals(1, exact.firstLevel());
        assertFalse(exact.coversBar());
    }

    @Test
    public void chipsForDay_combinesOverflowIntoSingleChipAtLastFreeLevel() {
        Chips overflowByOne = AssignmentRules.chipsForDay(3, 1, 3);
        assertEquals(1, overflowByOne.separateCount());
        assertEquals(2, overflowByOne.combinedCount());
        assertEquals(1, overflowByOne.firstLevel());
        assertFalse(overflowByOne.coversBar());

        Chips singleFreeLevel = AssignmentRules.chipsForDay(2, 2, 3);
        assertEquals(0, singleFreeLevel.separateCount());
        assertEquals(2, singleFreeLevel.combinedCount());
        assertEquals(2, singleFreeLevel.firstLevel());
        assertFalse(singleFreeLevel.coversBar());
    }

    @Test
    public void chipsForDay_coversLastBarLevelWhenNoFreeLevelsOrUsedExceedsMax() {
        Chips full = AssignmentRules.chipsForDay(3, 3, 3);
        assertEquals(0, full.separateCount());
        assertEquals(3, full.combinedCount());
        assertEquals(2, full.firstLevel());
        assertTrue(full.coversBar());

        Chips exceeded = AssignmentRules.chipsForDay(3, 5, 3);
        assertEquals(0, exceeded.separateCount());
        assertEquals(3, exceeded.combinedCount());
        assertEquals(2, exceeded.firstLevel());
        assertTrue(exceeded.coversBar());
    }

    @Test
    public void chipsForDay_treatsZeroOrNegativeMaxLevelsAsOne() {
        Chips zeroMaxSingleDue = AssignmentRules.chipsForDay(1, 0, 0);
        assertEquals(1, zeroMaxSingleDue.separateCount());
        assertEquals(0, zeroMaxSingleDue.combinedCount());
        assertEquals(0, zeroMaxSingleDue.firstLevel());
        assertFalse(zeroMaxSingleDue.coversBar());

        Chips zeroMaxMultipleDue = AssignmentRules.chipsForDay(3, 0, 0);
        assertEquals(0, zeroMaxMultipleDue.separateCount());
        assertEquals(3, zeroMaxMultipleDue.combinedCount());
        assertEquals(0, zeroMaxMultipleDue.firstLevel());
        assertFalse(zeroMaxMultipleDue.coversBar());

        Chips negativeMaxCoveringBar = AssignmentRules.chipsForDay(2, 1, -3);
        assertEquals(0, negativeMaxCoveringBar.separateCount());
        assertEquals(2, negativeMaxCoveringBar.combinedCount());
        assertEquals(0, negativeMaxCoveringBar.firstLevel());
        assertTrue(negativeMaxCoveringBar.coversBar());
    }

    @Test
    public void chipsForDay_returnsNoChipsWhenDueCountIsZero() {
        for (int[] caseParams : new int[][]{{0, 3}, {3, 3}, {5, 3}, {0, 0}, {2, -1}}) {
            Chips chips = AssignmentRules.chipsForDay(0, caseParams[0], caseParams[1]);
            assertEquals(0, chips.separateCount());
            assertEquals(0, chips.combinedCount());
            assertFalse(chips.coversBar());
        }
    }

    @Test
    public void chipsForDay_preservesTotalAndLevelBoundsAcrossCombinations() {
        for (int maxLevels = -2; maxLevels <= 5; maxLevels++) {
            int effectiveMax = Math.max(1, maxLevels);
            for (int usedLevels = 0; usedLevels <= 6; usedLevels++) {
                for (int dueCount = 0; dueCount <= 8; dueCount++) {
                    Chips chips = AssignmentRules.chipsForDay(dueCount, usedLevels, maxLevels);
                    String label = "due=" + dueCount + ", used=" + usedLevels + ", max=" + maxLevels;

                    assertEquals(label, dueCount, chips.separateCount() + chips.combinedCount());
                    int totalChips = chips.separateCount() + (chips.combinedCount() > 0 ? 1 : 0);
                    if (dueCount == 0) {
                        assertEquals(label, 0, totalChips);
                        assertFalse(label, chips.coversBar());
                    } else {
                        assertTrue(label, totalChips >= 1);
                        assertTrue(label, totalChips <= effectiveMax);
                        assertTrue(label, chips.firstLevel() >= 0);
                        assertTrue(label, chips.firstLevel() + totalChips <= effectiveMax);
                    }
                }
            }
        }
    }

    private static CourseAssignment missingItem(long courseId, String courseName,
                                                long assignmentId, Long dueAt) {
        return item(courseId, courseName, assignmentId, dueAt, UPLOAD, Submission.NONE);
    }

    private static CourseAssignment item(long courseId, String courseName, long assignmentId,
                                         Long dueAt, List<String> submissionTypes,
                                         Submission submission) {
        Assignment assignment = new Assignment(
                assignmentId, "과제 " + assignmentId, dueAt, null, submissionTypes, submission);
        return new CourseAssignment(courseId, courseName, assignment);
    }

    private static List<Long> idsOf(List<CourseAssignment> items) {
        assertNotNull(items);
        List<Long> ids = new ArrayList<>();
        for (CourseAssignment item : items) {
            ids.add(item.assignment().id());
        }
        return ids;
    }
}
