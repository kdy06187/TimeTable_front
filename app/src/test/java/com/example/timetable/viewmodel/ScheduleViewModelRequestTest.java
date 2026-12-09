package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Schedule;
import com.example.timetable.network.ApiError;
import com.example.timetable.repository.FakeScheduleRepository;

import org.junit.Rule;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

// 일정 생성·수정·삭제 요청의 성공·실패 콜백 호출, 오류 알림 발행, 목록 유지 및 재조회 동작을 검증한다.
public class ScheduleViewModelRequestTest {

    private static final String NETWORK_ERROR_MESSAGE =
            "서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요.";

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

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

    private static ScheduleCreateRequestDto sampleRequest(String title) {
        return new ScheduleCreateRequestDto(
                title,
                "메모",
                "2026-05-01T10:00:00",
                "2026-05-01T11:00:00"
        );
    }

    // 일정 생성이 성공하면 성공 콜백만 한 번 불리고 실패 콜백은 불리지 않으며 목록에 새 일정이 추가된다.
    @Test
    public void requestCreateSchedule_onSuccess_callsOnSuccessOnceDoesNotCallOnFailureAndAddsSchedule() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueCreateSuccess(sampleScheduleDto(2L, "발표 준비"));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<Schedule> createdRef = new AtomicReference<>();

