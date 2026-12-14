package com.example.timetable.utils;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.example.timetable.R;

import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Schedule;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CustomCalendarView extends View {
    private Paint linePaint; // 격자 선
    private Paint textPaint; // 날짜 텍스트
    private Paint weekdayTextPaint; // 요일 텍스트
    private Paint barPaint; // 일정 바
    private Paint barTextPaint; // 일정 텍스트

    // 테마(라이트/다크)에 따라 바뀌는 색. loadColors()가 채운다.
    private int textColor;
    private int sundayColor;
    private int saturdayColor;

    private float cellWidth;
    private float cellHeight;

    // 현재 월과 연도 정보
    private Calendar calendar = Calendar.getInstance();
    // 일정 데이터를 저장할 리스트
    private List<Schedule> scheduleList = new ArrayList<>();
    // 일정 id → 색 번호(1~8). 없으면 색 없음으로 그린다.
    private Map<Long, Integer> scheduleColors = new HashMap<>();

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
        initPaints();
        loadColors();
    }
    // ===========================페인트 초기화========================
    private void initPaints(){
        linePaint = new Paint();
        linePaint.setStrokeWidth(2f);

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setTextSize(40f);
        textPaint.setTextAlign(Paint.Align.CENTER);

        weekdayTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        weekdayTextPaint.setTextSize(36f);
        weekdayTextPaint.setFakeBoldText(true);
        weekdayTextPaint.setTextAlign(Paint.Align.CENTER);

        barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        barTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        barTextPaint.setTextSize(26f);
        barTextPaint.setTextAlign(Paint.Align.LEFT);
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
    }

    // 액티비티를 다시 만들지 않고 다크 모드가 바뀌는 경우에도 색을 새로 읽는다.
    @Override
    protected void onConfigurationChanged(Configuration newConfig){
        super.onConfigurationChanged(newConfig);
        loadColors();
        invalidate();
    }

    //========================= 화면 크기 계산====================
    @Override
    protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        cellWidth = w/7f; // 가로 7칸
        cellHeight = h / 7f; // 세로 6줄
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

    // =====================월 변경======================================
    public void goToNextMonth() {
        calendar.add(Calendar.MONTH, 1); // 달력 한 달 앞으로!
        invalidate(); // 도화지 다시 그려라!
    }

    public void goToPreviousMonth() {
        calendar.add(Calendar.MONTH, -1); // 달력 한 달 뒤로!
        invalidate();
    }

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
        if(event.getAction()==MotionEvent.ACTION_DOWN){
            float x = event.getX();
            float y = event.getY();

            // 클릭한 행과 열 계산
            int col = (int) (x / cellWidth);
            int row = (int) (y / cellHeight);


            if (row == 0) return true;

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
            return true;
        }
        return super.onTouchEvent(event);
    }

    // ====================그리기 로직==========================================
    @Override
    protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        drawGrid(canvas); // 격자 그리기
        drawWeekDays(canvas);// 요일 텍스트 그리기
        drawDates(canvas); // 날짜 텍스트 그리기
        drawSchedules(canvas); // 일정 바 그리기
    }

    // 격자 선 그리기
    private void drawGrid(Canvas canvas){
        for(int i = 1;i <7;i++){
            canvas.drawLine(i*cellWidth,0,i*cellWidth,getHeight(),linePaint);
        }
        for(int i = 1; i<6; i++){
            canvas.drawLine(0,i* cellHeight, getWidth(), i* cellHeight, linePaint);
        }
    }
    // 요일 텍스트 그리기
    private void drawWeekDays(Canvas canvas) {
        for (int i = 0; i < 7; i++) {
            weekdayTextPaint.setColor(colorForColumn(i));

            float x = (i * cellWidth) + (cellWidth / 2f);
            float y = (cellHeight / 2f) + 15f; // 첫 번째 칸 정중앙에 배치
            canvas.drawText(WEEK_DAYS[i], x, y, weekdayTextPaint);
        }
    }

    // 0열 = 일요일, 6열 = 토요일
    private int colorForColumn(int column) {
        if (column == 0) return sundayColor;
        if (column == 6) return saturdayColor;
        return textColor;
    }

    //날짜 텍스트 그리기
    private void drawDates(Canvas canvas){
        calendar.set(Calendar.DAY_OF_MONTH, 1);
        int offset = calendar.get(Calendar.DAY_OF_WEEK) - 1;
        int maxDays = calendar.getActualMaximum(Calendar.DAY_OF_MONTH);

        for (int day = 1; day <= maxDays; day++) {
            int column = (day + offset - 1) % 7;
            int row = (day + offset - 1) / 7 + 1;

            textPaint.setColor(colorForColumn(column));

            float x = (column * cellWidth) + (cellWidth / 2f);
            float y = (row * cellHeight) + 60f; // 숫자는 칸의 위쪽에!
            canvas.drawText(String.valueOf(day), x, y, textPaint);
        }
    }
    // 색 자원은 그릴 때마다 읽어서 라이트·다크 전환을 그대로 따른다.
    private void applyScheduleColor(Schedule schedule){
        Integer number = scheduleColors.get(schedule.getId());
        int colorNumber = number != null ? number : ColorPalette.NONE;
        barPaint.setColor(PaletteColors.background(getContext(), colorNumber));
        barTextPaint.setColor(PaletteColors.text(getContext(), colorNumber));
    }

    // 일정 바 그리기
    private void drawSchedules(Canvas canvas){
        if (scheduleList == null || scheduleList.isEmpty()) return;

        // 🌟 핵심 개조: 복잡한 Map이나 String 파싱 대신, 1일~31일의 층수를 기억할 '정수 배열' 사용!
        int[] dailyLevels = new int[32];

        // 달력의 기본 세팅값 (수석님의 캘린더에 맞게 조정하세요)
        float barHeight = 40f; // 일정 바 하나의 높이
        float barSpacing = 8f; // 일정 바 사이의 간격 (여백)
        float baseTopOffset = 80f; // 날짜 글씨가 차지하는 상단 여백

        int drawYear = calendar.get(Calendar.YEAR);
        int drawMonth = calendar.get(Calendar.MONTH) + 1;

        for (Schedule schedule : scheduleList) {
            CalendarBarLayout.Result layout = CalendarBarLayout.layout(
                    drawYear, drawMonth, schedule.getStartTime(), schedule.getEndTime());
            // 이 달과 겹치지 않거나 날짜가 깨진 일정은 그리지 않는다.
            if (layout.isEmpty()) continue;

            int level = highestLevel(dailyLevels, layout.firstDay, layout.lastDay);
            // 0층이면 80f, 1층이면 80f + 48f... 겹치는 일정은 아래로 내려간다.
            float levelTopOffset = baseTopOffset + (level * (barHeight + barSpacing));

            applyScheduleColor(schedule);
            for (CalendarBarLayout.Segment segment : layout.segments) {
                drawBarSegment(canvas, segment, schedule.getTitle(), levelTopOffset, barHeight);
            }

            for (int d = layout.firstDay; d <= layout.lastDay; d++) {
                dailyLevels[d] = level + 1;
            }
        }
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
                                float levelTopOffset, float barHeight) {
        float top = (segment.row * cellHeight) + levelTopOffset;
        float bottom = top + barHeight;
        float left = (segment.startCol * cellWidth) + 10f;
        float right = ((segment.endCol + 1) * cellWidth) - 10f;

        String text = title == null ? "" : title;
        if (segment.continued) {
            text = text + " (계속)";
        }

        canvas.drawRoundRect(new RectF(left, top, right, bottom), 8f, 8f, barPaint);
        canvas.drawText(text, left + 10f, bottom - 10f, barTextPaint);
    }
}



