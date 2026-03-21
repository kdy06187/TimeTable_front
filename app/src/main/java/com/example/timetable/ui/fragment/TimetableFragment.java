package com.example.timetable.ui.fragment;



import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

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
import com.example.timetable.viewmodel.CourseViewModel;

import java.util.ArrayList;
import java.util.List;

public class TimetableFragment extends Fragment {
    private List<Course> courseList = new ArrayList<>();
    private long tempIdCounter = 1L;
    private CourseRepository repository;
    private CourseMapper mapper = new CourseMapper();
    private CourseViewModel sharedViewModel;
    private String CURRENT_SEMESTER = "1학년 1학기"; // 현재 학기 고정
    private Spinner spinnerSemester;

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

        // ViewModel 초기화 (공유된 뷰모델)
        sharedViewModel = new ViewModelProvider(requireActivity()).get(CourseViewModel.class);
        // ViewModel의 과목 리스트 관찰 -> 서버에서 데이터가 업데이트되면 UI도 자동으로 새로고침
        sharedViewModel.getAllCourses().observe(getViewLifecycleOwner(),courses ->{
            if(courses == null || courses.isEmpty()) return;
            courseList = sharedViewModel.getCoursesBySemester(CURRENT_SEMESTER); // 서버에서 받아온 과목 리스트로 로컬 리스트 업데이트
            refreshTimetableUI(); // UI 새로고침
        });
        // 시간표 블록을 담을 레이아웃 참조
        blockLayer = view.findViewById(R.id.layer_blocks);

        ImageButton btnAddCourse = view.findViewById(R.id.btn_add_course);
        btnAddCourse.setOnClickListener(v -> {
            // 1. 바텀 시트 객체 생성
            CourseEditBottomSheet bottomSheet = CourseEditBottomSheet.newInstance(CURRENT_SEMESTER);
            // 2. 수정 완료 콜백 설정 (새 과목이니까 courseId
            bottomSheet.setSetupData(null,(request,courseId)->{
                sharedViewModel.requestCreateCourse(request);
            });
            bottomSheet.show(getChildFragmentManager(), "CourseEditBottomSheet");
        });

        spinnerSemester = view.findViewById(R.id.spinner_semester);
        // 🌟 1. 스피너에 넣을 학기 목록 만들기
        String[] semesters = {
                "1학년 1학기", "1학년 2학기",
                "2학년 1학기", "2학년 2학기",
                "3학년 1학기", "3학년 2학기",
                "4학년 1학기", "4학년 2학기"
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, semesters);
        spinnerSemester.setAdapter(adapter);

        // 🌟 2. 스피너 선택 이벤트 리스너 달기 (학기를 바꿀 때마다 실행됨!)
        spinnerSemester.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                CURRENT_SEMESTER = semesters[position];
                courseList = sharedViewModel.getCoursesBySemester(CURRENT_SEMESTER); // 선택된 학기에 해당하는 과목 리스트로 업데이트
                // 선택된 학기가 바뀌었으니, 시간표 엔진 가동!
                refreshTimetableUI();
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
//        // 1️⃣ 툴바 설정 (이게 있어야 상단 메뉴가 보입니다)
//        Toolbar toolbar = view.findViewById(R.id.toolbar);
//        toolbar.inflateMenu(R.menu.timetable_menu); // 메뉴 XML 연결
//        // 메뉴 아이콘 클릭 이벤트 처리
//        toolbar.setOnMenuItemClickListener(item -> {
//            // 클릭된 메뉴 아이템의 ID로 어떤 버튼이 클릭됐는지 구분
//            int id = item.getItemId();
//            // (+) 버튼 클릭 시 -> 과목 추가 다이얼로그 띄우기
//            if (id == R.id.action_add_course) {
//                // 1. 바텀 시트 객체 생성
//                CourseEditBottomSheet bottomSheet = new CourseEditBottomSheet();
//                // 2. 수정 완료 콜백 설정 (새 과목이니까 courseId는 null)
//                bottomSheet.setSetupData(null,(request,courseId)->{
//                    sharedViewModel.requestCreateCourse(request);
//                });
//                bottomSheet.show(getChildFragmentManager(), "CourseEditBottomSheet");
//                return true;
//            }
//            // (학기) 버튼 클릭 시 -> 학기 선택 다이얼로그 (구현 예정)
//            else if (id == R.id.action_change_semester) {
//                Toast.makeText(getActivity(), "학기 변경 기능 준비 중", Toast.LENGTH_SHORT).show();
//                return true;
//            }
//            return false;
//        });

        // 📌 화면이 처음 열릴 때 서버에서 과목 데이터 불러오기
//        requestGetCourses(CURRENT_SEMESTER);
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
    // =========================================================================
    // UI 새로고침 함수 (과목 추가/수정/삭제 후 호출)
    // =========================================================================
    private void refreshTimetableUI() {
        // 🎨 1. 기존에 그려진 블록들 제거 (깨끗이 청소)
        blockLayer.removeAllViews();
        // 🎨 2. 업데이트된 리스트(localCourseList)를 보고 처음부터 다시 예쁘게 그리기
        for (Course c : courseList) {
            addSchedule(c,blockLayer);
        }
    }
    // =========================================================================
    // 📋 과목 클릭 시 -> 상세 정보 + 수정/삭제 선택지 바텀 시트로 띄우기
    // =========================================================================
    private void showCourseBottomSheet(Course course) {
        // 1. 바텀 시트 객체 생성
        CourseBottomSheet bottomSheet = new CourseBottomSheet();
        // 2. 과목 데이터와 클릭 리스너 설정
        bottomSheet.setCourseData(course, new CourseBottomSheet.CourseActionListener() {
            @Override
            public void onEditClick(Course course) {
                CourseEditBottomSheet editBottomSheet = CourseEditBottomSheet.newInstance(CURRENT_SEMESTER);
                editBottomSheet.setSetupData(course,(request,courseId)->{
                    sharedViewModel.requestUpdateCourse(courseId, request);
                });
                editBottomSheet.show(getChildFragmentManager(), "CourseEditBottomSheet");
            }
            @Override
            public void onDeleteClick(Course course) {
                // 서버로 삭제 요청 보내기 (DELETE API)
                sharedViewModel.requestDeleteCourse(course.getId());
            }
        });

        // 프래그먼트 매니저를 통해 화면에 띄웁니다!
        bottomSheet.show(getChildFragmentManager(), "CourseBottomSheet");
    }

    // 🪄 DP 단위를 실제 픽셀(PX)로 변환해 주는 마법의 함수
    private int dpToPx(int dp) {
        // 현재 스마트폰 화면의 밀도(Density) 값을 가져옵니다.
        float density = getResources().getDisplayMetrics().density;
        // dp 값에 밀도를 곱해서 실제 픽셀 값을 반환합니다. 반올림(Math.round) 처리.
        return Math.round(dp * density);
    }
}
