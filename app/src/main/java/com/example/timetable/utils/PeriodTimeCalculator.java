package com.example.timetable.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 1교시 시작 시각 + 수업 시간 + 쉬는 시간으로 1~10교시의 시작·끝 시각을 계산한다.
 * 안드로이드에 기대지 않는 순수 Java 클래스라서 단위 테스트로 바로 확인할 수 있다.
 * 시각은 모두 "자정부터 몇 분째인가"(0 = 00:00, 570 = 09:30)로 다룬다.
 */
public final class PeriodTimeCalculator {

    public static final int PERIOD_COUNT = 10;

    public static final int MIN_CLASS_MINUTES = 10;
    public static final int MAX_CLASS_MINUTES = 180;
    public static final int MIN_BREAK_MINUTES = 0;
    public static final int MAX_BREAK_MINUTES = 60;

    private static final int MINUTES_PER_DAY = 24 * 60;

    /** 입력값에서 찾을 수 있는 문제. 여러 개가 함께 생길 수 있다. */
    public enum Problem {
        CLASS_MINUTES_OUT_OF_RANGE,
        BREAK_MINUTES_OUT_OF_RANGE,
        PASSES_MIDNIGHT
    }

    private PeriodTimeCalculator() {
    }

    /** period교시(1부터 시작)의 시작 시각. */
    public static int startMinuteOf(int period, int firstStartMinute, int classMinutes, int breakMinutes) {
        return firstStartMinute + (period - 1) * (classMinutes + breakMinutes);
    }

    /** period교시(1부터 시작)의 끝 시각. */
    public static int endMinuteOf(int period, int firstStartMinute, int classMinutes, int breakMinutes) {
        return startMinuteOf(period, firstStartMinute, classMinutes, breakMinutes) + classMinutes;
    }

    /** 1~10교시의 시작 시각 목록. */
    public static List<Integer> startMinutes(PeriodTimeSettings settings) {
        List<Integer> result = new ArrayList<>();
        for (int period = 1; period <= PERIOD_COUNT; period++) {
            result.add(startMinuteOf(period, settings.getFirstStartMinute(),
                    settings.getClassMinutes(), settings.getBreakMinutes()));
        }
        return result;
    }

    /**
     * 입력값을 검사해 문제 목록을 돌려준다. 빈 목록이면 저장해도 된다.
     * 수업·쉬는 시간 칸이 비어 있으면 null 로 넘긴다.
     */
    public static List<Problem> validate(int firstStartMinute, Integer classMinutes, Integer breakMinutes) {
        List<Problem> problems = new ArrayList<>();
        boolean classOk = isInRange(classMinutes, MIN_CLASS_MINUTES, MAX_CLASS_MINUTES);
        boolean breakOk = isInRange(breakMinutes, MIN_BREAK_MINUTES, MAX_BREAK_MINUTES);

        if (!classOk) problems.add(Problem.CLASS_MINUTES_OUT_OF_RANGE);
        if (!breakOk) problems.add(Problem.BREAK_MINUTES_OUT_OF_RANGE);

        // 두 값이 정상일 때만 자정 검사가 의미 있다.
        if (classOk && breakOk) {
            int lastEnd = endMinuteOf(PERIOD_COUNT, firstStartMinute, classMinutes, breakMinutes);
            // 딱 24:00에 끝나는 것은 허용하고, 그보다 늦으면 오류.
            if (lastEnd > MINUTES_PER_DAY) problems.add(Problem.PASSES_MIDNIGHT);
        }
        return problems;
    }

    /** 자정부터의 분을 "HH:mm"으로. 하루 끝(1440분)은 "24:00"으로 보인다. */
    public static String formatTime(int minuteOfDay) {
        return String.format(Locale.US, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60);
    }

    private static boolean isInRange(Integer value, int min, int max) {
        return value != null && value >= min && value <= max;
    }
}
