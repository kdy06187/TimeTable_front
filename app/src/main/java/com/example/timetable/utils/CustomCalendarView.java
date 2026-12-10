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

        calendar.set(Calendar.DAY_OF_MONTH, 1);
        int offset = calendar.get(Calendar.DAY_OF_WEEK) - 1;

        // 현재 달의 연도와 월 정보
        int currentDrawYear = calendar.get(Calendar.YEAR);
        int currentDrawMonth = calendar.get(Calendar.MONTH) + 1;

        for (Schedule schedule : scheduleList) {
            try {
                // "2026-03-25T09:00:00"에서 날짜 '25'만 파싱
                if (schedule.getStartTime() == null || schedule.getEndTime() == null) {
                    Log.e("CalendarDraw", "❌ 에러: 시작/종료 시간이 null입니다.");
                    continue;
                }


                int sYear = Integer.parseInt(schedule.getStartTime().substring(0, 4));
                int sMonth = Integer.parseInt(schedule.getStartTime().substring(5, 7));
                int startDay = Integer.parseInt(schedule.getStartTime().substring(8, 10));

                int endDay = Integer.parseInt(schedule.getEndTime().substring(8, 10));
                int eMonth = Integer.parseInt(schedule.getEndTime().substring(5, 7));

                if (sYear != currentDrawYear || sMonth != currentDrawMonth) {
                    continue;
                }

                // 🌟 1. 이번 달을 넘어가는 일정 방어 (예: 3월 29일 ~ 4월 2일)
                // 종료일이 다음 달이면, 이번 달 달력에서는 말일(31일)까지만 층수를 계산합니다.
                int drawEndDay = endDay;
                if (eMonth > sMonth || Integer.parseInt(schedule.getEndTime().substring(0, 4)) > sYear) {
                    drawEndDay = 31;
                }
                // 🌟 2. 배열을 돌면서 가장 높은 층수 찾기 (O(N) 정수 탐색이라 엄청나게 빠릅니다)
                int currentLevel = 0;
                for (int d = startDay; d <= drawEndDay; d++) {
                    if (dailyLevels[d] > currentLevel) {
                        currentLevel = dailyLevels[d];
                    }
                }
                applyScheduleColor(schedule);
                // 🌟 2. 층수를 반영하여 Y좌표(Top) 오프셋을 동적으로 계산!
                // 0층이면 80f, 1층이면 80f + 48f, 2층이면 80f + 96f... 밑으로 내려갑니다.
                float dynamicTopOffset = baseTopOffset + (currentLevel * (barHeight + barSpacing));

                int startRow = (startDay + offset - 1) / 7 + 1;
                int startCol = (startDay + offset - 1) % 7;
                int endRow = (endDay + offset - 1) / 7 + 1;
                int endCol = (endDay + offset - 1) % 7;

                // 🌟 동적 오프셋 적용!
                float top = (startRow * cellHeight) + dynamicTopOffset;
                float bottom = top + barHeight;

                // [분기점] 일정이 같은 주에 끝나는가? 아니면 다음 주로 넘어가는가?
                if (startRow == endRow) {
                    // 👉 Case A: 한 줄에 쭉 그리기
                    float left = (startCol * cellWidth) + 10f;
                    float right = ((endCol + 1) * cellWidth) - 10f;

                    RectF rect = new RectF(left, top, right, bottom);
                    canvas.drawRoundRect(rect, 8f, 8f, barPaint);
                    canvas.drawText(schedule.getTitle(), left + 10f, bottom - 10f, barTextPaint);
                } else {
                    // 👉 Case B: 주가 넘어가면 끊어서 그리기
                    // 1. 이번 주 토요일까지 그리기
                    float left1 = (startCol * cellWidth) + 10f;
                    float right1 = (7 * cellWidth) - 10f;
                    RectF rect1 = new RectF(left1, top, right1, bottom);
                    canvas.drawRoundRect(rect1, 8f, 8f, barPaint);
                    canvas.drawText(schedule.getTitle(), left1 + 10f, bottom - 10f, barTextPaint);

                    // 2. 다음 주 일요일부터 마저 그리기
                    float top2 = (endRow * cellHeight) + dynamicTopOffset;
                    float bottom2 = top2 + barHeight;
                    float left2 = (0 * cellWidth) + 10f;
                    float right2 = ((endCol + 1) * cellWidth) - 10f;
                    RectF rect2 = new RectF(left2, top2, right2, bottom2);
                    canvas.drawRoundRect(rect2, 8f, 8f, barPaint);
                    canvas.drawText(schedule.getTitle() + " (계속)", left2 + 10f, bottom2 - 10f, barTextPaint);

                }
                // 🌟 4. 그림을 다 그렸으면 장부(배열) 층수 + 1 업데이트!
                for (int d = startDay; d <= drawEndDay; d++) {
                    dailyLevels[d] = currentLevel + 1;
                }
            }
            catch (Exception e) {
                // 파싱 에러나면 무시 (앱 튕김 방지)
                Log.e("CalendarDraw", "❌ 파싱 에러 발생: [" + schedule.getTitle() + "] " + e.getMessage());
            }
        }
    }
}



