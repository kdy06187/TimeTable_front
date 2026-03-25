package com.example.timetable.repository;


import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.network.ScheduleApiService;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ScheduleRepository {
    private final ScheduleApiService apiService;
    public ScheduleRepository(ScheduleApiService apiService) {
        this.apiService = apiService;
    }
    public void createSchedule(ScheduleCreateRequestDto request,
                             final ScheduleRepository.DataCallback<ScheduleResponseDto> callback) {
        apiService.createCourse(request).enqueue(new Callback<ScheduleResponseDto>() {
            @Override
            public void onResponse(Call<ScheduleResponseDto> call, Response<ScheduleResponseDto> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onFailure("Failed to create course: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<ScheduleResponseDto> call, Throwable t) {
                callback.onFailure("Network error: " + t.getMessage());
            }
        });
    }

    public interface DataCallback<T> {
        void onSuccess(T data);
        void onFailure(String message);
    }

    public interface ActionCallback {
        void onSuccess();
        void onFailure(String message);
    }
}
