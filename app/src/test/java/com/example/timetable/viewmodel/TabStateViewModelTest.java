package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.dto.Grade;
import com.example.timetable.entity.Course;
import com.example.timetable.repository.FakeCourseRepository;
import com.example.timetable.repository.FakeScheduleRepository;
import com.example.timetable.utils.CalendarMonth;

import org.junit.Rule;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TabStateViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private static Course sampleCourse(Long id, String title) {
        return new Course(
                id,
                CourseViewModel.DEFAULT_SEMESTER,
                title,
                "김교수",
                "공학관 101",
                3,
                true,
                false,
                Grade.A_PLUS,
                Collections.emptyList()
        );
    }

    private static CalendarMonth currentCalendarMonth() {
        Calendar today = Calendar.getInstance();
        return new CalendarMonth(today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1);
    }

    @Test
    public void courseViewModel_selectedSemester_defaultsToDefaultSemester() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());

        CourseViewModel viewModel = new CourseViewModel(repository);

        assertEquals(CourseViewModel.DEFAULT_SEMESTER, viewModel.getSelectedSemester());
    }

    @Test
    public void courseViewModel_selectedSemester_retainsUpdatedSemester() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());

        CourseViewModel viewModel = new CourseViewModel(repository);
        viewModel.setSelectedSemester("2학년 2학기");
        viewModel.setSelectedSemester("3학년 1학기");

        assertEquals("3학년 1학기", viewModel.getSelectedSemester());
    }

    @Test
    public void courseViewModel_selectedSemester_persistsAcrossServerRefetch() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "자료구조"))));

        CourseViewModel viewModel = new CourseViewModel(repository);
        viewModel.setSelectedSemester("4학년 2학기");
        viewModel.fetchCoursesFromServer();

        assertEquals("4학년 2학기", viewModel.getSelectedSemester());
    }

    @Test
    public void courseViewModel_setSelectedSemesterWithNull_ignoresNullAndKeepsPreviousValue() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());

        CourseViewModel viewModel = new CourseViewModel(repository);
        viewModel.setSelectedSemester("2학년 1학기");
        viewModel.setSelectedSemester(null);

        assertEquals("2학년 1학기", viewModel.getSelectedSemester());
    }

    @Test
    public void courseViewModel_getCourseById_returnsMatchingCourseWhenPresent() {
        FakeCourseRepository repository = new FakeCourseRepository();
        Course first = sampleCourse(1L, "알고리즘");
        Course second = sampleCourse(2L, "운영체제");
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(first, second)));

        CourseViewModel viewModel = new CourseViewModel(repository);

        Course found = viewModel.getCourseById(2L);
        assertNotNull(found);
        assertEquals(Long.valueOf(2L), found.getId());
        assertEquals("운영체제", found.getTitle());
    }

    @Test
    public void courseViewModel_getCourseById_returnsNullWhenIdDoesNotExistOrListIsEmpty() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));

        CourseViewModel viewModel = new CourseViewModel(repository);

        assertNull(viewModel.getCourseById(999L));

        viewModel.setAllCourses(new ArrayList<>());
        assertNull(viewModel.getCourseById(1L));
    }

    @Test
    public void courseViewModel_getCourseById_returnsNullWhenIdOrCourseListIsNull() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));

        CourseViewModel viewModel = new CourseViewModel(repository);

        assertNull(viewModel.getCourseById(null));

        viewModel.setAllCourses(null);
        assertNull(viewModel.getCourseById(1L));
    }

    @Test
    public void scheduleViewModel_displayedMonth_defaultsToCurrentMonth() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());

        // 월 경계(말일 자정)에 실행되더라도 생성 전후 현재 달과 일치하는지 확인한다.
        CalendarMonth before = currentCalendarMonth();
        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        CalendarMonth after = currentCalendarMonth();

        CalendarMonth actual = viewModel.getDisplayedMonth();
        assertNotNull(actual);
        assertTrue(actual.equals(before) || actual.equals(after));
    }

    @Test
    public void scheduleViewModel_displayedMonth_retainsUpdatedMonth() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        CalendarMonth target = new CalendarMonth(2027, 8);
        viewModel.setDisplayedMonth(target);

        assertEquals(target, viewModel.getDisplayedMonth());
    }

    @Test
    public void scheduleViewModel_displayedMonth_retainsYearBoundaryTransitionAndPersistsAcrossRefetch() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());
        repository.enqueueFetchSuccess(new ArrayList<>());

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        CalendarMonth nextYearJanuary = new CalendarMonth(2026, 12).next();
        viewModel.setDisplayedMonth(nextYearJanuary);
        viewModel.getSchedulesFromServer();

        assertEquals(new CalendarMonth(2027, 1), viewModel.getDisplayedMonth());
    }

    @Test
    public void scheduleViewModel_setDisplayedMonthWithNull_ignoresNullAndKeepsPreviousValue() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        CalendarMonth selected = new CalendarMonth(2025, 11);
        viewModel.setDisplayedMonth(selected);
        viewModel.setDisplayedMonth(null);

        assertEquals(selected, viewModel.getDisplayedMonth());
    }
}
