package com.example.timetable.utils;

import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class DailyClassFinderTest {

    private static final String SPRING_2026 = "2026-1학기";
    private static final String SUMMER_2026 = "2026-여름학기";

    @Test
    public void classesOn_withinSemesterPeriod_returnsOnlyMatchingWeekdayClasses() {
        // 2026-03-09는 월요일(0) ~ 2026-03-13은 금요일(4)
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        List<Course> courses = Arrays.asList(
                course(1L, SPRING_2026, "월요일 수업", "101", false, new CourseTime(0, 1, 1)),
                course(2L, SPRING_2026, "화요일 수업", "102", false, new CourseTime(1, 1, 1)),
                course(3L, SPRING_2026, "수요일 수업", "103", false, new CourseTime(2, 1, 1)),
                course(4L, SPRING_2026, "목요일 수업", "104", false, new CourseTime(3, 1, 1)),
                course(5L, SPRING_2026, "금요일 수업", "105", false, new CourseTime(4, 1, 1)));

        String[] expectedTitles = {"월요일 수업", "화요일 수업", "수요일 수업", "목요일 수업", "금요일 수업"};
        for (int offset = 0; offset < 5; offset++) {
            CalendarDate date = new CalendarDate(2026, 3, 9 + offset);
            List<DailyClassFinder.ClassBlock> blocks = DailyClassFinder.classesOn(
                    date, courses, periods, PeriodTimeSettings.DEFAULT);

            assertEquals(1, blocks.size());
            assertEquals(expectedTitles[offset], blocks.get(0).title);
        }
    }

    @Test
    public void classesOn_atSemesterBoundaries_includesStartAndEndDaysAndExcludesDayBeforeAndAfter() {
        // 2026-03-02(월) 하루 전, 2026-03-03(화) 개강일, 2026-06-18(목) 종강일, 2026-06-19(금) 하루 뒤
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 3, 2026, 6, 18));
        Course course = course(1L, SPRING_2026, "자료구조", "301", false,
                new CourseTime(0, 1, 1),
                new CourseTime(1, 2, 1),
                new CourseTime(3, 3, 1),
                new CourseTime(4, 4, 1));
        List<Course> courses = Collections.singletonList(course);

        assertTrue(DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 2), courses, periods, PeriodTimeSettings.DEFAULT).isEmpty());
        assertEquals(1, DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 3), courses, periods, PeriodTimeSettings.DEFAULT).size());
        assertEquals(1, DailyClassFinder.classesOn(
                new CalendarDate(2026, 6, 18), courses, periods, PeriodTimeSettings.DEFAULT).size());
        assertTrue(DailyClassFinder.classesOn(
                new CalendarDate(2026, 6, 19), courses, periods, PeriodTimeSettings.DEFAULT).isEmpty());
    }

    @Test
    public void classesOn_whenSemesterHasNoPeriodConfigured_excludesItsCourses() {
        Map<String, SemesterPeriod> periods = new HashMap<>();
        periods.put(SPRING_2026, null);
        periods.put(SUMMER_2026, period(2026, 6, 1, 2026, 7, 31));
        List<Course> courses = Arrays.asList(
                course(1L, SPRING_2026, "기간 미설정", "101", false, new CourseTime(0, 1, 1)),
                course(2L, "2026-2학기", "맵에 없는 학기", "102", false, new CourseTime(0, 1, 1)),
                course(3L, SUMMER_2026, "여름 특강", "103", false, new CourseTime(0, 2, 1)));

        List<DailyClassFinder.ClassBlock> blocks = DailyClassFinder.classesOn(
                new CalendarDate(2026, 6, 8), courses, periods, PeriodTimeSettings.DEFAULT);

        assertEquals(1, blocks.size());
        assertEquals("여름 특강", blocks.get(0).title);
    }

    @Test
    public void classesOn_excludesOnlineCoursesAndCoursesWithoutTimes() {
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        List<Course> courses = Arrays.asList(
                course(1L, SPRING_2026, "온라인 과목", "", true, new CourseTime(0, 1, 1)),
                new Course(2L, SPRING_2026, "시간 null", "", "101", 3, true, false, null, null),
                new Course(3L, SPRING_2026, "시간 빈 목록", "", "102", 3, true, false, null, Collections.<CourseTime>emptyList()),
                course(4L, SPRING_2026, "오프라인 과목", "201", false, new CourseTime(0, 2, 1)));

        List<DailyClassFinder.ClassBlock> blocks = DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 9), courses, periods, PeriodTimeSettings.DEFAULT);

        assertEquals(1, blocks.size());
        assertEquals("오프라인 과목", blocks.get(0).title);
    }

    @Test
    public void classesOn_mergesOverlappingAndAdjacentPeriodsAndKeepsNonAdjacentSeparate() {
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        Course overlapping = course(1L, SPRING_2026, "겹침 합치기", "301", false,
                new CourseTime(0, 4, 1),
                new CourseTime(0, 3, 3));
        Course adjacentAndGap = course(2L, SPRING_2026, "인접과 분리", "302", false,
                new CourseTime(0, 1, 1),
                new CourseTime(0, 2, 1),
                new CourseTime(0, 5, 1));

        List<DailyClassFinder.ClassBlock> mergedOnly = DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 9), Collections.singletonList(overlapping),
                periods, PeriodTimeSettings.DEFAULT);

        assertEquals(1, mergedOnly.size());
        assertEquals(3, mergedOnly.get(0).startPeriod);
        assertEquals(5, mergedOnly.get(0).endPeriod);
        assertEquals("3~5교시 11:30~14:20", mergedOnly.get(0).label());

        List<DailyClassFinder.ClassBlock> splitBlocks = DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 9), Collections.singletonList(adjacentAndGap),
                periods, PeriodTimeSettings.DEFAULT);

        assertEquals(2, splitBlocks.size());
        assertEquals(1, splitBlocks.get(0).startPeriod);
        assertEquals(2, splitBlocks.get(0).endPeriod);
        assertEquals(5, splitBlocks.get(1).startPeriod);
        assertEquals(5, splitBlocks.get(1).endPeriod);
    }

    @Test
    public void classesOn_withDefaultSettings_calculatesExactMinutesAndLabels() {
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        List<Course> courses = Arrays.asList(
                course(1L, SPRING_2026, "한 교시", "101", false, new CourseTime(0, 2, 1)),
                course(2L, SPRING_2026, "두 교시", "102", false, new CourseTime(0, 3, 2)));

        List<DailyClassFinder.ClassBlock> blocks = DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 9), courses, periods, PeriodTimeSettings.DEFAULT);

        assertEquals(2, blocks.size());
        assertEquals(10 * 60 + 30, blocks.get(0).startMinute);
        assertEquals(11 * 60 + 20, blocks.get(0).endMinute);
        assertEquals("2교시 10:30~11:20", blocks.get(0).label());

        assertEquals(11 * 60 + 30, blocks.get(1).startMinute);
        assertEquals(13 * 60 + 20, blocks.get(1).endMinute);
        assertEquals("3~4교시 11:30~13:20", blocks.get(1).label());
    }

    @Test
    public void classesOn_whenSettingsIsNull_usesDefaultPeriodTimeSettings() {
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        List<Course> courses = Collections.singletonList(
                course(1L, SPRING_2026, "운영체제", "401", false, new CourseTime(0, 2, 1)));

        List<DailyClassFinder.ClassBlock> withNull = DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 9), courses, periods, null);
        PeriodTimeSettings custom = new PeriodTimeSettings(9 * 60, 60, 15);
        List<DailyClassFinder.ClassBlock> withCustom = DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 9), courses, periods, custom);

        assertEquals(1, withNull.size());
        assertEquals(10 * 60 + 30, withNull.get(0).startMinute);
        assertEquals(11 * 60 + 20, withNull.get(0).endMinute);
        assertEquals("2교시 10:30~11:20", withNull.get(0).label());

        assertEquals(1, withCustom.size());
        assertEquals(10 * 60 + 15, withCustom.get(0).startMinute);
        assertEquals(11 * 60 + 15, withCustom.get(0).endMinute);
        assertEquals("2교시 10:15~11:15", withCustom.get(0).label());
    }

    @Test
    public void classesOn_whenMultipleSemestersOverlap_returnsClassesFromAllOverlappingSemesters() {
        Map<String, SemesterPeriod> periods = new HashMap<>();
        periods.put(SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        periods.put(SUMMER_2026, period(2026, 6, 1, 2026, 7, 31));
        List<Course> courses = Arrays.asList(
                course(1L, SPRING_2026, "정규 수업", "101", false, new CourseTime(0, 1, 1)),
                course(2L, SUMMER_2026, "계절 수업", "202", false, new CourseTime(0, 3, 1)));
        CalendarDate overlappingMonday = new CalendarDate(2026, 6, 8);

        List<DailyClassFinder.ClassBlock> blocks = DailyClassFinder.classesOn(
                overlappingMonday, courses, periods, PeriodTimeSettings.DEFAULT);

        assertEquals(2, blocks.size());
        assertEquals("정규 수업", blocks.get(0).title);
        assertEquals("계절 수업", blocks.get(1).title);
        assertEquals(SPRING_2026, DailyClassFinder.semesterOn(overlappingMonday, periods));
    }

    @Test
    public void classesOn_sortsByStartMinuteThenByTitleWithNullTitleLast() {
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        List<Course> courses = Arrays.asList(
                course(1L, SPRING_2026, "자료구조", "301", false, new CourseTime(0, 3, 1)),
                course(2L, SPRING_2026, "알고리즘", "302", false, new CourseTime(0, 2, 1)),
                course(3L, SPRING_2026, null, "303", false, new CourseTime(0, 2, 1)),
                course(4L, SPRING_2026, "네트워크", "304", false, new CourseTime(0, 2, 1)));

        List<DailyClassFinder.ClassBlock> blocks = DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 9), courses, periods, PeriodTimeSettings.DEFAULT);

        assertEquals(4, blocks.size());
        assertEquals("네트워크", blocks.get(0).title);
        assertEquals("알고리즘", blocks.get(1).title);
        assertNull(blocks.get(2).title);
        assertEquals("자료구조", blocks.get(3).title);
    }

    @Test
    public void classesOn_onWeekend_returnsEmptyList() {
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        Course weekdayCourse = course(1L, SPRING_2026, "평일 수업", "101", false,
                new CourseTime(0, 1, 1),
                new CourseTime(1, 1, 1),
                new CourseTime(2, 1, 1),
                new CourseTime(3, 1, 1),
                new CourseTime(4, 1, 1));
        List<Course> courses = Collections.singletonList(weekdayCourse);

        // 2026-03-07 토요일, 2026-03-08 일요일
        assertTrue(DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 7), courses, periods, PeriodTimeSettings.DEFAULT).isEmpty());
        assertTrue(DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 8), courses, periods, PeriodTimeSettings.DEFAULT).isEmpty());
    }

    @Test
    public void classesOn_withNullInputsOrOutOfRangePeriods_handlesSafelyWithoutThrowing() {
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        Course mixedPeriods = course(1L, SPRING_2026, "경계 교시", "101", false,
                null,
                new CourseTime(0, 0, 1),
                new CourseTime(0, 1, 0),
                new CourseTime(0, 11, 1),
                new CourseTime(0, 9, 3),
                new CourseTime(0, 10, 1));
        List<Course> courses = Collections.singletonList(mixedPeriods);

        assertTrue(DailyClassFinder.classesOn(null, courses, periods, null).isEmpty());
        assertTrue(DailyClassFinder.classesOn(new CalendarDate(2026, 3, 9), null, periods, null).isEmpty());
        assertTrue(DailyClassFinder.classesOn(new CalendarDate(2026, 3, 9), courses, null, null).isEmpty());
        assertNull(DailyClassFinder.semesterOn(new CalendarDate(2026, 3, 9), null));

        List<DailyClassFinder.ClassBlock> blocks = DailyClassFinder.classesOn(
                new CalendarDate(2026, 3, 9), courses, periods, PeriodTimeSettings.DEFAULT);

        assertEquals(1, blocks.size());
        assertEquals(10, blocks.get(0).startPeriod);
        assertEquals(10, blocks.get(0).endPeriod);
        assertEquals("10교시 18:30~19:20", blocks.get(0).label());
    }

    private static SemesterPeriod period(int startY, int startM, int startD, int endY, int endM, int endD) {
        return new SemesterPeriod(new CalendarDate(startY, startM, startD), new CalendarDate(endY, endM, endD));
    }

    private static Course course(Long id, String semester, String title, String room,
                                 boolean isOnline, CourseTime... times) {
        return new Course(id, semester, title, "", room, 3, true, isOnline, null, Arrays.asList(times));
    }
}
