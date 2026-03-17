package com.example.timetable.viewmodel;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.timetable.entity.Course;

import java.util.ArrayList;
import java.util.List;

public class CourseViewModel extends ViewModel {
    private final MutableLiveData<List<Course>> allCourses = new MutableLiveData<>(new ArrayList<>());

    public MutableLiveData<List<Course>> getAllCourses(){
        return allCourses;
    }

    public void setAllCourses(List<Course> courses){
        allCourses.setValue(courses);
    }

}
