package com.example.timetable.ui.dialog;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.timetable.R;
import com.example.timetable.utils.PeriodTimeCalculator;
import com.example.timetable.utils.PeriodTimeCalculator.Problem;
import com.example.timetable.utils.PeriodTimeSettings;
import com.example.timetable.utils.PeriodTimeStore;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.util.List;

/**
 * 교시 시각 설정 시트. 세 값을 바꾸면 미리보기를 바로 다시 계산하고,
 * "저장"을 눌러야 휴대폰에 저장된다. 저장되면 RESULT_KEY 로 결과를 알린다.
 */
public class PeriodTimeBottomSheet extends BottomSheetDialogFragment {

    public static final String RESULT_KEY = "period_time_saved";

    private static final String STATE_FIRST_START = "first_start_minute";
    private static final String TIME_PICKER_TAG = "first_start_picker";

    private static final String MSG_CLASS_RANGE = "수업 시간은 10~180분 사이로 입력해 주세요.";
    private static final String MSG_BREAK_RANGE = "쉬는 시간은 0~60분 사이로 입력해 주세요.";

    private PeriodTimeStore store;
    private int firstStartMinute;

    private Button btnFirstStart;
    private TextInputLayout tilClassMinutes;
    private TextInputLayout tilBreakMinutes;
    private EditText etClassMinutes;
    private EditText etBreakMinutes;
    private TextView tvMidnightError;
    private TextView tvPreviewEmpty;
    private View layoutPreview;
    private TextView tvPreviewLeft;
    private TextView tvPreviewRight;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_period_time, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        store = new PeriodTimeStore(requireContext());
        bindViews(view);

        if (savedInstanceState == null) {
            fillWith(store.load());
        } else {
            // 숫자 칸 글자는 화면 회전 때 EditText 가 스스로 되살린다. 시작 시각만 따로 복원.
            firstStartMinute = savedInstanceState.getInt(STATE_FIRST_START);
            showFirstStart();
        }

        TextWatcher recalculate = new SimpleTextWatcher(this::refresh);
        etClassMinutes.addTextChangedListener(recalculate);
        etBreakMinutes.addTextChangedListener(recalculate);

        btnFirstStart.setOnClickListener(v -> showTimePicker());
        view.findViewById(R.id.btn_reset_period_time)
                .setOnClickListener(v -> fillWith(PeriodTimeSettings.DEFAULT));
        view.findViewById(R.id.btn_save_period_time).setOnClickListener(v -> save());

        // 화면 회전 뒤 다시 만들어진 시각 선택 창에도 확인 동작을 붙인다.
        MaterialTimePicker restoredPicker =
                (MaterialTimePicker) getChildFragmentManager().findFragmentByTag(TIME_PICKER_TAG);
        if (restoredPicker != null) listenToPicker(restoredPicker);

