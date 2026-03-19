package com.example.timetable.viewmodel;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.timetable.dto.CourseGradeUpdateRequestDto;
import com.example.timetable.entity.Course;
import com.example.timetable.mapper.CourseMapper;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.repository.CourseRepository;

import java.util.ArrayList;
import java.util.List;

public class CourseViewModel extends ViewModel {
    private final MutableLiveData<List<Course>> allCourses = new MutableLiveData<>(new ArrayList<>());
    private CourseRepository repository;
    private CourseMapper mapper = new CourseMapper();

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


    // 서버에서 과목 리스트를 가져오는 메서드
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
    // 서버에 과목 업데이트 요청을 보내는 메서드
    public void updateCourseOnServer(Course updatedCourse){
        // 1. LiveData에서 현재 과목 리스트를 가져와서 업데이트된 과목으로 교체
        List<Course> currentList = allCourses.getValue();
        if(currentList != null){
            for(int i = 0; i < currentList.size();i++){
                if(currentList.get(i).getId().equals(updatedCourse.getId())){
                    currentList.set(i, updatedCourse);
                    break;
                }
            }
            allCourses.setValue(currentList); // LiveData 업데이트
        }
        // 2. CourseMapper를 사용해서 CourseGradeUpdateRequestDto로 변환
        CourseGradeUpdateRequestDto dto = mapper.EntityToGradeUpdateRequestDto(updatedCourse);
        // 3. CourseRepository의 updateCourseGrade 메서드를 호출해서 서버에 PATCH 요청 보내기
        repository.updateCourseGrade(updatedCourse.getId(), dto, new CourseRepository.ActionCallback() {
            @Override
            public void onSuccess() {

            }

            @Override
            public void onFailure(String message) {

            }
        });
    }



}
