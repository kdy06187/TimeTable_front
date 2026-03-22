package com.example.timetable.ui.dialog;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.timetable.R;
import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseTimeDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;
import com.example.timetable.mapper.CourseMapper;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.ArrayList;
import java.util.List;

public class CourseEditBottomSheet extends BottomSheetDialogFragment {
    private CourseMapper mapper = new CourseMapper();
    private String CURRENT_SEMESTER = "1학년 1학기"; // 현재 학기 고정
    private Course course;
    private OnSaveListener saveListener;
    private LinearLayout scheduleContainer;

    public static CourseEditBottomSheet newInstance(String semester) {
        CourseEditBottomSheet bottomSheet = new CourseEditBottomSheet();

        Bundle args = new Bundle();
        args.putString("semester", semester);
        bottomSheet.setArguments(args);

        return bottomSheet;
    }
    public CourseEditBottomSheet() {
        // Required empty public constructor
    }
    public interface OnSaveListener {
        void onSave(CourseCreateRequestDto request, Long courseId);
    }
    public void setSetupData(Course course, OnSaveListener saveListener) {
        this.course = course;
        this.saveListener = saveListener;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 인자로 받은 학기 정보는 필요에 따라 활용 가능 (예: 드롭다운 초기값 설정)
        if (getArguments() != null) {
            CURRENT_SEMESTER = getArguments().getString("semester");
        }
    }
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,@Nullable Bundle savedInstanceState){
        return inflater.inflate(R.layout.bottom_sheet_edit_course, container, false);
    }
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState){
        super.onViewCreated(view, savedInstanceState);
        //===================================뷰 초기화==========================================
        TextView tvHeader = view.findViewById(R.id.tv_dialog_header);
        EditText etTitle = view.findViewById(R.id.et_course_title);
        EditText etProfessor = view.findViewById(R.id.et_professor);
        EditText etRoom = view.findViewById(R.id.et_room);
        scheduleContainer = view.findViewById(R.id.layout_schedule_container);
        Button btnAddTime = view.findViewById(R.id.btn_add_time);
        Button btnSave = view.findViewById(R.id.btn_save_course);
        CheckBox cbIsOnline = view.findViewById(R.id.cb_isOnline);
        //=====================수정모드에 따라 텍스트 수정=============================================
        if(course != null) {
            if (tvHeader != null) tvHeader.setText("수업 수정");
            btnSave.setText("수정 완료");

            etTitle.setText(course.getTitle());
            etProfessor.setText(course.getProfessor());
            etRoom.setText(course.getRoom());
            cbIsOnline.setChecked(course.isOnline());

            if (course.getTimes() != null) {
                for (CourseTime time : course.getTimes()) {
                    addScheduleInputRow(time);
                }
            }
        }
        else{
            if(tvHeader != null) tvHeader.setText("새 수업 추가");
            addScheduleInputRow(null);
        }
        //==================================각 버튼 리스너 설정=========================================
        btnAddTime.setOnClickListener(v-> addScheduleInputRow(null));

        btnSave.setOnClickListener(v ->{
            // 입력값 가져오기
            String title = etTitle.getText().toString().trim();
            String professor = etProfessor.getText().toString().trim();
            String room = etRoom.getText().toString().trim();
            boolean isOnline = cbIsOnline.isChecked();
            // 일정 정보는 여러 개일 수 있으므로 -> List로 묶어서 DTO에 담기
            List<CourseTimeDto> times = new ArrayList<>();
            // scheduleContainer 안에 있는 모든 행을 순회하면서 ->
            // 각 행의 스피너에서 선택된 값을 읽어서 ->
            // CourseTimeDto 객체로 만들어서 리스트에 추가
            for(int i = 0; i<scheduleContainer.getChildCount();i++){
                View rowView = scheduleContainer.getChildAt(i);
                Spinner spDay = rowView.findViewById(R.id.spinner_day);
                Spinner spStart = rowView.findViewById(R.id.spinner_start_period);
                Spinner spEnd = rowView.findViewById(R.id.spinner_end_period);

                int day = spDay.getSelectedItemPosition();
                int start = spStart.getSelectedItemPosition() + 1;
                int end = spEnd.getSelectedItemPosition() + 1;

                if(end < start) {
                    // 종료 교시가 시작 교시보다 빠르면 -> 오류 메시지 띄우고 저장 중단
                    Toast.makeText(requireContext(), "종료 교시는 시작 교시보다 빠를 수 없습니다.", Toast.LENGTH_SHORT).show();
                    return;
                }

                int count = end - start + 1;
                times.add(new CourseTimeDto(day, start, count));
            }
            // 필수 입력값 체크
            if (title.isEmpty()) {
                Toast.makeText(getActivity(), "과목명은 필수입니다.", Toast.LENGTH_SHORT).show();
                return;
            }
            //dto 만들어서 리스너에 전달
            CourseCreateRequestDto request = new CourseCreateRequestDto(
                    CURRENT_SEMESTER,
                    title,
                    professor,
                    room,
                    isOnline,
                    times);

            Long updateId = course != null ? course.getId() : null;
            if (saveListener != null) saveListener.onSave(request, updateId);
            dismiss();
        });

    }

    private void addScheduleInputRow(@Nullable CourseTime time) {
        View rowView = LayoutInflater.from(requireContext()).inflate(R.layout.item_schedule_input, scheduleContainer, false);

        Spinner spDay = rowView.findViewById(R.id.spinner_day);
        Spinner spStart = rowView.findViewById(R.id.spinner_start_period);
        Spinner spEnd = rowView.findViewById(R.id.spinner_end_period);
        View btnRemove = rowView.findViewById(R.id.btn_remove_schedule);

        // 1. 스피너에 들어갈 목록 데이터
        String[] days = {"월요일", "화요일", "수요일", "목요일", "금요일"};
        String[] periods = {"1교시", "2교시", "3교시", "4교시", "5교시", "6교시", "7교시", "8교시", "9교시", "10교시"};

        // 2. 어댑터 생성 및 연결 (기본 안드로이드 드롭다운 디자인 사용)
        ArrayAdapter<String> dayAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, days);
        spDay.setAdapter(dayAdapter);

        ArrayAdapter<String> periodAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, periods);
        spStart.setAdapter(periodAdapter);
        spEnd.setAdapter(periodAdapter);

        if(time != null){
            spDay.setSelection(time.getDayOfWeek());
            spStart.setSelection(time.getStartTime() - 1);
            spEnd.setSelection(time.getStartTime() + time.getEndTime() - 2);
        }
        // 삭제 버튼
        btnRemove.setOnClickListener(v -> scheduleContainer.removeView(rowView));

        // 쟁반에 붙이기
        scheduleContainer.addView(rowView);
    }
}

