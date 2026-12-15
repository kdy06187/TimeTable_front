package com.example.timetable.ui.fragment;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.adapter.ScheduleAdapter;
import com.example.timetable.entity.Schedule;
import com.example.timetable.ui.ErrorMessageHost;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.utils.CalendarMonth;
import com.example.timetable.utils.ColorStore;
import com.example.timetable.utils.CustomCalendarView;
import com.example.timetable.utils.EmptyState;

import com.example.timetable.viewmodel.ScheduleViewModel;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.prolificinteractive.materialcalendarview.CalendarDay;
import com.prolificinteractive.materialcalendarview.MaterialCalendarView;
import com.prolificinteractive.materialcalendarview.OnDateSelectedListener;

import com.example.timetable.R;

import org.threeten.bp.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public class CalendarFragment extends Fragment {
    private MaterialCalendarView calendarView;
    private CustomCalendarView customCalendarView;
    private TextView tvCurrentMonth;
    private ScheduleViewModel scheduleViewModel;


    private List<Schedule> currentSchedules = new ArrayList<>();
    private Map<Long, Integer> scheduleColors = new HashMap<>();
    private ColorStore colorStore;
    private FloatingActionButton fabAddSchedule;
    private BottomSheetDialog dateSheetDialog;

    // 앱을 켜 둔 채 자정이 지나거나 사용자가 날짜·시간대를 바꾸면 오늘 표시를 다시 그린다.
    private final BroadcastReceiver dateChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (customCalendarView != null) customCalendarView.invalidate();
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_calendar, container, false);
        colorStore = new ColorStore(requireContext());

        //============================ViewModel 설정 ===================
        scheduleViewModel = new ViewModelProvider(requireActivity()).get(ScheduleViewModel.class);

        //===================================뷰 초기화==========================================

        customCalendarView = view.findViewById(R.id.custom_calendar);
        tvCurrentMonth = view.findViewById(R.id.tv_current_month);
        ImageButton btnPrevMonth = view.findViewById(R.id.btn_prev_month);
        ImageButton btnNextMonth = view.findViewById(R.id.btn_next_month);

        // 탭을 다시 열면 마지막에 보던 달을 보여 준다(처음이면 이번 달).
        showMonth(scheduleViewModel.getDisplayedMonth());

        //===================================리스너 설정==========================================
        //터치 리스너
        customCalendarView.setOnDateClickListener((year,month,day) ->{
            showBottomSheetDialog(year,month,day);
        });

        // 🌟 3. 이전 달 / 다음 달 버튼 클릭 이벤트
        btnPrevMonth.setOnClickListener(v -> moveMonth(scheduleViewModel.getDisplayedMonth().previous()));
        btnNextMonth.setOnClickListener(v -> moveMonth(scheduleViewModel.getDisplayedMonth().next()));
        view.findViewById(R.id.btn_semester_period).setOnClickListener(v -> openSemesterPeriod());

        //======================================================================================
        fabAddSchedule = view.findViewById(R.id.fab_add_schedule);
        fabAddSchedule.setOnClickListener(v -> {
            showScheduleEditer("");
        });

        //============================데이터 관찰 ===================
        // 뷰를 모두 찾은 뒤에 관찰을 시작해야 첫 알림에서 빈 뷰를 건드리지 않는다.
        // 목록이 0개가 되어도 달력에 넘겨야 마지막으로 지운 일정 막대가 남지 않는다.
        scheduleViewModel.getAllSchedules().observe(getViewLifecycleOwner(), schedules -> {
            currentSchedules = schedules != null ? schedules : new ArrayList<>();
            scheduleColors = ensureScheduleColors(currentSchedules);
            customCalendarView.setScheduleColors(scheduleColors);
            customCalendarView.setSchedules(currentSchedules);
        });

        scheduleViewModel.getErrorEvent().observe(getViewLifecycleOwner(), event -> {
            String message = event.getContentIfNotHandled();
            if (message != null) showErrorMessage(message);
        });

        // ViewModel이 처음 만들어질 때 이미 조회하므로, 첫 조회가 실패했을 때만 다시 불러온다.
        scheduleViewModel.refetchIfNotLoaded();
        return view;
    }
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState){
        super.onViewCreated(view,savedInstanceState);


    }
    // 일정 입력 화면이 열려 있으면 그 화면이 달력을 덮으므로 그 위에 띄우고, 아니면 FAB 바로 위에 띄운다.
    private void showErrorMessage(String message) {
        Fragment fullScreen = requireActivity().getSupportFragmentManager()
                .findFragmentById(R.id.full_screen_container);
        if (fullScreen instanceof ErrorMessageHost && fullScreen.getView() != null && !fullScreen.isRemoving()) {
            ((ErrorMessageHost) fullScreen).showErrorMessage(message);
        } else {
            ErrorSnackbar.show(requireView(), message, fabAddSchedule);
        }
    }

    // 일정 추가/수정 (추후 수정)
    public void showScheduleEditer(String str){
        // 일정 추가 다이얼로그 열기
        ScheduleAddFragment addFragment = ScheduleAddFragment.newInstanceForCreate(str);
        requireActivity().getSupportFragmentManager().beginTransaction()
                .replace(R.id.full_screen_container, addFragment)
                .addToBackStack(null)
                .commit();
    }
    // 학기 기간 화면을 달력 위에 덮어 연다. 뒤로 가면 달력으로 돌아온다.
    private void openSemesterPeriod() {
        FragmentManager fragmentManager = requireActivity().getSupportFragmentManager();
        // 연타하면 같은 화면이 두 겹 쌓여 뒤로 가기를 두 번 눌러야 하므로 이미 열려 있으면 무시한다.
        // 상태 저장 뒤에 화면을 바꾸면 예외가 난다.
        if (fragmentManager.isStateSaved()) return;
        if (fragmentManager.findFragmentById(R.id.full_screen_container) instanceof SemesterPeriodFragment) return;
        fragmentManager.beginTransaction()
                .replace(R.id.full_screen_container, new SemesterPeriodFragment())
                .addToBackStack(null)
                .commit();
        // commit은 다음 차례에 실행되므로, 바로 실행해 두어야 같은 순간의 두 번째 누름이 위 검사에 걸린다.
        fragmentManager.executePendingTransactions();
    }

    // 바텀 시트 호출
    private void showBottomSheetDialog(int year,int month,int day){
        // 날짜를 연달아 누르면 창이 겹치고, 먼저 연 창은 참조를 잃어 나중에 닫을 수 없게 된다.
        closeDateSheet();
        BottomSheetDialog bottomSheetDialog = new BottomSheetDialog(requireContext());
        dateSheetDialog = bottomSheetDialog;
        View bottomSheetView = getLayoutInflater().inflate(R.layout.dialog_bottom_schedule, null);
        bottomSheetDialog.setContentView(bottomSheetView);

        ImageButton btnAdd = bottomSheetView.findViewById(R.id.btn_add_schedule);
        btnAdd.setOnClickListener(v -> {
            bottomSheetDialog.dismiss();
            showScheduleEditer(String.format("%04d-%02d-%02d", year, month, day));
        });


        // 2. 제목 날짜 세팅
        TextView tvDate = bottomSheetView.findViewById(R.id.tv_bottom_sheet_date);
        tvDate.setText(year + "년 " + month + "월 " + day + "일 일정");

        // 3. 서버 데이터(전체) 중, 터치한 날짜의 데이터만 걸러내기 (Filtering)
        List<Schedule> allSchedules = currentSchedules;
        List<Schedule> dailySchedules = new ArrayList<>();

        // 비교를 위해 날짜를 "YYYY-MM-DD" 형태로 포맷팅 (예: 2026-03-05)
        String targetDate = String.format("%04d-%02d-%02d", year, month, day);

        if (allSchedules != null) {
            for (Schedule schedule : allSchedules) {
                try {
                    String startDate = schedule.getStartDate();
                    String endDate = schedule.getEndDate();
                    if (startDate != null && endDate != null) {
                        // 🌟 3. 아키텍트의 범위(Range) 수학 필터링!
                        // 문자열 비교(compareTo)를 통해 타겟 날짜가 시작일과 종료일 사이에 있는지 완벽하게 검사합니다.
                        if (targetDate.compareTo(startDate) >= 0 && targetDate.compareTo(endDate) <= 0) {
                            dailySchedules.add(schedule); // 조건에 맞으면 장바구니에 쏙!
                        }
                    }
                } catch (Exception e) {
                    // 데이터 파싱 에러 발생 시 앱 튕김 방지
                }
            }
        }

        // 4. 리사이클러뷰에 필터링된 데이터 꽂아주기
        RecyclerView rvSchedules = bottomSheetView.findViewById(R.id.rv_bottom_sheet_schedules);
        rvSchedules.setLayoutManager(new LinearLayoutManager(requireContext()));

        // 🌟 수석님께서 원래 사용하시던 리사이클러뷰 어댑터를 여기에 연결하시면 됩니다!
         ScheduleAdapter adapter = new ScheduleAdapter(dailySchedules, targetDate, scheduleColors, schedule ->{
             bottomSheetDialog.dismiss();
             // 일정 클릭 시 로직(추후 구현)
             ScheduleAddFragment addFragment = ScheduleAddFragment.newInstanceForEdit(schedule.getId());
             requireActivity().getSupportFragmentManager().beginTransaction()
                     .replace(R.id.full_screen_container, addFragment)
                     .addToBackStack(null)
                     .commit();
         });
         rvSchedules.setAdapter(adapter);
        TextView tvEmpty = bottomSheetView.findViewById(R.id.tv_bottom_sheet_empty);
        boolean showEmpty = EmptyState.shouldShow(scheduleViewModel.getHasLoaded().getValue(), dailySchedules);
        tvEmpty.setVisibility(showEmpty ? View.VISIBLE : View.GONE);

        // 5. 화면에 띄우기!
        bottomSheetDialog.show();
    }
    /** 일정마다 저장된 색을 읽고, 색이 없는 일정은 기본 색(마지막 색의 다음)으로 배정·저장한다. */
    private Map<Long, Integer> ensureScheduleColors(List<Schedule> schedules) {
        Map<Long, Integer> colors = new HashMap<>();
        for (Schedule schedule : schedules) {
            if (schedule.getId() == null) continue;
            colors.put(schedule.getId(), colorStore.ensureScheduleColor(schedule.getId()));
        }
        return colors;
    }

    private void moveMonth(CalendarMonth month) {
        scheduleViewModel.setDisplayedMonth(month);
        showMonth(month);
    }

    private void showMonth(CalendarMonth month) {
        customCalendarView.setYearMonth(month.getYear(), month.getMonth());
        tvCurrentMonth.setText(month.getYear() + "년 " + month.getMonth() + "월");
    }

    // 화면이 보이는 동안만 받는다. 시스템이 보내는 방송이라 NOT_EXPORTED로 등록해도 전달된다.
    @Override
    public void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        ContextCompat.registerReceiver(requireContext(), dateChangeReceiver, filter,
                ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    // 다른 앱에 갔다 오는 사이 날짜가 바뀌었을 수 있다.
    @Override
    public void onResume() {
        super.onResume();
        customCalendarView.invalidate();
    }

    @Override
    public void onStop() {
        requireContext().unregisterReceiver(dateChangeReceiver);
        super.onStop();
    }

    // 이 창은 화면 회전·다크 모드 전환 뒤 되살아나지 않는다. 화면보다 오래 남으면 창 누수가 나므로 함께 닫는다.
    @Override
    public void onDestroyView() {
        closeDateSheet();
        super.onDestroyView();
    }

    private void closeDateSheet() {
        if (dateSheetDialog != null && dateSheetDialog.isShowing()) dateSheetDialog.dismiss();
        dateSheetDialog = null;
    }
}



