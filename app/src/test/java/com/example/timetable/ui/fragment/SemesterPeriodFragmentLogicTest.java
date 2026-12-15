package com.example.timetable.ui.fragment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.timetable.entity.Course;
import com.example.timetable.utils.CalendarDate;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class SemesterPeriodFragmentLogicTest {

    private static final List<String> ORDER = Arrays.asList(
            "1학년 1학기", "1학년 2학기", "2학년 1학기", "2학년 2학기"
    );

    private static Course courseIn(String semester) {
        Course course = new Course();
        course.setSemester(semester);
        return course;
    }

    private static CalendarDate date(int year, int month, int day) {
        return new CalendarDate(year, month, day);
    }

    // ============================ semestersWithCourses ============================

    @Test
    public void semestersWithCourses_returnsOnlySemestersWithCoursesInOrder() {
        List<Course> courses = Arrays.asList(
                courseIn("2학년 1학기"),
                courseIn("1학년 1학기")
        );

        List<String> result = SemesterPeriodFragment.semestersWithCourses(courses, ORDER);

        assertEquals(Arrays.asList("1학년 1학기", "2학년 1학기"), result);
    }

    @Test
    public void semestersWithCourses_duplicateSemesters_areDeduplicated() {
        List<Course> courses = Arrays.asList(
                courseIn("1학년 2학기"),
                courseIn("1학년 1학기"),
                courseIn("1학년 2학기"),
                courseIn("1학년 1학기")
        );

        List<String> result = SemesterPeriodFragment.semestersWithCourses(courses, ORDER);

        assertEquals(Arrays.asList("1학년 1학기", "1학년 2학기"), result);
    }

    @Test
    public void semestersWithCourses_outOfOrderSemesters_appendedInFirstSeenOrder() {
        List<Course> courses = Arrays.asList(
                courseIn("계절학기 B"),
                courseIn("2학년 1학기"),
                courseIn("계절학기 A"),
                courseIn("계절학기 B"),
                courseIn("1학년 1학기")
        );

        List<String> result = SemesterPeriodFragment.semestersWithCourses(courses, ORDER);

        assertEquals(
                Arrays.asList("1학년 1학기", "2학년 1학기", "계절학기 B", "계절학기 A"),
                result
        );
    }

    @Test
    public void semestersWithCourses_emptyCourses_returnsEmptyList() {
        List<String> result = SemesterPeriodFragment.semestersWithCourses(
                Collections.emptyList(), ORDER);

        assertTrue(result.isEmpty());
    }

    @Test
    public void semestersWithCourses_emptyOrder_returnsSemestersInFirstSeenOrder() {
        List<Course> courses = Arrays.asList(
                courseIn("2학년 1학기"),
                courseIn("1학년 1학기"),
                courseIn("2학년 1학기")
        );

        List<String> result = SemesterPeriodFragment.semestersWithCourses(
                courses, Collections.emptyList());

        assertEquals(Arrays.asList("2학년 1학기", "1학년 1학기"), result);
    }

    @Test
    public void semestersWithCourses_nullCoursesOrNullEntries_areIgnored() {
        assertTrue(SemesterPeriodFragment.semestersWithCourses(null, ORDER).isEmpty());

        List<Course> courses = Arrays.asList(
                null,
                courseIn(null),
                courseIn("1학년 2학기")
        );
        List<String> result = SemesterPeriodFragment.semestersWithCourses(courses, ORDER);

        assertEquals(Collections.singletonList("1학년 2학기"), result);
    }

    // ============================ initialPickerDate ============================

    @Test
    public void initialPickerDate_draftSavedTodayAllPresent_returnsDraft() {
        CalendarDate draft = date(2026, 3, 10);
        CalendarDate saved = date(2026, 3, 2);
        CalendarDate today = date(2026, 12, 15);

        assertEquals(draft, SemesterPeriodFragment.initialPickerDate(draft, saved, today));
    }

    @Test
    public void initialPickerDate_draftPresentAndSavedNull_returnsDraft() {
        CalendarDate draft = date(2026, 3, 10);
        CalendarDate today = date(2026, 12, 15);

        assertEquals(draft, SemesterPeriodFragment.initialPickerDate(draft, null, today));
    }

    @Test
    public void initialPickerDate_draftNullAndSavedPresent_returnsSaved() {
        CalendarDate saved = date(2026, 3, 2);
        CalendarDate today = date(2026, 12, 15);

        assertEquals(saved, SemesterPeriodFragment.initialPickerDate(null, saved, today));
    }

    @Test
    public void initialPickerDate_draftAndSavedNull_returnsToday() {
        CalendarDate today = date(2026, 12, 15);

        assertEquals(today, SemesterPeriodFragment.initialPickerDate(null, null, today));
    }

    @Test
    public void initialPickerDate_allNull_returnsNull() {
        assertNull(SemesterPeriodFragment.initialPickerDate(null, null, null));
    }
}
