package com.example.timetable.utils;

import com.example.timetable.entity.Course;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class DaySheetRulesTest {

    @Test
    public void title_formatsMonthDayAndKoreanWeekday() {
        assertEquals("12월 14일 (월)", DaySheetRules.title(new CalendarDate(2026, 12, 14)));
        assertEquals("12월 20일 (일)", DaySheetRules.title(new CalendarDate(2026, 12, 20)));
        assertEquals("1월 1일 (목)", DaySheetRules.title(new CalendarDate(2026, 1, 1)));
    }

    @Test
    public void subtitle_withSemesterAndLoadedCourses_includesSemesterAndCounts() {
        assertEquals("2학년 2학기 · 수업 3개 · 일정 2개",
                DaySheetRules.subtitle("2학년 2학기", 3, 2, true));
        assertEquals("2학년 2학기 · 수업 0개 · 일정 1개",
                DaySheetRules.subtitle("2학년 2학기", 0, 1, true));
    }

    @Test
    public void subtitle_withoutSemester_omitsSemesterPrefix() {
        assertEquals("수업 0개 · 일정 2개", DaySheetRules.subtitle(null, 0, 2, true));
        assertEquals("수업 0개 · 일정 0개", DaySheetRules.subtitle(null, 0, 0, true));
    }

    @Test
    public void subtitle_whileCoursesLoading_showsLoadingMessageInsteadOfClassCount() {
        assertEquals("2학년 2학기 · 수업 불러오는 중 · 일정 2개",
                DaySheetRules.subtitle("2학년 2학기", 3, 2, false));
        assertEquals("수업 불러오는 중 · 일정 1개",
                DaySheetRules.subtitle(null, 0, 1, false));
    }

    @Test
    public void showsEmptyState_emptyTimelineAndBothLoaded_returnsTrue() {
        assertTrue(DaySheetRules.showsEmptyState(true, Boolean.TRUE, Boolean.TRUE));
    }

    @Test
    public void showsEmptyState_notEmptyOrUnloadedOrNull_returnsFalse() {
        assertFalse(DaySheetRules.showsEmptyState(false, Boolean.TRUE, Boolean.TRUE));
        assertFalse(DaySheetRules.showsEmptyState(true, Boolean.FALSE, Boolean.TRUE));
        assertFalse(DaySheetRules.showsEmptyState(true, Boolean.TRUE, Boolean.FALSE));
        assertFalse(DaySheetRules.showsEmptyState(true, null, Boolean.TRUE));
        assertFalse(DaySheetRules.showsEmptyState(true, Boolean.TRUE, null));
        assertFalse(DaySheetRules.showsEmptyState(true, null, null));
    }

    @Test
    public void showsNoPeriodNotice_nullSemesterWithAtLeastOneCourse_returnsTrue() {
        List<Course> courses = Collections.singletonList(course(1L, "2026-1학기", "자료구조"));
        assertTrue(DaySheetRules.showsNoPeriodNotice(null, courses));
    }

    @Test
    public void showsNoPeriodNotice_withSemesterOrEmptyOrNullCourses_returnsFalse() {
        List<Course> courses = Collections.singletonList(course(1L, "2026-1학기", "자료구조"));
        assertFalse(DaySheetRules.showsNoPeriodNotice("2026-1학기", courses));
        assertFalse(DaySheetRules.showsNoPeriodNotice(null, Collections.<Course>emptyList()));
        assertFalse(DaySheetRules.showsNoPeriodNotice(null, null));
    }

    @Test
    public void blockDescription_classAndSchedule_formatsKindTitleAndDetail() {
        DayTimeline.Entry classEntry = entry(
                DayTimeline.Entry.Kind.CLASS, "자료구조", "3~4교시 11:30~13:20 · 공학관 301");
        DayTimeline.Entry scheduleEntry = entry(
                DayTimeline.Entry.Kind.SCHEDULE, "팀 회의", "14:00~15:30");

        assertEquals("수업, 자료구조, 3~4교시 11:30~13:20 · 공학관 301",
                DaySheetRules.blockDescription(classEntry));
        assertEquals("일정, 팀 회의, 14:00~15:30",
                DaySheetRules.blockDescription(scheduleEntry));
    }

    @Test
    public void blockDescription_emptyOrNullDetail_omitsDetailPart() {
        DayTimeline.Entry classEntry = entry(DayTimeline.Entry.Kind.CLASS, "자료구조", null);
        DayTimeline.Entry scheduleEntry = entry(DayTimeline.Entry.Kind.SCHEDULE, "팀 회의", "");

        assertEquals("수업, 자료구조", DaySheetRules.blockDescription(classEntry));
        assertEquals("일정, 팀 회의", DaySheetRules.blockDescription(scheduleEntry));
    }

    @Test
    public void blockFullText_joinsTitleAndDetailWithNewlineOrReturnsTitleOnly() {
        assertEquals("자료구조\n3~4교시 11:30~13:20 · 공학관 301",
                DaySheetRules.blockFullText(entry(
                        DayTimeline.Entry.Kind.CLASS, "자료구조", "3~4교시 11:30~13:20 · 공학관 301")));
        assertEquals("자료구조",
                DaySheetRules.blockFullText(entry(DayTimeline.Entry.Kind.CLASS, "자료구조", null)));
        assertEquals("팀 회의",
                DaySheetRules.blockFullText(entry(DayTimeline.Entry.Kind.SCHEDULE, "팀 회의", "")));
        assertEquals("",
                DaySheetRules.blockFullText(entry(DayTimeline.Entry.Kind.SCHEDULE, null, null)));
    }

    @Test
    public void coursesOf_matchingSemesterOnly_skipsOtherNullSemesterAndNullCourse() {
        Course first = course(1L, "2026-1학기", "자료구조");
        Course other = course(2L, "2026-2학기", "운영체제");
        Course noSemester = course(3L, null, "미분류");
        Course second = course(4L, "2026-1학기", "알고리즘");

        List<Course> filtered = DaySheetRules.coursesOf(
                "2026-1학기", Arrays.asList(first, other, noSemester, null, second));

        assertEquals(2, filtered.size());
        assertSame(first, filtered.get(0));
        assertSame(second, filtered.get(1));
    }

    @Test
    public void coursesOf_nullSemesterOrNullList_returnsEmptyList() {
        List<Course> withNullSemester = Collections.singletonList(course(1L, null, "미분류"));

        assertTrue(DaySheetRules.coursesOf(null, withNullSemester).isEmpty());
        assertTrue(DaySheetRules.coursesOf("2026-1학기", null).isEmpty());
    }

    private static Course course(Long id, String semester, String title) {
        return new Course(id, semester, title, "", "", 3, true, false, null, null);
    }

    private static DayTimeline.Entry entry(DayTimeline.Entry.Kind kind, String title, String detail) {
        return new DayTimeline.Entry(kind, 1L, title, detail, 9 * 60, 10 * 60, false, false, false, null);
    }
}
