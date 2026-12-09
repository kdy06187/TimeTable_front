package com.example.timetable.ui.fragment;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Schedule;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.network.ScheduleApiService;
import com.example.timetable.repository.ScheduleRepository;
import com.example.timetable.ui.widget.ColorPickerView;
import com.example.timetable.utils.ColorStore;
import com.example.timetable.viewmodel.CourseViewModel;
import com.example.timetable.viewmodel.ScheduleViewModel;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class ScheduleAddFragment extends Fragment {
    private static final String ARG_ID = "arg_id";
    private static final String ARG_SELECTED_DATE = "arg_selected_date";

    // 현재 모드를 기억할 변수 (null이면 생성 모드, 값이 있으면 수정 모드)
    private Long currentScheduleId;

    private TextView tvTopTitle; // 상단 "새 일정" or "일정 수정" 텍스트
    private EditText etTitle, etMemo; // 실제 입력창
    private TextView tvStartDate, tvStartTime, tvEndDate, tvEndTime;

    private Calendar startCalendar, endCalendar;

    private ScheduleViewModel scheduleViewModel;
    private ColorStore colorStore;
    private ColorPickerView colorPicker;
    // 🌟 2. 아키텍트의 화면 진입점 (생성 모드)
    public static ScheduleAddFragment newInstanceForCreate(String date) {
        ScheduleAddFragment fragment = new ScheduleAddFragment();
        Bundle args = new Bundle();
        args.putString(ARG_SELECTED_DATE, date);
        fragment.setArguments(args);
        return fragment;
    }

    // 🌟 3. 아키텍트의 화면 진입점 (수정 모드)
    public static ScheduleAddFragment newInstanceForEdit(Long id) {
        ScheduleAddFragment fragment = new ScheduleAddFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_ID, id);
        fragment.setArguments(args);
        return fragment;
    }

    public ScheduleAddFragment() {
        // Required empty public constructor
    }
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
         View view = inflater.inflate(R.layout.fragment_schedule_add, container, false);


         //============================ViewModel 설정 ===================
        scheduleViewModel = new ViewModelProvider(requireActivity()).get(ScheduleViewModel.class);

        //===================================뷰 초기화==========================================
        tvTopTitle = view.findViewById(R.id.tv_top_title);
        etTitle = view.findViewById(R.id.et_schedule_title);
        etMemo = view.findViewById(R.id.et_schedule_memo);
        colorPicker = view.findViewById(R.id.color_picker_schedule);
        colorStore = new ColorStore(requireContext());

        tvStartDate = view.findViewById(R.id.tv_start_date);
        tvStartTime = view.findViewById(R.id.tv_start_time);
        tvEndDate = view.findViewById(R.id.tv_end_date);
        tvEndTime = view.findViewById(R.id.tv_end_time);

        TextView btnSave = view.findViewById(R.id.btn_save_schedule);
        TextView btnDelete = view.findViewById(R.id.btn_delete_schedule);
        ImageButton btnBack = view.findViewById(R.id.btn_back_calendar);


        //기본 시간 세팅 - 시작 시간은 선택된 날짜의 9시, 종료 시간은 10시로 설정
        startCalendar = Calendar.getInstance();
        endCalendar = Calendar.getInstance();
        endCalendar.add(Calendar.HOUR_OF_DAY, 1); // 종료 시간은 시작 시간보다 1시간 뒤로 설정

        setupInitialData();
        btnDelete.setVisibility(currentScheduleId != null ? View.VISIBLE : View.GONE);
        keepAboveSystemBars(view.findViewById(R.id.layout_schedule_actions));
        // 리스너 설정
        tvStartDate.setOnClickListener(v-> showDatePicker(startCalendar,true));
        tvEndDate.setOnClickListener(v-> showDatePicker(endCalendar,false));
        tvStartTime.setOnClickListener(v-> showTimePicker(startCalendar,true));
        tvEndTime.setOnClickListener(v-> showTimePicker(endCalendar,false));

        // 저장 버튼 클릭 리스너 (추후 구현)
        btnSave.setOnClickListener(v->{
           // 1. 입력된 일정 정보 수집 (예: 제목, 메모 등 추가 입력 필드가 있다면 그 정보도 함께 수집)
            String title = etTitle.getText().toString().trim();
            String memo = etMemo.getText().toString().trim();

            if(title.isEmpty()){
                // 제목이 비어있으면 저장하지 않고 사용자에게 알림 (예: Toast 메시지)
                return;
            }
            if(startCalendar.after(endCalendar)){
                // 시작 시간이 종료 시간보다 늦으면 저장하지 않고 사용자에게 알림 (예: Toast 메시지)
                return;
            }

            SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.KOREAN);
            String startDateTime = isoFormat.format(startCalendar.getTime());
            String endDateTime = isoFormat.format(endCalendar.getTime());
            int colorNumber = colorPicker.getSelectedNumber();

            if (currentScheduleId == null) {
                // [생성 모드]
                ScheduleCreateRequestDto requestdto = new ScheduleCreateRequestDto(title, memo, startDateTime, endDateTime);
                scheduleViewModel.requestCreateSchedule(requestdto, created -> {
                    if (created.getId() != null) colorStore.setScheduleColor(created.getId(), colorNumber);
                });
                Toast.makeText(requireContext(), "새 일정을 저장했습니다.", Toast.LENGTH_SHORT).show();
            }
            else {
                // [수정 모드] (DTO 이름은 프로젝트에 맞게 수정하세요)
                ScheduleCreateRequestDto requestdto = new ScheduleCreateRequestDto(title, memo, startDateTime, endDateTime);
                scheduleViewModel.requestUpdateSchedule(currentScheduleId, requestdto,
                        id -> colorStore.setScheduleColor(id, colorNumber));
                Toast.makeText(requireContext(), "일정을 수정했습니다.", Toast.LENGTH_SHORT).show();
            }

            requireActivity().getSupportFragmentManager().popBackStack();
        });

        btnDelete.setOnClickListener(v -> {
            if(currentScheduleId != null){
                scheduleViewModel.requestDeleteSchedule(currentScheduleId, colorStore::removeScheduleColor);
                requireActivity().getSupportFragmentManager().popBackStack();
            }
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

    // 전체 화면 위에 그려지므로 내비게이션 바·키보드 높이만큼 아래 여백을 더한다.
    private void keepAboveSystemBars(View bottomBar) {
        int basePaddingBottom = bottomBar.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(bottomBar, (v, windowInsets) -> {
            int types = WindowInsetsCompat.Type.navigationBars() | WindowInsetsCompat.Type.ime();
            Insets insets = windowInsets.getInsets(types);
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(),
                    basePaddingBottom + insets.bottom);
            return windowInsets;
        });
    }

    // 🌟 초기 데이터 세팅 함수
    private void setupInitialData() {
        if (getArguments() != null && getArguments().containsKey(ARG_ID)) {
            // [수정 모드] 보따리에 데이터가 있다!
            currentScheduleId = getArguments().getLong(ARG_ID);
            Schedule schedule = scheduleViewModel.getScheduleById(currentScheduleId);
            if (tvTopTitle != null) tvTopTitle.setText("일정 수정");
            etTitle.setText(schedule.getTitle());
            etMemo.setText(schedule.getMemo());
            colorPicker.setSelectedNumber(colorStore.ensureScheduleColor(currentScheduleId));

            // 서버에서 온 원본 날짜를 캘린더 객체에 주입
            try {
                SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.KOREAN);
                startCalendar.setTime(isoFormat.parse(schedule.getStartTime()));
                endCalendar.setTime(isoFormat.parse(schedule.getEndTime()));
            } catch (ParseException e) {
                e.printStackTrace();
            }
        } else {
            // [생성 모드]
            if (tvTopTitle != null) tvTopTitle.setText("새 일정");
            colorPicker.setSelectedNumber(colorStore.nextScheduleColor());
            String selectedDate = getArguments().getString(ARG_SELECTED_DATE);
            // 만약 특정 날짜(selectedDate)를 넘겨받았다면 해당 날짜로 세팅하는 로직 (선택사항)
            if (selectedDate != null) {
                try {
                    SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.KOREAN);
                    startCalendar.setTime(dateFormat.parse(selectedDate));
                    endCalendar.setTime(dateFormat.parse(selectedDate));
                } catch (ParseException e) {
                    e.printStackTrace();
                }
            }
            // (여기서는 일단 기본값으로 현재 시간 ~ 1시간 뒤로 설정)
            endCalendar.add(Calendar.HOUR_OF_DAY, 1);
        }

        // 세팅된 캘린더를 화면에 반영
        updateDateTimeViews();
    }
    // 날짜 및 시간 선택 리스너 설정 메서드
    private void showDatePicker(Calendar targetCalendar,boolean isStart) {
        // 날짜 선택 다이얼로그 구현
        DatePickerDialog dialog = new DatePickerDialog(requireContext(),
                (view, year, month, dayOfMonth) -> {
                    targetCalendar.set(Calendar.YEAR, year);
                    targetCalendar.set(Calendar.MONTH, month);
                    targetCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    // 디테일: 시작일을 종료일보다 뒤로 밀면, 종료일을 시작일과 똑같이 맞춰줌
                    if (isStart && startCalendar.after(endCalendar)) {
                        endCalendar.set(Calendar.YEAR, year);
                        endCalendar.set(Calendar.MONTH, month);
                        endCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    }
                    // 화면 갱신
                    updateDateTimeViews();
                },
                targetCalendar.get(Calendar.YEAR),
                targetCalendar.get(Calendar.MONTH),
                targetCalendar.get(Calendar.DAY_OF_MONTH));
        dialog.show();
    }
    // 시간 선택 다이얼로그 구현 메서드
    private void showTimePicker(Calendar targetCalendar,boolean isStart) {
        // 시간 선택 다이얼로그 구현
        TimePickerDialog dialog = new TimePickerDialog(requireContext(),
                (view, hourOfDay, minute) -> {
                    targetCalendar.set(Calendar.HOUR_OF_DAY, hourOfDay);
                    targetCalendar.set(Calendar.MINUTE, minute);
                    if (isStart && startCalendar.after(endCalendar)) {
                        endCalendar.set(Calendar.HOUR_OF_DAY, hourOfDay + 1);
                        endCalendar.set(Calendar.MINUTE, minute);
                    }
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
