package com.example.timetable.utils;

/** 과목 시트에서 저장 전에 수업 시간 입력을 확인한다. */
public final class CourseTimeCheck {

    public static final String MISSING_TIMES = "수업 시간을 하나 이상 추가해 주세요.";
    public static final String END_BEFORE_START = "종료 교시는 시작 교시보다 빠를 수 없습니다.";

    private CourseTimeCheck() {
    }

    // 온라인이 아닌 과목은 시간표 격자에만 그려지므로, 시간이 없으면 화면 어디에도 보이지 않는다.
    public static boolean isMissingTimes(boolean isOnline, int timeCount) {
        return !isOnline && timeCount <= 0;
    }

    /** 교시 번호는 1부터 센다. 시작과 끝이 같은 한 교시짜리 수업은 허용한다. */
    public static boolean isEndBeforeStart(int startPeriod, int endPeriod) {
        return endPeriod < startPeriod;
    }
}
