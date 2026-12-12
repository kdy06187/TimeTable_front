package com.example.timetable.network;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.Path;

public interface ScheduleApiService {
    @POST("/api/schedules")
    Call<ScheduleResponseDto> createCourse(@Body ScheduleCreateRequestDto request);

    @GET("/api/schedules")
    Call<List<ScheduleResponseDto>> getSchedules();

    @PATCH("/api/schedules/{id}")
    Call<ScheduleResponseDto> updateSchedule(@Path("id") Long id, @Body ScheduleCreateRequestDto request);

    @DELETE("/api/schedules/{id}")
    Call<Void> deleteSchedule(@Path("id") Long id);
}
