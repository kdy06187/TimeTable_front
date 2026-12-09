package com.example.timetable.ui.dialog;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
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
import com.example.timetable.ui.ErrorMessageHost;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.widget.ColorPickerView;
import com.example.timetable.utils.ColorPalette;
import com.example.timetable.utils.CreditChoice;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

public class CourseEditBottomSheet extends BottomSheetDialogFragment implements ErrorMessageHost {
    private CourseMapper mapper = new CourseMapper();
    private String CURRENT_SEMESTER = "1학년 1학기"; // 현재 학기 고정
    private Course course;
    private OnSaveListener saveListener;
    private LinearLayout scheduleContainer;
    private View timeSection;
    private Spinner spCredit;
    private TextView tvCreditError;
    private int currentColor = ColorPalette.NONE;
    private Button btnSave;
    private CharSequence saveButtonLabel;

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
        // colorNumber: 수정 모드에서 고른 색(1~8). 새 과목이면 0.
        // 서버 응답 뒤 성공이면 onSaved, 실패면 onFailed 중 하나를 꼭 불러야 시트가 닫히거나 버튼이 다시 켜진다.
        void onSave(CourseCreateRequestDto request, Long courseId, int colorNumber,
                    Runnable onSaved, Runnable onFailed);
    }
    public void setSetupData(Course course, OnSaveListener saveListener) {
        this.course = course;
        this.saveListener = saveListener;
    }

    public void setCurrentColor(int colorNumber) {
        this.currentColor = colorNumber;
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
        timeSection = view.findViewById(R.id.layout_time_section);
        spCredit = view.findViewById(R.id.spinner_credit);
        tvCreditError = view.findViewById(R.id.tv_credit_error);
        Button btnAddTime = view.findViewById(R.id.btn_add_time);
        btnSave = view.findViewById(R.id.btn_save_course);
        TextInputLayout tilTitle = view.findViewById(R.id.til_course_title);
        CheckBox cbIsOnline = view.findViewById(R.id.cb_isOnline);
        View colorSection = view.findViewById(R.id.layout_color_section);
        ColorPickerView colorPicker = view.findViewById(R.id.color_picker_course);
        setupCreditSpinner();
        //=====================수정모드에 따라 텍스트 수정=============================================
        if(course != null) {
            if (tvHeader != null) tvHeader.setText("수업 수정");
            btnSave.setText("수정 완료");

            etTitle.setText(course.getTitle());
            etProfessor.setText(course.getProfessor());
            etRoom.setText(course.getRoom());
            cbIsOnline.setChecked(course.isOnline());
            spCredit.setSelection(CreditChoice.positionOf(course.getCredit()));
            colorSection.setVisibility(View.VISIBLE);
            colorPicker.setSelectedNumber(currentColor);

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
        saveButtonLabel = btnSave.getText();
        timeSection.setVisibility(cbIsOnline.isChecked() ? View.GONE : View.VISIBLE);
        cbIsOnline.setOnCheckedChangeListener((button, checked) -> showTimeSection(!checked));
        //==================================각 버튼 리스너 설정=========================================
        btnAddTime.setOnClickListener(v-> addScheduleInputRow(null));

        btnSave.setOnClickListener(v ->{
            String title = etTitle.getText().toString().trim();
            String professor = etProfessor.getText().toString().trim();
            String room = etRoom.getText().toString().trim();
            boolean isOnline = cbIsOnline.isChecked();
            Integer credit = CreditChoice.creditAt(spCredit.getSelectedItemPosition());

            if (title.isEmpty()) {
                tilTitle.setError("과목명을 입력해 주세요.");
                etTitle.requestFocus();
                return;
            }
            tilTitle.setError(null);
            // 수정 모드에서 학점이 비어 있으면 null로 보내 서버 값을 그대로 둔다.
            if (course == null && credit == null) {
                showCreditError("학점을 선택해 주세요.");
                return;
            }

            List<CourseTimeDto> times = isOnline ? new ArrayList<>() : readTimes();
            if (times == null) return;

            CourseCreateRequestDto request = new CourseCreateRequestDto(
                    CURRENT_SEMESTER,
                    title,
                    professor,
                    room,
                    isOnline,
                    credit,
                    times);

            Long updateId = course != null ? course.getId() : null;
            int colorNumber = course != null ? colorPicker.getSelectedNumber() : ColorPalette.NONE;
            // 화면 회전 뒤 다시 만들어진 시트는 저장 리스너가 없어 보낼 곳이 없으므로 닫기만 한다.
            if (saveListener == null) {
                dismiss();
                return;
            }
            showSaving(true);
            saveListener.onSave(request, updateId, colorNumber, this::closeAfterSave, this::onSaveFailed);
        });

    }

    @Override
    public void showErrorMessage(String message) {
        View view = getView();
        if (view == null) return;
        ErrorSnackbar.show(view, message, btnSave);
    }

    // 완료를 다시 누를 수 없게 잠가 같은 요청이 두 번 가지 않게 한다.
    private void showSaving(boolean saving) {
        btnSave.setEnabled(!saving);
        btnSave.setText(saving ? "저장 중…" : saveButtonLabel);
    }

    // 응답이 왔을 때 앱이 백그라운드일 수 있어 상태 저장 뒤에도 닫히는 방법을 쓴다.
    private void closeAfterSave() {
        if (isAdded()) dismissAllowingStateLoss();
    }

    // 입력값은 그대로 두고 버튼만 다시 켠다. 알림은 오류 이벤트로 따로 뜬다.
    private void onSaveFailed() {
        if (getView() != null) showSaving(false);
    }

    private void setupCreditSpinner() {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, CreditChoice.labels());
        spCredit.setAdapter(adapter);
        spCredit.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position != CreditChoice.NOT_SELECTED) tvCreditError.setVisibility(View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void showCreditError(String message) {
        tvCreditError.setText(message);
        tvCreditError.setVisibility(View.VISIBLE);
        // 스피너는 터치 모드에서 포커스를 받지 않아 오류 칸이 보이도록 스크롤만 맞춘다.
        spCredit.getParent().requestChildFocus(spCredit, spCredit);
    }

    private void showTimeSection(boolean visible) {
        timeSection.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible && scheduleContainer.getChildCount() == 0) addScheduleInputRow(null);
    }

    /** 시간 줄들을 읽는다. 종료 교시가 시작보다 빠른 줄이 있으면 안내하고 null을 돌려준다. */
    @Nullable
    private List<CourseTimeDto> readTimes() {
        List<CourseTimeDto> times = new ArrayList<>();
        for (int i = 0; i < scheduleContainer.getChildCount(); i++) {
            View rowView = scheduleContainer.getChildAt(i);
            Spinner spDay = rowView.findViewById(R.id.spinner_day);
            Spinner spStart = rowView.findViewById(R.id.spinner_start_period);
            Spinner spEnd = rowView.findViewById(R.id.spinner_end_period);

            int day = spDay.getSelectedItemPosition();
            int start = spStart.getSelectedItemPosition() + 1;
            int end = spEnd.getSelectedItemPosition() + 1;

            if (end < start) {
                Toast.makeText(requireContext(), "종료 교시는 시작 교시보다 빠를 수 없습니다.", Toast.LENGTH_SHORT).show();
                return null;
            }
            // 서버 형식은 (요일, 시작 교시, 교시 수)다.
            times.add(new CourseTimeDto(day, start, end - start + 1));
        }
        return times;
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

