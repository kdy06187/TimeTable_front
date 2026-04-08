package com.example.timetable.repository;


import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.Schedule;
import com.example.timetable.mapper.CourseMapper;
import com.example.timetable.mapper.ScheduleMapper;
import com.example.timetable.network.ScheduleApiService;

import java.util.List;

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

    public void fetchSchedule(final DataCallback<List<Schedule>> callback){
        apiService.getSchedules().enqueue(new Callback<List<ScheduleResponseDto>>(){
            @Override
            public void onResponse(Call<List<ScheduleResponseDto>> call,Response<List<ScheduleResponseDto>> response){
                if(response.isSuccessful() && response.body() != null){
                    List<Schedule> entityList = ScheduleMapper.toEntityList(response.body());
                    callback.onSuccess(entityList);
                } else {
                    callback.onFailure("Failed to fetch data: " + response.message());
                }
            }

            @Override
            public void onFailure(Call<List<ScheduleResponseDto>> call,Throwable t) {
                callback.onFailure("Network error: " + t.getMessage());
            }

        });
    }
    public void updateSchedule(Long id, ScheduleCreateRequestDto dto, final ActionCallback callback){
        apiService.updateSchedule(id,dto).enqueue(new Callback<Void>(){
            @Override
            public void onResponse(Call<Void> call, Response<Void> response){
                if(response.isSuccessful()){
                    callback.onSuccess();
                }
                else{
                    callback.onFailure("Failed to update schedule: " + response.code());
                }
            }
            @Override
            public void onFailure(Call<Void> call, Throwable t){
                callback.onFailure("Network error: " + t.getMessage());
            }
        });
    }

    public void deleteSchedule(Long id, final ActionCallback callback){
        apiService.deleteSchedule(id).enqueue(new Callback<Void>(){
            @Override
            public void onResponse(Call<Void> call, Response<Void> response){
                if(response.isSuccessful()){
                    callback.onSuccess();
                }
                else{
                    callback.onFailure("Failed to delete schedule: " + response.code());
                }
            }
            @Override
            public void onFailure(Call<Void> call, Throwable t){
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
