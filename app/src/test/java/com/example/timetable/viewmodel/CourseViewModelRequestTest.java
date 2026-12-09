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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

// 과목 생성·수정·삭제 콜백 동작, 성적 서버 수정 시 복사본·복원 처리, 과목 복사본 독립성을 검증한다.
public class CourseViewModelRequestTest {

    private static final String NETWORK_ERROR_MESSAGE =
            "서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요.";

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private static Course sampleCourse(Long id, String title) {
        return sampleCourse(id, title, 3, true, Grade.A_PLUS);
    }

    private static Course sampleCourse(Long id, String title, Integer credit, boolean isMajor, Grade grade) {
        return new Course(
                id,
                "2026-1",
                title,
                "김교수",
                "공학관 101",
                credit,
                isMajor,
                false,
                grade,
                Collections.emptyList()
        );
    }

    private static CourseResponseDto sampleCourseDto(Long id, String title) {
        return sampleCourseDto(id, title, 3, true, Grade.A_PLUS);
    }

    private static CourseResponseDto sampleCourseDto(Long id, String title, Integer credit,
                                                     boolean isMajor, Grade grade) {
        CourseResponseDto dto = new CourseResponseDto();
        dto.setId(id);
        dto.setSemester("2026-1");
        dto.setTitle(title);
        dto.setProfessor("김교수");
        dto.setRoom("공학관 101");
        dto.setCredit(credit);
        dto.setMajor(isMajor);
        dto.setOnline(false);
        dto.setGrade(grade);
        dto.setTimes(Collections.emptyList());
        return dto;
    }

    private static CourseCreateRequestDto sampleCreateRequest(String title) {
        return new CourseCreateRequestDto(
                "2026-1", title, "김교수", "공학관 101", false, 3, Collections.emptyList()
        );
    }

    // 과목 생성이 성공하면 성공 콜백만 한 번 불리고 실패 콜백은 불리지 않으며 목록에 새 과목이 추가된다.
    @Test
    public void requestCreateCourse_onSuccess_callsOnSuccessOnceDoesNotCallOnFailureAndAddsCourse() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueCreateSuccess(sampleCourseDto(2L, "운영체제"));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<Course> createdRef = new AtomicReference<>();

        viewModel.requestCreateCourse(
                sampleCreateRequest("운영체제"),
                created -> {
                    successCount.incrementAndGet();
                    createdRef.set(created);
                },
                failureCount::incrementAndGet
        );

        assertEquals(1, successCount.get());
        assertEquals(0, failureCount.get());
        assertNotNull(createdRef.get());
        assertEquals(Long.valueOf(2L), createdRef.get().getId());
        assertEquals("운영체제", createdRef.get().getTitle());
        assertNull(viewModel.getErrorEvent().getValue());

