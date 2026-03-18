package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.dto.Grade;
import com.example.timetable.entity.Course;
import com.example.timetable.ui.GpaCourseAdapter;
import com.example.timetable.viewmodel.CourseViewModel;
import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.List;

public class GpaFragment extends Fragment {
    private TabLayout tabLayout;
    private GpaCourseAdapter courseAdapter;
    private TextView tv_current_semester_title;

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

        courseAdapter = new GpaCourseAdapter();

        courseAdapter.setOnCourseChangeListener(new GpaCourseAdapter.OnCourseChangeListener(){
            @Override
            public void onCourseUpdated(Course updatedCourse){
                // 화면 상단 업데이트

                // ViewModel을 통해 서버에 PATCH 요청 보내서 데이터 업데이트

                Log.d("GPA_TEST", updatedCourse.getTitle() + " 과목이 수정됨! 서버 전송 준비 완료");
            }
        });


        tabLayout = view.findViewById(R.id.tab_layout_semesters);
        tv_current_semester_title = view.findViewById(R.id.tv_current_semester_title);
        String[] semesters = {"1학년 1학기", "1학년 2학기", "2학년 1학기", "2학년 2학기",
                "3학년 1학기", "3학년 2학기", "4학년 1학기", "4학년 2학기"
        };

        //리사이클러뷰
        RecyclerView rvCourses = view.findViewById(R.id.rv_courses);
        rvCourses.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvCourses.setAdapter(courseAdapter);
//        loadDummyData();

        sharedViewModel = new ViewModelProvider(requireActivity()).get(CourseViewModel.class);
        sharedViewModel.getAllCourses().observe(getViewLifecycleOwner(), courses -> {
            allCourses = courses; // 서버에서 받아온 전체 과목 리스트 저장
            filterCoursesBySemester(courses, semesters[0]); // 초기에는 첫 번째 학기 과목들만 보여줌
            tv_current_semester_title.setText(semesters[0]);
        });


        // 3. 🌟 반복문을 돌면서 탭을 하나씩 동적으로 생성해서 끼워 넣기
        for (String semester : semesters) {
            tabLayout.addTab(tabLayout.newTab().setText(semester));
        }
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener(){
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                // 1. 유저가 방금 누른 탭의 글자("2학년 1학기" 등)를 가져옵니다.
                String selectedSemester = tab.getText().toString();
                // 2. 데이터 리스트에서 해당 학기에 해당하는 과목들만 골라서 새로운 리스트 생성
                filterCoursesBySemester(allCourses, selectedSemester);
                tv_current_semester_title.setText(selectedSemester);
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
