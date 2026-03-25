package com.example.timetable.viewmodel;

import android.widget.Toast;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseGradeUpdateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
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
        CourseApiService apiService = RetrofitClient.getInstance().create(CourseApiService.class);
        repository = new CourseRepository(apiService);
        fetchCoursesFromServer();
    }

    public MutableLiveData<List<Course>> getAllCourses(){
        return allCourses;
    }

    public void setAllCourses(List<Course> courses){
        allCourses.setValue(courses);
    }
    // 학기 필터링
    public List<Course> getCoursesBySemester(String semester){
        List<Course> filtered = new ArrayList<>();
        List<Course> currentList = allCourses.getValue();
        if(currentList != null){
            for(Course c : currentList){
                if(c.getSemester().equals(semester)){
                    filtered.add(c);
                }
            }
        }
        return filtered;
    }

    // 실제 서버 요청 함수 (추가)
    public void requestCreateCourse(CourseCreateRequestDto request) {
        repository.createCourse(request, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto dto) {
                Course newCourse = mapper.toEntity(dto);
                List<Course> currentList = allCourses.getValue();
                if (currentList != null) {
                    currentList.add(newCourse);
                    allCourses.setValue(currentList); // LiveData 업데이트
                }
            }
            @Override
            public void onFailure(String message) {

            }
        });
    }
    // 실제 서버 요청 함수 (수정)
    public void requestUpdateCourse(Long courseId, CourseCreateRequestDto request) {
        repository.updateCourse(courseId, request, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto dto) {
                Course updatedCourse = mapper.toEntity(dto);
                List<Course> courseList = allCourses.getValue();
                if(courseList != null){
                    for(int i = 0; i < courseList.size(); i++){
                        if(courseList.get(i).getId().equals(courseId)){
                            courseList.set(i, updatedCourse);
                            break;
                        }
                    }
                    allCourses.setValue(courseList); // LiveData 업데이트
                }
            }
            @Override
            public void onFailure(String message) {
            }
        });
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
    // 서버에 과목 삭제 요청을 보내는 메서드
    public void requestDeleteCourse(Long courseId){
        repository.deleteCourse(courseId, new CourseRepository.ActionCallback(){
            @Override
            public void onSuccess() {
                List<Course> currentList = allCourses.getValue();
                // 로컬 리스트에서도 해당 과목 제거
                currentList.removeIf(c -> c.getId().equals(courseId));
                allCourses.setValue(currentList); // LiveData 업데이트
            }
            @Override
            public void onFailure(String message) {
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
