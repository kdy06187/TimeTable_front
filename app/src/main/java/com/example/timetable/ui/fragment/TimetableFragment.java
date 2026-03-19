package com.example.timetable.ui.fragment;



import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import com.example.timetable.R;
import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;
import com.example.timetable.mapper.CourseMapper;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.ui.dialog.CourseBottomSheet;
import com.example.timetable.ui.dialog.CourseEditBottomSheet;

import java.util.ArrayList;
import java.util.List;

public class TimetableFragment extends Fragment {
    private List<Course> courseList = new ArrayList<>();
    private long tempIdCounter = 1L;
    private CourseRepository repository;
    private CourseMapper mapper = new CourseMapper();
    private final String CURRENT_SEMESTER = "1학년 1학기"; // 현재 학기 고정

    private RelativeLayout blockLayer; // 시간표 블록을 담을 레이아웃

    // 1. 화면 그리기 (onCreateView)
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        // 기존 activity_timetable.xml 레이아웃 사용!
        return inflater.inflate(R.layout.activity_timetable, container, false);
    }
    // 2. 로직 실행 (onViewCreated)
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        CourseApiService apiService = RetrofitClient.getCourseApiService();
        repository = new CourseRepository(apiService);

        blockLayer = view.findViewById(R.id.layer_blocks); // 시간표 블록을 담을 레이아웃 참조
        // 1️⃣ 툴바 설정 (이게 있어야 상단 메뉴가 보입니다)
        Toolbar toolbar = view.findViewById(R.id.toolbar);
        toolbar.inflateMenu(R.menu.timetable_menu); // 메뉴 XML 연결
        toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();

            if (id == R.id.action_add_course) {
                // (+) 버튼 클릭 시 -> 과목 추가 다이얼로그 띄우기
                showAddCourseDialog();
                return true;
            }
            else if (id == R.id.action_change_semester) {
                // (학기) 버튼 클릭 시 -> 학기 선택 다이얼로그 (구현 예정)
                Toast.makeText(getActivity(), "학기 변경 기능 준비 중", Toast.LENGTH_SHORT).show();
                return true;
            }

            return false;
        });

        // 📌 화면이 처음 열릴 때 서버에서 과목 데이터 불러오기
        requestGetCourses(CURRENT_SEMESTER);
    }
    // 🛠️ 쟁반(Container)에 붕어빵(입력 칸)을 하나 추가하는 함수
    private void addScheduleInputRow(LinearLayout container) {
        View rowView = LayoutInflater.from(requireContext()).inflate(R.layout.item_schedule_input, container, false);

        Spinner spDay = rowView.findViewById(R.id.spinner_day);
        Spinner spStart = rowView.findViewById(R.id.spinner_start_period);
        Spinner spEnd = rowView.findViewById(R.id.spinner_end_period);
        View btnRemove = rowView.findViewById(R.id.btn_remove_schedule);

        // 1. 스피너에 들어갈 목록 데이터
        String[] days = {"월요일", "화요일", "수요일", "목요일", "금요일"};
        String[] periods = {"1교시", "2교시", "3교시", "4교시", "5교시", "6교시", "7교시", "8교시", "9교시", "10교시"};

        // 2. 어댑터 생성 및 연결 (기본 안드로이드 드롭다운 디자인 사용)
        ArrayAdapter<String> dayAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, days);
        spDay.setAdapter(dayAdapter);

        ArrayAdapter<String> periodAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, periods);
        spStart.setAdapter(periodAdapter);
        spEnd.setAdapter(periodAdapter);

        // 삭제 버튼
        btnRemove.setOnClickListener(v -> container.removeView(rowView));

        // 쟁반에 붙이기
        container.addView(rowView);
    }
    // =========================================================================
    // 일정 추가
    // =========================================================================
    private void addSchedule(Course course,RelativeLayout blockLayer){
        int timeColumnWidth = dpToPx(50);
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int dayWidth = (screenWidth - timeColumnWidth) / 5; // 5일 기준
        int timeHeight = dpToPx(80); // 1시간 블록 높이 (예시)

        for(CourseTime time : course.getTimes()) {
            View block = getLayoutInflater().inflate(R.layout.item_course_block, blockLayer, false);

            TextView tvTitle = block.findViewById(R.id.tv_block_title);
            TextView tvprofessor = block.findViewById(R.id.tv_block_professor);
            tvTitle.setText(course.getTitle());
            tvprofessor.setText(course.getProfessor());

            int marginLeft = timeColumnWidth + (time.getDayOfWeek() * dayWidth);
            int marginTop = (time.getStartTime() - 1) * timeHeight;
            int blockHeight = time.getEndTime() * timeHeight;

            RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(dayWidth, blockHeight);
            params.leftMargin = marginLeft;
            params.topMargin = marginTop;
            params.rightMargin = dpToPx(1);  // 우측 여백 살짝
            params.bottomMargin = dpToPx(1); // 하단 여백 살짝

            block.setLayoutParams(params);
            block.setOnClickListener(v -> {
                showCourseBottomSheet(course);
            });
            blockLayer.addView(block);
        }
    }
    private void refreshTimetableUI() {
        // 💣 1. 기존에 그려진 블록들 몽땅 폭파! (이게 없어서 중복된 겁니다)
        blockLayer.removeAllViews();
        // 🎨 2. 업데이트된 리스트(localCourseList)를 보고 처음부터 다시 예쁘게 그리기
        for (Course c : courseList) {
            addSchedule(c,blockLayer);
        }
    }
    private void showCourseBottomSheet(Course course) {
        CourseBottomSheet bottomSheet = new CourseBottomSheet();

        // 데이터와 클릭 시 할 일(리스너)을 바텀 시트에 넘겨줍니다.
        bottomSheet.setCourseData(course, new CourseBottomSheet.CourseActionListener() {
            @Override
            public void onEditClick(Course course) {
                CourseEditBottomSheet editBottomSheet = new CourseEditBottomSheet();
                editBottomSheet.setSetupData(course,(request,courseId)->{
                    requestUpdateCourse(courseId, request);
                });
                editBottomSheet.show(getChildFragmentManager(), "CourseEditBottomSheet");
            }
            @Override
            public void onDeleteClick(Course course) {
                // 서버로 삭제 요청 보내기 (DELETE API)
                requestDeleteCourse(course.getId());
            }
        });

        // 프래그먼트 매니저를 통해 화면에 띄웁니다!
        bottomSheet.show(getChildFragmentManager(), "CourseBottomSheet");
    }

    // =========================================================================
    // ➕ 과목 추가 (POST) 영역
    // =========================================================================
    private void showAddCourseDialog() {
        CourseEditBottomSheet bottomSheet = new CourseEditBottomSheet();
        bottomSheet.setSetupData(null,(request,courseId)->{
                requestCreateCourse(request);
            });
        bottomSheet.show(getChildFragmentManager(), "CourseEditBottomSheet");
    }

    // 실제 서버 요청 함수 (추가)
    private void requestCreateCourse(CourseCreateRequestDto request) {
        repository.createCourse(request, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto dto) {
                Toast.makeText(getActivity(), "과목 추가 완료!", Toast.LENGTH_SHORT).show();
                Course newCourse = mapper.toEntity(dto);
                courseList.add(newCourse); // 로컬 리스트에도 새 과목 추가
                refreshTimetableUI(); // UI 새로고침
            }

            @Override
            public void onFailure(String message) {
                Toast.makeText(getActivity(), "추가 실패: " + message, Toast.LENGTH_SHORT).show();
            }
        });
    }
    // 실제 서버 요청 함수 (수정)
    private void requestUpdateCourse(Long courseId, CourseCreateRequestDto request) {
        repository.updateCourse(courseId, request, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto dto) {
                Course updatedCourse = mapper.toEntity(dto);
                // 로컬 리스트에서 해당 과목 찾아서 업데이트
                for (int i = 0; i < courseList.size(); i++) {
                    if (courseList.get(i).getId().equals(courseId)) {
                        courseList.set(i, updatedCourse);
                        break;
                    }
                }
                refreshTimetableUI(); // UI 새로고침

                Toast.makeText(getActivity(), "과목 수정 완료!", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(String message) {
                Toast.makeText(getActivity(), "수정 실패: " + message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    //========================================================================
    // 과목 로드 (GET) 영역
    // =========================================================================
    private void requestGetCourses(String semester){
        repository.fetchCourses(semester, new CourseRepository.DataCallback<List<Course>>() {
            @Override
            public void onSuccess(List<Course> courses) {
                courseList = courses; // 서버에서 받아온 과목 리스트로 로컬 리스트 업데이트
                refreshTimetableUI(); // UI 새로고침
            }

            @Override
            public void onFailure(String message) {
                Toast.makeText(getActivity(), "과목 불러오기 실패: " + message, Toast.LENGTH_SHORT).show();
            }
        });
    }
    // =========================================================================
    // 🗑️ 과목 삭제 (DELETE) 영역
    // =========================================================================
    private void requestDeleteCourse(Long courseId){
        repository.deleteCourse(courseId, new CourseRepository.ActionCallback(){
            @Override
            public void onSuccess(){
                Toast.makeText(getContext(), "과목 삭제 완료!", Toast.LENGTH_SHORT).show();
                // 로컬 리스트에서도 해당 과목 제거
                courseList.removeIf(c -> c.getId().equals(courseId));
                refreshTimetableUI(); // UI 새로고침
            }
            @Override
            public void onFailure(String message) {
                Toast.makeText(getContext(), "과목 삭제 실패: " + message, Toast.LENGTH_SHORT).show();
            }
        });
    }
    // 🪄 DP 단위를 실제 픽셀(PX)로 변환해 주는 마법의 함수
    private int dpToPx(int dp) {
        // 현재 스마트폰 화면의 밀도(Density) 값을 가져옵니다.
        float density = getResources().getDisplayMetrics().density;
        // dp 값에 밀도를 곱해서 실제 픽셀 값을 반환합니다. 반올림(Math.round) 처리.
        return Math.round(dp * density);
    }
}
