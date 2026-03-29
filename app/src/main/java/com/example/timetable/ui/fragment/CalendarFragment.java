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
import com.example.timetable.utils.EventDecorator;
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
            Log.d("CalendarDebug", "서버에서 받아온 일정 개수: " + schedules.size());
            HashSet<CalendarDay> eventDates = new HashSet<>();
            // 일정 리스트에서 날짜 정보 추출하여 이벤트 표시
            for(Schedule schedule : schedules){
                try{
                    String datePart = schedule.getStartTime().substring(0,10);
                    Log.d("CalendarDebug", "파싱된 날짜: " + datePart);
                    LocalDate localDate = LocalDate.parse(datePart);
                    eventDates.add(CalendarDay.from(localDate));
                } catch(Exception e){
                    Log.e("CalendarDebug", "날짜 변환 에러 발생: " + e.getMessage());
                    e.printStackTrace();
                }
            }

            calendarView.addDecorator(new EventDecorator(Color.parseColor("#FF5252"), eventDates));
            // ViewModel의 일정 리스트 관찰 -> 서버에서 데이터가 업데이트되면 UI도 자동으로 새로고침
            calendarView.invalidateDecorators();
        });

        scheduleViewModel.getSchedulesFromServer();

        //===================================뷰 초기화==========================================
        calendarView = view.findViewById(R.id.calendarView);
        tvSelectedDate = view.findViewById(R.id.tv_selected_date);
        //앱 실행 시 오늘 날짜로 초기화
        CalendarDay today = CalendarDay.today();
        calendarView.setSelectedDate(today);
        updateDateText(today);
        //===================================리스너 설정==========================================
        calendarView.setOnDateChangedListener(new OnDateSelectedListener() {
            @Override
            public void onDateSelected(@NonNull MaterialCalendarView widget, @NonNull CalendarDay date, boolean selected) {
                // 날짜가 선택될 때마다 텍스트뷰 업데이트
                updateDateText(date);
                // 날짜에 해당하는 일정 리스트 로드(추후 구현)

                // 가져온 리스트를 ViewModel에 저장(추후 구현)
            }
        });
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
