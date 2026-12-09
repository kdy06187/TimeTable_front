package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.Observer;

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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

// 완료 기준 (1)(2)(3) 검증: 일정 요청 실패 알림, 400·500·네트워크 실패 시 목록 유지, 대상 없음(404) 시 1회 재조회, 성공 시 새 목록 갱신 및 일회성 이벤트 소비
public class ScheduleViewModelTest {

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

    // 실패 알림 Event는 getContentIfNotHandled로 한 번만 꺼내지고, peekContent는 계속 같은 값을 반환한다.
    @Test
    public void errorEvent_isConsumedOnceWhilePeekContentAlwaysReturnsValue() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(Collections.singletonList(sampleSchedule(1L, "팀 회의")));
        repository.enqueueDeleteFailure(new ApiError("VALIDATION_FAILED", "잘못된 일정 요청입니다."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        viewModel.requestDeleteSchedule(1L);

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("잘못된 일정 요청입니다.", event.peekContent());
        assertEquals("잘못된 일정 요청입니다.", event.getContentIfNotHandled());
        assertNull(event.getContentIfNotHandled());
        assertEquals("잘못된 일정 요청입니다.", event.peekContent());
    }

    // 400 실패 시 errorEvent에 ApiError.message가 전달되고 목록은 그대로이며 추가 조회하지 않는다.
    @Test
    public void requestCreateSchedule_on400Failure_publishesErrorAndKeepsListUnchanged() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueCreateFailure(new ApiError("VALIDATION_FAILED", "일정 제목을 입력해 주세요."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();

        viewModel.requestCreateSchedule(sampleRequest(""));

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("일정 제목을 입력해 주세요.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals("팀 회의", viewModel.getAllSchedules().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
        assertEquals(1, repository.getCreateCount());
    }

    // 500 실패 시 errorEvent에 서버 메시지가 전달되고 목록은 바뀌지 않으며 추가 조회하지 않는다.
    @Test
    public void requestUpdateSchedule_on500Failure_publishesErrorAndKeepsListUnchanged() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueUpdateFailure(new ApiError("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();

        viewModel.requestUpdateSchedule(1L, sampleRequest("수정된 회의"));

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버 내부 오류가 발생했습니다.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals("팀 회의", viewModel.getAllSchedules().getValue().get(0).getTitle());
        assertEquals(1, repository.getFetchCount());
        assertEquals(1, repository.getUpdateCount());
    }

    // NETWORK 실패 시 연결 안내 메시지가 전달되고 목록은 그대로 유지되며 추가 조회하지 않는다.
    @Test
    public void requestDeleteSchedule_onNetworkFailure_publishesErrorAndKeepsListUnchanged() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleSchedule(1L, "팀 회의"),
                sampleSchedule(2L, "발표 준비")
        )));
        repository.enqueueDeleteFailure(new ApiError(
                ApiError.CODE_NETWORK,
                "서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요."
        ));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();

        viewModel.requestDeleteSchedule(1L);

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요.", event.getContentIfNotHandled());
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals(2, viewModel.getAllSchedules().getValue().size());
        assertEquals(1, repository.getFetchCount());
        assertEquals(1, repository.getDeleteCount());
    }

