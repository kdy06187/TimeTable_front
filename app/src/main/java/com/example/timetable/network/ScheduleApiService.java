package com.example.timetable.network;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.POST;

public interface ScheduleApiService {
    @POST("/api/schedules")
    Call<ScheduleResponseDto> createCourse(@Body ScheduleCreateRequestDto request);
}
