package com.example.timetable.utils;

import java.util.concurrent.TimeUnit;

/** 새 일정 화면에 처음 채워 둘 시각을 정한다. */
public final class ScheduleDefaultTime {

    public static final int DEFAULT_LENGTH_HOURS = 1;

    private ScheduleDefaultTime() {
    }

    /** 시작 시각에서 기본 길이(1시간)만큼 뒤의 시각을 밀리초로 돌려준다. */
    public static long endMillisFor(long startMillis) {
        return startMillis + TimeUnit.HOURS.toMillis(DEFAULT_LENGTH_HOURS);
    }
}
