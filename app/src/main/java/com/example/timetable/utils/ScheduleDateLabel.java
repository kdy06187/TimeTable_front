package com.example.timetable.utils;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** 일정 입력 화면의 날짜 칸에 보여 줄 글자를 만든다. */
public final class ScheduleDateLabel {

    private ScheduleDateLabel() {
    }

    /** 올해면 "12. 21. (월)", 다른 해면 "2027. 1. 2. (토)". */
    public static String of(Calendar date, int currentYear) {
        boolean isCurrentYear = date.get(Calendar.YEAR) == currentYear;
        String pattern = isCurrentYear ? "M. d. (E)" : "yyyy. M. d. (E)";
        SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.KOREAN);
        format.setTimeZone(date.getTimeZone());
        return format.format(date.getTime());
    }
}
