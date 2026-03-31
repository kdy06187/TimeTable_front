package com.example.timetable.ui.dialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.dto.CourseGradeUpdateRequestDto;
import com.example.timetable.dto.Grade;
import com.example.timetable.dto.SemesterGradeSummaryResponse;
import com.example.timetable.entity.Course;
import com.example.timetable.mapper.CourseMapper;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.adapter.CourseAdapter;

import java.util.ArrayList;
import java.util.List;

public class GradeCalculatorDialog extends DialogFragment{
    private TextView tvSemesterTitle, tvTotalGpa, tvTotalCredits;
    private RecyclerView rvCourseList;

    private CourseAdapter courseAdapter;
    private CourseRepository repository;
    private CourseMapper mapper = new CourseMapper();
    private final String CURRENT_SEMESTER = "2026-1"; // 현재 학기 고정
    public interface OnDismissListener {
        void onDismiss();
    }
    private OnDismissListener onDismissListener;
    public void setOnDismissListener(OnDismissListener listener) {
        this.onDismissListener = listener;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container, @Nullable Bundle savedInstanceState){
        View view = inflater.inflate(R.layout.dialog_grade_calc, container, false);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState){
        super.onViewCreated(view, savedInstanceState);

        // 1. 통신 준비 (레포지토리 생성)
        CourseApiService apiService = RetrofitClient.getInstance().create(CourseApiService.class);
        repository = new CourseRepository(apiService);

        // 2. 뷰 초기화
        tvSemesterTitle = view.findViewById(R.id.tv_semester_title);
        tvTotalGpa = view.findViewById(R.id.tv_total_gpa);
        tvTotalCredits = view.findViewById(R.id.tv_total_credits);
        rvCourseList = view.findViewById(R.id.rv_dialog_courses);
        View btnClose = view.findViewById(R.id.btn_close);

        // 3. 리사이클러뷰 설정
        setupRecyclerView();

        // 4. 데이터 로딩

        //5. 닫기 버튼 이벤트
        btnClose.setOnClickListener(v -> dismiss());
    }