        List<Course> afterList = viewModel.getAllCourses().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(2, afterList.size());
        assertEquals(Long.valueOf(2L), afterList.get(1).getId());
        assertEquals("운영체제", afterList.get(1).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 생성이 400 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestCreateCourse_on400Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueCreateFailure(new ApiError("VALIDATION_FAILED", "과목명을 입력해 주세요."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestCreateCourse(
                sampleCreateRequest(""),
                created -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("과목명을 입력해 주세요.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
        assertEquals("알고리즘", viewModel.getAllCourses().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 생성이 500 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestCreateCourse_on500Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueCreateFailure(new ApiError("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestCreateCourse(
                sampleCreateRequest("운영체제"),
                created -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버 내부 오류가 발생했습니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 생성이 네트워크 오류로 실패하면 실패 콜백만 한 번 불리고 연결 안내 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestCreateCourse_onNetworkFailure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueCreateFailure(new ApiError(ApiError.CODE_NETWORK, NETWORK_ERROR_MESSAGE));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestCreateCourse(
                sampleCreateRequest("운영체제"),
                created -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals(NETWORK_ERROR_MESSAGE, event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 생성이 대상 없음 오류로 실패하면 실패 콜백이 한 번 불리고 오류 알림 후 목록을 한 번 다시 조회한다.
    @Test
    public void requestCreateCourse_onNotFound_callsOnFailureOncePublishesErrorAndRefetchesOnce() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueCreateFailure(new ApiError("COURSE_NOT_FOUND", "대상을 찾을 수 없습니다."));
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(3L, "컴퓨터구조"))));

        CourseViewModel viewModel = new CourseViewModel(repository);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestCreateCourse(
                sampleCreateRequest("운영체제"),
                created -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("대상을 찾을 수 없습니다.", event.getContentIfNotHandled());
        assertEquals(2, repository.getFetchCount());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
        assertEquals(Long.valueOf(3L), viewModel.getAllCourses().getValue().get(0).getId());
    }

    // 과목 수정이 성공하면 성공 콜백만 한 번 불리고 실패 콜백은 불리지 않으며 목록이 수정된 과목으로 바뀐다.
    @Test
    public void requestUpdateCourse_onSuccess_callsOnSuccessOnceDoesNotCallOnFailureAndUpdatesCourse() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueUpdateSuccess(sampleCourseDto(1L, "고급 알고리즘"));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<Long> updatedIdRef = new AtomicReference<>();

        viewModel.requestUpdateCourse(
                1L,
                sampleCreateRequest("고급 알고리즘"),
                id -> {
                    successCount.incrementAndGet();
                    updatedIdRef.set(id);
                },
                failureCount::incrementAndGet
        );

        assertEquals(1, successCount.get());
        assertEquals(0, failureCount.get());
        assertEquals(Long.valueOf(1L), updatedIdRef.get());
        assertNull(viewModel.getErrorEvent().getValue());

        List<Course> afterList = viewModel.getAllCourses().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(1, afterList.size());
        assertEquals("고급 알고리즘", afterList.get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 수정이 400 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestUpdateCourse_on400Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueUpdateFailure(new ApiError("VALIDATION_FAILED", "학점 범위가 올바르지 않습니다."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestUpdateCourse(
                1L,
                sampleCreateRequest("고급 알고리즘"),
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("학점 범위가 올바르지 않습니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals("알고리즘", viewModel.getAllCourses().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 수정이 500 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestUpdateCourse_on500Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueUpdateFailure(new ApiError("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestUpdateCourse(
                1L,
                sampleCreateRequest("고급 알고리즘"),
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버 내부 오류가 발생했습니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals("알고리즘", viewModel.getAllCourses().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 수정이 네트워크 오류로 실패하면 실패 콜백만 한 번 불리고 연결 안내 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestUpdateCourse_onNetworkFailure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueUpdateFailure(new ApiError(ApiError.CODE_NETWORK, NETWORK_ERROR_MESSAGE));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestUpdateCourse(
                1L,
                sampleCreateRequest("고급 알고리즘"),
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals(NETWORK_ERROR_MESSAGE, event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals("알고리즘", viewModel.getAllCourses().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 수정이 대상 없음 오류로 실패하면 실패 콜백이 한 번 불리고 오류 알림 후 목록을 한 번 다시 조회한다.
    @Test
    public void requestUpdateCourse_onNotFound_callsOnFailureOncePublishesErrorAndRefetchesOnce() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueUpdateFailure(new ApiError("COURSE_NOT_FOUND", "수정할 과목을 찾을 수 없습니다."));
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(2L, "자료구조"))));

        CourseViewModel viewModel = new CourseViewModel(repository);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestUpdateCourse(
                1L,
                sampleCreateRequest("고급 알고리즘"),
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("수정할 과목을 찾을 수 없습니다.", event.getContentIfNotHandled());
        assertEquals(2, repository.getFetchCount());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
        assertEquals(Long.valueOf(2L), viewModel.getAllCourses().getValue().get(0).getId());
    }

    // 과목 삭제가 성공하면 성공 콜백만 한 번 불리고 실패 콜백은 불리지 않으며 목록에서 해당 과목이 제거된다.
    @Test
    public void requestDeleteCourse_onSuccess_callsOnSuccessOnceDoesNotCallOnFailureAndRemovesCourse() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleCourse(1L, "알고리즘"),
                sampleCourse(2L, "운영체제")
        )));
        repository.enqueueDeleteSuccess();

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<Long> deletedIdRef = new AtomicReference<>();

        viewModel.requestDeleteCourse(
                1L,
                id -> {
                    successCount.incrementAndGet();
                    deletedIdRef.set(id);
                },
                failureCount::incrementAndGet
        );

        assertEquals(1, successCount.get());
        assertEquals(0, failureCount.get());
        assertEquals(Long.valueOf(1L), deletedIdRef.get());
        assertNull(viewModel.getErrorEvent().getValue());

        List<Course> afterList = viewModel.getAllCourses().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(1, afterList.size());
        assertEquals(Long.valueOf(2L), afterList.get(0).getId());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 삭제가 400 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestDeleteCourse_on400Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleCourse(1L, "알고리즘"),
                sampleCourse(2L, "운영체제")
        )));
        repository.enqueueDeleteFailure(new ApiError("VALIDATION_FAILED", "잘못된 과목 ID입니다."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestDeleteCourse(
                1L,
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("잘못된 과목 ID입니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals(2, viewModel.getAllCourses().getValue().size());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 삭제가 500 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestDeleteCourse_on500Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleCourse(1L, "알고리즘"),
                sampleCourse(2L, "운영체제")
        )));
        repository.enqueueDeleteFailure(new ApiError("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다."));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestDeleteCourse(
                1L,
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버 내부 오류가 발생했습니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals(2, viewModel.getAllCourses().getValue().size());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 삭제가 네트워크 오류로 실패하면 실패 콜백만 한 번 불리고 연결 안내 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestDeleteCourse_onNetworkFailure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleCourse(1L, "알고리즘"),
                sampleCourse(2L, "운영체제")
        )));
        repository.enqueueDeleteFailure(new ApiError(ApiError.CODE_NETWORK, NETWORK_ERROR_MESSAGE));

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestDeleteCourse(
                1L,
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals(NETWORK_ERROR_MESSAGE, event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        assertEquals(2, viewModel.getAllCourses().getValue().size());
        assertEquals(1, repository.getFetchCount());
    }

    // 과목 삭제가 대상 없음 오류로 실패하면 실패 콜백이 한 번 불리고 오류 알림 후 목록을 한 번 다시 조회한다.
    @Test
    public void requestDeleteCourse_onNotFound_callsOnFailureOncePublishesErrorAndRefetchesOnce() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleCourse(1L, "알고리즘"),
                sampleCourse(2L, "운영체제")
        )));
        repository.enqueueDeleteFailure(new ApiError("COURSE_NOT_FOUND", "이미 삭제된 과목입니다."));
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(2L, "운영체제"))));

        CourseViewModel viewModel = new CourseViewModel(repository);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestDeleteCourse(
                1L,
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("이미 삭제된 과목입니다.", event.getContentIfNotHandled());
        assertEquals(2, repository.getFetchCount());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
        assertEquals(Long.valueOf(2L), viewModel.getAllCourses().getValue().get(0).getId());
    }

    // 성적 수정 요청 중에는 목록 값이 원래대로 유지되고, 성공하면 서버 응답 값으로 교체된다.
    @Test
    public void updateCourseOnServer_whileInFlightAndOnSuccess_keepsOriginalDuringRequestThenReplacesWithServerResponse() {
        FakeCourseRepository repository = new FakeCourseRepository();
        Course original = sampleCourse(1L, "알고리즘", 3, true, Grade.A_PLUS);
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(original)));
        repository.setDeferUpdateGrade(true);

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();

        Course changedCopy = original.copy();
        changedCopy.setGrade(Grade.B_ZERO);
        changedCopy.setCredit(2);
        changedCopy.setMajor(false);

        viewModel.updateCourseOnServer(changedCopy);

        // 요청 중에는 목록 인스턴스와 과목 값이 그대로 유지된다.
        assertTrue(repository.hasPendingUpdateGrade());
        assertSame(beforeList, viewModel.getAllCourses().getValue());
        Course inFlightCourse = viewModel.getAllCourses().getValue().get(0);
        assertEquals(Grade.A_PLUS, inFlightCourse.getGrade());
        assertEquals(Integer.valueOf(3), inFlightCourse.getCredit());
        assertTrue(inFlightCourse.isMajor());

        // 서버가 반환한 응답 값으로 목록이 교체된다.
        CourseResponseDto serverResponse = sampleCourseDto(1L, "알고리즘", 2, false, Grade.B_PLUS);
        repository.completePendingUpdateGradeSuccess(serverResponse);

        List<Course> afterList = viewModel.getAllCourses().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(1, afterList.size());
        assertEquals(Grade.B_PLUS, afterList.get(0).getGrade());
        assertEquals(Integer.valueOf(2), afterList.get(0).getCredit());
        assertFalse(afterList.get(0).isMajor());
        assertNull(viewModel.getErrorEvent().getValue());
    }

