package com.example.timetable.ui.widget;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.timetable.R;
import com.example.timetable.utils.DayTimeline;
import com.example.timetable.utils.PeriodTimeCalculator;
import com.example.timetable.utils.TimelineGeometry;

import java.util.List;

/**
 * 하루 타임라인. 왼쪽 열에 00:00~23:00 시각 글자와 정시 가로선을 그리고(onDraw),
 * 오른쪽 영역에 블록(자식 View)을 시작·끝 분과 열 번호 비율대로 놓는다(onMeasure → onLayout).
 */
public class TimelineLayout extends ViewGroup {

    /** 블록 하나의 View를 만든다. 색·글자·클릭은 만드는 쪽이 정한다. */
    public interface BlockBinder {
        View create(ViewGroup parent, DayTimeline.Placed placed);
    }

    private static final int HOURS = 24;
    private static final String WIDEST_LABEL = "00:00";

    private final Paint linePaint = new Paint();
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int hourHeight;
    private int labelWidth;
    private int labelPadding;
    private int blockGap;

    public TimelineLayout(Context context) {
        this(context, null);
    }

    public TimelineLayout(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        // ViewGroup은 기본으로 onDraw를 건너뛰므로, 눈금을 그리려면 켜야 한다.
        setWillNotDraw(false);
        loadDimens();
        loadColors();
    }

    /** 기존 블록을 모두 지우고 새로 놓는다. 자식은 이 메서드로만 넣는다(위치 정보가 LayoutParams에 있어야 한다). */
    public void setBlocks(List<DayTimeline.Placed> placed, BlockBinder binder) {
        removeAllViews();
        for (DayTimeline.Placed block : placed) {
            addView(binder.create(this, block), new LayoutParams(block));
        }
    }

    /** 자정부터 minute분의 세로 위치(px). 처음 스크롤 위치를 정할 때 쓴다. */
    public int yOfMinute(int minute) {
        return TimelineGeometry.yOfMinute(minute, hourHeight);
    }

    /** 왼쪽 시각 열 폭(px). 큰 글꼴이면 넓어진다. 종일 줄의 "종일" 칸을 이 폭에 맞춘다. */
    public int getLabelWidth() {
        return labelWidth;
    }

    // ============================ 크기·배치 ============================

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = HOURS * hourHeight;
        setMeasuredDimension(width, height);

        // 자식에게 정확한 크기를 주어야 긴 제목이 칸 안에서 "…"로 줄어든다.
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            int[] box = blockBox((LayoutParams) child.getLayoutParams(), width);
            child.measure(
                    MeasureSpec.makeMeasureSpec(box[2] - box[0], MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(box[3] - box[1], MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            int[] box = blockBox((LayoutParams) child.getLayoutParams(), getWidth());
            child.layout(box[0], box[1], box[2], box[3]);
        }
    }

    /** 블록 위치 {왼, 위, 오른, 아래}. 오른쪽·아래에 틈을 두어 붙은 블록이 한 덩어리로 보이지 않게 한다. */
    private int[] blockBox(LayoutParams params, int totalWidth) {
        int areaWidth = Math.max(0, totalWidth - labelWidth);
        int left = labelWidth + TimelineGeometry.columnLeft(areaWidth, params.column, params.columnCount);
        int right = labelWidth + TimelineGeometry.columnLeft(areaWidth, params.column + 1, params.columnCount);
        int top = yOfMinute(params.startMinute);
        int bottom = yOfMinute(params.endMinute);
        // 틈을 빼고도 1px은 남겨 아주 좁은·짧은 블록도 사라지지 않게 한다.
        right = Math.max(left + 1, right - blockGap);
        bottom = Math.max(top + 1, bottom - blockGap);
        return new int[]{left, top, right, bottom};
    }

    // ============================ 눈금 그리기 ============================

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        // 글자 윗부분이 가로선 바로 아래에 오도록 기준선을 내린다(ascent는 음수).
        float textTopOffset = labelPadding - labelPaint.ascent();
        for (int hour = 0; hour <= HOURS; hour++) {
            float y = hour * hourHeight;
            canvas.drawLine(labelWidth, y, getWidth(), y, linePaint);
            if (hour < HOURS) {
                String label = PeriodTimeCalculator.formatTime(hour * 60);
                canvas.drawText(label, labelPadding, y + textTopOffset, labelPaint);
            }
        }
    }

    private void loadDimens() {
        Resources res = getResources();
        hourHeight = res.getDimensionPixelSize(R.dimen.timeline_hour_height);
        labelPadding = res.getDimensionPixelSize(R.dimen.space_xs);
        blockGap = res.getDimensionPixelSize(R.dimen.timeline_block_gap);
        linePaint.setStrokeWidth(res.getDimension(R.dimen.divider));
        labelPaint.setTextSize(res.getDimension(R.dimen.timeline_label_text));
        labelWidth = TimelineGeometry.labelColumnWidth(
                labelPaint.measureText(WIDEST_LABEL),
                labelPadding,
                res.getDimensionPixelSize(R.dimen.timeline_label_width));
    }

    // 색 자원은 values / values-night 에서 테마에 맞는 값이 골라진다.
    private void loadColors() {
        Context context = getContext();
        linePaint.setColor(ContextCompat.getColor(context, R.color.color_divider));
        labelPaint.setColor(ContextCompat.getColor(context, R.color.color_text_sub));
    }

    // 창이 열린 채 다크 모드·글꼴 크기가 바뀌어도 Paint에 담아 둔 색·크기를 새로 읽는다.
    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        loadDimens();
        loadColors();
        requestLayout();
        invalidate();
    }

    // ============================ LayoutParams ============================

    /** 자식마다 붙는 위치 정보: 그릴 시작·끝 분과 열. */
    public static class LayoutParams extends ViewGroup.LayoutParams {
        final int startMinute;
        final int endMinute;
        final int column;
        final int columnCount;

        LayoutParams(DayTimeline.Placed placed) {
            super(MATCH_PARENT, MATCH_PARENT);
            startMinute = placed.drawStartMinute;
            endMinute = placed.drawEndMinute;
            column = placed.column;
            columnCount = Math.max(1, placed.columnCount);
        }
    }
}
