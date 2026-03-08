package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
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
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.ui.TimetableActivity;

import java.util.ArrayList;
import java.util.List;

public class TimetableFragment extends Fragment {
    private CourseRepository repository;
    private final String CURRENT_SEMESTER = "2026-1"; // 현재 학기 고정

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
    private void addSchedule(CourseResponse course, int dayIndex, int startTime, int endTime){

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
        List<CourseTimeDto> times = new ArrayList<>();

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
                    System.out.println("dayIndex: " + dayIndex + ", startTime: " + startTime + ", endTime: " + endTime);

                    times.add(new CourseTimeDto(dayIndex, startTime, endTime));

                    if (title.isEmpty() || creditStr.isEmpty()) {
                        Toast.makeText(getActivity(), "과목명과 학점은 필수입니다.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    // 전송할 데이터 객체(DTO) 생성
                    CourseCreateRequest request = new CourseCreateRequest(
                            CURRENT_SEMESTER,
                            title,
                            professor,
                            "room101", // 강의실 정보는 일단 고정값 (추후 수정 가능)
                            Integer.parseInt(creditStr),
                            true,// 전공 여부 (일단 true 고정)
                            false,
                            times
                    );

                    // 서버로 전송!
                    requestCreateCourse(request);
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
}