        viewModel.requestCreateSchedule(
                sampleRequest("발표 준비"),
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
        assertEquals("발표 준비", createdRef.get().getTitle());
        assertNull(viewModel.getErrorEvent().getValue());

        List<Schedule> afterList = viewModel.getAllSchedules().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(2, afterList.size());
        assertEquals(Long.valueOf(2L), afterList.get(1).getId());
        assertEquals("발표 준비", afterList.get(1).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 생성이 400 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestCreateSchedule_on400Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueCreateFailure(new ApiError("VALIDATION_FAILED", "일정 제목을 입력해 주세요."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestCreateSchedule(
                sampleRequest(""),
                created -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("일정 제목을 입력해 주세요.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals("팀 회의", viewModel.getAllSchedules().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 생성이 500 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestCreateSchedule_on500Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueCreateFailure(new ApiError("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestCreateSchedule(
                sampleRequest("발표 준비"),
                created -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버 내부 오류가 발생했습니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 생성이 네트워크 오류로 실패하면 실패 콜백만 한 번 불리고 연결 안내 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestCreateSchedule_onNetworkFailure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueCreateFailure(new ApiError(ApiError.CODE_NETWORK, NETWORK_ERROR_MESSAGE));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestCreateSchedule(
                sampleRequest("발표 준비"),
                created -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals(NETWORK_ERROR_MESSAGE, event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 생성이 대상 없음 오류로 실패하면 실패 콜백이 한 번 불리고 오류 알림 후 목록을 한 번 다시 조회한다.
    @Test
    public void requestCreateSchedule_onNotFound_callsOnFailureOncePublishesErrorAndRefetchesOnce() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueCreateFailure(new ApiError("SCHEDULE_NOT_FOUND", "일정 대상을 찾을 수 없습니다."));
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(3L, "스터디"))));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestCreateSchedule(
                sampleRequest("발표 준비"),
                created -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("일정 대상을 찾을 수 없습니다.", event.getContentIfNotHandled());
        assertEquals(2, repository.getFetchCount());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals(Long.valueOf(3L), viewModel.getAllSchedules().getValue().get(0).getId());
    }

    // 일정 수정이 성공하면 성공 콜백만 한 번 불리고 실패 콜백은 불리지 않으며 목록에 수정 내용이 반영된다.
    @Test
    public void requestUpdateSchedule_onSuccess_callsOnSuccessOnceDoesNotCallOnFailureAndUpdatesSchedule() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueUpdateSuccess();

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<Long> updatedIdRef = new AtomicReference<>();

        viewModel.requestUpdateSchedule(
                1L,
                sampleRequest("수정된 팀 회의"),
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

        List<Schedule> afterList = viewModel.getAllSchedules().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(1, afterList.size());
        assertEquals("수정된 팀 회의", afterList.get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 수정이 400 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestUpdateSchedule_on400Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueUpdateFailure(new ApiError("VALIDATION_FAILED", "종료 시간은 시작 시간보다 뒤여야 합니다."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestUpdateSchedule(
                1L,
                sampleRequest("수정된 팀 회의"),
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("종료 시간은 시작 시간보다 뒤여야 합니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals("팀 회의", viewModel.getAllSchedules().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 수정이 500 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestUpdateSchedule_on500Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueUpdateFailure(new ApiError("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestUpdateSchedule(
                1L,
                sampleRequest("수정된 팀 회의"),
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버 내부 오류가 발생했습니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals("팀 회의", viewModel.getAllSchedules().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 수정이 네트워크 오류로 실패하면 실패 콜백만 한 번 불리고 연결 안내 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestUpdateSchedule_onNetworkFailure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueUpdateFailure(new ApiError(ApiError.CODE_NETWORK, NETWORK_ERROR_MESSAGE));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestUpdateSchedule(
                1L,
                sampleRequest("수정된 팀 회의"),
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals(NETWORK_ERROR_MESSAGE, event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals("팀 회의", viewModel.getAllSchedules().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 수정이 대상 없음 오류로 실패하면 실패 콜백이 한 번 불리고 오류 알림 후 목록을 한 번 다시 조회한다.
    @Test
    public void requestUpdateSchedule_onNotFound_callsOnFailureOncePublishesErrorAndRefetchesOnce() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueUpdateFailure(new ApiError("SCHEDULE_NOT_FOUND", "수정할 일정을 찾을 수 없습니다."));
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(2L, "발표 준비"))));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestUpdateSchedule(
                1L,
                sampleRequest("수정된 팀 회의"),
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("수정할 일정을 찾을 수 없습니다.", event.getContentIfNotHandled());
        assertEquals(2, repository.getFetchCount());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals(Long.valueOf(2L), viewModel.getAllSchedules().getValue().get(0).getId());
    }

    // 일정 삭제가 성공하면 성공 콜백만 한 번 불리고 실패 콜백은 불리지 않으며 목록에서 해당 일정이 제거된다.
    @Test
    public void requestDeleteSchedule_onSuccess_callsOnSuccessOnceDoesNotCallOnFailureAndRemovesSchedule() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleSchedule(1L, "팀 회의"),
                sampleSchedule(2L, "발표 준비")
        )));
        repository.enqueueDeleteSuccess();

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<Long> deletedIdRef = new AtomicReference<>();

        viewModel.requestDeleteSchedule(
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

        List<Schedule> afterList = viewModel.getAllSchedules().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(1, afterList.size());
        assertEquals(Long.valueOf(2L), afterList.get(0).getId());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 삭제가 400 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestDeleteSchedule_on400Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleSchedule(1L, "팀 회의"),
                sampleSchedule(2L, "발표 준비")
        )));
        repository.enqueueDeleteFailure(new ApiError("VALIDATION_FAILED", "잘못된 일정 ID입니다."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestDeleteSchedule(
                1L,
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("잘못된 일정 ID입니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals(2, viewModel.getAllSchedules().getValue().size());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 삭제가 500 오류로 실패하면 실패 콜백만 한 번 불리고 오류 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestDeleteSchedule_on500Failure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleSchedule(1L, "팀 회의"),
                sampleSchedule(2L, "발표 준비")
        )));
        repository.enqueueDeleteFailure(new ApiError("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestDeleteSchedule(
                1L,
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버 내부 오류가 발생했습니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals(2, viewModel.getAllSchedules().getValue().size());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 삭제가 네트워크 오류로 실패하면 실패 콜백만 한 번 불리고 연결 안내 메시지가 발행되며 목록은 그대로 유지된다.
    @Test
    public void requestDeleteSchedule_onNetworkFailure_callsOnFailureOncePublishesErrorAndKeepsList() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleSchedule(1L, "팀 회의"),
                sampleSchedule(2L, "발표 준비")
        )));
        repository.enqueueDeleteFailure(new ApiError(ApiError.CODE_NETWORK, NETWORK_ERROR_MESSAGE));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestDeleteSchedule(
                1L,
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals(NETWORK_ERROR_MESSAGE, event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals(2, viewModel.getAllSchedules().getValue().size());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 삭제가 대상 없음 오류로 실패하면 실패 콜백이 한 번 불리고 오류 알림 후 목록을 한 번 다시 조회한다.
    @Test
    public void requestDeleteSchedule_onNotFound_callsOnFailureOncePublishesErrorAndRefetchesOnce() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleSchedule(1L, "팀 회의"),
                sampleSchedule(2L, "발표 준비")
        )));
        repository.enqueueDeleteFailure(new ApiError("SCHEDULE_NOT_FOUND", "이미 삭제된 일정입니다."));
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(2L, "발표 준비"))));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestDeleteSchedule(
                1L,
                id -> successCount.incrementAndGet(),
                failureCount::incrementAndGet
        );

        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("이미 삭제된 일정입니다.", event.getContentIfNotHandled());
        assertEquals(2, repository.getFetchCount());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals(Long.valueOf(2L), viewModel.getAllSchedules().getValue().get(0).getId());
    }
}
