package com.example.timetable.utils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 한 달 달력에서 일정 바를 어느 줄·어느 칸에 그릴지 계산한다.
 * 화면 기능이 없는 순수 Java 클래스라서 단위 테스트로 바로 확인할 수 있다.
 * 줄 번호는 1부터(0줄은 요일 머리글), 칸 번호는 0(일)~6(토).
 */
public final class CalendarBarLayout {

    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    private CalendarBarLayout() {
    }

    /** 한 줄(한 주) 안에 그릴 바 조각. */
    public static final class Segment {
        public final int row;
        public final int startCol;
        public final int endCol;
        /** true면 일정의 실제 시작일이 아닌 조각이라 제목 뒤에 " (계속)"을 붙인다. */
        public final boolean continued;

        Segment(int row, int startCol, int endCol, boolean continued) {
            this.row = row;
            this.startCol = startCol;
            this.endCol = endCol;
            this.continued = continued;
        }
    }

    /** 이 달 안에 보이는 구간. 겹치지 않으면 조각이 없고 firstDay·lastDay는 0. */
    public static final class Result {
        public final List<Segment> segments;
        public final int firstDay;
        public final int lastDay;

        Result(List<Segment> segments, int firstDay, int lastDay) {
            this.segments = segments;
            this.firstDay = firstDay;
            this.lastDay = lastDay;
        }

        public boolean isEmpty() {
            return segments.isEmpty();
        }
    }

    /**
     * year·month(1~12) 달력에 일정(startTime~endTime)을 그릴 조각을 돌려준다.
     * 날짜는 앞 10자리 "yyyy-MM-dd"로 읽고, 끝이 다음 날 00:00 정각이면 그 날 칸은 뺀다.
     * 날짜를 읽을 수 없거나, 종료가 시작보다 이르거나, 이 달과 겹치지 않으면 빈 결과.
     */
    public static Result layout(int year, int month, String startTime, String endTime) {
        int[] start = parseDate(startTime);
        int[] end = parseDate(endTime);
        if (start == null || end == null) return emptyResult();
        end = trimMidnightEnd(startTime, endTime, end);

        int startKey = toKey(start[0], start[1], start[2]);
        int endKey = toKey(end[0], end[1], end[2]);
        if (endKey < startKey) return emptyResult();

        int maxDays = daysInMonth(year, month);
        int monthFirstKey = toKey(year, month, 1);
        int monthLastKey = toKey(year, month, maxDays);
        if (endKey < monthFirstKey || startKey > monthLastKey) return emptyResult();

        boolean startsInThisMonth = startKey >= monthFirstKey;
        int firstDay = startsInThisMonth ? start[2] : 1;
        int lastDay = endKey <= monthLastKey ? end[2] : maxDays;

        List<Segment> segments = splitByWeek(firstDay, lastDay, firstDayOffset(year, month), startsInThisMonth);
        return new Result(segments, firstDay, lastDay);
    }

