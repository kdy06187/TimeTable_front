package com.example.timetable.ui.fragment;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Schedule;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.network.ScheduleApiService;
import com.example.timetable.repository.ScheduleRepository;
import com.example.timetable.viewmodel.CourseViewModel;
import com.example.timetable.viewmodel.ScheduleViewModel;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class ScheduleAddFragment extends Fragment {

    private ScheduleRepository repository;

    private String selectedDate; // 선택된 날짜 정보 저장 변수

    private ScheduleViewModel scheduleViewModel;
    private List<Schedule> currentSchedules = new ArrayList<>();

    private TextView tvStartDate, tvStartTime, tvEndDate, tvEndTime;
    private Calendar startCalendar, endCalendar;
    public static ScheduleAddFragment newInstance(String date){
        ScheduleAddFragment fragment = new ScheduleAddFragment();
        Bundle args = new Bundle();
        args.putString("date", date);
        fragment.setArguments(args);
        return fragment;
    }

    public ScheduleAddFragment() {
        // Required empty public constructor
    }
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 인자로 받은 날짜 정보는 필요에 따라 활용 가능 (예: 입력 폼 초기값 설정)
        if(getArguments() != null) {
            selectedDate = getArguments().getString("date");
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
         View view = inflater.inflate(R.layout.fragment_schedule_add, container, false);

         ScheduleApiService apiService = RetrofitClient.getInstance().create(ScheduleApiService.class);
         repository = new ScheduleRepository(apiService);
         //============================ViewModel 설정 ===================
        scheduleViewModel = new ViewModelProvider(requireActivity()).get(ScheduleViewModel.class);
        scheduleViewModel.getAllSchedules().observe(getViewLifecycleOwner(),schedules ->{
            if(schedules == null || schedules.isEmpty()) return;
            scheduleViewModel.getSchedulesFromServer();

        });

        //===================================뷰 초기화==========================================
        tvStartDate = view.findViewById(R.id.tv_start_date);
        tvStartTime = view.findViewById(R.id.tv_start_time);
        tvEndDate = view.findViewById(R.id.tv_end_date);
        tvEndTime = view.findViewById(R.id.tv_end_time);

        TextView btnSave = view.findViewById(R.id.btn_save_schedule);
        ImageButton btnBack = view.findViewById(R.id.btn_back_calendar);

        //기본 시간 세팅 - 시작 시간은 선택된 날짜의 9시, 종료 시간은 10시로 설정
        startCalendar = Calendar.getInstance();
        endCalendar = Calendar.getInstance();
        endCalendar.add(Calendar.HOUR_OF_DAY, 1); // 종료 시간은 시작 시간보다 1시간 뒤로 설정

        // 리스너 설정
        tvStartDate.setOnClickListener(v-> showDatePicker(startCalendar));
        tvEndDate.setOnClickListener(v-> showDatePicker(endCalendar));
        tvStartTime.setOnClickListener(v-> showTimePicker(startCalendar));
        tvEndTime.setOnClickListener(v-> showTimePicker(endCalendar));

        // 저장 버튼 클릭 리스너 (추후 구현)
        btnSave.setOnClickListener(v->{
           // 1. 입력된 일정 정보 수집 (예: 제목, 메모 등 추가 입력 필드가 있다면 그 정보도 함께 수집)
            String title = "새 일정"; // 예시 제목, 실제로는 EditText에서 입력받아야 함
            String memo = "memo"; // 예시 메모, 실제로는 EditText에서 입력받아야 함

            if(title.isEmpty()){
                // 제목이 비어있으면 저장하지 않고 사용자에게 알림 (예: Toast 메시지)
                return;
            }
            SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.KOREAN);
            String startDateTime = isoFormat.format(startCalendar.getTime());
            String endDateTime = isoFormat.format(endCalendar.getTime());
            if(startCalendar.after(endCalendar)){
                // 시작 시간이 종료 시간보다 늦으면 저장하지 않고 사용자에게 알림 (예: Toast 메시지)
                return;
            }
            // 일정 정보 객체 생성 (예: Schedule 클래스)
            ScheduleCreateRequestDto requestdto = new ScheduleCreateRequestDto(
                    title, memo, startDateTime, endDateTime);

            // 2. ViewModel 또는 Repository를 통해 서버에 일정 정보 저장 요청
            scheduleViewModel.requestCreateSchedule(requestdto);

            requireActivity().getSupportFragmentManager().popBackStack();
        });

        // 뒤로가기 버튼 클릭 리스너
        btnBack.setOnClickListener(v->{
            requireActivity().getSupportFragmentManager().popBackStack();
        });
         return view;
    }
    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
    }

    // 날짜 및 시간 선택 리스너 설정 메서드
    private void showDatePicker(Calendar targetCalendar) {
        // 날짜 선택 다이얼로그 구현 (추후 구현)
        DatePickerDialog dialog = new DatePickerDialog(requireContext(),
                (view, year, month, dayOfMonth) -> {
                    targetCalendar.set(Calendar.YEAR, year);
                    targetCalendar.set(Calendar.MONTH, month);
                    targetCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    // 화면 갱신
                    updateDateTimeViews();
                },
                targetCalendar.get(Calendar.YEAR),
                targetCalendar.get(Calendar.MONTH),
                targetCalendar.get(Calendar.DAY_OF_MONTH));
        dialog.show();
    }
    // 시간 선택 다이얼로그 구현 메서드 (추후 구현)
    private void showTimePicker(Calendar targetCalendar) {
        // 시간 선택 다이얼로그 구현
        TimePickerDialog dialog = new TimePickerDialog(requireContext(),
                (view, hourOfDay, minute) -> {
                    targetCalendar.set(Calendar.HOUR_OF_DAY, hourOfDay);
                    targetCalendar.set(Calendar.MINUTE, minute);
                    // 화면 갱신
                    updateDateTimeViews();
                },
                targetCalendar.get(Calendar.HOUR_OF_DAY),
                targetCalendar.get(Calendar.MINUTE),
                true);
        dialog.show();
    }

    // 화면 갱신 메서드 (선택된 날짜와 시간을 텍스트뷰에 표시)
    private void updateDateTimeViews() {
        // "yyyy. M. d. (E)" -> E가 바로 '월, 화, 수' 같은 요일을 뽑아주는 마법의 알파벳입니다!
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy. M. d. (E)", Locale.KOREAN);

        // "a h:mm" -> a는 '오전/오후', h는 시간(1~12), mm은 분(00~59)을 의미합니다.
        SimpleDateFormat timeFormat = new SimpleDateFormat("a h:mm", Locale.KOREAN);

        // 1. 시작 및 종료 날짜 세팅 (요일 포함)
        tvStartDate.setText(dateFormat.format(startCalendar.getTime()));
        tvEndDate.setText(dateFormat.format(endCalendar.getTime()));

        // 2. 시작 및 종료 시간 세팅
        tvStartTime.setText(timeFormat.format(startCalendar.getTime()));
        tvEndTime.setText(timeFormat.format(endCalendar.getTime()));
    }

}
