package com.example.timetable.ui.widget;

import android.content.Context;
import android.os.Build;
import android.text.InputFilter;
import android.util.AttributeSet;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.NumberPicker;

import androidx.annotation.Nullable;

import com.example.timetable.R;
import com.example.timetable.utils.TimeWheelChoice;

import java.util.Locale;

/** 오전/오후 · 시 · 분을 위아래로 돌려 고르는 휠. */
public class TimeWheelView extends LinearLayout {

    public interface OnTimeChangedListener {
        void onTimeChanged(int hourOfDay, int minute);
    }

    private static final String[] HALF_LABELS = {"오전", "오후"};

    private NumberPicker halfPicker;
    private NumberPicker hourPicker;
    private NumberPicker minutePicker;
    private int[] minutes;
    @Nullable
    private OnTimeChangedListener listener;

    public TimeWheelView(Context context) {
        this(context, null);
    }

    public TimeWheelView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        setBackgroundResource(R.drawable.bg_time_wheel);
        int sidePadding = getResources().getDimensionPixelSize(R.dimen.space_s);
        setPadding(sidePadding, 0, sidePadding, 0);
        // 세 휠 속 글자 칸의 id가 같아서, 자동 복원에 맡기면 회전 뒤 모두 같은 글자로 채워진다.
        setSaveFromParentEnabled(false);
        setTime(0, 0);
    }

    public void setOnTimeChangedListener(@Nullable OnTimeChangedListener listener) {
        this.listener = listener;
    }

    /** 휠을 이 시각에 맞춘다. 사용자가 돌린 것이 아니므로 리스너는 부르지 않는다. */
    public void setTime(int hourOfDay, int minute) {
        // 돌다가 접힌 휠은 다시 보일 때 남은 만큼 더 돌아 값이 바뀌므로, 매번 새로 만든다.
        removeAllViews();
        minutes = TimeWheelChoice.minuteChoices(minute);
        halfPicker = addPicker("오전 오후", HALF_LABELS, TimeWheelChoice.halfOf(hourOfDay));
        hourPicker = addPicker("시", TimeWheelChoice.hourLabels(), TimeWheelChoice.hourIndexOf(hourOfDay));
        minutePicker = addPicker("분", minuteLabels(minutes), indexOf(minutes, minute));
    }

    private NumberPicker addPicker(String name, String[] labels, int selectedIndex) {
        NumberPicker picker = new NumberPicker(getContext());
        EditText input = findInput(picker);
        // 기본 자동 완성 필터는 "1"을 먼저 나오는 "12"로 바꿔 보여 주므로 뺀다.
        if (input != null) input.setFilters(new InputFilter[0]);

        picker.setDisplayedValues(labels);
        picker.setMinValue(0);
        picker.setMaxValue(labels.length - 1);
        picker.setWrapSelectorWheel(false);
        picker.setValue(selectedIndex);
        applyWheelStyle(picker);

        // setDisplayedValues가 입력 종류를 다시 켜므로 그 뒤에 막아야 키보드가 뜨지 않는다.
        picker.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        if (input != null) input.setKeyListener(null);

        picker.setContentDescription(name);
        describeValue(input, name, labels[selectedIndex]);
        picker.setOnValueChangedListener((view, oldIndex, newIndex) -> {
            describeValue(input, name, labels[newIndex]);
            notifyTimeChanged();
        });

        int height = getResources().getDimensionPixelSize(R.dimen.time_wheel_height);
        addView(picker, new LayoutParams(0, height, 1f));
        return picker;
    }

    // Android 10 전에는 바꿀 수 없어 기본 글자 크기와 가운데 구분선을 그대로 쓴다.
    private void applyWheelStyle(NumberPicker picker) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        picker.setTextSize(getResources().getDimension(R.dimen.text_title));
        picker.setSelectionDividerHeight(0);
    }

    private void notifyTimeChanged() {
        if (listener == null) return;
        int hourOfDay = TimeWheelChoice.hourOfDay(halfPicker.getValue(), hourPicker.getValue());
        listener.onTimeChanged(hourOfDay, minutes[minutePicker.getValue()]);
    }

    // 스크린 리더는 휠 자체가 아니라 가운데 글자 칸을 읽으므로 이름을 거기에 붙인다.
    private static void describeValue(@Nullable EditText input, String name, String value) {
        if (input != null) input.setContentDescription(name + " " + value);
    }

    @Nullable
    private static EditText findInput(NumberPicker picker) {
        for (int i = 0; i < picker.getChildCount(); i++) {
            View child = picker.getChildAt(i);
            if (child instanceof EditText) return (EditText) child;
        }
        return null;
    }

    private static String[] minuteLabels(int[] minutes) {
        String[] labels = new String[minutes.length];
        for (int i = 0; i < minutes.length; i++) {
            labels[i] = String.format(Locale.KOREAN, "%02d", minutes[i]);
        }
        return labels;
    }

    private static int indexOf(int[] values, int target) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == target) return i;
        }
        return 0;
    }
}
