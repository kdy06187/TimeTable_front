package com.example.timetable.viewmodel;

import androidx.annotation.Nullable;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

public class CourseViewModel extends ViewModel {
    public static final String DEFAULT_SEMESTER = "1학년 1학기";
    // 시간표 스피너와 학점 탭이 같은 순서로 보여 준다.
    public static final List<String> SEMESTERS = Collections.unmodifiableList(Arrays.asList(
            "1학년 1학기", "1학년 2학기",
            "2학년 1학기", "2학년 2학기",
            "3학년 1학기", "3학년 2학기",
            "4학년 1학기", "4학년 2학기"));

    private final MutableLiveData<List<Course>> allCourses = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Event<String>> errorEvent = new MutableLiveData<>();
    // 목록이 처음부터 빈 리스트라서, "아직 못 불러옴"과 "불러왔는데 0개"를 이 값으로 구분한다.
    private final MutableLiveData<Boolean> hasLoaded = new MutableLiveData<>(false);
    // 목록 조회 응답을 기다리는 중인지. 그동안은 같은 조회를 또 보내지 않는다.
    private boolean fetching;
    private final CourseRepository repository;
    // 시간표·학점 탭이 함께 보는 학기. 탭을 바꿔 화면이 새로 만들어져도 유지된다.
    private String selectedSemester = DEFAULT_SEMESTER;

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

    public LiveData<Boolean> getHasLoaded() {
        return hasLoaded;
    }

    // 열어 둔 과목이 이미 없을 때 화면에 알린다. 서버가 준 문구가 없으면 기본 문구를 쓴다.
    public void notifyCourseNotFound(@Nullable String serverMessage) {
        errorEvent.setValue(new Event<>(notFoundMessage(serverMessage)));
    }

    public static String notFoundMessage(@Nullable String serverMessage) {
        if (serverMessage == null || serverMessage.trim().isEmpty()) return "과목을 찾을 수 없습니다.";
        return serverMessage;
    }

    public String getSelectedSemester() {
        return selectedSemester;
    }

    public void setSelectedSemester(String semester) {
        if (semester != null) selectedSemester = semester;
    }

    // 목록에 없는 학기면 첫 학기 위치를 돌려준다.
    public static int semesterIndex(String semester) {
        return Math.max(SEMESTERS.indexOf(semester), 0);
    }

    public int getSelectedSemesterIndex() {
        return semesterIndex(selectedSemester);
    }

    @Nullable
    public Course getCourseById(Long id) {
        List<Course> list = allCourses.getValue();
        if (list == null || id == null) return null;
        for (Course c : list) {
            if (id.equals(c.getId())) return c;
        }
        return null;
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
        requestCreateCourse(request, null);
    }

    public void requestCreateCourse(CourseCreateRequestDto request, SuccessListener<Course> onCreated) {
        requestCreateCourse(request, onCreated, null);
    }

