package com.example.timetable.utils;

import com.example.timetable.lms.AssignmentRules;
import com.example.timetable.lms.AssignmentRules.Chips;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsTime;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DayDeadlineTextTest {

    private static final List<String> UPLOAD = Collections.singletonList("online_upload");

    @Test
    public void maxLevels_fitsExactHeightWithoutTrailingSpacingBelowLastBar() {
        float barTop = 20f;
        float barHeight = 16f;
        float barSpacing = 4f;

        // 3층은 마지막 막대 아래 간격(4)을 빼고 20 + 16*3 + 4*2 = 76이면 들어간다.
        assertEquals(1, CalendarBarLayout.maxLevels(36f, barTop, barHeight, barSpacing));
        assertEquals(2, CalendarBarLayout.maxLevels(56f, barTop, barHeight, barSpacing));
        assertEquals(3, CalendarBarLayout.maxLevels(76f, barTop, barHeight, barSpacing));
        assertEquals(3, CalendarBarLayout.maxLevels(79f, barTop, barHeight, barSpacing));
    }

    @Test
    public void maxLevels_returnsOneLessWhenHeightIsSlightlyShort() {
        float barTop = 20f;
        float barHeight = 16f;
        float barSpacing = 4f;

        assertEquals(1, CalendarBarLayout.maxLevels(55.5f, barTop, barHeight, barSpacing));
        assertEquals(2, CalendarBarLayout.maxLevels(75.5f, barTop, barHeight, barSpacing));
    }

    @Test
    public void maxLevels_returnsOneForVeryLowCell() {
        float barTop = 20f;
        float barHeight = 16f;
        float barSpacing = 4f;

        assertEquals(1, CalendarBarLayout.maxLevels(25f, barTop, barHeight, barSpacing));
        assertEquals(1, CalendarBarLayout.maxLevels(20f, barTop, barHeight, barSpacing));
        assertEquals(1, CalendarBarLayout.maxLevels(0f, barTop, barHeight, barSpacing));
    }

    @Test
    public void combinedChip_usesOtherPrefixWhenSeparateChipsAreShownTogether() {
        Chips withOneSeparate = AssignmentRules.chipsForDay(3, 0, 2);
        assertEquals("외 2개", AssignmentText.combinedChip(withOneSeparate));

        Chips withTwoSeparate = AssignmentRules.chipsForDay(5, 0, 3);
        assertEquals("외 3개", AssignmentText.combinedChip(withTwoSeparate));
    }

    @Test
    public void combinedChip_usesDeadlinePrefixWhenOnlyCombinedChipIsShown() {
        Chips onlyCombinedInFreeLevel = AssignmentRules.chipsForDay(3, 1, 2);
        assertEquals("마감 3개", AssignmentText.combinedChip(onlyCombinedInFreeLevel));

        Chips onlyCombinedCoveringBar = AssignmentRules.chipsForDay(3, 2, 2);
        assertEquals("마감 3개", AssignmentText.combinedChip(onlyCombinedCoveringBar));
    }

    @Test
    public void deadlineLine_formatsMissingUpcomingOverdueAndOtherStatuses() throws Exception {
        long dueAt = LmsTime.parse("2026-12-24T14:59:00Z");
        CourseAssignment missing = new CourseAssignment(1L, "자료구조",
                new Assignment(10L, "실습 보고서", dueAt, null, UPLOAD, Submission.NONE));

        assertEquals("23:59 마감 · 자료구조 · 실습 보고서 · 미제출",
                DaySheetRules.deadlineLine(missing, dueAt - 60_000L));
        assertEquals("23:59 마감 · 자료구조 · 실습 보고서 · 미제출(마감 지남)",
                DaySheetRules.deadlineLine(missing, dueAt));
        assertEquals("23:59 마감 · 자료구조 · 실습 보고서 · 미제출(마감 지남)",
                DaySheetRules.deadlineLine(missing, dueAt + 60_000L));

        long midnightDue = LmsTime.parse("2026-12-24T15:00:00Z");
        CourseAssignment submitted = new CourseAssignment(2L, "운영체제",
                new Assignment(11L, "퀴즈", midnightDue, null, UPLOAD,
                        new Submission("submitted", midnightDue - 10_000L, false, false)));
        assertEquals("00:00 마감 · 운영체제 · 퀴즈 · 제출",
                DaySheetRules.deadlineLine(submitted, midnightDue + 60_000L));
    }

    @Test
    public void subtitle_matchesOriginalWhenNoDeadlinesAndAppendsCountWhenPresent() {
        assertEquals(
                DaySheetRules.subtitle("2학년 2학기", 3, 2, true),
                DaySheetRules.subtitle("2학년 2학기", 3, 2, true, 0));
        assertEquals(
                DaySheetRules.subtitle(null, 0, 1, false),
                DaySheetRules.subtitle(null, 0, 1, false, 0));

        assertEquals("2학년 2학기 · 수업 3개 · 일정 2개 · 마감 1개",
                DaySheetRules.subtitle("2학년 2학기", 3, 2, true, 1));
        assertEquals("수업 불러오는 중 · 일정 0개 · 마감 3개",
                DaySheetRules.subtitle(null, 0, 0, false, 3));
    }

    @Test
    public void showsEmptyState_isAlwaysFalseWhenDeadlinesExist() {
        Boolean[] loadedStates = {null, Boolean.FALSE, Boolean.TRUE};
        for (boolean timelineEmpty : new boolean[]{true, false}) {
            for (Boolean coursesLoaded : loadedStates) {
                for (Boolean schedulesLoaded : loadedStates) {
                    assertFalse(DaySheetRules.showsEmptyState(
                            timelineEmpty, coursesLoaded, schedulesLoaded, 1));
                    assertFalse(DaySheetRules.showsEmptyState(
                            timelineEmpty, coursesLoaded, schedulesLoaded, 4));
                }
            }
        }

        assertTrue(DaySheetRules.showsEmptyState(true, Boolean.TRUE, Boolean.TRUE, 0));
        assertFalse(DaySheetRules.showsEmptyState(false, Boolean.TRUE, Boolean.TRUE, 0));
        assertFalse(DaySheetRules.showsEmptyState(true, null, Boolean.TRUE, 0));
        assertFalse(DaySheetRules.showsEmptyState(true, Boolean.TRUE, Boolean.FALSE, 0));
    }

    @Test
    public void showsTimeline_isFalseOnlyWhenConfirmedEmptyAndTrueWhenNotLoadedYet() {
        assertFalse(DaySheetRules.showsTimeline(true, Boolean.TRUE, Boolean.TRUE));

        assertTrue(DaySheetRules.showsTimeline(true, null, Boolean.TRUE));
        assertTrue(DaySheetRules.showsTimeline(true, Boolean.TRUE, null));
        assertTrue(DaySheetRules.showsTimeline(true, null, null));
        assertTrue(DaySheetRules.showsTimeline(true, Boolean.FALSE, Boolean.TRUE));
        assertTrue(DaySheetRules.showsTimeline(true, Boolean.TRUE, Boolean.FALSE));
        assertTrue(DaySheetRules.showsTimeline(true, Boolean.FALSE, Boolean.FALSE));
        assertTrue(DaySheetRules.showsTimeline(true, null, Boolean.FALSE));
        assertTrue(DaySheetRules.showsTimeline(true, Boolean.FALSE, null));

        assertTrue(DaySheetRules.showsTimeline(false, Boolean.TRUE, Boolean.TRUE));
        assertTrue(DaySheetRules.showsTimeline(false, null, null));
        assertTrue(DaySheetRules.showsTimeline(false, Boolean.FALSE, Boolean.FALSE));
    }
}
