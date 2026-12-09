package com.example.timetable.repository;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseGradeUpdateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.entity.Course;
import com.example.timetable.network.ApiError;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

// ViewModel 단위 테스트용 가짜 과목 저장소: 호출별 성공/실패 결과를 미리 쌓아 두고 호출 횟수를 기록한다.
public class FakeCourseRepository extends CourseRepository {

    private final Queue<Result<List<Course>>> fetchResults = new ArrayDeque<>();
    private final Queue<Result<CourseResponseDto>> createResults = new ArrayDeque<>();
    private final Queue<Result<CourseResponseDto>> updateResults = new ArrayDeque<>();
    private final Queue<Result<CourseResponseDto>> updateGradeResults = new ArrayDeque<>();
    private final Queue<Result<Void>> deleteResults = new ArrayDeque<>();

    private int fetchCount = 0;
    private int createCount = 0;
    private int updateCount = 0;
    private int updateGradeCount = 0;
    private int deleteCount = 0;

    private Runnable onFetchListener;

    private boolean deferUpdateGrade = false;
    private DataCallback<CourseResponseDto> pendingUpdateGradeCallback;
    private Long lastUpdateGradeCourseId;
    private CourseGradeUpdateRequestDto lastUpdateGradeRequest;

    public FakeCourseRepository() {
        super(null);
    }

    public void setOnFetchListener(Runnable listener) {
        this.onFetchListener = listener;
    }

    public void setDeferUpdateGrade(boolean defer) {
        this.deferUpdateGrade = defer;
    }

    public boolean hasPendingUpdateGrade() {
        return pendingUpdateGradeCallback != null;
    }

    public Long getLastUpdateGradeCourseId() {
        return lastUpdateGradeCourseId;
    }

    public CourseGradeUpdateRequestDto getLastUpdateGradeRequest() {
        return lastUpdateGradeRequest;
    }

    public void completePendingUpdateGradeSuccess(CourseResponseDto dto) {
        DataCallback<CourseResponseDto> callback = takePendingUpdateGradeCallback();
        callback.onSuccess(dto);
    }

    public void completePendingUpdateGradeFailure(ApiError error) {
        DataCallback<CourseResponseDto> callback = takePendingUpdateGradeCallback();
        callback.onFailure(error);
    }

    private DataCallback<CourseResponseDto> takePendingUpdateGradeCallback() {
        if (pendingUpdateGradeCallback == null) {
            throw new IllegalStateException("대기 중인 성적 수정 요청이 없습니다.");
        }
        DataCallback<CourseResponseDto> callback = pendingUpdateGradeCallback;
        pendingUpdateGradeCallback = null;
        return callback;
    }

    public void enqueueFetchSuccess(List<Course> courses) {
        fetchResults.add(Result.success(courses));
    }

    public void enqueueFetchFailure(ApiError error) {
        fetchResults.add(Result.failure(error));
    }

    public void enqueueCreateSuccess(CourseResponseDto dto) {
        createResults.add(Result.success(dto));
    }

    public void enqueueCreateFailure(ApiError error) {
        createResults.add(Result.failure(error));
    }

    public void enqueueUpdateSuccess(CourseResponseDto dto) {
        updateResults.add(Result.success(dto));
    }

    public void enqueueUpdateFailure(ApiError error) {
        updateResults.add(Result.failure(error));
    }

    public void enqueueUpdateGradeSuccess(CourseResponseDto dto) {
        updateGradeResults.add(Result.success(dto));
    }

    public void enqueueUpdateGradeFailure(ApiError error) {
        updateGradeResults.add(Result.failure(error));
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

    public int getUpdateGradeCount() {
        return updateGradeCount;
    }

    public int getDeleteCount() {
        return deleteCount;
    }

    @Override
    public void fetchAllCourses(DataCallback<List<Course>> callback) {
        fetchCount++;
        if (onFetchListener != null) {
            onFetchListener.run();
        }
        Result<List<Course>> result = pollOrThrow(fetchResults, "fetchAllCourses");
        if (result.success) {
            callback.onSuccess(result.data);
        } else {
            callback.onFailure(result.error);
        }
    }

    @Override
    public void createCourse(CourseCreateRequestDto request, DataCallback<CourseResponseDto> callback) {
        createCount++;
        Result<CourseResponseDto> result = pollOrThrow(createResults, "createCourse");
        if (result.success) {
            callback.onSuccess(result.data);
        } else {
            callback.onFailure(result.error);
        }
    }

    @Override
    public void updateCourse(Long courseId, CourseCreateRequestDto request, DataCallback<CourseResponseDto> callback) {
        updateCount++;
        Result<CourseResponseDto> result = pollOrThrow(updateResults, "updateCourse");
        if (result.success) {
            callback.onSuccess(result.data);
        } else {
            callback.onFailure(result.error);
        }
    }

    @Override
    public void updateCourseGrade(Long courseId, CourseGradeUpdateRequestDto dto, DataCallback<CourseResponseDto> callback) {
        updateGradeCount++;
        lastUpdateGradeCourseId = courseId;
        lastUpdateGradeRequest = dto;
        if (deferUpdateGrade) {
            pendingUpdateGradeCallback = callback;
            return;
        }
        Result<CourseResponseDto> result = pollOrThrow(updateGradeResults, "updateCourseGrade");
        if (result.success) {
            callback.onSuccess(result.data);
        } else {
            callback.onFailure(result.error);
        }
    }

    @Override
    public void deleteCourse(Long courseId, ActionCallback callback) {
        deleteCount++;
        Result<Void> result = pollOrThrow(deleteResults, "deleteCourse");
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
