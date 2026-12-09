package com.example.timetable.network;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseGradeUpdateRequestDto;
import com.example.timetable.dto.CourseResponseDto;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.Path;

public interface CourseApiService {
    @POST("/api/courses")
    Call<CourseResponseDto> createCourse(@Body CourseCreateRequestDto request);
    @PATCH("/api/courses/{id}")
    Call<CourseResponseDto> updateCourse(@Path("id") Long courseId, @Body CourseCreateRequestDto request);
    @GET("/api/courses")
    Call<List<CourseResponseDto>> getAllCourses();

    @PATCH("/api/courses/{id}/grade")
    Call<CourseResponseDto> updateCourseGrade(@Path("id") Long courseId, @Body CourseGradeUpdateRequestDto request);
    @DELETE("/api/courses/{id}")
    Call<Void> deleteCourse(@Path("id") Long id);
}
