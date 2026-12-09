package com.example.timetable.repository;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseGradeUpdateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.entity.Course;
import com.example.timetable.mapper.CourseMapper;
import com.example.timetable.network.ApiError;
import com.example.timetable.network.ApiErrorParser;
import com.example.timetable.network.CourseApiService;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

// 테스트에서 가짜 하위 클래스로 바꿔 끼우므로 클래스·메서드를 final로 만들지 않는다.
public class CourseRepository {
    private final CourseApiService apiService;

    public CourseRepository(CourseApiService apiService) {
        this.apiService = apiService;
    }

    public void createCourse(CourseCreateRequestDto request, final DataCallback<CourseResponseDto> callback) {
        apiService.createCourse(request).enqueue(new Callback<CourseResponseDto>() {
            @Override
            public void onResponse(Call<CourseResponseDto> call, Response<CourseResponseDto> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onFailure(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Call<CourseResponseDto> call, Throwable t) {
                callback.onFailure(ApiErrorParser.fromThrowable(t));
            }
        });
    }

    public void updateCourse(Long courseId, CourseCreateRequestDto request, final DataCallback<CourseResponseDto> callback) {
        apiService.updateCourse(courseId, request).enqueue(new Callback<CourseResponseDto>() {
            @Override
            public void onResponse(Call<CourseResponseDto> call, Response<CourseResponseDto> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onFailure(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Call<CourseResponseDto> call, Throwable t) {
                callback.onFailure(ApiErrorParser.fromThrowable(t));
            }
        });
    }

    public void fetchAllCourses(final DataCallback<List<Course>> callback) {
        apiService.getAllCourses().enqueue(new Callback<List<CourseResponseDto>>() {
            @Override
            public void onResponse(Call<List<CourseResponseDto>> call, Response<List<CourseResponseDto>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    List<Course> entityList = CourseMapper.toEntityList(response.body());
                    callback.onSuccess(entityList);
                } else {
                    callback.onFailure(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Call<List<CourseResponseDto>> call, Throwable t) {
                callback.onFailure(ApiErrorParser.fromThrowable(t));
            }
        });
    }

    public void updateCourseGrade(Long courseId, CourseGradeUpdateRequestDto dto, final DataCallback<CourseResponseDto> callback) {
        apiService.updateCourseGrade(courseId, dto).enqueue(new Callback<CourseResponseDto>() {
            @Override
            public void onResponse(Call<CourseResponseDto> call, Response<CourseResponseDto> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onFailure(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Call<CourseResponseDto> call, Throwable t) {
                callback.onFailure(ApiErrorParser.fromThrowable(t));
            }
        });
    }

    public void deleteCourse(Long courseId, final ActionCallback callback) {
        apiService.deleteCourse(courseId).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess();
                } else {
                    callback.onFailure(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                callback.onFailure(ApiErrorParser.fromThrowable(t));
            }
        });
    }

    public interface DataCallback<T> {
        void onSuccess(T data);
        void onFailure(ApiError error);
    }

    public interface ActionCallback {
        void onSuccess();
        void onFailure(ApiError error);
    }
}
