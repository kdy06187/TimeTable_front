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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class RefetchAfterInitialFailureTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    // 조회 응답을 보류하면서 조회 호출 횟수를 기록하는 가짜 과목 저장소
    private static class CountingDeferredCourseRepository extends FakeCourseRepository {
        private int deferredFetchCount = 0;
        private CourseRepository.DataCallback<List<Course>> pendingFetchCallback;

        @Override
        public void fetchAllCourses(CourseRepository.DataCallback<List<Course>> callback) {
            deferredFetchCount++;
            pendingFetchCallback = callback;
        }

        int getDeferredFetchCount() {
            return deferredFetchCount;
        }

        void completeFetchSuccess(List<Course> courses) {
            CourseRepository.DataCallback<List<Course>> callback = pendingFetchCallback;
            pendingFetchCallback = null;
            callback.onSuccess(courses);
        }
    }

    // 조회 응답을 보류하면서 조회 호출 횟수를 기록하는 가짜 일정 저장소
    private static class CountingDeferredScheduleRepository extends FakeScheduleRepository {
        private int deferredFetchCount = 0;
        private ScheduleRepository.DataCallback<List<Schedule>> pendingFetchCallback;

        @Override
        public void fetchSchedule(ScheduleRepository.DataCallback<List<Schedule>> callback) {
            deferredFetchCount++;
            pendingFetchCallback = callback;
        }

        int getDeferredFetchCount() {
            return deferredFetchCount;
        }

        void completeFetchSuccess(List<Schedule> schedules) {
            ScheduleRepository.DataCallback<List<Schedule>> callback = pendingFetchCallback;
            pendingFetchCallback = null;
            callback.onSuccess(schedules);
        }
    }

    private static Course sampleCourse(Long id, String title) {
        return new Course(
                id, "2026-1", title, "김교수", "공학관 101", 3, true, false, Grade.A_PLUS, Collections.emptyList()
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
        return new Schedule(id, title, "메모", "2026-05-01T10:00:00", "2026-05-01T11:00:00");
    }

    private static ScheduleResponseDto sampleScheduleDto(Long id, String title) {
        return new ScheduleResponseDto(id, title, "메모", "2026-05-01T10:00:00", "2026-05-01T11:00:00");
    }

    private static ScheduleCreateRequestDto sampleScheduleRequest(String title) {
        return new ScheduleCreateRequestDto(title, "메모", "2026-05-01T10:00:00", "2026-05-01T11:00:00");
    }

    @Test
    public void courseViewModel_createSuccessAfterInitialFetchFailure_refetchesAndSetsHasLoadedTrue() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchFailure(new ApiError(ApiError.CODE_NETWORK, "네트워크 오류"));
        repository.enqueueCreateSuccess(sampleCourseDto(2L, "운영체제"));
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleCourse(1L, "알고리즘"),
                sampleCourse(2L, "운영체제")
        )));

        CourseViewModel viewModel = new CourseViewModel(repository);
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());
        assertEquals(1, repository.getFetchCount());

        viewModel.requestCreateCourse(sampleCourseRequest("운영체제"));

        assertEquals(2, repository.getFetchCount());
        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());
        assertEquals(2, viewModel.getAllCourses().getValue().size());
    }

    @Test
    public void courseViewModel_deleteSuccessAfterInitialFetchFailure_refetchesAndSetsHasLoadedTrue() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchFailure(new ApiError(ApiError.CODE_NETWORK, "네트워크 오류"));
        repository.enqueueDeleteSuccess();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(2L, "운영체제"))));

        CourseViewModel viewModel = new CourseViewModel(repository);
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());
        assertEquals(1, repository.getFetchCount());

        viewModel.requestDeleteCourse(1L);

        assertEquals(2, repository.getFetchCount());
        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
        assertEquals(Long.valueOf(2L), viewModel.getAllCourses().getValue().get(0).getId());
    }

    @Test
    public void scheduleViewModel_createSuccessAfterInitialFetchFailure_refetchesAndSetsHasLoadedTrue() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchFailure(new ApiError(ApiError.CODE_NETWORK, "네트워크 오류"));
        repository.enqueueCreateSuccess(sampleScheduleDto(2L, "발표 준비"));
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleSchedule(1L, "팀 회의"),
                sampleSchedule(2L, "발표 준비")
        )));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());
        assertEquals(1, repository.getFetchCount());

        viewModel.requestCreateSchedule(sampleScheduleRequest("발표 준비"));

        assertEquals(2, repository.getFetchCount());
        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());
        assertEquals(2, viewModel.getAllSchedules().getValue().size());
    }

    @Test
    public void scheduleViewModel_deleteSuccessAfterInitialFetchFailure_refetchesAndSetsHasLoadedTrue() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchFailure(new ApiError(ApiError.CODE_NETWORK, "네트워크 오류"));
        repository.enqueueDeleteSuccess();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(2L, "발표 준비"))));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());
        assertEquals(1, repository.getFetchCount());

        viewModel.requestDeleteSchedule(1L);

        assertEquals(2, repository.getFetchCount());
        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals(Long.valueOf(2L), viewModel.getAllSchedules().getValue().get(0).getId());
    }

    @Test
    public void courseViewModel_createOrDeleteSuccessWhileFetchInProgress_doesNotRefetchAgain() {
        CountingDeferredCourseRepository repository = new CountingDeferredCourseRepository();
        repository.enqueueCreateSuccess(sampleCourseDto(1L, "알고리즘"));
        repository.enqueueDeleteSuccess();

        CourseViewModel viewModel = new CourseViewModel(repository);
        assertEquals(1, repository.getDeferredFetchCount());
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());

        viewModel.requestCreateCourse(sampleCourseRequest("알고리즘"));
        assertEquals(1, repository.getDeferredFetchCount());
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());

        viewModel.requestDeleteCourse(1L);
        assertEquals(1, repository.getDeferredFetchCount());
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());

        repository.completeFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(3L, "자료구조"))));
        assertEquals(1, repository.getDeferredFetchCount());
        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());
    }

    @Test
    public void scheduleViewModel_createOrDeleteSuccessWhileFetchInProgress_doesNotRefetchAgain() {
        CountingDeferredScheduleRepository repository = new CountingDeferredScheduleRepository();
        repository.enqueueCreateSuccess(sampleScheduleDto(1L, "팀 회의"));
        repository.enqueueDeleteSuccess();

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        assertEquals(1, repository.getDeferredFetchCount());
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());

        viewModel.requestCreateSchedule(sampleScheduleRequest("팀 회의"));
        assertEquals(1, repository.getDeferredFetchCount());
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());

        viewModel.requestDeleteSchedule(1L);
        assertEquals(1, repository.getDeferredFetchCount());
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());

        repository.completeFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(3L, "스터디"))));
        assertEquals(1, repository.getDeferredFetchCount());
        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());
    }

    @Test
    public void courseViewModel_createAndDeleteWhenAlreadyLoaded_doesNotRefetch() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueCreateSuccess(sampleCourseDto(2L, "운영체제"));
        repository.enqueueDeleteSuccess();

        CourseViewModel viewModel = new CourseViewModel(repository);
        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());

        viewModel.requestCreateCourse(sampleCourseRequest("운영체제"));
        viewModel.requestDeleteCourse(1L);

        assertEquals(1, repository.getFetchCount());
        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());
    }

    @Test
    public void scheduleViewModel_createAndDeleteWhenAlreadyLoaded_doesNotRefetch() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueCreateSuccess(sampleScheduleDto(2L, "발표 준비"));
        repository.enqueueDeleteSuccess();

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());

        viewModel.requestCreateSchedule(sampleScheduleRequest("발표 준비"));
        viewModel.requestDeleteSchedule(1L);

        assertEquals(1, repository.getFetchCount());
        assertEquals(Boolean.TRUE, viewModel.getHasLoaded().getValue());
    }

    @Test
    public void courseViewModel_createOrDeleteFailureAfterInitialFetchFailure_doesNotRefetch() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchFailure(new ApiError(ApiError.CODE_NETWORK, "초기 조회 실패"));
        repository.enqueueCreateFailure(new ApiError("VALIDATION_FAILED", "잘못된 입력"));
        repository.enqueueDeleteFailure(new ApiError("INTERNAL_ERROR", "서버 오류"));

        CourseViewModel viewModel = new CourseViewModel(repository);
        assertEquals(1, repository.getFetchCount());

        viewModel.requestCreateCourse(sampleCourseRequest(""));
        viewModel.requestDeleteCourse(1L);

        assertEquals(1, repository.getFetchCount());
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());
    }

    @Test
    public void scheduleViewModel_createOrDeleteFailureAfterInitialFetchFailure_doesNotRefetch() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchFailure(new ApiError(ApiError.CODE_NETWORK, "초기 조회 실패"));
        repository.enqueueCreateFailure(new ApiError("VALIDATION_FAILED", "잘못된 입력"));
        repository.enqueueDeleteFailure(new ApiError("INTERNAL_ERROR", "서버 오류"));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        assertEquals(1, repository.getFetchCount());

        viewModel.requestCreateSchedule(sampleScheduleRequest(""));
        viewModel.requestDeleteSchedule(1L);

        assertEquals(1, repository.getFetchCount());
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());
    }

    @Test
    public void courseViewModel_refetchFailureAfterCreateSuccess_doesNotLoopAndKeepsHasLoadedFalse() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchFailure(new ApiError(ApiError.CODE_NETWORK, "초기 조회 실패"));
        repository.enqueueCreateSuccess(sampleCourseDto(1L, "알고리즘"));
        repository.enqueueFetchFailure(new ApiError(ApiError.CODE_NETWORK, "재조회 실패"));

        CourseViewModel viewModel = new CourseViewModel(repository);
        viewModel.requestCreateCourse(sampleCourseRequest("알고리즘"));

        assertEquals(2, repository.getFetchCount());
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("재조회 실패", event.getContentIfNotHandled());
    }

    @Test
    public void scheduleViewModel_refetchFailureAfterCreateSuccess_doesNotLoopAndKeepsHasLoadedFalse() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchFailure(new ApiError(ApiError.CODE_NETWORK, "초기 조회 실패"));
        repository.enqueueCreateSuccess(sampleScheduleDto(1L, "팀 회의"));
        repository.enqueueFetchFailure(new ApiError(ApiError.CODE_NETWORK, "재조회 실패"));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        viewModel.requestCreateSchedule(sampleScheduleRequest("팀 회의"));

        assertEquals(2, repository.getFetchCount());
        assertEquals(Boolean.FALSE, viewModel.getHasLoaded().getValue());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("재조회 실패", event.getContentIfNotHandled());
    }
}
