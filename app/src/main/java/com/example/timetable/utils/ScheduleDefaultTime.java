package com.example.timetable.utils;

import java.util.concurrent.TimeUnit;

/** 새 일정 화면에 처음 채워 둘 시각을 정한다. */
public final class ScheduleDefaultTime {

    public static final int DEFAULT_LENGTH_HOURS = 1;

    private static final int LAST_HOUR = 23;

    private ScheduleDefaultTime() {
    }

    /** 시작 시각에서 기본 길이(1시간)만큼 뒤의 시각을 밀리초로 돌려준다. */
    public static long endMillisFor(long startMillis) {
        return startMillis + TimeUnit.HOURS.toMillis(DEFAULT_LENGTH_HOURS);
    }

    /** 다가오는 정각의 시. 23시가 넘으면 날짜가 바뀌지 않게 23시로 둔다. */
    public static int startHourFor(int hourOfDay, int minute) {
        int nextHour = minute == 0 ? hourOfDay : hourOfDay + 1;
        return Math.min(nextHour, LAST_HOUR);
    }

    /** 시작을 옮겨도 일정 길이가 그대로이도록 새 종료 시각을 돌려준다. */
    public static long movedEndMillis(long oldStart, long oldEnd, long newStart) {
        // 종료가 시작보다 앞서 있던 잘못된 상태면 길이를 0으로 본다.
        long length = Math.max(0, oldEnd - oldStart);
        return newStart + length;
    }
}
