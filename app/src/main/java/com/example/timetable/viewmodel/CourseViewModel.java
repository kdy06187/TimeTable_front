package com.example.timetable.viewmodel;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.timetable.entity.Course;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.repository.CourseRepository;

import java.util.ArrayList;
import java.util.List;

public class CourseViewModel extends ViewModel {
    private final MutableLiveData<List<Course>> allCourses = new MutableLiveData<>(new ArrayList<>());
    private CourseRepository repository;

    public CourseViewModel() {
        CourseApiService apiService = RetrofitClient.getCourseApiService();
        repository = new CourseRepository(apiService);
        fetchCoursesFromServer();
    }

    public MutableLiveData<List<Course>> getAllCourses(){
        return allCourses;
    }

    public void setAllCourses(List<Course> courses){
        allCourses.setValue(courses);
    }


    public void fetchCoursesFromServer(){
        repository.fetchAllCourses(new CourseRepository.DataCallback<List<Course>>() {
            @Override
            public void onSuccess(List<Course> data) {
                setAllCourses(data);
            }

            @Override
            public void onFailure(String errorMessage) {
                // 에러 처리 (예: 토스트 메시지, 로그 등)
            }
        });
    }

}
