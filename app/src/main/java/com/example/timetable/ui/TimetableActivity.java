package com.example.timetable.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;


import com.example.timetable.R;
import com.example.timetable.dto.CourseCreateRequest;
import com.example.timetable.dto.CourseResponse;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.network.CourseApiService;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

public class TimetableActivity extends AppCompatActivity {
    private CourseRepository repository;
    private final String CURRENT_SEMESTER = "2026-1"; // 현재 학기 고정
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_timetable);

        CourseApiService apiService = RetrofitClient.getCourseApiService();
        repository = new CourseRepository(apiService);

        // 1️⃣ 툴바 설정 (이게 있어야 상단 메뉴가 보입니다)
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
    }

//    // =========================================================
//    // 🌟 1. 상단 메뉴(ToolBar) 관련 로직
//    // =========================================================
//
//    // 메뉴 XML을 화면에 붙이기
//    @Override
//    public boolean onCreateOptionsMenu(Menu menu) {
//        getMenuInflater().inflate(R.menu.timetable_menu, menu);
//        return true;
//    }
//    // 메뉴 아이콘 클릭 이벤트 처리
//    @Override
//    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
//        int id = item.getItemId();
//
//        if (id == R.id.action_add_course) {
//            // (+) 버튼 클릭 시 -> 과목 추가 다이얼로그 띄우기
//            showAddCourseDialog();
//            return true;
//        }
//        else if (id == R.id.action_change_semester) {
//            // (학기) 버튼 클릭 시 -> 학기 선택 다이얼로그 (구현 예정)
//            Toast.makeText(this, "학기 변경 기능 준비 중", Toast.LENGTH_SHORT).show();
//            return true;
//        }
//
//        return super.onOptionsItemSelected(item);
//    }
////     =========================================================
////     🌟 2. 시간표 블록 그리기 & 클릭 이벤트 (수정)
////     =========================================================
////     기존 addBlock 함수 수정
//    private void addBlock(CourseResponse course) { // DTO를 통째로 받도록 수정
//
//        // ... (기존 좌표 계산 및 뷰 생성 로직 동일) ...
//        // RelativeLayout container = ...
//        // View block = ...
//        // LayoutParams params = ...
//
//        // 🌟 [핵심] 블록 클릭 시 -> 수정 다이얼로그 띄우기
//        block.setOnClickListener(v -> {
//            showModifyDialog(course);
//        });
//        container.addView(block);
//    }
//    // =========================================================
//    // 🌟 3. 과목 수정/삭제 다이얼로그 (클릭 시 실행)
//    // =========================================================
//
//    private void showModifyDialog(CourseResponse course) {
//        // 선택지: 수정할지, 삭제할지, 성적 입력할지
//        String[] options = {"시간/강의실 수정", "성적 입력", "과목 삭제"};
//
//        new AlertDialog.Builder(this)
//                .setTitle(course.getTitle()) // 제목: 과목명
//                .setItems(options, (dialog, which) -> {
//                    switch (which) {
//                        case 0: // 시간/강의실 수정
//                            showEditInfoDialog(course);
//                            break;
//                        case 1: // 성적 입력
//                            showGradeInputDialog(course);
//                            break;
//                        case 2: // 삭제
//                            requestDeleteCourse(course.getId());
//                            break;
//                    }
//                })
//                .show();
//    }
//    // (A) 시간/강의실 수정 다이얼로그 (상세 구현 필요)
//    private void showEditInfoDialog(CourseResponse course) {
//        // 여기에 dialog_add_course.xml과 비슷한 레이아웃을 띄우고
//        // 기존 정보를 setText()로 미리 채워둔 뒤
//        // [수정] 누르면 PATCH 요청 보내기
//        Toast.makeText(this, "수정 팝업 구현 필요", Toast.LENGTH_SHORT).show();
//    }
//    // =========================================================================
//    // ➕ 과목 추가 (POST) 영역
//    // =========================================================================
//    private void showAddCourseDialog() {
//        // 커스텀 레이아웃(dialog_add_course.xml) 불러오기
//        View dialogView = LayoutInflater.from(TimetableActivity.this).inflate(R.layout.dialog_add_course, null);
//        EditText etTitle = dialogView.findViewById(R.id.et_course_title);
//        EditText etProfessor = dialogView.findViewById(R.id.et_professor);
//        EditText etCredit = dialogView.findViewById(R.id.et_credit);
//
//        new AlertDialog.Builder(TimetableActivity.this)
//                .setTitle("새 과목 추가")
//                .setView(dialogView)
//                .setPositiveButton("저장", (dialog, which) -> {
//                    // 입력값 가져오기
//                    String title = etTitle.getText().toString().trim();
//                    String professor = etProfessor.getText().toString().trim();
//                    String creditStr = etCredit.getText().toString().trim();
//
//                    if (title.isEmpty() || creditStr.isEmpty()) {
//                        Toast.makeText(TimetableActivity.this, "과목명과 학점은 필수입니다.", Toast.LENGTH_SHORT).show();
//                        return;
//                    }
//
//                    // 전송할 데이터 객체(DTO) 생성
//                    CourseCreateRequest request = new CourseCreateRequest(
//                            CURRENT_SEMESTER,
//                            title,
//                            professor,
//                            Integer.parseInt(creditStr),
//                            true,// 전공 여부 (일단 true 고정)
//                            false
//                    );
//
//                    // 서버로 전송!
//                    requestCreateCourse(request);
//                })
//                .setNegativeButton("취소", null)
//                .show();
//    }
//
//    // 실제 서버 요청 함수 (추가)
//    private void requestCreateCourse(CourseCreateRequest request) {
//        repository.createCourse(request, new CourseRepository.ActionCallback() {
//            @Override
//            public void onSuccess() {
//                Toast.makeText(TimetableActivity.this, "과목 추가 완료!", Toast.LENGTH_SHORT).show();
//                refreshAllData(); // ✨ 리스트와 점수판을 새로고침!
//            }
//
//            @Override
//            public void onFailure(String message) {
//                Toast.makeText(TimetableActivity.this, "추가 실패: " + message, Toast.LENGTH_SHORT).show();
//            }
//        });
//    }
}
