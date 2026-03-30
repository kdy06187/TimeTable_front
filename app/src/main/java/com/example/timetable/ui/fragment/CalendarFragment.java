package com.example.timetable.ui.fragment;

import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.entity.Schedule;
import com.example.timetable.utils.CustomCalendarView;

import com.example.timetable.viewmodel.ScheduleViewModel;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.prolificinteractive.materialcalendarview.CalendarDay;
import com.prolificinteractive.materialcalendarview.MaterialCalendarView;
import com.prolificinteractive.materialcalendarview.OnDateSelectedListener;

import com.example.timetable.R;

import org.threeten.bp.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;

public class CalendarFragment extends Fragment {
    private MaterialCalendarView calendarView;
    private CustomCalendarView customCalendarView;
    private ScheduleViewModel scheduleViewModel;
    private TextView tvSelectedDate;

    private List<Schedule> currentSchedules = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_calendar, container, false);

        //============================ViewModel 설정 ===================
        scheduleViewModel = new ViewModelProvider(requireActivity()).get(ScheduleViewModel.class);

        scheduleViewModel.getAllSchedules().observe(getViewLifecycleOwner(),schedules ->{
            if(schedules == null || schedules.isEmpty()) return;
            currentSchedules = schedules;
            customCalendarView.setSchedules(schedules);

        });

        scheduleViewModel.getSchedulesFromServer();

        //===================================뷰 초기화==========================================

        customCalendarView = view.findViewById(R.id.custom_calendar);
        tvSelectedDate = view.findViewById(R.id.tv_selected_date);
        //앱 실행 시 오늘 날짜로 초기화
        CalendarDay today = CalendarDay.today();

        updateDateText(today);
        //===================================리스너 설정==========================================

        //======================================================================================
        FloatingActionButton fabAddSchedule = view.findViewById(R.id.fab_add_schedule);
        fabAddSchedule.setOnClickListener(v -> {
            // 일정 추가 다이얼로그 열기
            CalendarDay selected = calendarView.getSelectedDate();
            if(selected != null){
                selected = calendarView.getSelectedDate();
            }
            // 문자열로 변경
            String dateString = selected.getYear() + "년 " + (selected.getMonth() + 1) + "월 " + selected.getDay() + "일";
            // 일정 추가 다이얼로그 열기
            ScheduleAddFragment addFragment = ScheduleAddFragment.newInstance(dateString);
            requireActivity().getSupportFragmentManager().beginTransaction()
                    .replace(R.id.full_screen_container, addFragment)
                    .addToBackStack(null)
                    .commit();
        });
        return view;
    }
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState){
        super.onViewCreated(view,savedInstanceState);


    }

    private void updateDateText(CalendarDay date){
        String dateString = date.getMonth() + "월 " + date.getDay() + "일 일정";
        tvSelectedDate.setText(dateString);
    }
}
