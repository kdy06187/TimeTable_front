package com.example.timetable.utils;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

/**
 * 시각 없이 연·월·일만 가진 날짜(월은 1~12). 바뀌지 않는 값이라 계산하면 새 객체를 돌려준다.
 * minSdk 24에서는 java.time을 쓸 수 없어 Calendar로 검사·계산한다.
 */
public final class CalendarDate implements Comparable<CalendarDate> {

    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    private final int year;
    private final int month;
    private final int day;

    /** 없는 날짜(2월 30일, 평년 2월 29일 등)면 IllegalArgumentException. */
    public CalendarDate(int year, int month, int day) {
        if (!isRealDate(year, month, day)) {
            throw new IllegalArgumentException("no such date: " + year + "-" + month + "-" + day);
        }
        this.year = year;
        this.month = month;
        this.day = day;
    }

    public static CalendarDate of(Calendar calendar) {
        return new CalendarDate(
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH));
    }

    /** 앞 10자리 "yyyy-MM-dd"만 읽는다. 형식이 틀리거나 없는 날짜면 null. */
    public static CalendarDate parse(String text) {
        if (text == null || text.length() < 10) return null;
        String datePart = text.substring(0, 10);
        if (!DATE.matcher(datePart).matches()) return null;

        int year = Integer.parseInt(datePart.substring(0, 4));
        int month = Integer.parseInt(datePart.substring(5, 7));
        int day = Integer.parseInt(datePart.substring(8, 10));
        try {
            return new CalendarDate(year, month, day);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 기기 시간대의 오늘. 테스트에서는 생성자로 날짜를 직접 만든다. */
    public static CalendarDate today() {
        return of(Calendar.getInstance());
    }

    public int getYear() {
        return year;
    }

    public int getMonth() {
        return month;
    }

    public int getDay() {
        return day;
    }

    /** 월=0 … 금=4, 토=5, 일=6. */
    public int dayOfWeekMondayZero() {
        int sundayOne = toCalendar().get(Calendar.DAY_OF_WEEK); // 일=1 … 토=7
        return (sundayOne + 5) % 7;
    }

    /** 음수면 앞 날짜. 월말·연말은 Calendar가 넘겨 준다. */
    public CalendarDate plusDays(int days) {
        Calendar calendar = toCalendar();
        calendar.add(Calendar.DAY_OF_MONTH, days);
        return of(calendar);
    }

    /** "2026-03-02" */
    public String format() {
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day);
    }

    @Override
    public int compareTo(CalendarDate other) {
        return Integer.compare(toKey(), other.toKey());
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof CalendarDate)) return false;
        return toKey() == ((CalendarDate) other).toKey();
    }

    @Override
    public int hashCode() {
        return toKey();
    }

    @Override
    public String toString() {
        return format();
    }

    // 20261224처럼 이어 붙이면 정수 크기 비교가 곧 날짜 순서 비교가 된다.
    private int toKey() {
        return year * 10000 + month * 100 + day;
    }

    // 계산용이라 lenient(기본값)로 둔다. 값 자체는 생성자에서 이미 검사했다.
    private Calendar toCalendar() {
        Calendar calendar = utcCalendar();
        calendar.clear();
        calendar.set(year, month - 1, day);
        return calendar;
    }

    // 날짜만 다루므로 UTC로 계산한다. 자정에 서머타임이 시작되는 시간대에서는
    // 그 날 00:00이 없어 엄격 모드가 멀쩡한 날짜를 거부할 수 있기 때문이다.
    private static Calendar utcCalendar() {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC"));
    }

    private static boolean isRealDate(int year, int month, int day) {
        Calendar calendar = utcCalendar();
        calendar.clear();
        // 엄격 모드: 2월 30일을 3월 2일로 넘기지 않고 예외로 알린다.
        calendar.setLenient(false);
        calendar.set(year, month - 1, day);
        try {
            calendar.getTimeInMillis();
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
