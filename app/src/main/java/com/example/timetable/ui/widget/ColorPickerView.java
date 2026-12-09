package com.example.timetable.ui.widget;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.timetable.R;
import com.example.timetable.utils.ColorPalette;
import com.example.timetable.utils.PaletteColors;

/**
 * 팔레트 8색을 4개씩 2줄 동그라미로 보여 주고 하나를 고르게 한다.
 * 고른 색은 체크 + 두꺼운 테두리로 표시해 색을 못 구분해도 알 수 있게 한다.
 */
public class ColorPickerView extends LinearLayout {

    private static final int PER_ROW = 4;
    private static final int CELL_DP = 48;
    private static final int CIRCLE_DP = 40;
    private static final int GAP_DP = 8;

    private final View[] cells = new View[ColorPalette.SIZE + 1];
    private final View[] circles = new View[ColorPalette.SIZE + 1];
    private final ImageView[] checks = new ImageView[ColorPalette.SIZE + 1];
    private int selected = ColorPalette.NONE;

    public ColorPickerView(Context context) {
        this(context, null);
    }

    public ColorPickerView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        buildRows();
        setSelectedNumber(ColorPalette.NONE);
    }

    /** 0이면 아무 색도 체크하지 않는다. */
    public void setSelectedNumber(int number) {
        selected = ColorPalette.isValid(number) ? number : ColorPalette.NONE;
        for (int n = 1; n <= ColorPalette.SIZE; n++) {
            showSelection(n, n == selected);
        }
    }

    public int getSelectedNumber() {
        return selected;
    }

    private void buildRows() {
        int number = 1;
        while (number <= ColorPalette.SIZE) {
            LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(HORIZONTAL);
            for (int i = 0; i < PER_ROW && number <= ColorPalette.SIZE; i++, number++) {
                row.addView(createCell(number, i < PER_ROW - 1));
            }
            addView(row);
        }
    }

    private View createCell(int number, boolean hasGapAfter) {
        FrameLayout cell = new FrameLayout(getContext());
        LayoutParams cellParams = new LayoutParams(dp(CELL_DP), dp(CELL_DP));
        if (hasGapAfter) cellParams.setMarginEnd(dp(GAP_DP));
        cell.setLayoutParams(cellParams);
        cell.setBackgroundResource(themeResource(android.R.attr.selectableItemBackgroundBorderless));
        cell.setOnClickListener(v -> setSelectedNumber(number));

        View circle = new View(getContext());
        cell.addView(circle, new FrameLayout.LayoutParams(dp(CIRCLE_DP), dp(CIRCLE_DP), Gravity.CENTER));

        ImageView check = new ImageView(getContext());
        check.setImageResource(R.drawable.ic_check);
        check.setColorFilter(PaletteColors.text(getContext(), number));
        // 체크는 장식이고 선택 여부는 칸의 설명 글로 읽어 준다.
        check.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        cell.addView(check, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        cells[number] = cell;
        circles[number] = circle;
        checks[number] = check;
        return cell;
    }

    private void showSelection(int number, boolean isSelected) {
        circles[number].setBackground(circleDrawable(number, isSelected));
        checks[number].setVisibility(isSelected ? VISIBLE : GONE);
        String label = PaletteColors.label(number);
        cells[number].setContentDescription(isSelected ? label + ", 선택됨" : label);
        cells[number].setSelected(isSelected);
    }

    private GradientDrawable circleDrawable(int number, boolean isSelected) {
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(PaletteColors.background(getContext(), number));
        if (isSelected) {
            circle.setStroke(dp(3), ContextCompat.getColor(getContext(), R.color.color_text));
        } else {
            circle.setStroke(dp(1), ContextCompat.getColor(getContext(), R.color.course_block_stroke));
        }
        return circle;
    }

    private int themeResource(int attr) {
        TypedValue value = new TypedValue();
        getContext().getTheme().resolveAttribute(attr, value, true);
        return value.resourceId;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
