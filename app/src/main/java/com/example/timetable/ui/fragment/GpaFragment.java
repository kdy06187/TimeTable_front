package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.timetable.R;
import com.google.android.material.tabs.TabLayout;

public class GpaFragment extends Fragment {
    private TabLayout tabLayout;
    private TextView tv_current_semester_title;
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        // 기존 activity_timetable.xml 레이아웃 사용!
        return inflater.inflate(R.layout.fragment_gpa, container, false);
    }
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState){
        super.onViewCreated(view,savedInstanceState);

        tabLayout = view.findViewById(R.id.tab_layout_semesters);
        tv_current_semester_title = view.findViewById(R.id.tv_current_semester_title);

        String[] semesters = {
                "1학년 1학기", "1학년 2학기",
                "2학년 1학기", "2학년 2학기",
                "3학년 1학기", "3학년 2학기"
        };
        // 3. 🌟 반복문을 돌면서 탭을 하나씩 동적으로 생성해서 끼워 넣기
        for (String semester : semesters) {
            tabLayout.addTab(tabLayout.newTab().setText(semester));
        }
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener(){
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                // 유저가 방금 누른 탭의 글자("2학년 1학기" 등)를 가져옵니다.
                String selectedSemester = tab.getText().toString();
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
}
