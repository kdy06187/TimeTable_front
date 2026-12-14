package com.example.timetable.utils;

/**
 * 달력에 보이는 연·월(월은 1~12). 바뀌지 않는 값이라 이동하면 새 객체를 돌려준다.
 * 날짜(일)를 들고 있지 않으므로 31일에 다음 달로 가도 두 달 뒤로 넘어가지 않는다.
 */
public final class CalendarMonth {

    private final int year;
    private final int month;

    public CalendarMonth(int year, int month) {
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("month must be 1~12: " + month);
        }
        this.year = year;
        this.month = month;
    }

    public int getYear() {
        return year;
    }

    public int getMonth() {
        return month;
    }

    public CalendarMonth previous() {
        return plusMonths(-1);
    }

    public CalendarMonth next() {
        return plusMonths(1);
    }

    /** 음수도 받는다. 연을 넘나들 때 월을 0~11로 바꿔 계산한다. */
    public CalendarMonth plusMonths(int months) {
        int totalMonths = year * 12 + (month - 1) + months;
        int newYear = Math.floorDiv(totalMonths, 12);
        int newMonth = Math.floorMod(totalMonths, 12) + 1;
        return new CalendarMonth(newYear, newMonth);
    }

    public boolean contains(CalendarDate date) {
        if (date == null) return false;
        return date.getYear() == year && date.getMonth() == month;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof CalendarMonth)) return false;
        CalendarMonth that = (CalendarMonth) other;
        return year == that.year && month == that.month;
    }

    @Override
    public int hashCode() {
        return year * 31 + month;
    }

    @Override
    public String toString() {
        return year + "-" + month;
    }
}
