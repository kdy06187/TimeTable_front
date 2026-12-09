package com.example.timetable.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.timetable.ServiceLocator;
import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseGradeUpdateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.entity.Course;
import com.example.timetable.mapper.CourseMapper;
import com.example.timetable.network.ApiError;
import com.example.timetable.repository.CourseRepository;

import java.util.ArrayList;
import java.util.List;

public class CourseViewModel extends ViewModel {
    private final MutableLiveData<List<Course>> allCourses = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Event<String>> errorEvent = new MutableLiveData<>();
    private final CourseRepository repository;

    // ViewModelProvider 기본 팩토리가 부르는 생성자
    public CourseViewModel() {
        this(ServiceLocator.courseRepository());
    }

    // 테스트에서 가짜 Repository를 넣을 때 쓰는 생성자
    public CourseViewModel(CourseRepository repository) {
        this.repository = repository;
        fetchCoursesFromServer();
    }

    public MutableLiveData<List<Course>> getAllCourses(){
        return allCourses;
    }

    public LiveData<Event<String>> getErrorEvent() {
        return errorEvent;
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

    public void requestCreateCourse(CourseCreateRequestDto request) {
        repository.createCourse(request, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto dto) {
                List<Course> newList = copyOfCourses();
                newList.add(CourseMapper.toEntity(dto));
                allCourses.setValue(newList);
            }

            @Override
            public void onFailure(ApiError error) {
                handleFailure(error);
            }
        });
    }

    public void requestUpdateCourse(Long courseId, CourseCreateRequestDto request) {
        repository.updateCourse(courseId, request, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto dto) {
                allCourses.setValue(replaceCourse(copyOfCourses(), CourseMapper.toEntity(dto)));
            }

            @Override
            public void onFailure(ApiError error) {
                handleFailure(error);
            }
        });
    }

    public void fetchCoursesFromServer(){
        repository.fetchAllCourses(new CourseRepository.DataCallback<List<Course>>() {
            @Override
            public void onSuccess(List<Course> data) {
                setAllCourses(data);
            }

            // 다시 불러오기가 또 실패해도 재조회하지 않는다(무한 반복 방지).
            @Override
            public void onFailure(ApiError error) {
                publishError(error);
            }
        });
    }

    public void requestDeleteCourse(Long courseId){
        repository.deleteCourse(courseId, new CourseRepository.ActionCallback(){
            @Override
            public void onSuccess() {
                List<Course> newList = copyOfCourses();
                newList.removeIf(c -> c.getId().equals(courseId));
                allCourses.setValue(newList);
            }

            @Override
            public void onFailure(ApiError error) {
                handleFailure(error);
            }
        });
    }

    public void updateCourseOnServer(Course updatedCourse){
        allCourses.setValue(replaceCourse(copyOfCourses(), updatedCourse));

        CourseGradeUpdateRequestDto dto = CourseMapper.EntityToGradeUpdateRequestDto(updatedCourse);
        repository.updateCourseGrade(updatedCourse.getId(), dto, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto data) {
            }

            @Override
            public void onFailure(ApiError error) {
                handleFailure(error);
            }
        });
    }

    // 실패를 화면 알림으로 보내고, 대상이 이미 사라진 경우에만 목록을 한 번 다시 불러온다.
    // 그 밖의 실패는 목록을 그대로 둔다.
    void handleFailure(ApiError error) {
        publishError(error);
        if (error.isNotFound()) {
            fetchCoursesFromServer();
        }
    }

    private void publishError(ApiError error) {
        errorEvent.setValue(new Event<>(error.getMessage()));
    }

    // LiveData가 들고 있는 리스트를 직접 고치면 관찰자가 변경을 놓칠 수 있어 항상 복사본을 고친다.
    private List<Course> copyOfCourses() {
        List<Course> current = allCourses.getValue();
        return current == null ? new ArrayList<>() : new ArrayList<>(current);
    }

    private static List<Course> replaceCourse(List<Course> list, Course course) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getId().equals(course.getId())) {
                list.set(i, course);
                break;
            }
        }
        return list;
    }
}
