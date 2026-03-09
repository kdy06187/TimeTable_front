package com.example.timetable.ui.fragment;



import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import com.example.timetable.R;
import com.example.timetable.dto.CourseCreateRequest;
import com.example.timetable.dto.CourseResponse;
import com.example.timetable.dto.CourseTimeDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;
import com.example.timetable.mapper.CourseMapper;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.ui.TimetableActivity;
import com.example.timetable.ui.dialog.CourseBottomSheet;

import java.util.ArrayList;
import java.util.List;

public class TimetableFragment extends Fragment {
    private CourseRepository repository;
    private CourseMapper mapper = new CourseMapper();
    private final String CURRENT_SEMESTER = "2026-1"; // 현재 학기 고정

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
    private void showCourseBottomSheet(Course course) {
        CourseBottomSheet bottomSheet = new CourseBottomSheet();

        // 데이터와 클릭 시 할 일(리스너)을 바텀 시트에 넘겨줍니다.
        bottomSheet.setCourseData(course, new CourseBottomSheet.CourseActionListener() {
            @Override
            public void onEditClick(Course course) {
                // 수정 다이얼로그 띄우기 (또는 수정 액티비티로 이동)
                Toast.makeText(requireContext(), course.getTitle() + " 수정", Toast.LENGTH_SHORT).show();
            }


            @Override
            public void onDeleteClick(Course course) {
                // 서버로 삭제 요청 보내기 (DELETE API)


            }
        });

        // 프래그먼트 매니저를 통해 화면에 띄웁니다!
        bottomSheet.show(getChildFragmentManager(), "CourseBottomSheet");
    }

    // =========================================================================
    // ➕ 과목 추가 (POST) 영역
    // =========================================================================
    private void showAddCourseDialog() {
        // 커스텀 레이아웃(dialog_add_course.xml) 불러오기
        View dialogView = LayoutInflater.from(getActivity()).inflate(R.layout.dialog_add_course, null);
        EditText etTitle = dialogView.findViewById(R.id.et_course_title);
        EditText etProfessor = dialogView.findViewById(R.id.et_professor);
        EditText etCredit = dialogView.findViewById(R.id.et_credit);
        EditText etRoom = dialogView.findViewById(R.id.et_room);

        LinearLayout scheduleContainer = dialogView.findViewById(R.id.layout_schedule_container);
        Button btnAddTime = dialogView.findViewById(R.id.btn_add_time);
        addScheduleInputRow(scheduleContainer);
        btnAddTime.setOnClickListener(v -> addScheduleInputRow(scheduleContainer));
        List<CourseTime> times = new ArrayList<>();

        new AlertDialog.Builder(getActivity())
                .setTitle("새 과목 추가")
                .setView(dialogView)
                .setPositiveButton("저장", (dialog, which) -> {
                    // 입력값 가져오기
                    String title = etTitle.getText().toString().trim();
                    String professor = etProfessor.getText().toString().trim();
                    String creditStr = etCredit.getText().toString().trim();
                    String room = etRoom.getText().toString().trim();

                    for (int i = 0; i < scheduleContainer.getChildCount(); i++) {
                        View rowView = scheduleContainer.getChildAt(i);

                        Spinner spDay = rowView.findViewById(R.id.spinner_day);
                        Spinner spStart = rowView.findViewById(R.id.spinner_start_period);
                        Spinner spEnd = rowView.findViewById(R.id.spinner_end_period);

                        // 🌟 스피너에서 선택된 인덱스 가져오기
                        int dayOfWeek = spDay.getSelectedItemPosition(); // 0(월) ~ 4(금)
                        int startPeriod = spStart.getSelectedItemPosition() + 1; // 1 ~ 10
                        int endPeriod = spEnd.getSelectedItemPosition() + 1;     // 1 ~ 10

                        // 방어 로직: 3교시 시작인데 1교시 종료로 선택한 경우 컷!
                        if (endPeriod < startPeriod) {
                            Toast.makeText(requireContext(), "종료 교시가 시작 교시보다 빠를 수 없습니다.", Toast.LENGTH_SHORT).show();
                            return; // 저장 중단
                        }

                        // 📐 핵심: 연강 수 계산 (예: 1교시~1교시면 1, 2교시~3교시면 2)
                        int periodCount = endPeriod - startPeriod + 1;

                        times.add(new CourseTime(dayOfWeek, startPeriod, periodCount));
                    }

                    if (title.isEmpty() || creditStr.isEmpty()) {
                        Toast.makeText(getActivity(), "과목명과 학점은 필수입니다.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Course newCourse = new Course(null,
                            CURRENT_SEMESTER,
                            title,
                            professor,
                            room,
                            Integer.parseInt(creditStr),
                            true,
                            false,
                            null,
                            times);

                    CourseCreateRequest request = mapper.EntityToCreateRequestDto(newCourse);

                    // 서버로 전송!
                    requestCreateCourse(request);

                    addSchedule(newCourse, blockLayer);
                })
                .setNegativeButton("취소", null)
                .show();
    }

    // 실제 서버 요청 함수 (추가)
    private void requestCreateCourse(CourseCreateRequest request) {
        repository.createCourse(request, new CourseRepository.ActionCallback() {
            @Override
            public void onSuccess() {
                Toast.makeText(getActivity(), "과목 추가 완료!", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(String message) {
                Toast.makeText(getActivity(), "추가 실패: " + message, Toast.LENGTH_SHORT).show();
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