    // 성적 수정 요청이 실패하면 목록 값은 원래대로 유지하되 새 리스트 인스턴스로 다시 발행하고 오류 알림을 보낸다.
    @Test
    public void updateCourseOnServer_onFailure_keepsOriginalValuesPublishesNewListInstanceAndErrorEvent() {
        FakeCourseRepository repository = new FakeCourseRepository();
        Course original = sampleCourse(1L, "알고리즘", 3, true, Grade.A_PLUS);
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(original)));
        repository.setDeferUpdateGrade(true);

        CourseViewModel viewModel = new CourseViewModel(repository);
        List<Course> beforeList = viewModel.getAllCourses().getValue();

        AtomicInteger listEmissionCount = new AtomicInteger();
        Observer<List<Course>> observer = courses -> listEmissionCount.incrementAndGet();
        viewModel.getAllCourses().observeForever(observer);

        try {
            assertEquals(1, listEmissionCount.get());

            Course changedCopy = original.copy();
            changedCopy.setGrade(Grade.F);
            changedCopy.setCredit(1);
            changedCopy.setMajor(false);

            viewModel.updateCourseOnServer(changedCopy);

            // 요청 중에는 목록이 바뀌지 않는다.
            assertTrue(repository.hasPendingUpdateGrade());
            assertEquals(1, listEmissionCount.get());
            assertSame(beforeList, viewModel.getAllCourses().getValue());

            repository.completePendingUpdateGradeFailure(
                    new ApiError("INTERNAL_ERROR", "성적을 저장하지 못했습니다.")
            );

            List<Course> afterList = viewModel.getAllCourses().getValue();
            assertEquals(2, listEmissionCount.get());
            assertNotSame(beforeList, afterList);
            assertEquals(1, afterList.size());
            assertEquals(Grade.A_PLUS, afterList.get(0).getGrade());
            assertEquals(Integer.valueOf(3), afterList.get(0).getCredit());
            assertTrue(afterList.get(0).isMajor());

            Event<String> event = viewModel.getErrorEvent().getValue();
            assertNotNull(event);
            assertEquals("성적을 저장하지 못했습니다.", event.getContentIfNotHandled());
            assertEquals(1, repository.getFetchCount());
        } finally {
            viewModel.getAllCourses().removeObserver(observer);
        }
    }

    // 성적 수정 요청이 대상 없음 오류로 실패하면 오류 알림을 보내고 목록을 한 번 다시 조회한다.
    @Test
    public void updateCourseOnServer_onNotFound_publishesErrorAndRefetchesOnce() {
        FakeCourseRepository repository = new FakeCourseRepository();
        Course original = sampleCourse(1L, "알고리즘", 3, true, Grade.A_PLUS);
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(original)));
        repository.enqueueUpdateGradeFailure(new ApiError("COURSE_NOT_FOUND", "이미 삭제된 과목입니다."));
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(2L, "운영체제"))));

        CourseViewModel viewModel = new CourseViewModel(repository);
        Course changedCopy = original.copy();
        changedCopy.setGrade(Grade.B_PLUS);

        viewModel.updateCourseOnServer(changedCopy);

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("이미 삭제된 과목입니다.", event.getContentIfNotHandled());
        assertEquals(2, repository.getFetchCount());
        assertEquals(1, viewModel.getAllCourses().getValue().size());
        assertEquals(Long.valueOf(2L), viewModel.getAllCourses().getValue().get(0).getId());
    }

    // 과목 복사본은 원본과 다른 객체이며 복사본 필드를 바꿔도 원본 값은 변하지 않는다.
    @Test
    public void courseCopy_createsDistinctInstanceAndMutationsDoNotAffectOriginal() {
        Course original = sampleCourse(1L, "알고리즘", 3, true, Grade.A_PLUS);

        Course copy = original.copy();

        assertNotSame(original, copy);
        assertEquals(original.getId(), copy.getId());
        assertEquals(original.getSemester(), copy.getSemester());
        assertEquals(original.getTitle(), copy.getTitle());
        assertEquals(original.getProfessor(), copy.getProfessor());
        assertEquals(original.getRoom(), copy.getRoom());
        assertEquals(original.getCredit(), copy.getCredit());
        assertEquals(original.isMajor(), copy.isMajor());
        assertEquals(original.isOnline(), copy.isOnline());
        assertEquals(original.getGrade(), copy.getGrade());

        copy.setSemester("2026-2");
        copy.setTitle("변경된 과목");
        copy.setCredit(2);
        copy.setMajor(false);
        copy.setGrade(Grade.C_ZERO);

        assertEquals("2026-2", copy.getSemester());
        assertEquals("변경된 과목", copy.getTitle());
        assertEquals(Integer.valueOf(2), copy.getCredit());
        assertFalse(copy.isMajor());
        assertEquals(Grade.C_ZERO, copy.getGrade());

        assertEquals("2026-1", original.getSemester());
        assertEquals("알고리즘", original.getTitle());
        assertEquals(Integer.valueOf(3), original.getCredit());
        assertTrue(original.isMajor());
        assertEquals(Grade.A_PLUS, original.getGrade());
    }
}