    // 대상 없음 접미사가 없는 NOT_FOUND 오류는 알림만 보내고 목록을 다시 조회하지 않는다.
    @Test
    public void requestDeleteSchedule_onPlainNotFound_doesNotRefetch() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueDeleteFailure(new ApiError("NOT_FOUND", "요청 주소를 찾을 수 없습니다."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        viewModel.requestDeleteSchedule(1L);

        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("요청 주소를 찾을 수 없습니다.", event.getContentIfNotHandled());
        assertEquals(1, repository.getFetchCount());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
    }

    // SCHEDULE_NOT_FOUND 실패 시 알림을 먼저 발행한 뒤 서버 목록을 정확히 1번 더 조회해 갱신한다.
    @Test
    public void requestDeleteSchedule_onScheduleNotFound_publishesErrorThenRefetchesOnce() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleSchedule(1L, "팀 회의"),
                sampleSchedule(2L, "발표 준비")
        )));
        repository.enqueueDeleteFailure(new ApiError("SCHEDULE_NOT_FOUND", "이미 삭제된 일정입니다."));
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(2L, "발표 준비"))));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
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
            viewModel.requestDeleteSchedule(1L);
        } finally {
            viewModel.getErrorEvent().removeObserver(observer);
        }

        assertEquals(Arrays.asList("error:이미 삭제된 일정입니다.", "fetch"), sequence);
        assertEquals(2, repository.getFetchCount());
        assertEquals(1, repository.getDeleteCount());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals(Long.valueOf(2L), viewModel.getAllSchedules().getValue().get(0).getId());
    }

    // SCHEDULE_NOT_FOUND 뒤 재조회도 네트워크 오류로 실패하면 더 이상 재조회하지 않는다.
    @Test
    public void requestDeleteSchedule_onScheduleNotFoundAndRefetchFailsWithNetwork_doesNotRefetchAgain() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueDeleteFailure(new ApiError("SCHEDULE_NOT_FOUND", "이미 삭제된 일정입니다."));
        repository.enqueueFetchFailure(new ApiError(
                ApiError.CODE_NETWORK,
                "서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요."
        ));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<String> emittedErrors = new ArrayList<>();
        Observer<Event<String>> observer = event -> {
            if (event != null) {
                emittedErrors.add(event.getContentIfNotHandled());
            }
        };
        viewModel.getErrorEvent().observeForever(observer);

        try {
            viewModel.requestDeleteSchedule(1L);
        } finally {
            viewModel.getErrorEvent().removeObserver(observer);
        }

        assertEquals(2, repository.getFetchCount());
        assertEquals(
                Arrays.asList("이미 삭제된 일정입니다.", "서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요."),
                emittedErrors
        );
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
    }

    // 재조회 자체가 _NOT_FOUND로 실패해도 추가 재조회 없이 멈춘다.
    @Test
    public void requestUpdateSchedule_onScheduleNotFoundAndRefetchFailsWithNotFound_doesNotLoop() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueUpdateFailure(new ApiError("SCHEDULE_NOT_FOUND", "수정할 일정이 없습니다."));
        repository.enqueueFetchFailure(new ApiError("SCHEDULE_NOT_FOUND", "일정 목록을 찾지 못했습니다."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        viewModel.requestUpdateSchedule(1L, sampleRequest("변경된 회의"));

        assertEquals(2, repository.getFetchCount());
        assertEquals(1, repository.getUpdateCount());
    }

    // 일정 추가가 성공하면 새 리스트 객체로 목록이 갱신된다.
    @Test
    public void requestCreateSchedule_onSuccess_addsScheduleWithNewListInstance() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueCreateSuccess(sampleScheduleDto(2L, "발표 준비"));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();

        viewModel.requestCreateSchedule(sampleRequest("발표 준비"));

        List<Schedule> afterList = viewModel.getAllSchedules().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(2, afterList.size());
        assertEquals(Long.valueOf(2L), afterList.get(1).getId());
        assertEquals("발표 준비", afterList.get(1).getTitle());
        assertNull(viewModel.getErrorEvent().getValue());
        assertEquals(1, repository.getFetchCount());
    }

    // 일정 수정이 성공하면 새 리스트 객체에 수정된 일정이 반영된다.
    @Test
    public void requestUpdateSchedule_onSuccess_replacesScheduleWithNewListInstance() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "팀 회의"))));
        repository.enqueueUpdateSuccess();

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();

        viewModel.requestUpdateSchedule(1L, sampleRequest("수정된 팀 회의"));

        List<Schedule> afterList = viewModel.getAllSchedules().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(1, afterList.size());
        assertEquals("수정된 팀 회의", afterList.get(0).getTitle());
        assertNull(viewModel.getErrorEvent().getValue());
    }

    // 일정 삭제가 성공하면 새 리스트 객체에서 해당 일정이 제거된다.
    @Test
    public void requestDeleteSchedule_onSuccess_removesScheduleWithNewListInstance() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleSchedule(1L, "팀 회의"),
                sampleSchedule(2L, "발표 준비")
        )));
        repository.enqueueDeleteSuccess();

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();

        viewModel.requestDeleteSchedule(1L);

        List<Schedule> afterList = viewModel.getAllSchedules().getValue();
        assertNotSame(beforeList, afterList);
        assertEquals(1, afterList.size());
        assertEquals(Long.valueOf(2L), afterList.get(0).getId());
        assertNull(viewModel.getErrorEvent().getValue());
    }
}