    /**
     * 그 달 day일이 놓이는 칸. {줄(1~6), 칸(0=일~6=토)}.
     * month가 1~12 밖이거나 day가 1~그 달 마지막 날 밖이면 IllegalArgumentException.
     */
    public static int[] cellOf(int year, int month, int day) {
        // 13월을 다음 해 1월로 넘기지 않도록 Calendar에 넣기 전에 막는다.
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("month must be 1~12: " + month);
        }
        Calendar calendar = Calendar.getInstance();
        calendar.clear();
        calendar.set(year, month - 1, 1);
        int maxDays = calendar.getActualMaximum(Calendar.DAY_OF_MONTH);
        if (day < 1 || day > maxDays) {
            throw new IllegalArgumentException("day must be 1~" + maxDays + ": " + day);
        }
        int offset = calendar.get(Calendar.DAY_OF_WEEK) - 1;
        return cellFromOffset(day, offset);
    }

    // 1일 앞의 빈칸 수(offset)만큼 밀어 0부터 센 칸 번호를 7로 나눈다. 0줄은 요일 머리글이라 +1.
    private static int[] cellFromOffset(int day, int offset) {
        int cell = day + offset - 1;
        return new int[]{cell / 7 + 1, cell % 7};
    }

    /** firstDay~lastDay를 주(일~토)마다 끊는다. offset은 그 달 1일의 요일(일=0). */
    static List<Segment> splitByWeek(int firstDay, int lastDay, int offset, boolean startsInThisMonth) {
        List<Segment> segments = new ArrayList<>();
        int day = firstDay;
        while (day <= lastDay) {
            int[] position = cellFromOffset(day, offset);
            int row = position[0];
            int startCol = position[1];
            int segmentLastDay = Math.min(lastDay, day + (6 - startCol));
            int endCol = (segmentLastDay + offset - 1) % 7;

            boolean isRealStart = day == firstDay && startsInThisMonth;
            segments.add(new Segment(row, startCol, endCol, !isRealStart));
            day = segmentLastDay + 1;
        }
        return segments;
    }

    /** 그 달 1일의 요일. 일요일 0 ~ 토요일 6. */
    public static int firstDayOffset(int year, int month) {
        Calendar calendar = Calendar.getInstance();
        calendar.clear();
        calendar.set(year, month - 1, 1);
        return calendar.get(Calendar.DAY_OF_WEEK) - 1;
    }

    /** 날짜 칸 하나에 막대가 몇 층까지 온전히 들어가는지. 칸이 아주 낮아도 1층은 쓴다. */
    public static int maxLevels(float cellHeight, float barTop, float barHeight, float barSpacing) {
        // 마지막 막대 아래에는 간격이 없어도 되므로 간격 하나를 더한 높이로 나눈다.
        float room = cellHeight - barTop + barSpacing;
        int levels = (int) (room / (barHeight + barSpacing));
        return Math.max(1, levels);
    }

    /**
     * 막대 두 층(일정 하나, 마감 하나)이 온전히 들어가는 날짜 칸의 최소 높이(px).
     * @param bottomGap 마지막 층 아래에 비워 둘 높이. 오늘 테두리가 막대와 겹치지 않게 한다
     */
    public static int minCellHeight(float barTop, float barHeight, float barSpacing, float bottomGap) {
        float height = barTop + (barHeight * 2) + barSpacing + bottomGap;
        // 버림하면 1px이 모자라 한 층만 들어갈 수 있다.
        return (int) Math.ceil(height);
    }

    public static int daysInMonth(int year, int month) {
        Calendar calendar = Calendar.getInstance();
        calendar.clear();
        calendar.set(year, month - 1, 1);
        return calendar.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    /** "yyyy-MM-dd..."의 앞 10자리를 {연, 월, 일}로. 없는 날짜(2월 30일 등)면 null. */
    static int[] parseDate(String text) {
        if (text == null || text.length() < 10) return null;
        String datePart = text.substring(0, 10);
        if (!DATE.matcher(datePart).matches()) return null;

        int year = Integer.parseInt(datePart.substring(0, 4));
        int month = Integer.parseInt(datePart.substring(5, 7));
        int day = Integer.parseInt(datePart.substring(8, 10));
        if (month < 1 || month > 12) return null;
        if (day < 1 || day > daysInMonth(year, month)) return null;
        return new int[]{year, month, day};
    }

    /**
     * 끝이 다음 날 이후의 00:00 정각이면 마지막 칸을 하루 앞으로 당긴 {연, 월, 일}.
     * 시각을 읽을 수 없으면 날짜만으로 그리도록 dateEnd를 그대로 돌려준다.
     */
    static int[] trimMidnightEnd(String startTime, String endTime, int[] dateEnd) {
        ScheduleOverlap.DateTime start = ScheduleOverlap.parseDateTime(startTime);
        ScheduleOverlap.DateTime end = ScheduleOverlap.parseDateTime(endTime);
        if (start == null || end == null) return dateEnd;

        CalendarDate last = ScheduleOverlap.lastDate(start, end);
        return new int[]{last.getYear(), last.getMonth(), last.getDay()};
    }

    // 20261224처럼 이어 붙이면 정수 크기 비교가 곧 날짜 순서 비교가 된다.
    private static int toKey(int year, int month, int day) {
        return year * 10000 + month * 100 + day;
    }

    private static Result emptyResult() {
        return new Result(Collections.<Segment>emptyList(), 0, 0);
    }
}
