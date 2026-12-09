package com.example.timetable.utils;

/**
 * 교시 시각 설정 세 값(1교시 시작 시각, 수업 시간, 쉬는 시간). 한 번 만들면 바뀌지 않는다.
 */
public final class PeriodTimeSettings {

    public static final PeriodTimeSettings DEFAULT = new PeriodTimeSettings(9 * 60 + 30, 50, 10);

    private final int firstStartMinute;
    private final int classMinutes;
    private final int breakMinutes;

    /** @param firstStartMinute 1교시 시작 시각, 자정부터의 분(예: 09:30 → 570) */
    public PeriodTimeSettings(int firstStartMinute, int classMinutes, int breakMinutes) {
        this.firstStartMinute = firstStartMinute;
        this.classMinutes = classMinutes;
        this.breakMinutes = breakMinutes;
    }

    public int getFirstStartMinute() {
        return firstStartMinute;
    }

    public int getClassMinutes() {
        return classMinutes;
    }

    public int getBreakMinutes() {
        return breakMinutes;
    }
}
