package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.Grade;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.Schedule;
import com.example.timetable.network.ApiError;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.repository.FakeCourseRepository;
import com.example.timetable.repository.FakeScheduleRepository;
import com.example.timetable.repository.ScheduleRepository;

import org.junit.Rule;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class EmptyListViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    // 생성자 초기 조회 응답이 오기 전 상태를 검증하기 위해 조회 콜백을 보류한다.
    private static class DeferredFetchCourseRepository extends FakeCourseRepository {
        private CourseRepository.DataCallback<List<Course>> pendingFetchCallback;

        @Override
        public void fetchAllCourses(CourseRepository.DataCallback<List<Course>> callback) {
            pendingFetchCallback = callback;
        }

        void completeFetchSuccess(List<Course> courses) {
            CourseRepository.DataCallback<List<Course>> callback = pendingFetchCallback;
            pendingFetchCallback = null;
            callback.onSuccess(courses);
        }

        void completeFetchFailure(ApiError error) {
            CourseRepository.DataCallback<List<Course>> callback = pendingFetchCallback;
            pendingFetchCallback = null;
            callback.onFailure(error);
        }
    }

    private static class DeferredFetchScheduleRepository extends FakeScheduleRepository {
        private ScheduleRepository.DataCallback<List<Schedule>> pendingFetchCallback;

        @Override
        public void fetchSchedule(ScheduleRepository.DataCallback<List<Schedule>> callback) {
            pendingFetchCallback = callback;
        }

        void completeFetchSuccess(List<Schedule> schedules) {
            ScheduleRepository.DataCallback<List<Schedule>> callback = pendingFetchCallback;
            pendingFetchCallback = null;
            callback.onSuccess(schedules);
        }

        void completeFetchFailure(ApiError error) {
            ScheduleRepository.DataCallback<List<Schedule>> callback = pendingFetchCallback;
            pendingFetchCallback = null;
            callback.onFailure(error);
        }
    }

    private static Course sampleCourse(Long id, String title) {
        return new Course(
                id,
                "2026-1",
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

    private static CourseResponseDto sampleCourseDto(Long id, String title) {
        CourseResponseDto dto = new CourseResponseDto();
        dto.setId(id);
        dto.setSemester("2026-1");
        dto.setTitle(title);
        dto.setProfessor("김교수");
        dto.setRoom("공학관 101");
        dto.setCredit(3);
        dto.setMajor(true);
        dto.setOnline(false);
        dto.setGrade(Grade.A_PLUS);
        dto.setTimes(Collections.emptyList());
        return dto;
    }

    private static CourseCreateRequestDto sampleCourseRequest(String title) {
        return new CourseCreateRequestDto(
                "2026-1", title, "김교수", "공학관 101", false, 3, Collections.emptyList()
        );
    }

    private static Schedule sampleSchedule(Long id, String title) {
        return new Schedule(
                id,
                title,
                "메모",
                "2026-05-01T10:00:00",
                "2026-05-01T11:00:00"
        );
    }

    private static ScheduleResponseDto sampleScheduleDto(Long id, String title) {
        return new ScheduleResponseDto(
                id,
                title,
                "메모",
                "2026-05-01T10:00:00",
                "2026-05-01T11:00:00"
        );
    }

    private static ScheduleCreateRequestDto sampleScheduleRequest(String title) {
        return new ScheduleCreateRequestDto(
                title,
                "메모",
                "2026-05-01T10:00:00",
                "2026-05-01T11:00:00"
        );
    }

    @Test
    public void courseViewModel_hasLoaded_isInitiallyFalseAndBecomesTrueAfterFetchSuccess() {
        DeferredFetchCourseRepository repository = new DeferredFetchCourseRepository();
        CourseViewModel viewModel = new CourseViewModel(repository);

        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());

        repository.completeFetchSuccess(new ArrayList<>());

        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());
        assertNotNull(viewModel.getAllCourses().getValue());
        assertTrue(viewModel.getAllCourses().getValue().isEmpty());
    }

    @Test
    public void courseViewModel_hasLoaded_remainsFalseAfterFetchFailure() {
        DeferredFetchCourseRepository repository = new DeferredFetchCourseRepository();
        CourseViewModel viewModel = new CourseViewModel(repository);

        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());

        repository.completeFetchFailure(new ApiError(ApiError.CODE_NETWORK, "네트워크 오류"));

        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());
        Event<String> errorEvent = viewModel.getErrorEvent().getValue();
        assertNotNull(errorEvent);
        assertEquals("네트워크 오류", errorEvent.getContentIfNotHandled());
    }

    @Test
    public void scheduleViewModel_hasLoaded_isInitiallyFalseAndBecomesTrueAfterFetchSuccess() {
        DeferredFetchScheduleRepository repository = new DeferredFetchScheduleRepository();
        ScheduleViewModel viewModel = new ScheduleViewModel(repository);

        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());

        repository.completeFetchSuccess(new ArrayList<>());

        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());
        assertNotNull(viewModel.getAllSchedules().getValue());
        assertTrue(viewModel.getAllSchedules().getValue().isEmpty());
    }

    @Test
    public void scheduleViewModel_hasLoaded_remainsFalseAfterFetchFailure() {
        DeferredFetchScheduleRepository repository = new DeferredFetchScheduleRepository();
        ScheduleViewModel viewModel = new ScheduleViewModel(repository);

        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());

        repository.completeFetchFailure(new ApiError(ApiError.CODE_NETWORK, "네트워크 오류"));

        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());
        Event<String> errorEvent = viewModel.getErrorEvent().getValue();
        assertNotNull(errorEvent);
        assertEquals("네트워크 오류", errorEvent.getContentIfNotHandled());
    }

    @Test
    public void courseViewModel_deleteLastCourseThenCreateNewCourse_emptiesWithoutRemnantAndAddsOne() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueDeleteSuccess();
        repository.enqueueCreateSuccess(sampleCourseDto(2L, "운영체제"));

        CourseViewModel viewModel = new CourseViewModel(repository);
        assertEquals(1, viewModel.getAllCourses().getValue().size());

        viewModel.requestDeleteCourse(1L);

        List<Course> afterDelete = viewModel.getAllCourses().getValue();
        assertNotNull(afterDelete);
        assertTrue(afterDelete.isEmpty());
        assertTrue(viewModel.getCoursesBySemester("2026-1").isEmpty());
        assertNull(viewModel.getErrorEvent().getValue());

        viewModel.requestCreateCourse(sampleCourseRequest("운영체제"));

        List<Course> afterCreate = viewModel.getAllCourses().getValue();
        assertNotNull(afterCreate);
        assertEquals(1, afterCreate.size());
        assertEquals(Long.valueOf(2L), afterCreate.get(0).getId());
        assertEquals("운영체제", afterCreate.get(0).getTitle());
        assertFalse(afterCreate.stream().anyMatch(course -> Long.valueOf(1L).equals(course.getId())));
        assertNull(viewModel.getErrorEvent().getValue());
    }

    @Test
    public void scheduleViewModel_deleteLastScheduleThenCreateNewSchedule_emptiesWithoutRemnantAndAddsOne() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueDeleteSuccess();
        repository.enqueueCreateSuccess(sampleScheduleDto(2L, "발표 준비"));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        assertEquals(1, viewModel.getAllSchedules().getValue().size());

        viewModel.requestDeleteSchedule(1L);

        List<Schedule> afterDelete = viewModel.getAllSchedules().getValue();
        assertNotNull(afterDelete);
        assertTrue(afterDelete.isEmpty());
        assertNull(viewModel.getScheduleById(1L));
        assertNull(viewModel.getErrorEvent().getValue());

        viewModel.requestCreateSchedule(sampleScheduleRequest("발표 준비"));

        List<Schedule> afterCreate = viewModel.getAllSchedules().getValue();
        assertNotNull(afterCreate);
        assertEquals(1, afterCreate.size());
        assertEquals(Long.valueOf(2L), afterCreate.get(0).getId());
        assertEquals("발표 준비", afterCreate.get(0).getTitle());
        assertNull(viewModel.getScheduleById(1L));
        assertNotNull(viewModel.getScheduleById(2L));
        assertNull(viewModel.getErrorEvent().getValue());
    }

    @Test
    public void scheduleViewModel_getScheduleById_returnsNullWhenIdDoesNotExist() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);

        assertNull(viewModel.getScheduleById(999L));
        assertNull(viewModel.getScheduleById(null));
    }

    @Test
    public void scheduleViewModel_getScheduleById_returnsNullWhenListIsEmpty() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);

        assertNull(viewModel.getScheduleById(1L));
    }

    @Test
    public void scheduleViewModel_notifyScheduleNotFound_publishesExpectedErrorMessage() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        viewModel.notifyScheduleNotFound();

        Event<String> errorEvent = viewModel.getErrorEvent().getValue();
        assertNotNull(errorEvent);
        assertEquals("일정을 찾을 수 없습니다.", errorEvent.getContentIfNotHandled());
    }
}
