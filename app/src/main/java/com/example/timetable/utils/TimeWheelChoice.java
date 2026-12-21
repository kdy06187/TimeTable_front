package com.example.timetable.utils;

import java.util.Arrays;

/** 시간 휠의 칸 번호와 24시간제 시각을 서로 바꾼다. */
public final class TimeWheelChoice {

    public static final int HOURS_PER_HALF = 12;
    public static final int MINUTE_STEP = 5;
    private static final int MINUTES_PER_HOUR = 60;

    private TimeWheelChoice() {
    }

    /** half는 0=오전, 1=오후. hourIndex는 0~11이고 0은 화면에 "12"로 보인다. */
    public static int hourOfDay(int half, int hourIndex) {
        return half * HOURS_PER_HALF + hourIndex;
    }

    public static int halfOf(int hourOfDay) {
        return hourOfDay / HOURS_PER_HALF;
    }

    public static int hourIndexOf(int hourOfDay) {
        return hourOfDay % HOURS_PER_HALF;
    }

    /** "12", "1", …, "11" 순서. 오전·오후 모두 12시가 가장 이른 시각이다. */
    public static String[] hourLabels() {
        String[] labels = new String[HOURS_PER_HALF];
        labels[0] = String.valueOf(HOURS_PER_HALF);
        for (int hour = 1; hour < HOURS_PER_HALF; hour++) {
            labels[hour] = String.valueOf(hour);
        }
        return labels;
    }

    /** 5분 단위 목록. 현재 값이 5분 단위가 아니면 잃어버리지 않게 순서에 맞춰 끼워 넣는다. */
    public static int[] minuteChoices(int currentMinute) {
        int stepCount = MINUTES_PER_HOUR / MINUTE_STEP;
        boolean needsExtra = currentMinute % MINUTE_STEP != 0;
        int[] choices = new int[needsExtra ? stepCount + 1 : stepCount];
        for (int i = 0; i < stepCount; i++) {
            choices[i] = i * MINUTE_STEP;
        }
        if (needsExtra) {
            choices[stepCount] = currentMinute;
            Arrays.sort(choices);
        }
        return choices;
    }
}
