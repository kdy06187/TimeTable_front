package com.example.timetable.utils;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.core.content.ContextCompat;

import com.example.timetable.R;
import com.example.timetable.entity.Schedule;
import com.example.timetable.lms.AssignmentRules;
import com.example.timetable.lms.LmsModels.CourseAssignment;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CustomCalendarView extends View {
    // 막대 글자는 시스템 글꼴을 키워도 기본 크기의 이 배수까지만 커진다.
    private static final float BAR_TEXT_MAX_SCALE = 1.3f;
    // 요일 1줄 + 날짜 최대 6줄
    private static final int ROWS = 7;

    private Paint linePaint; // 격자 선
    private Paint textPaint; // 날짜 텍스트
    private Paint weekdayTextPaint; // 요일 텍스트
    private Paint barPaint; // 일정 바
    private Paint barTextPaint; // 일정 텍스트
    private Paint chipFillPaint; // 막대를 덮는 마감 칩의 바탕
    private Paint chipBorderPaint; // 마감 칩 테두리
    private Paint chipTextPaint; // 마감 칩 글자
    private Paint todayCirclePaint; // 오늘 숫자 뒤 채운 동그라미
    private Paint todayBorderPaint; // 오늘 칸 테두리

    // 테마(라이트/다크)에 따라 바뀌는 색. loadColors()가 채운다.
    private int textColor;
    private int sundayColor;
    private int saturdayColor;
    private int todayTextColor;
    private int chipTextColor;
    private int chipDoneTextColor;

    // dimens.xml에서 읽은 크기(px로 바뀐 값)
    private float weekdayBaselineOffset;
    private float minDateBaseline;
    private float barHeight;
    private float barSpacing;
    private float barInset;
    private float barCorner;
    private float barTextPadding;
    private float todayBorderInset;

    // 날짜 글자 크기에 맞춰 계산한 값. 칸 위에서부터의 거리다.
    private float dateBaseline;
    private float todayCircleCenterY;
    private float todayCircleRadius;
    private float barTop;
    // 막대 위 → 막대 글자 기준선
    private float barTextBaseline;

    private float cellWidth;
    private float cellHeight;

    private final int touchSlop;
    private float downX;
    private float downY;
    // 손을 댄 뒤 아직 움직이지 않아, 떼면 누른 것으로 볼지
    private boolean tapPending;

    // 현재 월과 연도 정보
    private Calendar calendar = Calendar.getInstance();
    // 일정 데이터를 저장할 리스트
    private List<Schedule> scheduleList = new ArrayList<>();
    // 일정 id → 색 번호(1~8). 없으면 색 없음으로 그린다.
    private Map<Long, Integer> scheduleColors = new HashMap<>();
    private Map<CalendarDate, List<CourseAssignment>> deadlines = Collections.emptyMap();

    private final String[] WEEK_DAYS = {"일", "월", "화", "수", "목", "금", "토"};

    // ====================터치 리스너 인터페이스================================
    public interface onDateClickListener{
        void onDateClick(int year, int month, int day);
    }
    private onDateClickListener dateClickListener;
    public void setOnDateClickListener(onDateClickListener listener){
        this.dateClickListener = listener;
    }

    //=========================== 생성자===========================
    public CustomCalendarView(Context context, AttributeSet attrs){
        super(context,attrs);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        initPaints();
        loadDimens();
        loadColors();
        updateDateGeometry();
        updateBarGeometry();
    }
    // ===========================페인트 초기화========================
    private void initPaints(){
        linePaint = new Paint();

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setTextAlign(Paint.Align.CENTER);

        weekdayTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        weekdayTextPaint.setFakeBoldText(true);
        weekdayTextPaint.setTextAlign(Paint.Align.CENTER);

        barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        barTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        barTextPaint.setTextAlign(Paint.Align.LEFT);

        chipFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        chipBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        chipBorderPaint.setStyle(Paint.Style.STROKE);
        chipTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        todayCirclePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        todayCirclePaint.setStyle(Paint.Style.FILL);

        todayBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        todayBorderPaint.setStyle(Paint.Style.STROKE);
    }

    // dp·sp 자원을 이 기기의 px로 바꿔 읽는다. 화면 밀도가 달라도 같은 크기로 보인다.
    private void loadDimens(){
        Resources res = getResources();
        linePaint.setStrokeWidth(res.getDimension(R.dimen.cal_grid_line));
        textPaint.setTextSize(res.getDimension(R.dimen.cal_date_text));
        weekdayTextPaint.setTextSize(res.getDimension(R.dimen.cal_weekday_text));
        barTextPaint.setTextSize(barTextSize(res));
        chipTextPaint.setTextSize(barTextSize(res));
        chipBorderPaint.setStrokeWidth(res.getDimension(R.dimen.cal_deadline_border));
        todayBorderPaint.setStrokeWidth(res.getDimension(R.dimen.cal_today_border));

        weekdayBaselineOffset = res.getDimension(R.dimen.cal_weekday_baseline_offset);
        minDateBaseline = res.getDimension(R.dimen.cal_date_baseline);
        barSpacing = res.getDimension(R.dimen.cal_bar_spacing);
        barInset = res.getDimension(R.dimen.cal_bar_inset);
        barCorner = res.getDimension(R.dimen.cal_bar_corner);
        barTextPadding = res.getDimension(R.dimen.cal_bar_text_padding);
        todayBorderInset = res.getDimension(R.dimen.cal_today_border_inset);
    }

    /**
     * 동그라미 위치·크기와 첫 막대 위치를 날짜 글자 크기에 맞춘다.
     * 시스템 글꼴을 키우면 숫자가 커지므로 동그라미도 커지고, 막대는 그만큼 아래로 내려간다.
     */
    private void updateDateGeometry(){
        Resources res = getResources();
        todayCircleRadius = Math.max(
                res.getDimension(R.dimen.cal_today_radius),
                textPaint.getTextSize() * 0.65f);

        // ascent는 음수다. 둘의 평균만큼 기준선에서 올라가면 숫자의 눈에 보이는 가운데가 된다.
        float baselineToCenter = (textPaint.ascent() + textPaint.descent()) / 2f;
        // 동그라미 윗끝이 오늘 테두리 안쪽에 오도록, 필요하면 숫자를 아래로 내린다.
        float circleTopLimit = todayBorderInset
                + todayBorderPaint.getStrokeWidth()
                + res.getDimension(R.dimen.cal_today_circle_gap);
        float baselineForCircle = circleTopLimit + todayCircleRadius - baselineToCenter;
        dateBaseline = Math.max(minDateBaseline, baselineForCircle);
        todayCircleCenterY = dateBaseline + baselineToCenter;

        float circleBottom = todayCircleCenterY + todayCircleRadius;
        barTop = Math.max(
                res.getDimension(R.dimen.cal_bar_top),
                circleBottom + res.getDimension(R.dimen.cal_today_bar_gap));
    }
    // 막대 글자를 sp 그대로 쓰면 큰 글꼴에서 막대가 지나치게 두꺼워져, 기본 sp 값의 1.3배(dp 기준)에서 멈춘다.
    private float barTextSize(Resources res){
        TypedValue value = new TypedValue();
        res.getValue(R.dimen.cal_bar_text, value, true);
        float baseSp = TypedValue.complexToFloat(value.data);
        float maxPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                baseSp * BAR_TEXT_MAX_SCALE, res.getDisplayMetrics());
        return Math.min(res.getDimension(R.dimen.cal_bar_text), maxPx);
    }

    /**
     * 막대 높이를 글자 높이에 맞추고 글자를 막대 세로 가운데에 둔다.
     * 기본 글꼴에서는 cal_bar_height 그대로이고, 글꼴을 키우면 막대가 두꺼워져 층 간격도 함께 벌어진다.
     */
    private void updateBarGeometry(){
        Resources res = getResources();
        float textHeight = barTextPaint.descent() - barTextPaint.ascent();
        float padding = res.getDimension(R.dimen.cal_bar_text_padding_vertical);
        barHeight = Math.max(res.getDimension(R.dimen.cal_bar_height), textHeight + (padding * 2));
        // ascent는 음수다. 둘의 평균만큼 내리면 글자의 세로 가운데가 막대 가운데에 온다.
        barTextBaseline = (barHeight / 2f) - ((barTextPaint.ascent() + barTextPaint.descent()) / 2f);
    }
    // 색 자원은 values / values-night 에서 테마에 맞는 값이 골라진다.
    private void loadColors(){
        Context context = getContext();
        textColor = ContextCompat.getColor(context, R.color.color_text);
        sundayColor = ContextCompat.getColor(context, R.color.color_cal_sun);
        saturdayColor = ContextCompat.getColor(context, R.color.color_cal_sat);

        linePaint.setColor(ContextCompat.getColor(context, R.color.color_divider));
        barPaint.setColor(ContextCompat.getColor(context, R.color.color_bar));
        barTextPaint.setColor(ContextCompat.getColor(context, R.color.color_on_accent));

        chipTextColor = textColor;
        chipDoneTextColor = ContextCompat.getColor(context, R.color.color_text_sub);
        chipFillPaint.setColor(ContextCompat.getColor(context, R.color.color_bg));
        chipBorderPaint.setColor(ContextCompat.getColor(context, R.color.color_field_border));

        int accent = ContextCompat.getColor(context, R.color.color_accent);
        todayCirclePaint.setColor(accent);
        todayBorderPaint.setColor(accent);
        todayTextColor = ContextCompat.getColor(context, R.color.color_on_accent);
    }

    // 액티비티를 다시 만들지 않고 다크 모드가 바뀌는 경우에도 색을 새로 읽는다.
    @Override
    protected void onConfigurationChanged(Configuration newConfig){
        super.onConfigurationChanged(newConfig);
        // 글꼴 크기 설정이 바뀌어도 sp 값과 동그라미 위치를 다시 계산한다.
        loadDimens();
        updateDateGeometry();
        updateBarGeometry();
        loadColors();
        // 막대 높이가 달라지면 필요한 칸 높이도 달라진다.
        requestLayout();
        invalidate();
    }

    //========================= 화면 크기 계산====================
    // 칸이 너무 낮으면 막대가 다음 주 칸으로 넘치므로, 받은 높이가 모자라면 더 크게 잡고 스크롤에 맡긴다.
    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec){
        int width = getDefaultSize(getSuggestedMinimumWidth(), widthMeasureSpec);
        int height = minHeight();
        // 스크롤 뷰는 먼저 높이를 정하지 않고 재므로, 그때는 최소 높이를 알려 준다.
        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            height = Math.max(height, MeasureSpec.getSize(heightMeasureSpec));
        }
        setMeasuredDimension(width, height);
    }

    private int minHeight(){
        // 테두리 선은 좌표 양쪽으로 절반씩 퍼진다.
        float todayBorderSpace = todayBorderInset + (todayBorderPaint.getStrokeWidth() / 2f);
        return ROWS * CalendarBarLayout.minCellHeight(barTop, barHeight, barSpacing, todayBorderSpace);
    }

    @Override
    protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        cellWidth = w/7f; // 가로 7칸
        cellHeight = h / (float) ROWS;
    }
    //================== 데이터 주입 (프래그먼트에서 호출)=====================
    public void setSchedules(List<Schedule> schedules){
        this.scheduleList = schedules;
        invalidate(); // 데이터 변경 시 화면 갱신
    }

    public void setScheduleColors(Map<Long, Integer> colors){
        this.scheduleColors = colors != null ? colors : new HashMap<>();
        invalidate();
    }

    /** 날짜별 마감. 하루 안에서는 앞의 것부터 보인다. */
    public void setDeadlines(Map<CalendarDate, List<CourseAssignment>> deadlines){
        this.deadlines = deadlines != null ? deadlines : Collections.emptyMap();
        invalidate();
    }

    // =====================월 변경======================================
    /** month는 1~12. 일을 1일로 함께 맞춰야 31일에 2월을 고를 때 3월로 넘어가지 않는다. */
    public void setYearMonth(int year, int month) {
        calendar.set(year, month - 1, 1);
        invalidate();
    }

    public int getCurrentYear() {
        return calendar.get(Calendar.YEAR);
    }

    public int getCurrentMonth() {
        return calendar.get(Calendar.MONTH) + 1; // 자바 Calendar는 0월부터 시작하므로 +1
    }

    //================ 터치 이벤트 처리 (날짜 클릭 감지)==========================
    @Override
    public boolean onTouchEvent(MotionEvent event){
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                tapPending = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (movedFromDown(event)) tapPending = false;
                return true;
            case MotionEvent.ACTION_UP:
                boolean tapped = tapPending && !movedFromDown(event);
                tapPending = false;
                if (tapped) {
                    performClick();
                    openDateAt(downX, downY);
                }
                return true;
            case MotionEvent.ACTION_POINTER_DOWN: // 두 손가락 동작은 날짜 누르기가 아니다.
            case MotionEvent.ACTION_CANCEL: // 스크롤 뷰가 동작을 가져갔다.
                tapPending = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private boolean movedFromDown(MotionEvent event){
        return Math.hypot(event.getX() - downX, event.getY() - downY) >= touchSlop;
    }

    private void openDateAt(float x, float y){
        // 음수를 정수로 바꾸면 0이 되어 첫 칸으로 잘못 읽히므로 먼저 거른다.
        if (x < 0 || y < 0) return;
        // 클릭한 행과 열 계산
        int col = (int) (x / cellWidth);
        int row = (int) (y / cellHeight);
        if (row == 0 || row >= ROWS || col >= 7) return;

        // 달력에서의 위치 계산
        calendar.set(Calendar.DAY_OF_MONTH, 1);
        int offset = calendar.get(Calendar.DAY_OF_WEEK) - 1;
        int maxDays = calendar.getActualMaximum(Calendar.DAY_OF_MONTH);

        // 누른 칸의 날짜 계산
        int cellIndex= ((row-1) * 7) + col;
        int clickedDay = cellIndex - offset + 1;
        // 유효한 날짜인지 확인
        if(clickedDay >= 1 && clickedDay <= maxDays){
            if(dateClickListener != null){
                int year = calendar.get(Calendar.YEAR);
                int month = calendar.get(Calendar.MONTH) + 1;
                dateClickListener.onDateClick(year,month,clickedDay);
            }
        }
    }

    // ====================그리기 로직==========================================
    @Override
    protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        // 오늘을 필드에 저장하지 않고 그릴 때마다 구해야, 자정이 지난 뒤 다시 그리면 새 오늘이 된다.
        CalendarDate today = todayInShownMonth();
        int[] todayCell = today == null ? null : cellOf(today);

        // 순서가 곧 겹침 순서다. 동그라미는 숫자 뒤, 테두리는 넘친 막대보다 위에 그린다.
        drawGrid(canvas);
        drawWeekDays(canvas);
        drawTodayCircle(canvas, todayCell);
        drawDates(canvas, today);
        int[] usedLevels = drawSchedules(canvas);
        drawDeadlines(canvas, usedLevels);
        drawTodayBorder(canvas, todayCell);
    }

    /** 보고 있는 달에 오늘이 있으면 오늘, 없으면 null. */
    private CalendarDate todayInShownMonth(){
        CalendarDate today = CalendarDate.today();
        CalendarMonth shown = new CalendarMonth(getCurrentYear(), getCurrentMonth());
        return shown.contains(today) ? today : null;
    }

    private int[] cellOf(CalendarDate date){
        return CalendarBarLayout.cellOf(date.getYear(), date.getMonth(), date.getDay());
    }

    // 격자 선 그리기
    private void drawGrid(Canvas canvas){
        for(int i = 1;i <7;i++){
            canvas.drawLine(i*cellWidth,0,i*cellWidth,getHeight(),linePaint);
        }
        // 줄 사이 경계는 6개다. 5개만 그리면 6주짜리 달의 마지막 줄 위 선이 빠진다.
        for(int i = 1; i<7; i++){
            canvas.drawLine(0,i* cellHeight, getWidth(), i* cellHeight, linePaint);
        }
    }
    // 요일 텍스트 그리기
    private void drawWeekDays(Canvas canvas) {
        for (int i = 0; i < 7; i++) {
            weekdayTextPaint.setColor(colorForColumn(i));

            float x = (i * cellWidth) + (cellWidth / 2f);
            float y = (cellHeight / 2f) + weekdayBaselineOffset; // 첫 번째 칸 정중앙에 배치
            canvas.drawText(WEEK_DAYS[i], x, y, weekdayTextPaint);
        }
    }

    // 0열 = 일요일, 6열 = 토요일
    private int colorForColumn(int column) {
        if (column == 0) return sundayColor;
        if (column == 6) return saturdayColor;
        return textColor;
    }

    private void drawTodayCircle(Canvas canvas, int[] cell){
        if (cell == null) return;
        float centerX = (cell[1] * cellWidth) + (cellWidth / 2f);
        float centerY = (cell[0] * cellHeight) + todayCircleCenterY;
        canvas.drawCircle(centerX, centerY, todayCircleRadius, todayCirclePaint);
    }

    //날짜 텍스트 그리기
    private void drawDates(Canvas canvas, CalendarDate today){
        int year = getCurrentYear();
        int month = getCurrentMonth();
        int maxDays = CalendarBarLayout.daysInMonth(year, month);

        for (int day = 1; day <= maxDays; day++) {
            int[] cell = CalendarBarLayout.cellOf(year, month, day);
            int row = cell[0];
            int column = cell[1];

            // 오늘 숫자는 동그라미 위에 있으므로 일·토요일이어도 동그라미 대비 색으로 쓴다.
            boolean isToday = today != null && day == today.getDay();
            textPaint.setColor(isToday ? todayTextColor : colorForColumn(column));

            float x = (column * cellWidth) + (cellWidth / 2f);
            float y = (row * cellHeight) + dateBaseline; // 숫자는 칸의 위쪽에!
            canvas.drawText(String.valueOf(day), x, y, textPaint);
        }
    }

    // 선 굵기의 절반만큼 안쪽으로 들여야 선 전체가 칸 안에 들어와 옆 칸·뷰 아래 끝에서 잘리지 않는다.
    private void drawTodayBorder(Canvas canvas, int[] cell){
        if (cell == null) return;
        float left = (cell[1] * cellWidth) + todayBorderInset;
        float top = (cell[0] * cellHeight) + todayBorderInset;
        float right = ((cell[1] + 1) * cellWidth) - todayBorderInset;
        float bottom = ((cell[0] + 1) * cellHeight) - todayBorderInset;
        canvas.drawRect(left, top, right, bottom, todayBorderPaint);
    }
    // 색 자원은 그릴 때마다 읽어서 라이트·다크 전환을 그대로 따른다.
    private void applyScheduleColor(Schedule schedule){
        Integer number = scheduleColors.get(schedule.getId());
        int colorNumber = number != null ? number : ColorPalette.NONE;
        barPaint.setColor(PaletteColors.background(getContext(), colorNumber));
        barTextPaint.setColor(PaletteColors.text(getContext(), colorNumber));
    }

    /** 일정 바를 그리고, 날짜(1~31)마다 바가 쓴 층 수를 돌려준다. */
    private int[] drawSchedules(Canvas canvas){
        // 🌟 핵심 개조: 복잡한 Map이나 String 파싱 대신, 1일~31일의 층수를 기억할 '정수 배열' 사용!
        int[] dailyLevels = new int[32];
        if (scheduleList == null) return dailyLevels;

        int drawYear = calendar.get(Calendar.YEAR);
        int drawMonth = calendar.get(Calendar.MONTH) + 1;

        for (Schedule schedule : scheduleList) {
            CalendarBarLayout.Result layout = CalendarBarLayout.layout(
                    drawYear, drawMonth, schedule.getStartTime(), schedule.getEndTime());
            // 이 달과 겹치지 않거나 날짜가 깨진 일정은 그리지 않는다.
            if (layout.isEmpty()) continue;

            int level = highestLevel(dailyLevels, layout.firstDay, layout.lastDay);
            // 0층이면 barTop, 1층이면 그 아래 한 칸... 겹치는 일정은 아래로 내려간다.
            float levelTopOffset = topOfLevel(level);

            applyScheduleColor(schedule);
            for (CalendarBarLayout.Segment segment : layout.segments) {
                drawBarSegment(canvas, segment, schedule.getTitle(), levelTopOffset);
            }

            for (int d = layout.firstDay; d <= layout.lastDay; d++) {
                dailyLevels[d] = level + 1;
            }
        }
        return dailyLevels;
    }

    // 칸 위 → 그 층 막대·칩의 위
    private float topOfLevel(int level) {
        return barTop + (level * (barHeight + barSpacing));
    }

    // 구간 안에서 이미 쌓인 가장 높은 층. 새 바는 그 바로 아래 층에 그린다.
    private int highestLevel(int[] dailyLevels, int firstDay, int lastDay) {
        int level = 0;
        for (int d = firstDay; d <= lastDay; d++) {
            if (dailyLevels[d] > level) {
                level = dailyLevels[d];
            }
        }
        return level;
    }

    private void drawBarSegment(Canvas canvas, CalendarBarLayout.Segment segment, String title,
                                float levelTopOffset) {
        float top = (segment.row * cellHeight) + levelTopOffset;
        float bottom = top + barHeight;
        float left = (segment.startCol * cellWidth) + barInset;
        float right = ((segment.endCol + 1) * cellWidth) - barInset;

        String text = title == null ? "" : title;

        canvas.drawRoundRect(new RectF(left, top, right, bottom), barCorner, barCorner, barPaint);
        canvas.drawText(text, left + barTextPadding, top + barTextBaseline, barTextPaint);
    }

    // ====================마감 칩==========================================
    private void drawDeadlines(Canvas canvas, int[] usedLevels) {
        CalendarMonth shown = new CalendarMonth(getCurrentYear(), getCurrentMonth());
        int maxLevels = CalendarBarLayout.maxLevels(cellHeight, barTop, barHeight, barSpacing);

        for (Map.Entry<CalendarDate, List<CourseAssignment>> entry : deadlines.entrySet()) {
            CalendarDate date = entry.getKey();
            if (!shown.contains(date)) continue;
            List<CourseAssignment> items = entry.getValue();
            AssignmentRules.Chips chips = AssignmentRules.chipsForDay(
                    items.size(), usedLevels[date.getDay()], maxLevels);
            drawDayChips(canvas, cellOf(date), items, chips);
        }
    }

    private void drawDayChips(Canvas canvas, int[] cell, List<CourseAssignment> items,
                              AssignmentRules.Chips chips) {
        int level = chips.firstLevel();
        for (CourseAssignment item : items.subList(0, chips.separateCount())) {
            boolean done = AssignmentRules.isDone(item.assignment());
            drawChip(canvas, chipBox(cell, level), item.courseName(), done, false);
            level++;
        }
        if (chips.combinedCount() == 0) return;

        List<CourseAssignment> combined = items.subList(chips.separateCount(), items.size());
        drawChip(canvas, chipBox(cell, level), AssignmentText.combinedChip(chips),
                allDone(combined), chips.coversBar());
    }

    private static boolean allDone(List<CourseAssignment> items) {
        for (CourseAssignment item : items) {
            if (!AssignmentRules.isDone(item.assignment())) return false;
        }
        return true;
    }

    private RectF chipBox(int[] cell, int level) {
        float top = (cell[0] * cellHeight) + topOfLevel(level);
        float left = (cell[1] * cellWidth) + barInset;
        float right = ((cell[1] + 1) * cellWidth) - barInset;
        return new RectF(left, top, right, top + barHeight);
    }

    private void drawChip(Canvas canvas, RectF box, String text, boolean done, boolean filled) {
        if (filled) canvas.drawRoundRect(box, barCorner, barCorner, chipFillPaint);

        // 선은 좌표 양쪽으로 절반씩 퍼지므로, 그만큼 들여야 막대와 같은 크기가 된다.
        float borderWidth = chipBorderPaint.getStrokeWidth();
        RectF border = new RectF(box);
        border.inset(borderWidth / 2f, borderWidth / 2f);
        canvas.drawRoundRect(border, barCorner, barCorner, chipBorderPaint);

        chipTextPaint.setColor(done ? chipDoneTextColor : chipTextColor);
        chipTextPaint.setStrikeThruText(done);
        canvas.save();
        // 긴 과목명이 테두리와 옆 칸 위로 넘치지 않게 한다.
        canvas.clipRect(box.left + borderWidth, box.top, box.right - borderWidth, box.bottom);
        canvas.drawText(text, box.left + barTextPadding, box.top + barTextBaseline, chipTextPaint);
        canvas.restore();
    }
}
