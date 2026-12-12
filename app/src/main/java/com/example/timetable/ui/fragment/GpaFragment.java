package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.dto.Grade;
import com.example.timetable.entity.Course;
import com.example.timetable.adapter.GpaCourseAdapter;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.dialog.GraduationCreditsDialog;
import com.example.timetable.utils.EmptyState;
import com.example.timetable.utils.GpaCalculator;
import com.example.timetable.utils.GraduationCredits;
import com.example.timetable.utils.GraduationCreditsStore;
import com.example.timetable.viewmodel.CourseViewModel;
import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class GpaFragment extends Fragment {
    private TextView tv_total_gpa, tv_major_gpa, tv_acquired_credits;
    private TextView tv_summary_gpa, tv_summary_major, tv_summary_credits;
    private TabLayout tabLayout;
    private GpaCourseAdapter courseAdapter;
    private TextView tv_current_semester_title;
    private View layoutColumnHeader, dividerColumnHeader;
    private TextView tvEmpty;
    private TextView tv_target_credits;
    private GraduationCreditsStore graduationCreditsStore;
    private AlertDialog graduationDialog;

    private CourseViewModel sharedViewModel;
    List<Course> dummyList = new ArrayList<>();
    List<Course> allCourses = new ArrayList<>();  // 서버에서 받아온 전체 과목 리스트 (모든 학기 포함)
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        // 기존 activity_timetable.xml 레이아웃 사용!
        return inflater.inflate(R.layout.fragment_gpa, container, false);
    }
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState){
        super.onViewCreated(view,savedInstanceState);

        // 1. 뷰 초기화
        tv_total_gpa = view.findViewById(R.id.tv_total_gpa);
        tv_major_gpa = view.findViewById(R.id.tv_major_gpa);
        tv_acquired_credits = view.findViewById(R.id.tv_acquired_credits);

        tv_summary_gpa = view.findViewById(R.id.tv_summary_gpa);
        tv_summary_major = view.findViewById(R.id.tv_summary_major);
        tv_summary_credits = view.findViewById(R.id.tv_summary_credits);

        // 탭을 옮길 때마다 화면이 새로 만들어지므로, 서버 응답과 상관없이 저장된 값을 매번 읽어 보인다.
        tv_target_credits = view.findViewById(R.id.tv_target_credits);
        graduationCreditsStore = new GraduationCreditsStore(requireContext());
        showTargetCredits(graduationCreditsStore.load());
        view.findViewById(R.id.btn_gpa_settings).setOnClickListener(v -> openGraduationCreditsDialog());

        courseAdapter = new GpaCourseAdapter();
        sharedViewModel = new ViewModelProvider(requireActivity()).get(CourseViewModel.class);

        courseAdapter.setOnCourseChangeListener(new GpaCourseAdapter.OnCourseChangeListener(){
            @Override
            public void onCourseUpdated(Course changedCopy){
                // 목록은 서버가 성공을 돌려준 뒤에 바뀐다.
                sharedViewModel.updateCourseOnServer(changedCopy);
            }

            @Override
            public void onBlocked(String message) {
                ErrorSnackbar.show(requireView(), message, requireActivity().findViewById(R.id.bottom_navigation));
            }
        });


        tabLayout = view.findViewById(R.id.tab_layout_semesters);
        tv_current_semester_title = view.findViewById(R.id.tv_current_semester_title);
        layoutColumnHeader = view.findViewById(R.id.layout_gpa_column_header);
        dividerColumnHeader = view.findViewById(R.id.divider_gpa_column_header);
        tvEmpty = view.findViewById(R.id.tv_gpa_empty);

        //리사이클러뷰
        RecyclerView rvCourses = view.findViewById(R.id.rv_courses);
        rvCourses.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvCourses.setAdapter(courseAdapter);
//        loadDummyData();


        // 3. 🌟 반복문을 돌면서 탭을 하나씩 동적으로 생성해서 끼워 넣기
        for (String semester : CourseViewModel.SEMESTERS) {
            tabLayout.addTab(tabLayout.newTab().setText(semester));
        }
        // 리스너보다 먼저 맞춰야 첫 탭 선택 알림이 시간표에서 고른 학기를 덮어쓰지 않는다.
        int savedIndex = sharedViewModel.getSelectedSemesterIndex();
        tabLayout.selectTab(tabLayout.getTabAt(savedIndex));
        // 탭 줄은 그려진 뒤에야 고른 탭 위치로 스크롤할 수 있다.
        tabLayout.post(() -> tabLayout.setScrollPosition(savedIndex, 0f, true));
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener(){
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                String semester = tab.getText().toString();
                sharedViewModel.setSelectedSemester(semester);
                showSemester(semester);
            }
            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
                // 다른 탭을 선택해서 이 탭이 선택 해제되었을 때 (보통 비워둠)
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                // 이미 선택된 탭을 또 눌렀을 때 (보통 비워둠)
            }
        });

        // 뷰를 모두 찾은 뒤에 관찰을 시작해야 첫 알림에서 빈 뷰를 건드리지 않는다.
        sharedViewModel.getAllCourses().observe(getViewLifecycleOwner(), courses -> {
            if(courses == null) {
                ErrorSnackbar.show(requireView(), "과목 데이터를 불러오는 데 실패했습니다.",
                        requireActivity().findViewById(R.id.bottom_navigation));
                return;
            }
            allCourses = courses; // 서버에서 받아온 전체 과목 리스트 업데이트
            showSemester(selectedSemester());
        });

        sharedViewModel.getErrorEvent().observe(getViewLifecycleOwner(), event -> {
            String message = event.getContentIfNotHandled();
            if (message != null) {
                ErrorSnackbar.show(requireView(), message, requireActivity().findViewById(R.id.bottom_navigation));
            }
        });
    }

    private void openGraduationCreditsDialog() {
        // 연타해도 창이 겹쳐 뜨지 않게 한다.
        if (isGraduationDialogShowing()) return;
        graduationDialog = GraduationCreditsDialog.show(requireContext(),
                graduationCreditsStore.load(), this::saveGraduationCredits);
    }

    private void saveGraduationCredits(int credits) {
        graduationCreditsStore.save(credits);
        showTargetCredits(credits);
    }

    private void showTargetCredits(int credits) {
        tv_target_credits.setText(GraduationCredits.formatTarget(credits));
    }

    private boolean isGraduationDialogShowing() {
        return graduationDialog != null && graduationDialog.isShowing();
    }

    // 화면이 먼저 사라지면 창이 혼자 남아 창 누수가 생긴다.
    @Override
    public void onDestroyView() {
        if (isGraduationDialogShowing()) graduationDialog.dismiss();
        graduationDialog = null;
        super.onDestroyView();
    }

    private String selectedSemester() {
        TabLayout.Tab tab = tabLayout.getTabAt(tabLayout.getSelectedTabPosition());
        return tab != null && tab.getText() != null ? tab.getText().toString() : "";
    }

    /** 학기 제목·과목 목록·요약 숫자·빈 안내를 한 번에 맞춘다. 탭 전환과 목록 변경이 함께 쓴다. */
    private void showSemester(String semester) {
        List<Course> semesterCourses = sharedViewModel.getCoursesBySemester(semester);
        Boolean hasLoaded = sharedViewModel.getHasLoaded().getValue();

        tv_current_semester_title.setText(semester);
        courseAdapter.setCourseList(semesterCourses);
        // 조회에 성공하기 전(실패 포함)의 0은 진짜 0이 아니므로 숫자 대신 "-"를 보인다.
        if (Boolean.TRUE.equals(hasLoaded)) {
            updateGpaSummary(allCourses, semester);
        } else {
            showSummaryPlaceholder();
        }
        showEmptyState(EmptyState.shouldShow(hasLoaded, semesterCourses));
    }

    private void showSummaryPlaceholder() {
        TextView[] summaries = {tv_total_gpa, tv_major_gpa, tv_acquired_credits,
                tv_summary_gpa, tv_summary_major, tv_summary_credits};
        for (TextView tv : summaries) {
            tv.setText("-");
        }
    }

    // 과목이 없으면 열 이름 줄을 숨기고 그 자리에 안내를 띄운다.
    private void showEmptyState(boolean empty) {
        int headerVisibility = empty ? View.GONE : View.VISIBLE;
        layoutColumnHeader.setVisibility(headerVisibility);
        dividerColumnHeader.setVisibility(headerVisibility);
        tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }
    private void filterCoursesBySemester(List<Course> courseList, String semester) {
        List<Course> filteredCourses = new ArrayList<>();
        for (Course course : courseList) {
            if (course.getSemester().equals(semester)) {
                filteredCourses.add(course);
            }
        }
        courseAdapter.setCourseList(filteredCourses);
    }
    private void updateGpaSummary(List<Course> allCourses, String semester){
        GpaCalculator.Result result = GpaCalculator.calculate(allCourses, semester);

        tv_total_gpa.setText(formatGpa(result.getTotalGpa()));
        tv_major_gpa.setText(formatGpa(result.getMajorGpa()));
        tv_acquired_credits.setText(formatCredits(result.getTotalEarnedCredits()));

        tv_summary_gpa.setText(formatGpa(result.getSemesterGpa()));
        tv_summary_major.setText(formatGpa(result.getSemesterMajorGpa()));
        tv_summary_credits.setText(formatCredits(result.getSemesterEarnedCredits()));
    }

    // 기기 언어에 따라 소수점이 ","로 바뀌지 않게 Locale.US로 고정한다.
    private static String formatGpa(double gpa) {
        return String.format(Locale.US, "%.2f", gpa);
    }

    // 학점은 0.5 단위까지만 생기므로 정수면 "3", 아니면 "3.5"로 보인다.
    private static String formatCredits(double credits) {
        if (credits == Math.rint(credits)) {
            return String.valueOf((long) credits);
        }
        return String.format(Locale.US, "%.1f", credits);
    }

    // 서버 연동 전, 화면이 예쁘게 나오는지 확인하기 위한 가짜 데이터 함수
    private void loadDummyData() {
        dummyList = new ArrayList<>();

        // 주의: Course 객체 생성자는 수석님 프로젝트에 맞게 수정해주세요!
        // (과목명, 교수, 강의실, 학점... 등등)
        Course c1 = new Course();
        c1.setSemester("1학년 1학기");
        c1.setTitle("자료구조");
        c1.setCredit(2);
        c1.setGrade(Grade.A_PLUS); // Enum 타입으로 성적 설정
        c1.setMajor(true);

        Course c2 = new Course();
        c2.setSemester("1학년 2학기");
        c2.setTitle("운영체제");
        c2.setCredit(2);
        c2.setGrade(Grade.A_PLUS); // Enum 타입으로 성적 설정
        c2.setMajor(true);

        Course c3 = new Course();
        c3.setSemester("2학년 1학기");
        c3.setTitle("리눅스 프로그래밍");
        c3.setCredit(2);
        c3.setGrade(Grade.A_PLUS); // Enum 타입으로 성적 설정
        c3.setMajor(true);

        dummyList.add(c1);
        dummyList.add(c2);
        dummyList.add(c3);

        // 어댑터에 데이터를 넘겨서 화면을 업데이트!

    }
}
