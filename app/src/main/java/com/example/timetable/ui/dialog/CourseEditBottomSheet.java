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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseTimeDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;
import com.example.timetable.ui.ErrorMessageHost;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.widget.ColorPickerView;
import com.example.timetable.utils.ColorPalette;
import com.example.timetable.utils.ColorStore;
import com.example.timetable.utils.CourseTimeCheck;
import com.example.timetable.utils.CreditChoice;
import com.example.timetable.viewmodel.CourseViewModel;
import com.example.timetable.viewmodel.RequestStateViewModel;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

public class CourseEditBottomSheet extends BottomSheetDialogFragment implements ErrorMessageHost {
    private static final String ARG_SEMESTER = "semester";
    private static final String ARG_COURSE_ID = "course_id";
    private static final String STATE_COLOR = "selected_color";
    private static final String STATE_ROW_DAYS = "row_days";
    private static final String STATE_ROW_STARTS = "row_starts";
    private static final String STATE_ROW_ENDS = "row_ends";

    private String semester = CourseViewModel.DEFAULT_SEMESTER;
    // null이면 새 과목 추가, 값이 있으면 그 과목 수정
    private Long courseId;
    private CourseViewModel viewModel;
    private RequestStateViewModel requestState;
    private ColorStore colorStore;
    private ColorPickerView colorPicker;
    private LinearLayout scheduleContainer;
    private View timeSection;
    private Spinner spCredit;
    private TextView tvCreditError;
    private TextView tvTimeError;
    private Button btnSave;
    private CharSequence saveButtonLabel;

