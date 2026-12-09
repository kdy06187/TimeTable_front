package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.Observer;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.Grade;
import com.example.timetable.entity.Course;
import com.example.timetable.network.ApiError;
import com.example.timetable.repository.FakeCourseRepository;

import org.junit.Rule;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

// 완료 기준 (1)(2)(3) 검증: 과목 요청 실패 알림, 400·500·네트워크 실패 시 목록 유지, 대상 없음(404) 시 1회 재조회, 성공 시 새 목록 갱신 및 일회성 이벤트 소비
public class CourseViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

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

    private static CourseCreateRequestDto sampleCreateRequest(String title) {
        return new CourseCreateRequestDto(
                "2026-1", title, "김교수", "공학관 101", false, Collections.emptyList()
        );
    }

    // 실패 알림 Event는 getContentIfNotHandled로 한 번만 꺼내지고, peekContent는 계속 같은 값을 반환한다.
    @Test
    public void errorEvent_isConsumedOnceWhilePeekContentAlwaysReturnsValue() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(Collections.singletonList(sampleCourse(1L, "알고리즘")));
        repository.enqueueDeleteFailure(new ApiError("VALIDATION_FAILED", "잘못된 요청입니다."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        viewModel.requestDeleteCourse(1L);

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("잘못된 요청입니다.", event.peekContent());
        assertEquals("잘못된 요청입니다.", event.getContentIfNotHandled());
        assertNull(event.getContentIfNotHandled());
        assertEquals("잘못된 요청입니다.", event.peekContent());
    }

    // 400 실패 시 errorEvent에 ApiError.message가 전달되고 목록은 요청 전과 그대로이며 추가 조회하지 않는다.
    @Test
    public void requestCreateCourse_on400Failure_publishesErrorAndKeepsListUnchanged() {
        FakeCourseRepository repository = new FakeCourseRepository();
        List<Course> initial = new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘")));
        repository.enqueueFetchSuccess(initial);
        repository.enqueueCreateFailure(new ApiError("VALIDATION_FAILED", "과목명을 입력해 주세요."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();

        viewModel.requestCreateCourse(sampleCreateRequest(""));

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("과목명을 입력해 주세요.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
        assertEquals("알고리즘", viewModel.getAllCourses().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
        assertEquals(1, repository.getCreateCount());
    }

    // 500 실패 시 errorEvent에 서버 메시지가 전달되고 목록은 바뀌지 않으며 추가 조회하지 않는다.
    @Test
    public void requestUpdateCourse_on500Failure_publishesErrorAndKeepsListUnchanged() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueUpdateFailure(new ApiError("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();

        viewModel.requestUpdateCourse(1L, sampleCreateRequest("변경된 과목"));

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버 내부 오류가 발생했습니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals("알고리즘", viewModel.getAllCourses().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
        assertEquals(1, repository.getUpdateCount());
    }

    // NETWORK 실패 시 연결 안내 메시지가 전달되고 목록은 그대로 유지되며 추가 조회하지 않는다.
    @Test
    public void requestDeleteCourse_onNetworkFailure_publishesErrorAndKeepsListUnchanged() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleCourse(1L, "알고리즘"),
                sampleCourse(2L, "운영체제")
        )));
        repository.enqueueDeleteFailure(new ApiError(
                ApiError.CODE_NETWORK,
                "서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요."
        ));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();

        viewModel.requestDeleteCourse(1L);

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals(2, viewModel.getAllCourses().getValue().size());
        assertEquals(1, repository.getFetchCount());
        assertEquals(1, repository.getDeleteCount());
    }

    // 대상 없음 접미사가 없는 NOT_FOUND 오류는 알림만 보내고 목록을 다시 조회하지 않는다.
    @Test
    public void requestDeleteCourse_onPlainNotFound_doesNotRefetch() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueDeleteFailure(new ApiError("NOT_FOUND", "요청 주소를 찾을 수 없습니다."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        viewModel.requestDeleteCourse(1L);

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("요청 주소를 찾을 수 없습니다.", event.getContentIfNotHandled());
        assertEquals(1, repository.getFetchCount());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
    }

    // COURSE_NOT_FOUND 실패 시 알림을 먼저 발행한 뒤 서버 목록을 정확히 1번 더 조회해 갱신한다.
    @Test
    public void requestDeleteCourse_onCourseNotFound_publishesErrorThenRefetchesOnce() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleCourse(1L, "알고리즘"),
                sampleCourse(2L, "운영체제")
        )));
        repository.enqueueDeleteFailure(new ApiError("COURSE_NOT_FOUND", "이미 삭제된 과목입니다."));
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(2L, "운영체제"))));

        CourseViewModel viewModel = new CourseViewModel(repository);
        assertEquals(1, repository.getFetchCount());

        List<String> sequence = new ArrayList<>();
        Observer<Event<String>> observer = event -> {
            if (event != null) {
                sequence.add("error:" + event.peekContent());
            }
        };
        viewModel.getErrorEvent().observeForever(observer);
        repository.setOnFetchListener(() -> sequence.add("fetch"));

        try {
            viewModel.requestDeleteCourse(1L);
        } finally {
            viewModel.getErrorEvent().removeObserver(observer);
        }

        assertEquals(Arrays.asList("error:이미 삭제된 과목입니다.", "fetch"), sequence);
        assertEquals(2, repository.getFetchCount());
        assertEquals(1, repository.getDeleteCount());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
        assertEquals(Long.valueOf(2L), viewModel.getAllCourses().getValue().get(0).getId());
    }

    // COURSE_NOT_FOUND 뒤 재조회도 네트워크 오류로 실패하면 더 이상 재조회하지 않는다.
    @Test
    public void requestDeleteCourse_onCourseNotFoundAndRefetchFailsWithNetwork_doesNotRefetchAgain() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueDeleteFailure(new ApiError("COURSE_NOT_FOUND", "이미 삭제된 과목입니다."));
        repository.enqueueFetchFailure(new ApiError(
                ApiError.CODE_NETWORK,
                "서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요."
        ));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<String> emittedErrors = new ArrayList<>();
        Observer<Event<String>> observer = event -> {
            if (event != null) {
                emittedErrors.add(event.getContentIfNotHandled());
            }
        };
        viewModel.getErrorEvent().observeForever(observer);

        try {
            viewModel.requestDeleteCourse(1L);
        } finally {
            viewModel.getErrorEvent().removeObserver(observer);
        }

        assertEquals(2, repository.getFetchCount());
        assertEquals(
                Arrays.asList("이미 삭제된 과목입니다.", "서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요."),
                emittedErrors
        );
        assertEquals(1, viewModel.getAllCourses().getValue().size());
    }

    // 재조회 자체가 _NOT_FOUND로 실패해도 추가 재조회 없이 멈춘다.
    @Test
    public void requestUpdateCourse_onCourseNotFoundAndRefetchFailsWithNotFound_doesNotLoop() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueUpdateFailure(new ApiError("COURSE_NOT_FOUND", "수정할 과목이 없습니다."));
        repository.enqueueFetchFailure(new ApiError("COURSE_NOT_FOUND", "목록 조회 대상이 없습니다."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        viewModel.requestUpdateCourse(1L, sampleCreateRequest("자료구조"));

        assertEquals(2, repository.getFetchCount());
        assertEquals(1, repository.getUpdateCount());
    }

    // 과목 추가가 성공하면 새 리스트 객체로 목록이 갱신된다.
    @Test
    public void requestCreateCourse_onSuccess_addsCourseWithNewListInstance() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueCreateSuccess(sampleCourseDto(2L, "운영체제"));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();

        viewModel.requestCreateCourse(sampleCreateRequest("운영체제"));

        List<Course> afterList = viewModel.getAllCourses().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(2, afterList.size());
        assertEquals(Long.valueOf(2L), afterList.get(1).getId());
        assertEquals("운영체제", afterList.get(1).getTitle());
        assertNull(viewModel.getErrorEvent().getValue());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 수정이 성공하면 새 리스트 객체에 수정된 과목이 반영된다.
    @Test
    public void requestUpdateCourse_onSuccess_replacesCourseWithNewListInstance() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueUpdateSuccess(sampleCourseDto(1L, "고급 알고리즘"));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();

        viewModel.requestUpdateCourse(1L, sampleCreateRequest("고급 알고리즘"));

        List<Course> afterList = viewModel.getAllCourses().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(1, afterList.size());
        assertEquals("고급 알고리즘", afterList.get(0).getTitle());
        assertNull(viewModel.getErrorEvent().getValue());
    }

    // 과목 삭제가 성공하면 새 리스트 객체에서 해당 과목이 제거된다.
    @Test
    public void requestDeleteCourse_onSuccess_removesCourseWithNewListInstance() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleCourse(1L, "알고리즘"),
                sampleCourse(2L, "운영체제")
        )));
        repository.enqueueDeleteSuccess();

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();

        viewModel.requestDeleteCourse(1L);

        List<Course> afterList = viewModel.getAllCourses().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(1, afterList.size());
        assertEquals(Long.valueOf(2L), afterList.get(0).getId());
        assertNull(viewModel.getErrorEvent().getValue());
    }
}
