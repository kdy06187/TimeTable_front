package com.example.timetable.ui.widget;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;

import com.example.timetable.R;
import com.example.timetable.utils.TimelineGeometry;

/**
 * 하루 타임라인 블록·종일 칩 하나(item_timeline_block.xml).
 * 크기가 정해지면 좁거나 짧은 블록은 상세 줄을 숨기고 제목 줄 수를 줄인다.
 */
public class TimelineBlockView extends LinearLayout {

    private View eventLine;
    private View textBox;
    private TextView tvTitle;
    private TextView tvDetail;
    private boolean hasDetail;

    public TimelineBlockView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        eventLine = findViewById(R.id.view_timeline_event_line);
        textBox = findViewById(R.id.layout_timeline_text);
        tvTitle = findViewById(R.id.tv_timeline_title);
        tvDetail = findViewById(R.id.tv_timeline_detail);
        // 둥근 배경 밖으로 왼쪽 굵은 선이 삐져나오지 않게 자른다.
        setClipToOutline(true);
    }

    /** 글자와 색을 채운다. 일정이면 왼쪽 굵은 선을 보여 수업과 모양으로 구분한다. */
    public void bind(String title, String detail, @ColorInt int background, @ColorInt int textColor,
                     boolean isSchedule) {
        tvTitle.setText(title);
        tvDetail.setText(detail);
        hasDetail = detail != null && !detail.isEmpty();
        tvDetail.setVisibility(hasDetail ? VISIBLE : GONE);
        tvTitle.setTextColor(textColor);
        tvDetail.setTextColor(textColor);
        eventLine.setVisibility(isSchedule ? VISIBLE : GONE);

        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(getResources().getDimension(R.dimen.timeline_block_radius));
        setBackground(shape);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // 타임라인 블록은 정확한 크기를 받는다. 종일 칩처럼 높이가 내용에 맞춰지면 줄이지 않는다.
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            fitTextTo(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec));
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    private void fitTextTo(int width, int height) {
        int room = height - textBox.getPaddingTop() - textBox.getPaddingBottom();
        int titleLine = tvTitle.getLineHeight();
        int detailLine = tvDetail.getLineHeight();
        int minDetailWidth = getResources().getDimensionPixelSize(R.dimen.timeline_min_detail_width);

        boolean showDetail = hasDetail
                && TimelineGeometry.showsDetail(width, room, minDetailWidth, titleLine + detailLine);
        int titleRoom = showDetail ? room - detailLine : room;
        int titleLines = TimelineGeometry.titleMaxLines(width, minDetailWidth, titleRoom, titleLine);

        // 값이 바뀔 때만 건드린다. 같은 값을 다시 넣어도 레이아웃 요청이 생겨 측정이 반복될 수 있다.
        int detailVisibility = showDetail ? VISIBLE : GONE;
        if (tvDetail.getVisibility() != detailVisibility) tvDetail.setVisibility(detailVisibility);
        if (tvTitle.getMaxLines() != titleLines) tvTitle.setMaxLines(titleLines);
    }
}
