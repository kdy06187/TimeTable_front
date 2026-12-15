package com.example.timetable.utils;

import com.example.timetable.entity.Schedule;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 일정 시각 문자열을 읽고, 새로 저장할 일정과 시간이 겹치는 일정을 찾는다.
 * 안드로이드에 기대지 않는 순수 Java 클래스라서 단위 테스트로 바로 확인할 수 있다.
 */
public final class ScheduleOverlap {

    // 초는 있어도 되고 없어도 된다: "2026-03-25T09:00:00" 또는 "2026-03-25T09:00"
    private static final Pattern DATE_TIME =
            Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2})(?::(\\d{2}))?");

    private static final int MINUTES_PER_HOUR = 60;

    private ScheduleOverlap() {
    }

    /** 날짜 + 그 날 자정부터 몇 분째인지(0~1439). 초는 버린 값이다. */
    public static final class DateTime {
        public final CalendarDate date;
        public final int minuteOfDay;

        DateTime(CalendarDate date, int minuteOfDay) {
            this.date = date;
            this.minuteOfDay = minuteOfDay;
        }

        /** this가 other보다 이른 시각인지. */
        public boolean isBefore(DateTime other) {
            int byDate = date.compareTo(other.date);
            if (byDate != 0) return byDate < 0;
            return minuteOfDay < other.minuteOfDay;
        }
    }

    /**
     * "yyyy-MM-ddTHH:mm[:ss]"를 날짜와 분으로 읽는다. 초는 버린다(14:00:30 → 840분).
     * 형식 오류, 없는 날짜, 24시·60분·60초 같은 범위 밖 값이면 null.
     */
    public static DateTime parseDateTime(String text) {
        if (text == null) return null;
        Matcher matcher = DATE_TIME.matcher(text);
        if (!matcher.matches()) return null;

        int hour = Integer.parseInt(matcher.group(4));
        int minute = Integer.parseInt(matcher.group(5));
        String secondsText = matcher.group(6);
        int seconds = secondsText == null ? 0 : Integer.parseInt(secondsText);
        if (hour > 23 || minute > 59 || seconds > 59) return null;

        CalendarDate date = CalendarDate.parse(text);
        if (date == null) return null;
        return new DateTime(date, hour * MINUTES_PER_HOUR + minute);
    }

    /**
     * 일정이 실제로 걸친 마지막 날. 끝이 정확히 00:00이고 시작보다 뒤 날짜면
     * 그 날에는 1분도 걸치지 않으므로 하루 앞 날이 마지막 날이다.
     * 같은 날 00:00~00:00(0분 일정)은 그 날 그대로 둔다.
     */
    static CalendarDate lastDate(DateTime start, DateTime end) {
        boolean endsAtMidnight = end.minuteOfDay == 0;
        boolean endsOnLaterDay = end.date.compareTo(start.date) > 0;
        if (endsAtMidnight && endsOnLaterDay) return end.date.plusDays(-1);
        return end.date;
    }

    /**
     * 시각 문자열을 밀리초로 바꾼다. 형식이 다르거나 없는 날짜(2월 30일, 25시 등)면 null.
     */
    public static Long parseToMillis(String text) {
        if (text == null) return null;
        Matcher matcher = DATE_TIME.matcher(text);
        if (!matcher.matches()) return null;

        String seconds = matcher.group(6);
        Calendar calendar = Calendar.getInstance();
        calendar.clear();
        // 엄격 모드: 범위를 벗어난 값을 다음 달·다음 날로 넘기지 않고 예외로 알린다.
        calendar.setLenient(false);
        calendar.set(
                Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2)) - 1,
                Integer.parseInt(matcher.group(3)),
                Integer.parseInt(matcher.group(4)),
                Integer.parseInt(matcher.group(5)),
                seconds == null ? 0 : Integer.parseInt(seconds));
        try {
            return calendar.getTimeInMillis();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * all 가운데 target과 시간이 겹치는 일정을 순서대로 돌려준다.
     * 같은 id(수정 중인 자기 자신)와 시간이 깨진 일정은 건너뛴다.
     */
    public static List<Schedule> findOverlaps(Schedule target, List<Schedule> all) {
        List<Schedule> overlaps = new ArrayList<>();
        if (target == null || all == null) return overlaps;

        for (Schedule other : all) {
            if (other == null || isSameSchedule(target, other)) continue;
            if (overlaps(target, other)) overlaps.add(other);
        }
        return overlaps;
    }

    /**
     * 두 일정이 겹치는지. 한쪽이 끝나는 시각에 다른 쪽이 시작하면(맞닿음) 겹치지 않는다.
     * 길이가 0분 이하이거나 시간을 읽을 수 없는 일정은 어떤 일정과도 겹치지 않는다.
     */
    public static boolean overlaps(Schedule a, Schedule b) {
        Long aStart = parseToMillis(a.getStartTime());
        Long aEnd = parseToMillis(a.getEndTime());
        Long bStart = parseToMillis(b.getStartTime());
        Long bEnd = parseToMillis(b.getEndTime());
        if (!hasLength(aStart, aEnd) || !hasLength(bStart, bEnd)) return false;

        return aStart < bEnd && bStart < aEnd;
    }

    /**
     * 안내 창에 보일 한 줄: "제목 · 3/25 09:00~10:00".
     * 끝나는 날이 다르면 끝에도 날짜를 붙인다: "제목 · 3/25 23:00~3/26 01:00".
     */
    public static String describe(Schedule schedule) {
        Long start = parseToMillis(schedule.getStartTime());
        Long end = parseToMillis(schedule.getEndTime());
        String title = schedule.getTitle() == null ? "" : schedule.getTitle();
        if (start == null || end == null) return title;

        SimpleDateFormat dateTime = new SimpleDateFormat("M/d HH:mm", Locale.KOREAN);
        SimpleDateFormat timeOnly = new SimpleDateFormat("HH:mm", Locale.KOREAN);
        String endText = isSameDay(start, end)
                ? timeOnly.format(new Date(end))
                : dateTime.format(new Date(end));
        return title + " · " + dateTime.format(new Date(start)) + "~" + endText;
    }

    private static boolean isSameSchedule(Schedule target, Schedule other) {
        return target.getId() != null && target.getId().equals(other.getId());
    }

    private static boolean hasLength(Long start, Long end) {
        return start != null && end != null && start < end;
    }

    private static boolean isSameDay(long firstMillis, long secondMillis) {
        Calendar first = Calendar.getInstance();
        first.setTimeInMillis(firstMillis);
        Calendar second = Calendar.getInstance();
        second.setTimeInMillis(secondMillis);
        return first.get(Calendar.YEAR) == second.get(Calendar.YEAR)
                && first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR);
    }
}
