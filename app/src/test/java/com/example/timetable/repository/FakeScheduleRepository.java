package com.example.timetable.repository;

import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Schedule;
import com.example.timetable.network.ApiError;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

// ViewModel 단위 테스트용 가짜 일정 저장소: 호출별 성공/실패 결과를 미리 쌓아 두고 호출 횟수를 기록한다.
public class FakeScheduleRepository extends ScheduleRepository {

    private final Queue<Result<List<Schedule>>> fetchResults = new ArrayDeque<>();
    private final Queue<Result<ScheduleResponseDto>> createResults = new ArrayDeque<>();
    private final Queue<Result<ScheduleResponseDto>> updateResults = new ArrayDeque<>();
    private final Queue<Result<Void>> deleteResults = new ArrayDeque<>();

    private int fetchCount = 0;
    private int createCount = 0;
    private int updateCount = 0;
    private int deleteCount = 0;

    private Runnable onFetchListener;

    public FakeScheduleRepository() {
        super(null);
    }

    public void setOnFetchListener(Runnable listener) {
        this.onFetchListener = listener;
    }

    public void enqueueFetchSuccess(List<Schedule> schedules) {
        fetchResults.add(Result.success(schedules));
    }

    public void enqueueFetchFailure(ApiError error) {
        fetchResults.add(Result.failure(error));
    }

    public void enqueueCreateSuccess(ScheduleResponseDto dto) {
        createResults.add(Result.success(dto));
    }

    public void enqueueCreateFailure(ApiError error) {
        createResults.add(Result.failure(error));
    }

    public void enqueueUpdateSuccess() {
        updateResults.add(Result.success(null));
    }

    public void enqueueUpdateSuccess(ScheduleResponseDto dto) {
        updateResults.add(Result.success(dto));
    }

    public void enqueueUpdateFailure(ApiError error) {
        updateResults.add(Result.failure(error));
    }

    public void enqueueDeleteSuccess() {
        deleteResults.add(Result.success(null));
    }

    public void enqueueDeleteFailure(ApiError error) {
        deleteResults.add(Result.failure(error));
    }

    public int getFetchCount() {
        return fetchCount;
    }

    public int getCreateCount() {
        return createCount;
    }

    public int getUpdateCount() {
        return updateCount;
    }

    public int getDeleteCount() {
        return deleteCount;
    }

    @Override
    public void fetchSchedule(DataCallback<List<Schedule>> callback) {
        fetchCount++;
        if (onFetchListener != null) {
            onFetchListener.run();
        }
        Result<List<Schedule>> result = pollOrThrow(fetchResults, "fetchSchedule");
        if (result.success) {
            callback.onSuccess(result.data);
        } else {
            callback.onFailure(result.error);
        }
    }

    @Override
    public void createSchedule(ScheduleCreateRequestDto request, DataCallback<ScheduleResponseDto> callback) {
        createCount++;
        Result<ScheduleResponseDto> result = pollOrThrow(createResults, "createSchedule");
        if (result.success) {
            callback.onSuccess(result.data);
        } else {
            callback.onFailure(result.error);
        }
    }

    @Override
    public void updateSchedule(Long id, ScheduleCreateRequestDto dto, DataCallback<ScheduleResponseDto> callback) {
        updateCount++;
        Result<ScheduleResponseDto> result = pollOrThrow(updateResults, "updateSchedule");
        if (result.success) {
            ScheduleResponseDto response = result.data != null
                    ? result.data
                    : new ScheduleResponseDto(
                            id, dto.getTitle(), dto.getMemo(), dto.getStartTime(), dto.getEndTime());
            callback.onSuccess(response);
        } else {
            callback.onFailure(result.error);
        }
    }

    @Override
    public void deleteSchedule(Long id, ActionCallback callback) {
        deleteCount++;
        Result<Void> result = pollOrThrow(deleteResults, "deleteSchedule");
        if (result.success) {
            callback.onSuccess();
        } else {
            callback.onFailure(result.error);
        }
    }

    private static <T> Result<T> pollOrThrow(Queue<Result<T>> queue, String methodName) {
        Result<T> result = queue.poll();
        if (result == null) {
            throw new IllegalStateException("예정되지 않은 가짜 저장소 호출입니다: " + methodName);
        }
        return result;
    }

    private static final class Result<T> {
        final boolean success;
        final T data;
        final ApiError error;

        private Result(boolean success, T data, ApiError error) {
            this.success = success;
            this.data = data;
            this.error = error;
        }

        static <T> Result<T> success(T data) {
            return new Result<>(true, data, null);
        }

        static <T> Result<T> failure(ApiError error) {
            return new Result<>(false, null, error);
        }
    }
}