    private void setupRecyclerView() {
        rvCourseList.setLayoutManager(new LinearLayoutManager(getContext()));

        // 어댑터 생성 및 클릭 리스너 연결
        // (리스트 아이템을 클릭하면 -> 성적 수정 다이얼로그 실행!)
        courseAdapter = new CourseAdapter(new ArrayList<>(), course -> {
            showGradeUpdateDialog(course);
        });

        rvCourseList.setAdapter(courseAdapter);

        // 스와이프 삭제 기능 활성화
        enableSwipeToDelete();

    }
    private void enableSwipeToDelete() {
        ItemTouchHelper.SimpleCallback simpleCallback =
                new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
                    @Override
                    public boolean onMove(RecyclerView recyclerView,
                                          RecyclerView.ViewHolder viewHolder, RecyclerView.ViewHolder target) {
                        return false; // 위아래 이동은 안 함
                    }

                    @Override
                    public void onSwiped(RecyclerView.ViewHolder viewHolder, int direction) {
                        // 1. 스와이프된 아이템의 위치(index)를 찾음
                        int position = viewHolder.getAdapterPosition();

                        // 2. 그 위치의 과목 데이터(ID)를 가져옴
                        Course courseToDelete = courseAdapter.getItem(position);

                        // 3. 사용자에게 "진짜 삭제할래?" 물어보기 (다이얼로그)
                        new AlertDialog.Builder(getContext())
                                .setTitle("과목 삭제")
                                .setMessage("[" + courseToDelete.getTitle() + "] 과목을 삭제하시겠습니까?")
                                .setPositiveButton("삭제", (dialog, which) -> {
                                    // 4. 확인 누르면 -> 서버로 삭제 요청 발사! 🚀
                                    requestDeleteCourse(courseToDelete.getId());
                                })
                                .setNegativeButton("취소", (dialog, which) -> {
                                    // 취소하면 -> 스와이프됐던 걸 다시 원상복구 (중요!)
                                    courseAdapter.notifyItemChanged(position);
                                })
                                .setCancelable(false) // 바깥 터치로 안 꺼지게
                                .show();
                    }
                };
        // 리사이클러뷰에 도우미 부착
        new ItemTouchHelper(simpleCallback).attachToRecyclerView(rvCourseList);
    }
    // =========================================================================
    // 🔄 데이터 새로고침 (GET) 영역
    // =========================================================================
    private void refreshAllData() {
        loadHeaderSummary(); // 상단 점수판 갱신
        loadCourseList();    // 과목 리스트 갱신
    }
    private void loadHeaderSummary() {
        repository.fetchSemesterSummary(CURRENT_SEMESTER, new CourseRepository.DataCallback<SemesterGradeSummaryResponse>() {
            @Override
            public void onSuccess(SemesterGradeSummaryResponse data) {
                if (data != null) {
                    tvTotalGpa.setText(String.valueOf(data.getTotalGpa())); // "4.5"
                    tvTotalCredits.setText("/ " + data.getTotalEarnedCredits() + "학점"); // "18학점"
                }
            }

            @Override
            public void onFailure(String message) {
                // 실패 시 사용자에게 알림 (선택 사항)
                // Toast.makeText(MainActivity.this, "요약 로드 실패", Toast.LENGTH_SHORT).show();
            }
        });
    }
    // 2. 과목 리스트 가져오기
    private void loadCourseList() {
        repository.fetchCourses(CURRENT_SEMESTER, new CourseRepository.DataCallback<List<Course>>() {
            @Override
            public void onSuccess(List<Course> data) {

                // 어댑터에 데이터 밀어넣기 -> 화면 갱신
                courseAdapter.setList(data);
            }

            @Override
            public void onFailure(String message) {
                Toast.makeText(getContext(), "리스트 로드 실패: " + message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    // =========================================================================
    // 📝 성적 수정 (PATCH) 영역
    // =========================================================================

    private void showGradeUpdateDialog(Course course) {
        // 선택지 준비 (서버 Enum과 일치해야 함)
        final String[] grades = {"A+", "A0", "B+", "B0", "C+", "C0", "D+", "D0", "F", "P", "NP"};

        new AlertDialog.Builder(getContext())
                .setTitle("[" + course.getTitle() + "] 성적 입력")
                .setItems(grades, (dialog, which) -> {
                    String selectedGrade = grades[which]; // 유저가 선택한 값 (예: "A+")
                    Grade grade = Grade.fromLetter(selectedGrade);
                    course.setGrade(grade); // 로컬 데이터 업데이트 (선택 사항이지만, UI 반영 위해)

                    // 서버로 전송!
                    requestUpdateGrade(course.getId(), course);
                })
                .show();
    }

    // 실제 서버 요청 함수 (수정)
    private void requestUpdateGrade(Long courseId, Course course) {
        CourseGradeUpdateRequestDto dto = mapper.EntityToGradeUpdateRequestDto(course);
        repository.updateCourseGrade(courseId, dto, new CourseRepository.ActionCallback() {
            @Override
            public void onSuccess() {
                Toast.makeText(getContext(), "성적 저장 완료!", Toast.LENGTH_SHORT).show();
                refreshAllData(); // ✨ 평점이 바뀌었으니 새로고침 필수!
            }

            @Override
            public void onFailure(String message) {
                Toast.makeText(getContext(), "성적 저장 실패: " + message, Toast.LENGTH_SHORT).show();
            }
        });
    }
    //========================================================================
    // 🗑️ 과목 삭제 (DELETE) 영역
    // =========================================================================
    private void requestDeleteCourse(Long courseId){
        repository.deleteCourse(courseId, new CourseRepository.ActionCallback(){
            @Override
            public void onSuccess(){
                Toast.makeText(getContext(), "과목 삭제 완료!", Toast.LENGTH_SHORT).show();
                refreshAllData(); // ✨ 삭제됐으니 새로고침 필수!
            }
            @Override
            public void onFailure(String message){
                Toast.makeText(getContext(), "과목 삭제 실패: " + message, Toast.LENGTH_SHORT).show();
                refreshAllData();
            }
        });
    }
    // 6. 다이얼로그가 닫힐 때 (메인 화면 갱신을 위해)
    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (onDismissListener != null) {
            onDismissListener.onDismiss();
        }
    }

    // 다이얼로그 크기 조절 (가로 꽉 차게)
    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null && getDialog().getWindow() != null) {
            getDialog().getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
    }
}
