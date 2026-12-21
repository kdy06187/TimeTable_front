package com.example.timetable.ui.fragment;

import android.app.DatePickerDialog;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Schedule;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.network.ScheduleApiService;
import com.example.timetable.repository.ScheduleRepository;
import com.example.timetable.ui.ErrorMessageHost;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.dialog.DeleteConfirmDialog;
import com.example.timetable.ui.widget.ColorPickerView;
import com.example.timetable.ui.widget.TimeWheelView;
import com.example.timetable.utils.ColorStore;
import com.example.timetable.utils.DeleteConfirmText;
import com.example.timetable.utils.ScheduleDateLabel;
import com.example.timetable.utils.ScheduleDefaultTime;
import com.example.timetable.utils.ScheduleOverlap;
import com.example.timetable.viewmodel.CourseViewModel;
import com.example.timetable.viewmodel.RequestStateViewModel;
import com.example.timetable.viewmodel.ScheduleViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class ScheduleAddFragment extends Fragment implements ErrorMessageHost {
    private static final String ARG_ID = "arg_id";
    private static final String ARG_SELECTED_DATE = "arg_selected_date";
    private static final String STATE_START_MILLIS = "start_millis";
    private static final String STATE_END_MILLIS = "end_millis";
    private static final String STATE_COLOR = "selected_color";
    private static final String STATE_EDIT_TARGET_FILLED = "edit_target_filled";
    private static final String STATE_OPEN_WHEEL = "open_wheel";

    private static final int WHEEL_NONE = 0;
    private static final int WHEEL_START = 1;
    private static final int WHEEL_END = 2;
    private static final int OPEN_BUTTON_STROKE_DP = 2;

    private static final String END_BEFORE_START_MESSAGE = "종료 시간은 시작 시간보다 빠를 수 없습니다.";

    // 현재 모드를 기억할 변수 (null이면 생성 모드, 값이 있으면 수정 모드)
    private Long currentScheduleId;

    private TextView tvTopTitle; // 상단 "새 일정" or "일정 수정" 텍스트
    private EditText etTitle, etMemo; // 실제 입력창
    private TextView tvStartDate, tvEndDate;
    private MaterialButton btnStartTime, btnEndTime;
    private TimeWheelView startWheel, endWheel;
    private int openWheel = WHEEL_NONE;
    private TextView tvTitleError, tvEndTimeError;

    private Calendar startCalendar, endCalendar;

    private ScheduleViewModel scheduleViewModel;
    private RequestStateViewModel requestState;
    // 수정 모드에서 저장된 일정으로 입력 칸을 채웠는지. 채우기 전에 화면이 다시 만들어지면 그 뒤에 채운다.
    private boolean editTargetFilled;
    private ColorStore colorStore;
    private ColorPickerView colorPicker;
    private TextView btnSave, btnDelete;
    private CharSequence saveButtonLabel;
    private View actionBar;
    private AlertDialog confirmDialog;
    private AlertDialog overlapDialog;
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
        btnStartTime = view.findViewById(R.id.tv_start_time);
        tvEndDate = view.findViewById(R.id.tv_end_date);
        btnEndTime = view.findViewById(R.id.tv_end_time);
        startWheel = view.findViewById(R.id.time_wheel_start);
        endWheel = view.findViewById(R.id.time_wheel_end);
        tvTitleError = view.findViewById(R.id.tv_title_error);
        tvEndTimeError = view.findViewById(R.id.tv_end_time_error);

        btnSave = view.findViewById(R.id.btn_save_schedule);
        btnDelete = view.findViewById(R.id.btn_delete_schedule);
        actionBar = view.findViewById(R.id.layout_schedule_actions);
        saveButtonLabel = btnSave.getText();
        ImageButton btnBack = view.findViewById(R.id.btn_back_calendar);

        // 종료 시각은 생성 모드의 setupInitialData에서 시작 시각을 정한 뒤 한 번만 계산한다.
        startCalendar = Calendar.getInstance();
        endCalendar = Calendar.getInstance();
        // 휠은 시·분만 바꾸므로, 남은 초가 있으면 같은 시각끼리 비교해도 앞뒤가 갈린다.
        clearSecondsAndMillis(startCalendar);
        clearSecondsAndMillis(endCalendar);

        setupInitialData();
        // 제목·메모 칸은 안드로이드가 스스로 되살린다. 날짜·시간과 색만 직접 되살린다.
        if (savedInstanceState != null) restoreDateTimeAndColor(savedInstanceState);
        showOnlyWheel(savedInstanceState != null
                ? savedInstanceState.getInt(STATE_OPEN_WHEEL, WHEEL_NONE) : WHEEL_NONE);
        btnDelete.setVisibility(currentScheduleId != null ? View.VISIBLE : View.GONE);
        // 이미 채운 뒤 다시 만들어진 화면은 사용자가 고치던 내용을 저장된 일정으로 덮어쓰지 않는다(일정이 있는지만 확인).
        editTargetFilled = savedInstanceState != null
                && savedInstanceState.getBoolean(STATE_EDIT_TARGET_FILLED, false);
        if (currentScheduleId != null) fillEditTargetWhenLoaded(view, !editTargetFilled);
        keepAboveSystemBars(actionBar);
        requestState = new ViewModelProvider(this).get(RequestStateViewModel.class);
        requestState.getState().observe(getViewLifecycleOwner(), this::applyRequestState);
        // 리스너 설정
        tvStartDate.setOnClickListener(v-> showDatePicker(true));
        tvEndDate.setOnClickListener(v-> showDatePicker(false));
        btnStartTime.setOnClickListener(v -> toggleWheel(WHEEL_START));
        btnEndTime.setOnClickListener(v -> toggleWheel(WHEEL_END));
        startWheel.setOnTimeChangedListener((hourOfDay, minute) -> onTimePicked(true, hourOfDay, minute));
        endWheel.setOnTimeChangedListener((hourOfDay, minute) -> onTimePicked(false, hourOfDay, minute));

        etTitle.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.toString().trim().length() > 0) tvTitleError.setVisibility(View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        btnSave.setOnClickListener(v -> onSaveClicked());

        btnDelete.setOnClickListener(v -> {
            // 연타해도 확인 창이 겹쳐 뜨지 않게 한다.
            if (currentScheduleId == null || isConfirmShowing()) return;
            confirmDialog = DeleteConfirmDialog.show(requireContext(),
                    DeleteConfirmText.scheduleTitle(),
                    DeleteConfirmText.scheduleMessage(savedScheduleTitle()),
                    this::deleteSchedule);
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

    @Override
    public void showErrorMessage(String message) {
        View view = getView();
        if (view == null) return;
        ErrorSnackbar.show(view, message, actionBar);
    }

    private void onSaveClicked() {
        String title = etTitle.getText().toString().trim();
        String memo = etMemo.getText().toString().trim();

        if (title.isEmpty()) {
            showFieldError(tvTitleError, "제목을 입력해 주세요.", etTitle);
            etTitle.requestFocus();
            return;
        }
        if (startCalendar.after(endCalendar)) {
            showFieldError(tvEndTimeError, END_BEFORE_START_MESSAGE, btnEndTime);
            return;
        }
        if (requestState.isRunning() || isOverlapDialogShowing()) return;

        SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.KOREAN);
        String startDateTime = isoFormat.format(startCalendar.getTime());
        String endDateTime = isoFormat.format(endCalendar.getTime());
        ScheduleCreateRequestDto requestdto = new ScheduleCreateRequestDto(title, memo, startDateTime, endDateTime);

        // 이미 불러온 목록과만 비교한다. 수정 중이면 같은 id인 자기 자신은 빠진다.
        Schedule target = new Schedule(currentScheduleId, title, memo, startDateTime, endDateTime);
        List<Schedule> overlaps = ScheduleOverlap.findOverlaps(target,
                scheduleViewModel.getAllSchedules().getValue());
        if (overlaps.isEmpty()) {
            sendSaveRequest(requestdto);
        } else {
            showOverlapDialog(overlaps, requestdto);
        }
    }

    // "시간 고치기"·창 밖 터치·뒤로 가기는 창만 닫고 입력 화면에 남는다(요청을 보내지 않는다).
    private void showOverlapDialog(List<Schedule> overlaps, ScheduleCreateRequestDto requestdto) {
        StringBuilder message = new StringBuilder();
        for (Schedule schedule : overlaps) {
            if (message.length() > 0) message.append('\n');
            message.append(ScheduleOverlap.describe(schedule));
        }
        overlapDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("겹치는 일정이 있습니다.")
                .setMessage(message)
                .setNegativeButton("시간 고치기", null)
                .setPositiveButton("그래도 저장", (d, which) -> saveDespiteOverlap(requestdto))
                .show();
    }

    private void saveDespiteOverlap(ScheduleCreateRequestDto requestdto) {
        // 창이 떠 있는 사이 화면이 닫혔거나, 다른 요청이 이미 시작됐을 수 있다.
        if (getView() == null || requestState.isRunning()) return;
        sendSaveRequest(requestdto);
    }

    private void sendSaveRequest(ScheduleCreateRequestDto requestdto) {
        int colorNumber = colorPicker.getSelectedNumber();
        requestState.start();
        btnSave.setText("저장 중…");
        // 응답은 이 화면이 아니라 진행 상태에 기록한다. 그 사이 화면이 다시 만들어져도 새 화면이 받아 닫는다.
        ColorStore store = colorStore;
        RequestStateViewModel state = requestState;
        if (currentScheduleId == null) {
            scheduleViewModel.requestCreateSchedule(requestdto, created -> {
                if (created.getId() != null) store.setScheduleColor(created.getId(), colorNumber);
                state.succeed("저장했습니다.");
            }, state::fail);
        }
        else {
            scheduleViewModel.requestUpdateSchedule(currentScheduleId, requestdto, id -> {
                store.setScheduleColor(id, colorNumber);
                state.succeed("저장했습니다.");
            }, state::fail);
        }
    }

    // 오류 칸이 화면 밖이면 사용자가 못 보므로 해당 칸으로 스크롤한다.
    private void showFieldError(TextView errorView, String message, View field) {
        errorView.setText(message);
        errorView.setVisibility(View.VISIBLE);
        field.getParent().requestChildFocus(field, field);
    }

    private void deleteSchedule() {
        // 확인 창이 떠 있는 사이 화면이 닫혔을 수 있다.
        if (getView() == null || currentScheduleId == null) return;
        // 이미 저장·삭제 요청 중이면 다시 보내지 않는다.
        if (requestState.isRunning()) return;
        requestState.start();
        ColorStore store = colorStore;
        RequestStateViewModel state = requestState;
        scheduleViewModel.requestDeleteSchedule(currentScheduleId, id -> {
            store.removeScheduleColor(id);
            state.succeed(null);
        }, state::fail);
    }

    // 실패 알림은 오류 이벤트로 따로 뜨므로 여기서는 입력값을 그대로 두고 버튼만 다시 켠다.
    private void applyRequestState(RequestStateViewModel.State state) {
        switch (state) {
            case RUNNING:
                lockButtons(true);
                break;
            case SUCCEEDED:
                closeWithMessage(requestState.getSuccessMessage());
                break;
            case FAILED:
                unlockButtons();
                requestState.reset();
                break;
            default:
                unlockButtons();
        }
    }

    private boolean isConfirmShowing() {
        return confirmDialog != null && confirmDialog.isShowing();
    }

    private boolean isOverlapDialogShowing() {
        return overlapDialog != null && overlapDialog.isShowing();
    }

    // 화면이 먼저 닫히면(일정 없음으로 닫힘·회전) 확인 창이 혼자 남아 창 누수가 생긴다.
    @Override
    public void onDestroyView() {
        if (isConfirmShowing()) confirmDialog.dismiss();
        confirmDialog = null;
        if (isOverlapDialogShowing()) overlapDialog.dismiss();
        overlapDialog = null;
        super.onDestroyView();
    }

    // 지우는 대상은 저장된 일정이므로 입력 칸이 아니라 저장된 제목을 쓴다.
    // 목록을 불러오기 전이면 null이고, 확인 창은 "이 일정이"로 대신 보여 준다.
    @Nullable
    private String savedScheduleTitle() {
        Schedule saved = scheduleViewModel.getScheduleById(currentScheduleId);
        return saved != null ? saved.getTitle() : null;
    }

    // 응답이 올 때까지 저장·삭제를 다시 누를 수 없게 잠가 같은 요청이 두 번 가지 않게 한다.
    private void lockButtons(boolean locked) {
        btnSave.setEnabled(!locked);
        btnDelete.setEnabled(!locked);
    }

    // 첫 조회 전에는 목록이 비어 있어 멀쩡한 일정도 "없음"으로 보이므로, 조회가 끝난 뒤에 찾는다.
    // 한 번만 판정한다(다시 불러올 때마다 채우면 사용자가 고친 내용을 덮어쓴다).
    private void fillEditTargetWhenLoaded(View view, boolean fillInputs) {
        LiveData<Boolean> hasLoaded = scheduleViewModel.getHasLoaded();
        hasLoaded.observe(getViewLifecycleOwner(), new Observer<Boolean>() {
            @Override
            public void onChanged(Boolean loaded) {
                if (!Boolean.TRUE.equals(loaded)) return;
                hasLoaded.removeObserver(this);
                Schedule schedule = scheduleViewModel.getScheduleById(currentScheduleId);
                if (schedule == null) {
                    closeAndNotify(view, scheduleViewModel::notifyScheduleNotFound);
                } else if (fillInputs && !fillFromSchedule(schedule)) {
                    closeAndNotify(view, scheduleViewModel::notifyScheduleTimeUnreadable);
                }
            }
        });
    }

    // 화면 전환 중에 바로 닫으면 안전하지 않아 다음 차례에 닫는다.
    // 닫힌 뒤에 알려야 알림이 곧 사라질 이 화면이 아니라 달력 화면에 뜬다.
    private void closeAndNotify(View view, Runnable notify) {
        view.post(() -> {
            if (!isAdded()) return;
            FragmentManager fragmentManager = getParentFragmentManager();
            // 상태 저장 뒤에 화면을 빼면 예외가 나므로, 그때는 알림만 띄운다.
            if (!fragmentManager.isStateSaved()) {
                fragmentManager.popBackStack();
                fragmentManager.executePendingTransactions();
            }
            notify.run();
        });
    }

    // 화면이 보이는 동안에만 불리므로(관찰자) 상태 저장 뒤에 화면을 빼는 일은 없다.
    private void closeWithMessage(@Nullable String message) {
        if (!isAdded()) return;
        if (message != null) Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
        getParentFragmentManager().popBackStack();
    }

    private void unlockButtons() {
        lockButtons(false);
        btnSave.setText(saveButtonLabel);
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_EDIT_TARGET_FILLED, editTargetFilled);
        if (startCalendar == null || endCalendar == null || colorPicker == null) return;
        outState.putLong(STATE_START_MILLIS, startCalendar.getTimeInMillis());
        outState.putLong(STATE_END_MILLIS, endCalendar.getTimeInMillis());
        outState.putInt(STATE_COLOR, colorPicker.getSelectedNumber());
        outState.putInt(STATE_OPEN_WHEEL, openWheel);
    }

    private void restoreDateTimeAndColor(Bundle state) {
        if (!state.containsKey(STATE_START_MILLIS)) return;
        startCalendar.setTimeInMillis(state.getLong(STATE_START_MILLIS));
        endCalendar.setTimeInMillis(state.getLong(STATE_END_MILLIS));
        colorPicker.setSelectedNumber(state.getInt(STATE_COLOR));
        updateDateTimeViews();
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
            // 제목·메모·날짜는 일정 목록을 불러온 뒤 fillFromSchedule에서 채운다.
            currentScheduleId = getArguments().getLong(ARG_ID);
            if (tvTopTitle != null) tvTopTitle.setText("일정 수정");
            colorPicker.setSelectedNumber(colorStore.ensureScheduleColor(currentScheduleId));
        } else {
            // [생성 모드]
            if (tvTopTitle != null) tvTopTitle.setText("새 일정");
            colorPicker.setSelectedNumber(colorStore.nextScheduleColor());
            Calendar now = Calendar.getInstance();
            String selectedDate = getArguments().getString(ARG_SELECTED_DATE);
            // 만약 특정 날짜(selectedDate)를 넘겨받았다면 해당 날짜로 세팅하는 로직 (선택사항)
            if (selectedDate != null) {
                try {
                    SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.KOREAN);
                    startCalendar.setTime(dateFormat.parse(selectedDate));
                } catch (ParseException e) {
                    // 날짜 없이 들어오면(빈 문자열) 오늘로 둔다.
                    e.printStackTrace();
                }
            }
            startCalendar.set(Calendar.HOUR_OF_DAY, ScheduleDefaultTime.startHourFor(
                    now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)));
            startCalendar.set(Calendar.MINUTE, 0);
            endCalendar.setTimeInMillis(ScheduleDefaultTime.endMillisFor(startCalendar.getTimeInMillis()));
        }

        // 세팅된 캘린더를 화면에 반영
        updateDateTimeViews();
    }
    /** 저장된 일정으로 입력 칸을 채운다. 시각을 읽을 수 없으면 아무것도 바꾸지 않고 false. */
    private boolean fillFromSchedule(Schedule schedule) {
        Long startMillis = ScheduleOverlap.parseToMillis(schedule.getStartTime());
        Long endMillis = ScheduleOverlap.parseToMillis(schedule.getEndTime());
        if (startMillis == null || endMillis == null) return false;

        editTargetFilled = true;
        etTitle.setText(schedule.getTitle());
        etMemo.setText(schedule.getMemo());
        startCalendar.setTimeInMillis(startMillis);
        endCalendar.setTimeInMillis(endMillis);
        clearSecondsAndMillis(startCalendar);
        clearSecondsAndMillis(endCalendar);
        updateDateTimeViews();
        // 불러오기 전에 펼쳐 둔 휠이 있으면 새 값으로 다시 맞춘다.
        showOnlyWheel(openWheel);
        return true;
    }

    private static void clearSecondsAndMillis(Calendar calendar) {
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
    }

    private void showDatePicker(boolean isStart) {
        showOnlyWheel(WHEEL_NONE);
        Calendar shown = isStart ? startCalendar : endCalendar;
        DatePickerDialog dialog = new DatePickerDialog(requireContext(),
                (view, year, month, dayOfMonth) -> {
                    Calendar picked = copyOf(isStart ? startCalendar : endCalendar);
                    picked.set(year, month, dayOfMonth);
                    applyPicked(isStart, picked);
                },
                shown.get(Calendar.YEAR),
                shown.get(Calendar.MONTH),
                shown.get(Calendar.DAY_OF_MONTH));
        dialog.show();
    }

    // 휠이 도는 동안 계속 불린다. 여기서 휠에 값을 다시 넣으면 돌던 휠이 멈추므로 글자만 바꾼다.
    private void onTimePicked(boolean isStart, int hourOfDay, int minute) {
        Calendar picked = copyOf(isStart ? startCalendar : endCalendar);
        picked.set(Calendar.HOUR_OF_DAY, hourOfDay);
        picked.set(Calendar.MINUTE, minute);
        applyPicked(isStart, picked);
    }

    // 시작을 옮기면 일정 길이를 유지하며 종료도 옮기고, 종료를 바꾸면 시작은 그대로 둔다.
    private void applyPicked(boolean isStart, Calendar picked) {
        long pickedMillis = picked.getTimeInMillis();
        if (isStart) {
            endCalendar.setTimeInMillis(ScheduleDefaultTime.movedEndMillis(
                    startCalendar.getTimeInMillis(), endCalendar.getTimeInMillis(), pickedMillis));
            startCalendar.setTimeInMillis(pickedMillis);
        } else {
            endCalendar.setTimeInMillis(pickedMillis);
        }
        updateDateTimeViews();
    }

    private static Calendar copyOf(Calendar calendar) {
        return (Calendar) calendar.clone();
    }

    private void toggleWheel(int wheel) {
        hideKeyboard();
        boolean isClosing = openWheel == wheel;
        showOnlyWheel(isClosing ? WHEEL_NONE : wheel);
        if (!isClosing) scrollToWheel(wheel == WHEEL_START ? startWheel : endWheel);
    }

    private void showOnlyWheel(int wheel) {
        openWheel = wheel;
        showWheel(startWheel, btnStartTime, startCalendar, wheel == WHEEL_START);
        showWheel(endWheel, btnEndTime, endCalendar, wheel == WHEEL_END);
    }

    private void showWheel(TimeWheelView wheelView, MaterialButton timeButton, Calendar time, boolean isOpen) {
        if (isOpen) wheelView.setTime(time.get(Calendar.HOUR_OF_DAY), time.get(Calendar.MINUTE));
        wheelView.setVisibility(isOpen ? View.VISIBLE : View.GONE);
        float density = getResources().getDisplayMetrics().density;
        timeButton.setStrokeWidth(isOpen ? Math.round(OPEN_BUTTON_STROKE_DP * density) : 0);
        ViewCompat.setStateDescription(timeButton, isOpen ? "펼쳐짐" : "접힘");
    }

    // 막 펼친 휠은 아직 크기가 없으므로 배치가 끝난 다음 차례에 화면 안으로 들인다.
    private void scrollToWheel(View wheelView) {
        wheelView.post(() -> wheelView.requestRectangleOnScreen(
                new Rect(0, 0, wheelView.getWidth(), wheelView.getHeight())));
    }

    private void hideKeyboard() {
        InputMethodManager keyboard = requireContext().getSystemService(InputMethodManager.class);
        keyboard.hideSoftInputFromWindow(etTitle.getWindowToken(), 0);
    }

    // 화면 갱신 메서드 (선택된 날짜와 시간을 텍스트뷰에 표시)
    private void updateDateTimeViews() {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);
        tvStartDate.setText(ScheduleDateLabel.of(startCalendar, currentYear));
        tvEndDate.setText(ScheduleDateLabel.of(endCalendar, currentYear));

        // "a h:mm" -> a는 '오전/오후', h는 시간(1~12), mm은 분(00~59)을 의미합니다.
        SimpleDateFormat timeFormat = new SimpleDateFormat("a h:mm", Locale.KOREAN);
        btnStartTime.setText(timeFormat.format(startCalendar.getTime()));
        btnEndTime.setText(timeFormat.format(endCalendar.getTime()));

        updateEndTimeError();
    }

    private void updateEndTimeError() {
        if (!startCalendar.after(endCalendar)) {
            tvEndTimeError.setVisibility(View.GONE);
        } else if (tvEndTimeError.getVisibility() != View.VISIBLE) {
            // 휠이 도는 동안 스크린 리더가 같은 안내를 되풀이하지 않게 처음 한 번만 띄운다.
            tvEndTimeError.setText(END_BEFORE_START_MESSAGE);
            tvEndTimeError.setVisibility(View.VISIBLE);
        }
    }
}
