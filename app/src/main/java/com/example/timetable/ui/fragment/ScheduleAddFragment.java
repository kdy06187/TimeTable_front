package com.example.timetable.ui.fragment;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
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
import com.example.timetable.utils.ColorStore;
import com.example.timetable.utils.DeleteConfirmText;
import com.example.timetable.utils.ScheduleOverlap;
import com.example.timetable.viewmodel.CourseViewModel;
import com.example.timetable.viewmodel.RequestStateViewModel;
import com.example.timetable.viewmodel.ScheduleViewModel;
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

    // 현재 모드를 기억할 변수 (null이면 생성 모드, 값이 있으면 수정 모드)
    private Long currentScheduleId;

    private TextView tvTopTitle; // 상단 "새 일정" or "일정 수정" 텍스트
    private EditText etTitle, etMemo; // 실제 입력창
    private TextView tvStartDate, tvStartTime, tvEndDate, tvEndTime;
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
        tvStartTime = view.findViewById(R.id.tv_start_time);
        tvEndDate = view.findViewById(R.id.tv_end_date);
        tvEndTime = view.findViewById(R.id.tv_end_time);
        tvTitleError = view.findViewById(R.id.tv_title_error);
        tvEndTimeError = view.findViewById(R.id.tv_end_time_error);

        btnSave = view.findViewById(R.id.btn_save_schedule);
        btnDelete = view.findViewById(R.id.btn_delete_schedule);
        actionBar = view.findViewById(R.id.layout_schedule_actions);
        saveButtonLabel = btnSave.getText();
        ImageButton btnBack = view.findViewById(R.id.btn_back_calendar);

        //기본 시간 세팅 - 시작 시간은 선택된 날짜의 9시, 종료 시간은 10시로 설정
        startCalendar = Calendar.getInstance();
        endCalendar = Calendar.getInstance();
        endCalendar.add(Calendar.HOUR_OF_DAY, 1); // 종료 시간은 시작 시간보다 1시간 뒤로 설정
        // 피커는 시·분만 바꾸므로, 남은 초가 있으면 같은 시각끼리 비교해도 앞뒤가 갈린다.
        clearSecondsAndMillis(startCalendar);
        clearSecondsAndMillis(endCalendar);

        setupInitialData();
        // 제목·메모 칸은 안드로이드가 스스로 되살린다. 날짜·시간과 색만 직접 되살린다.
        if (savedInstanceState != null) restoreDateTimeAndColor(savedInstanceState);
        btnDelete.setVisibility(currentScheduleId != null ? View.VISIBLE : View.GONE);
        // 이미 채운 뒤 다시 만들어진 화면은 사용자가 고치던 내용을 저장된 일정으로 덮어쓰지 않는다(일정이 있는지만 확인).
        editTargetFilled = savedInstanceState != null
                && savedInstanceState.getBoolean(STATE_EDIT_TARGET_FILLED, false);
        if (currentScheduleId != null) fillEditTargetWhenLoaded(view, !editTargetFilled);
        keepAboveSystemBars(actionBar);
        requestState = new ViewModelProvider(this).get(RequestStateViewModel.class);
        requestState.getState().observe(getViewLifecycleOwner(), this::applyRequestState);
        // 리스너 설정
        tvStartDate.setOnClickListener(v-> showDatePicker(startCalendar,true));
        tvEndDate.setOnClickListener(v-> showDatePicker(endCalendar,false));
        tvStartTime.setOnClickListener(v-> showTimePicker(startCalendar,true));
        tvEndTime.setOnClickListener(v-> showTimePicker(endCalendar,false));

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
            showFieldError(tvEndTimeError, "종료 시간은 시작 시간보다 빠를 수 없습니다.", tvEndTime);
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
        return true;
    }

    private static void clearSecondsAndMillis(Calendar calendar) {
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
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
                    tvEndTimeError.setVisibility(View.GONE);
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
                    tvEndTimeError.setVisibility(View.GONE);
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
