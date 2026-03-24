package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.prolificinteractive.materialcalendarview.CalendarDay;
import com.prolificinteractive.materialcalendarview.MaterialCalendarView;
import com.prolificinteractive.materialcalendarview.OnDateSelectedListener;

import com.example.timetable.R;

public class CalendarFragment extends Fragment {
    private MaterialCalendarView calendarView;
    private TextView tvSelectedDate;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_calendar, container, false);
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
