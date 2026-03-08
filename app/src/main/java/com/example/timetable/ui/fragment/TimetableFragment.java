package com.example.timetable.ui.fragment;



import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.RelativeLayout;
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
    // =========================================================================
    // 일정 추가
    // =========================================================================
    private void addSchedule(Course course,RelativeLayout blockLayer){
        CourseTime time = course.getTimes().get(0); // 첫 번째 시간 정보만 사용 (예시)

        View block = getLayoutInflater().inflate(R.layout.item_course_block, blockLayer, false);

        TextView tvTitle = block.findViewById(R.id.tv_block_title);
        TextView tvprofessor = block.findViewById(R.id.tv_block_professor);
        tvTitle.setText(course.getTitle());
        tvprofessor.setText(course.getProfessor());

        int timeColumnWidth = dpToPx(50);
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int dayWidth = (screenWidth - timeColumnWidth) / 5; // 5일 기준
        int timeHeight = dpToPx(80); // 1시간 블록 높이 (예시)

        int marginLeft = timeColumnWidth + (time.getDayOfWeek() * dayWidth);
        int marginTop = (time.getStartTime() - 1) * timeHeight;
        int blockHeight = time.getEndTime() * timeHeight;

        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(dayWidth, blockHeight);
        params.leftMargin = marginLeft;
        params.topMargin = marginTop;
        params.rightMargin = dpToPx(1);  // 우측 여백 살짝
        params.bottomMargin = dpToPx(1); // 하단 여백 살짝

        block.setLayoutParams(params);

        blockLayer.addView(block);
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
        EditText etDay = dialogView.findViewById(R.id.et_day);
        EditText etStartTime = dialogView.findViewById(R.id.et_start_time);
        EditText etEndTime = dialogView.findViewById(R.id.et_end_time);
        List<CourseTime> times = new ArrayList<>();

        new AlertDialog.Builder(getActivity())
                .setTitle("새 과목 추가")
                .setView(dialogView)
                .setPositiveButton("저장", (dialog, which) -> {
                    // 입력값 가져오기
                    String title = etTitle.getText().toString().trim();
                    String professor = etProfessor.getText().toString().trim();
                    String creditStr = etCredit.getText().toString().trim();
                    int dayIndex = Integer.parseInt(etDay.getText().toString().trim());
                    int startTime = Integer.parseInt(etStartTime.getText().toString().trim());
                    int endTime = Integer.parseInt(etEndTime.getText().toString().trim());
                    String room = etRoom.getText().toString().trim();

                    times.add(new CourseTime(dayIndex, startTime, endTime));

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
