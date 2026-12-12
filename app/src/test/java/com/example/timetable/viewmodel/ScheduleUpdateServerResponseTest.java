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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class ScheduleUpdateServerResponseTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private static Schedule sampleSchedule(Long id, String title) {
        return new Schedule(id, title, "기존 메모", "2026-05-01T09:00:00", "2026-05-01T10:00:00");
    }

    @Test
    public void requestUpdateSchedule_onSuccess_updatesListWithServerResponseNotRequestValues() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "기존 제목"))));
        ScheduleResponseDto serverResponse = new ScheduleResponseDto(
                1L,
                "서버가 보정한 제목",
                "서버가 보정한 메모",
                "2026-05-02T14:00",
                "2026-05-02T15:30"
        );
        repository.enqueueUpdateSuccess(serverResponse);

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        ScheduleCreateRequestDto request = new ScheduleCreateRequestDto(
                "요청 제목",
                "요청 메모",
                "2026-05-02T14:00:00",
                "2026-05-02T15:00:00"
        );

        viewModel.requestUpdateSchedule(1L, request);

        List<Schedule> schedules = viewModel.getAllSchedules().getValue();
        assertNotNull(schedules);
        assertEquals(1, schedules.size());
        Schedule updated = schedules.get(0);
        assertEquals(Long.valueOf(1L), updated.getId());
        assertEquals("서버가 보정한 제목", updated.getTitle());
        assertEquals("서버가 보정한 메모", updated.getMemo());
        assertEquals("2026-05-02T14:00", updated.getStartTime());
        assertEquals("2026-05-02T15:30", updated.getEndTime());
    }

    @Test
    public void requestUpdateSchedule_withMultipleSchedules_replacesOnlyMatchingScheduleAtSameIndex() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleSchedule(1L, "첫 번째"),
                sampleSchedule(2L, "두 번째"),
                sampleSchedule(3L, "세 번째")
        )));
        repository.enqueueUpdateSuccess(new ScheduleResponseDto(
                2L, "서버 수정 두 번째", "서버 메모", "2026-05-03T11:00", "2026-05-03T12:00"
        ));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        ScheduleCreateRequestDto request = new ScheduleCreateRequestDto(
                "요청 두 번째", "요청 메모", "2026-05-03T11:00:00", "2026-05-03T12:00:00"
        );

        viewModel.requestUpdateSchedule(2L, request);

        List<Schedule> schedules = viewModel.getAllSchedules().getValue();
        assertNotNull(schedules);
        assertEquals(3, schedules.size());
        assertEquals("첫 번째", schedules.get(0).getTitle());
        assertEquals("서버 수정 두 번째", schedules.get(1).getTitle());
        assertEquals("서버 메모", schedules.get(1).getMemo());
        assertEquals("세 번째", schedules.get(2).getTitle());
    }

    @Test
    public void requestUpdateSchedule_whenServerResponseHasEmptyOrNullMemo_usesServerMemoInsteadOfRequest() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "기존 제목"))));
        repository.enqueueUpdateSuccess(new ScheduleResponseDto(
                1L, "첫 수정 응답", "", "2026-05-01T10:00", "2026-05-01T11:00"
        ));
        repository.enqueueUpdateSuccess(new ScheduleResponseDto(
                1L, "둘째 수정 응답", null, "2026-05-01T12:00", "2026-05-01T13:00"
        ));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        ScheduleCreateRequestDto requestWithMemo = new ScheduleCreateRequestDto(
                "요청 제목", "요청 메모", "2026-05-01T10:00:00", "2026-05-01T11:00:00"
        );

        viewModel.requestUpdateSchedule(1L, requestWithMemo);
        Schedule firstUpdated = viewModel.getAllSchedules().getValue().get(0);
        assertEquals("첫 수정 응답", firstUpdated.getTitle());
        assertEquals("", firstUpdated.getMemo());

        viewModel.requestUpdateSchedule(1L, requestWithMemo);
        Schedule secondUpdated = viewModel.getAllSchedules().getValue().get(0);
        assertEquals("둘째 수정 응답", secondUpdated.getTitle());
        assertNull(secondUpdated.getMemo());
    }

    @Test
    public void requestUpdateSchedule_whenTargetIdDoesNotExistOrIsNull_keepsExistingListUnchanged() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "기존 제목"))));
        repository.enqueueUpdateSuccess(new ScheduleResponseDto(
                999L, "없는 일정 응답", "메모", "2026-05-01T10:00", "2026-05-01T11:00"
        ));
        repository.enqueueUpdateSuccess(new ScheduleResponseDto(
                null, "널 ID 응답", "메모", "2026-05-01T10:00", "2026-05-01T11:00"
        ));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        ScheduleCreateRequestDto request = new ScheduleCreateRequestDto(
                "요청 제목", "요청 메모", "2026-05-01T10:00:00", "2026-05-01T11:00:00"
        );

        viewModel.requestUpdateSchedule(999L, request);
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals("기존 제목", viewModel.getAllSchedules().getValue().get(0).getTitle());

        viewModel.requestUpdateSchedule(null, request);
        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals(1, viewModel.getAllSchedules().getValue().size());
        assertEquals("기존 제목", viewModel.getAllSchedules().getValue().get(0).getTitle());
    }

    @Test
    public void requestUpdateSchedule_onFailure_keepsOriginalScheduleAndPublishesError() {
        FakeScheduleRepository repository = new FakeScheduleRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleSchedule(1L, "기존 제목"))));
        repository.enqueueUpdateFailure(new ApiError("EMPTY_BODY", "응답 본문이 비어 있습니다."));

        ScheduleViewModel viewModel = new ScheduleViewModel(repository);
        List<Schedule> beforeList = viewModel.getAllSchedules().getValue();
        ScheduleCreateRequestDto request = new ScheduleCreateRequestDto(
                "요청 제목", "요청 메모", "2026-05-01T10:00:00", "2026-05-01T11:00:00"
        );

        viewModel.requestUpdateSchedule(1L, request);

        assertSame(beforeList, viewModel.getAllSchedules().getValue());
        assertEquals("기존 제목", viewModel.getAllSchedules().getValue().get(0).getTitle());
        Event<String> errorEvent = viewModel.getErrorEvent().getValue();
        assertNotNull(errorEvent);
        assertEquals("응답 본문이 비어 있습니다.", errorEvent.getContentIfNotHandled());
    }
}