        refresh();
    }

    @Override
    public void onStart() {
        super.onStart();
        // 처음부터 다 펼쳐서 아래 고정 버튼이 바로 보이게 한다.
        BottomSheetDialog dialog = (BottomSheetDialog) getDialog();
        if (dialog != null) {
            dialog.getBehavior().setSkipCollapsed(true);
            dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_FIRST_START, firstStartMinute);
    }

    private void bindViews(View view) {
        btnFirstStart = view.findViewById(R.id.btn_first_start);
        tilClassMinutes = view.findViewById(R.id.til_class_minutes);
        tilBreakMinutes = view.findViewById(R.id.til_break_minutes);
        etClassMinutes = view.findViewById(R.id.et_class_minutes);
        etBreakMinutes = view.findViewById(R.id.et_break_minutes);
        tvMidnightError = view.findViewById(R.id.tv_midnight_error);
        tvPreviewEmpty = view.findViewById(R.id.tv_preview_empty);
        layoutPreview = view.findViewById(R.id.layout_preview);
        tvPreviewLeft = view.findViewById(R.id.tv_preview_left);
        tvPreviewRight = view.findViewById(R.id.tv_preview_right);
    }

    /** 세 값을 화면 칸에 채운다. 저장은 하지 않는다. */
    private void fillWith(PeriodTimeSettings settings) {
        firstStartMinute = settings.getFirstStartMinute();
        showFirstStart();
        etClassMinutes.setText(String.valueOf(settings.getClassMinutes()));
        etBreakMinutes.setText(String.valueOf(settings.getBreakMinutes()));
        refresh();
    }

    private void showFirstStart() {
        btnFirstStart.setText(PeriodTimeCalculator.formatTime(firstStartMinute));
        int hour = firstStartMinute / 60;
        int minute = firstStartMinute % 60;
        btnFirstStart.setContentDescription("1교시 시작 시각, " + hour + "시 " + minute + "분");
    }

    private void showTimePicker() {
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H)
                .setHour(firstStartMinute / 60)
                .setMinute(firstStartMinute % 60)
                .setTitleText("1교시 시작 시각")
                .build();
        listenToPicker(picker);
        picker.show(getChildFragmentManager(), TIME_PICKER_TAG);
    }

    private void listenToPicker(MaterialTimePicker picker) {
        picker.addOnPositiveButtonClickListener(v -> {
            firstStartMinute = picker.getHour() * 60 + picker.getMinute();
            showFirstStart();
            refresh();
        });
    }

    /** 지금 입력값을 검사해 오류와 미리보기를 다시 그리고, 찾은 문제 목록을 돌려준다. */
    private List<Problem> refresh() {
        Integer classMinutes = readNumber(etClassMinutes);
        Integer breakMinutes = readNumber(etBreakMinutes);
        List<Problem> problems =
                PeriodTimeCalculator.validate(firstStartMinute, classMinutes, breakMinutes);

        showProblems(problems);
        if (problems.isEmpty()) {
            showPreview(new PeriodTimeSettings(firstStartMinute, classMinutes, breakMinutes));
        } else {
            layoutPreview.setVisibility(View.GONE);
            tvPreviewEmpty.setVisibility(View.VISIBLE);
        }
        return problems;
    }

    private void showProblems(List<Problem> problems) {
        tilClassMinutes.setError(
                problems.contains(Problem.CLASS_MINUTES_OUT_OF_RANGE) ? MSG_CLASS_RANGE : null);
        tilBreakMinutes.setError(
                problems.contains(Problem.BREAK_MINUTES_OUT_OF_RANGE) ? MSG_BREAK_RANGE : null);
        tvMidnightError.setVisibility(
                problems.contains(Problem.PASSES_MIDNIGHT) ? View.VISIBLE : View.GONE);
    }

    private void showPreview(PeriodTimeSettings settings) {
        StringBuilder left = new StringBuilder();
        StringBuilder right = new StringBuilder();
        int half = PeriodTimeCalculator.PERIOD_COUNT / 2;

        for (int period = 1; period <= PeriodTimeCalculator.PERIOD_COUNT; period++) {
            StringBuilder column = period <= half ? left : right;
            if (column.length() > 0) column.append('\n');
            column.append(previewLine(period, settings));
        }
        tvPreviewLeft.setText(left);
        tvPreviewRight.setText(right);
        tvPreviewEmpty.setVisibility(View.GONE);
        layoutPreview.setVisibility(View.VISIBLE);
    }

    /** 예: "1교시 09:30~10:20" */
    private static String previewLine(int period, PeriodTimeSettings s) {
        int start = PeriodTimeCalculator.startMinuteOf(
                period, s.getFirstStartMinute(), s.getClassMinutes(), s.getBreakMinutes());
        int end = PeriodTimeCalculator.endMinuteOf(
                period, s.getFirstStartMinute(), s.getClassMinutes(), s.getBreakMinutes());
        return period + "교시 " + PeriodTimeCalculator.formatTime(start)
                + "~" + PeriodTimeCalculator.formatTime(end);
    }

    private void save() {
        List<Problem> problems = refresh();
        if (!problems.isEmpty()) return; // 오류가 있으면 닫지 않는다.

        store.save(new PeriodTimeSettings(firstStartMinute,
                readNumber(etClassMinutes), readNumber(etBreakMinutes)));
        getParentFragmentManager().setFragmentResult(RESULT_KEY, new Bundle());
        dismiss();
    }

    /** 칸이 비었거나 숫자가 아니면 null. */
    @Nullable
    private static Integer readNumber(EditText editText) {
        String text = editText.getText() == null ? "" : editText.getText().toString().trim();
        if (text.isEmpty()) return null;
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 글자가 바뀔 때마다 한 가지 동작만 하면 되는 TextWatcher. */
    private static class SimpleTextWatcher implements TextWatcher {
        private final Runnable onChanged;

        SimpleTextWatcher(Runnable onChanged) {
            this.onChanged = onChanged;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            onChanged.run();
        }
    }
}