    /** 새 과목 추가 시트 */
    public static CourseEditBottomSheet newInstance(String semester) {
        CourseEditBottomSheet bottomSheet = new CourseEditBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_SEMESTER, semester);
        bottomSheet.setArguments(args);
        return bottomSheet;
    }

    /** 과목 수정 시트. 과목은 id로만 받아, 화면이 다시 만들어져도 저장이 같은 과목으로 간다. */
    public static CourseEditBottomSheet newInstanceForEdit(String semester, Long courseId) {
        CourseEditBottomSheet bottomSheet = newInstance(semester);
        if (courseId != null) bottomSheet.requireArguments().putLong(ARG_COURSE_ID, courseId);
        return bottomSheet;
    }

    public CourseEditBottomSheet() {
        // Required empty public constructor
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = getArguments();
        if (args != null) {
            String argSemester = args.getString(ARG_SEMESTER);
            if (argSemester != null) semester = argSemester;
            if (args.containsKey(ARG_COURSE_ID)) courseId = args.getLong(ARG_COURSE_ID);
        }
    }

    private boolean isEditMode() {
        return courseId != null;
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
        tvTimeError = view.findViewById(R.id.tv_time_error);
        Button btnAddTime = view.findViewById(R.id.btn_add_time);
        btnSave = view.findViewById(R.id.btn_save_course);
        TextInputLayout tilTitle = view.findViewById(R.id.til_course_title);
        CheckBox cbIsOnline = view.findViewById(R.id.cb_isOnline);
        View colorSection = view.findViewById(R.id.layout_color_section);
        colorPicker = view.findViewById(R.id.color_picker_course);
        viewModel = new ViewModelProvider(requireActivity()).get(CourseViewModel.class);
        colorStore = new ColorStore(requireContext());
        setupCreditSpinner();
        //=====================수정모드에 따라 텍스트 수정=============================================
        if (isEditMode()) {
            if (tvHeader != null) tvHeader.setText("수업 수정");
            btnSave.setText("수정 완료");
            colorSection.setVisibility(View.VISIBLE);
        } else if (tvHeader != null) {
            tvHeader.setText("새 수업 추가");
        }

        if (savedInstanceState != null) {
            // 글자 칸·체크박스·학점은 같은 id라 안드로이드가 스스로 되살린다. 시간 줄과 색만 직접 되살린다.
            restoreRowsAndColor(savedInstanceState);
            if (isEditMode()) closeIfCourseMissingWhenLoaded();
        } else if (isEditMode()) {
            Course course = viewModel.getCourseById(courseId);
            if (course == null) {
                // 열려는 사이 과목이 사라졌다. 빈 칸으로 저장하지 않게 닫는다.
                view.post(this::closeAfterSave);
                return;
            }
            etTitle.setText(course.getTitle());
            etProfessor.setText(course.getProfessor());
            etRoom.setText(course.getRoom());
            cbIsOnline.setChecked(course.isOnline());
            spCredit.setSelection(CreditChoice.positionOf(course.getCredit()));
            colorPicker.setSelectedNumber(colorStore.getCourseColor(courseId));
            if (course.getTimes() != null) {
                for (CourseTime time : course.getTimes()) {
                    addScheduleInputRow(time);
                }
            }
        } else {
            addScheduleInputRow(null);
        }
        saveButtonLabel = btnSave.getText();
        requestState = new ViewModelProvider(this).get(RequestStateViewModel.class);
        requestState.getState().observe(getViewLifecycleOwner(), this::applyRequestState);
        timeSection.setVisibility(cbIsOnline.isChecked() ? View.GONE : View.VISIBLE);
        cbIsOnline.setOnCheckedChangeListener((button, checked) -> showTimeSection(!checked));
        //==================================각 버튼 리스너 설정=========================================
        btnAddTime.setOnClickListener(v -> {
            tvTimeError.setVisibility(View.GONE);
            addScheduleInputRow(null);
        });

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
            if (!isEditMode() && credit == null) {
                showCreditError("학점을 선택해 주세요.");
                return;
            }

            tvTimeError.setVisibility(View.GONE);
            List<CourseTimeDto> times = isOnline ? new ArrayList<>() : readTimes();
            if (times == null) return;
            if (CourseTimeCheck.isMissingTimes(isOnline, times.size())) {
                showTimeError(CourseTimeCheck.MISSING_TIMES);
                return;
            }

            CourseCreateRequestDto request = new CourseCreateRequestDto(
                    semester,
                    title,
                    professor,
                    room,
                    isOnline,
                    credit,
                    times);

            if (requestState.isRunning()) return;
            requestState.start();
            if (isEditMode()) {
                requestUpdate(request, colorPicker.getSelectedNumber());
            } else {
                requestCreate(request);
            }
        });

    }

    // 응답은 이 시트가 아니라 진행 상태에 기록한다. 그 사이 시트가 다시 만들어져도 새 시트가 받아 처리한다.
    private void requestCreate(CourseCreateRequestDto request) {
        ColorStore store = colorStore;
        CourseViewModel vm = viewModel;
        RequestStateViewModel state = requestState;
        vm.requestCreateCourse(request, created -> {
            assignColorToNewCourse(vm, store, created);
            state.succeed(null);
        }, state::fail);
    }

    private void requestUpdate(CourseCreateRequestDto request, int colorNumber) {
        ColorStore store = colorStore;
        RequestStateViewModel state = requestState;
        viewModel.requestUpdateCourse(courseId, request, id -> {
            store.setCourseColor(id, colorNumber);
            state.succeed(null);
        }, state::fail);
    }

    // 실패 알림은 오류 이벤트로 따로 뜨므로 여기서는 버튼만 다시 켠다.
    private void applyRequestState(RequestStateViewModel.State state) {
        switch (state) {
            case RUNNING:
                showSaving(true);
                break;
            case SUCCEEDED:
                closeAfterSave();
                break;
            case FAILED:
                showSaving(false);
                requestState.reset();
                break;
            default:
                showSaving(false);
        }
    }

    // 다시 만들어진 시트는 입력을 되살리느라 과목을 읽지 않으므로, 조회가 끝난 뒤 과목이 아직 있는지만 확인한다.
    private void closeIfCourseMissingWhenLoaded() {
        LiveData<Boolean> hasLoaded = viewModel.getHasLoaded();
        hasLoaded.observe(getViewLifecycleOwner(), new Observer<Boolean>() {
            @Override
            public void onChanged(Boolean loaded) {
                if (!Boolean.TRUE.equals(loaded)) return;
                hasLoaded.removeObserver(this);
                if (viewModel.getCourseById(courseId) == null) closeAfterSave();
            }
        });
    }

    // 새 과목은 아직 목록에 들어가기 전이라, 같은 학기 기존 과목들의 색만 보고 고른다.
    private static void assignColorToNewCourse(CourseViewModel vm, ColorStore store, Course created) {
        if (created.getId() == null) return;
        List<Integer> used = new ArrayList<>();
        for (Course c : vm.getCoursesBySemester(created.getSemester())) {
            if (c.getId() != null) used.add(store.getCourseColor(c.getId()));
        }
        store.setCourseColor(created.getId(), ColorPalette.pickForCourse(used));
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (scheduleContainer == null || colorPicker == null) return;
        int count = scheduleContainer.getChildCount();
        int[] days = new int[count];
        int[] starts = new int[count];
        int[] ends = new int[count];
        for (int i = 0; i < count; i++) {
            View row = scheduleContainer.getChildAt(i);
            days[i] = ((Spinner) row.findViewById(R.id.spinner_day)).getSelectedItemPosition();
            starts[i] = ((Spinner) row.findViewById(R.id.spinner_start_period)).getSelectedItemPosition();
            ends[i] = ((Spinner) row.findViewById(R.id.spinner_end_period)).getSelectedItemPosition();
        }
        outState.putIntArray(STATE_ROW_DAYS, days);
        outState.putIntArray(STATE_ROW_STARTS, starts);
        outState.putIntArray(STATE_ROW_ENDS, ends);
        outState.putInt(STATE_COLOR, colorPicker.getSelectedNumber());
    }

    private void restoreRowsAndColor(Bundle state) {
        colorPicker.setSelectedNumber(state.getInt(STATE_COLOR, ColorPalette.NONE));
        int[] days = state.getIntArray(STATE_ROW_DAYS);
        int[] starts = state.getIntArray(STATE_ROW_STARTS);
        int[] ends = state.getIntArray(STATE_ROW_ENDS);
        if (days == null || starts == null || ends == null) return;
        for (int i = 0; i < days.length; i++) {
            addScheduleInputRow(days[i], starts[i], ends[i]);
        }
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

    // 닫는 도중 다시 불려도 안전하게, 상태 저장 뒤에도 닫히는 방법을 쓴다.
    private void closeAfterSave() {
        if (isAdded()) dismissAllowingStateLoss();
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

    private AdapterView.OnItemSelectedListener hideTimeErrorOnChange() {
        return new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                tvTimeError.setVisibility(View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        };
    }

    private void showTimeError(String message) {
        tvTimeError.setText(message);
        tvTimeError.setVisibility(View.VISIBLE);
        // 시간 줄이 길면 안내가 화면 밖에 있을 수 있어 그 위치로 스크롤한다.
        tvTimeError.getParent().requestChildFocus(tvTimeError, tvTimeError);
    }

    private void showTimeSection(boolean visible) {
        timeSection.setVisibility(visible ? View.VISIBLE : View.GONE);
        tvTimeError.setVisibility(View.GONE);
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

            if (CourseTimeCheck.isEndBeforeStart(start, end)) {
                showTimeError(CourseTimeCheck.END_BEFORE_START);
                return null;
            }
            // 서버 형식은 (요일, 시작 교시, 교시 수)다.
            times.add(new CourseTimeDto(day, start, end - start + 1));
        }
        return times;
    }

    private void addScheduleInputRow(@Nullable CourseTime time) {
        if (time == null) {
            addScheduleInputRow(0, 0, 0);
            return;
        }
        // 서버 값은 (시작 교시, 교시 수)이고 스피너는 0부터 세는 위치다.
        int startIndex = time.getStartTime() - 1;
        int endIndex = time.getStartTime() + time.getEndTime() - 2;
        addScheduleInputRow(time.getDayOfWeek(), startIndex, endIndex);
    }

    private void addScheduleInputRow(int dayIndex, int startIndex, int endIndex) {
        View rowView = LayoutInflater.from(requireContext()).inflate(R.layout.item_schedule_input, scheduleContainer, false);
        // 줄마다 스피너 id가 같아 자동 복원이 마지막 줄 값으로 모든 줄을 덮는다. 줄은 직접 저장·복원한다.
        rowView.setSaveFromParentEnabled(false);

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

        spDay.setSelection(dayIndex);
        spStart.setSelection(startIndex);
        spEnd.setSelection(endIndex);
        // 교시를 고치면 안내를 바로 숨긴다. 줄을 처음 그릴 때도 한 번 불리지만 그때는 띄운 안내가 없다.
        spStart.setOnItemSelectedListener(hideTimeErrorOnChange());
        spEnd.setOnItemSelectedListener(hideTimeErrorOnChange());
        btnRemove.setOnClickListener(v -> {
            tvTimeError.setVisibility(View.GONE);
            scheduleContainer.removeView(rowView);
        });

        // 쟁반에 붙이기
        scheduleContainer.addView(rowView);
    }
}