    // 목록을 바꾸기 전에 알려 주어, 화면이 다시 그려질 때 성공 후 처리(예: 색 저장)가 이미 끝나 있게 한다.
    // onFailure는 오류 알림을 보낸 뒤 불린다(입력 화면이 버튼을 다시 켜는 용도).
    public void requestCreateCourse(CourseCreateRequestDto request, SuccessListener<Course> onCreated,
                                    Runnable onFailure) {
        repository.createCourse(request, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto dto) {
                Course created = CourseMapper.toEntity(dto);
                if (onCreated != null) onCreated.onSuccess(created);
                List<Course> newList = copyOfCourses();
                newList.add(created);
                allCourses.setValue(newList);
                refetchIfNotLoaded();
            }

            @Override
            public void onFailure(ApiError error) {
                handleFailure(error);
                runIfPresent(onFailure);
            }
        });
    }

    public void requestUpdateCourse(Long courseId, CourseCreateRequestDto request) {
        requestUpdateCourse(courseId, request, null);
    }

    public void requestUpdateCourse(Long courseId, CourseCreateRequestDto request, SuccessListener<Long> onUpdated) {
        requestUpdateCourse(courseId, request, onUpdated, null);
    }

    public void requestUpdateCourse(Long courseId, CourseCreateRequestDto request, SuccessListener<Long> onUpdated,
                                    Runnable onFailure) {
        repository.updateCourse(courseId, request, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto dto) {
                if (onUpdated != null) onUpdated.onSuccess(courseId);
                allCourses.setValue(replaceCourse(copyOfCourses(), CourseMapper.toEntity(dto)));
            }

            @Override
            public void onFailure(ApiError error) {
                handleFailure(error);
                runIfPresent(onFailure);
            }
        });
    }

    public void fetchCoursesFromServer(){
        // 응답이 요청 호출 안에서 바로 올 수도 있어 보내기 전에 표시한다.
        fetching = true;
        repository.fetchAllCourses(new CourseRepository.DataCallback<List<Course>>() {
            @Override
            public void onSuccess(List<Course> data) {
                fetching = false;
                // 목록 관찰자가 불릴 때 이미 true여야 하므로 목록보다 먼저 바꾼다.
                hasLoaded.setValue(true);
                setAllCourses(data);
            }

            // 다시 불러오기가 또 실패해도 재조회하지 않는다(무한 반복 방지).
            @Override
            public void onFailure(ApiError error) {
                fetching = false;
                publishError(error);
            }
        });
    }

    public void requestDeleteCourse(Long courseId){
        requestDeleteCourse(courseId, null);
    }

    public void requestDeleteCourse(Long courseId, SuccessListener<Long> onDeleted){
        requestDeleteCourse(courseId, onDeleted, null);
    }

    public void requestDeleteCourse(Long courseId, SuccessListener<Long> onDeleted, Runnable onFailure){
        requestDeleteCourse(courseId, onDeleted, onFailure, null);
    }

    // onNotFound가 있으면 "이미 없는 과목" 실패는 알림을 띄우지 않고 서버 문구를 넘긴다.
    // 시트 안에 띄운 알림은 시트가 닫힐 때 함께 사라지므로, 시트가 먼저 닫힌 뒤 직접 알리게 한다.
    public void requestDeleteCourse(Long courseId, SuccessListener<Long> onDeleted, Runnable onFailure,
                                    @Nullable Consumer<String> onNotFound){
        repository.deleteCourse(courseId, new CourseRepository.ActionCallback(){
            @Override
            public void onSuccess() {
                if (onDeleted != null) onDeleted.onSuccess(courseId);
                List<Course> newList = copyOfCourses();
                newList.removeIf(c -> c.getId().equals(courseId));
                allCourses.setValue(newList);
                refetchIfNotLoaded();
            }

            @Override
            public void onFailure(ApiError error) {
                if (onNotFound != null && error.isNotFound()) {
                    onNotFound.accept(error.getMessage());
                    fetchCoursesFromServer();
                    return;
                }
                handleFailure(error);
                runIfPresent(onFailure);
            }
        });
    }

    // 요청 전에는 목록을 바꾸지 않는다. 성공하면 서버가 돌려준 과목으로 바꾸고,
    // 실패하면 같은 내용의 새 목록을 다시 넣어 화면의 스피너·체크박스를 원래 값으로 되돌린다.
    public void updateCourseOnServer(Course changedCopy){
        CourseGradeUpdateRequestDto dto = CourseMapper.EntityToGradeUpdateRequestDto(changedCopy);
        repository.updateCourseGrade(changedCopy.getId(), dto, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto data) {
                allCourses.setValue(replaceCourse(copyOfCourses(), CourseMapper.toEntity(data)));
            }

            @Override
            public void onFailure(ApiError error) {
                allCourses.setValue(copyOfCourses());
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

    // 첫 조회가 실패했으면 지금 목록은 서버 전체가 아니라 이번에 바꾼 것만 담고 있다.
    // 한 번 다시 불러와야 빈 목록 안내·학점 요약이 실제 목록 기준으로 보인다. 조회 중이면 그 응답을 기다린다.
    private void refetchIfNotLoaded() {
        if (fetching || Boolean.TRUE.equals(hasLoaded.getValue())) return;
        fetchCoursesFromServer();
    }

    private static void runIfPresent(Runnable action) {
        if (action != null) action.run();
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
