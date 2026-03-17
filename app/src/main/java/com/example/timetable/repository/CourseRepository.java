package com.example.timetable.repository;

import com.example.timetable.dto.CourseCreateRequest;
import com.example.timetable.dto.CourseGradeUpdateRequest;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.SemesterGradeSummaryResponse;
import com.example.timetable.entity.Course;
import com.example.timetable.mapper.CourseMapper;
import com.example.timetable.network.CourseApiService;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
public class CourseRepository {
    private final CourseApiService apiService;
    public CourseRepository(CourseApiService apiService) {
        this.apiService = apiService;
    }
    public void createCourse(CourseCreateRequest request, final DataCallback<CourseResponseDto> callback) {
        apiService.createCourse(request).enqueue(new Callback<CourseResponseDto>() {
            @Override
            public void onResponse(Call<CourseResponseDto> call, Response<CourseResponseDto> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onFailure("Failed to create course: " + response.code());
                }
            }

            @Override
            public void onFailure(Call<CourseResponseDto> call, Throwable t) {
                callback.onFailure("Network error: " + t.getMessage());
            }
        });
    }
    public void updateCourse(Long courseId, CourseCreateRequest request, final DataCallback<CourseResponseDto> callback){
        apiService.updateCourse(courseId,request).enqueue(new Callback<CourseResponseDto>(){
            @Override
            public void onResponse(Call <CourseResponseDto> call,Response<CourseResponseDto> response){
                if(response.isSuccessful()){
                    callback.onSuccess(response.body());
                } else {
                    callback.onFailure("Failed to update course: " + response.code());
                }
            }
            @Override
            public void onFailure(Call<CourseResponseDto> call,Throwable t){
                callback.onFailure("Network error: " + t.getMessage());
            }
        });
    }


    // 1️⃣ [GET] 과목 리스트 가져오기
    public void fetchCourses(String semester, final DataCallback<List<Course>> callback) {
        apiService.getCourses(semester).enqueue(new Callback<List<CourseResponseDto>>() {
            @Override
            public void onResponse(Call<List<CourseResponseDto>> call, Response<List<CourseResponseDto>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    List<Course> entityList = CourseMapper.toEntityList(response.body());
                    callback.onSuccess(entityList);
                } else {
                    callback.onFailure("리스트 로딩 실패");
                }
            }
            @Override
            public void onFailure(Call<List<CourseResponseDto>> call, Throwable t) {
                callback.onFailure(t.getMessage());
            }
        });
    }
    public void fetchAllCourses(final DataCallback<List<Course>> callback){
        apiService.getAllCourses().enqueue(new Callback<List<CourseResponseDto>>(){
            @Override
            public void onResponse(Call<List<CourseResponseDto>> call,Response<List<CourseResponseDto>> response){
                if(response.isSuccessful() && response.body() != null){
                    List<Course> entityList = CourseMapper.toEntityList(response.body());
                    callback.onSuccess(entityList);
                } else {
                    callback.onFailure("Failed to fetch data: " + response.message());
                }
            }
            @Override
            public void onFailure(Call<List<CourseResponseDto>> call,Throwable t) {
                callback.onFailure("Network error: " + t.getMessage());
            }
        });
    }
    public void fetchSemesterSummary(String semester, final DataCallback<SemesterGradeSummaryResponse> callback){
            apiService.getGradeSummary(semester).enqueue(new Callback<SemesterGradeSummaryResponse>(){
                @Override
                public void onResponse(Call<SemesterGradeSummaryResponse> call,Response<SemesterGradeSummaryResponse> response){
                    if(response.isSuccessful() && response.body() != null){
                        callback.onSuccess(response.body());
                    } else {
                        callback.onFailure("Failed to fetch data: " + response.message());
                    }

                }
                @Override
                public void onFailure(Call<SemesterGradeSummaryResponse> call,Throwable t){
                    callback.onFailure("Network error: " + t.getMessage());
                }
            });

    }
    public void updateCourseGrade(Long courseId,String grade, final ActionCallback callback){
        CourseGradeUpdateRequest request = new CourseGradeUpdateRequest(grade);
        apiService.updateCourseGrade(courseId,request).enqueue(new Callback<Void>(){
            @Override
            public void onResponse(Call<Void> call,Response<Void> response){
                if(response.isSuccessful()){
                    callback.onSuccess();
                } else {
                    callback.onFailure("Failed to update grade: " + response.code());
                }
            }
            @Override
            public void onFailure(Call<Void> call,Throwable t){
                callback.onFailure("Network error: " + t.getMessage());
            }
        });
    }

    public void deleteCourse(Long courseId, final ActionCallback callback){
        apiService.deleteCourse(courseId).enqueue(new Callback<Void>(){
            @Override
            public void onResponse(Call<Void> call,Response<Void> response){
                if(response.isSuccessful()){
                    callback.onSuccess();
                } else {
                    callback.onFailure("Failed to delete course: " + response.code());
                }
            }
            @Override
            public void onFailure(Call<Void> call,Throwable t){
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
