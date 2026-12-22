package com.example.timetable.lms;

import com.example.timetable.utils.CalendarDate;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

/** LMS 시각을 읽고, 휴대폰 시간대와 상관없이 한국 날짜·시각으로 바꾼다. */
public final class LmsTime {

    // SimpleDateFormat은 뒤에 남는 글자를 무시하므로 전체 모양을 먼저 확인한다.
    private static final Pattern SHAPE = Pattern.compile(
            "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(Z|[+-][0-9]{2}:[0-9]{2})");

    private LmsTime() {
    }

    /** "2026-12-21T14:59:00Z"나 "...-06:00"을 1970년부터 센 밀리초로 바꾼다. */
    public static long parse(String text) throws ParseException {
        if (text == null || !SHAPE.matcher(text).matches()) {
            throw new ParseException("LMS 시각 형식이 아닙니다", 0);
        }
        // 스레드끼리 나눠 쓸 수 없는 클래스라 매번 만든다.
        // X 하나만 쓰면 "-03:30"의 30분을 버리므로 XXX를 쓴다.
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        // 13월을 다음 해 1월로 넘기지 않고 거부한다.
        format.setLenient(false);
        return format.parse(text).getTime();
    }

    public static CalendarDate koreanDate(long millis) {
        return CalendarDate.of(koreanCalendar(millis));
    }

    /** "23:59" */
    public static String koreanTime(long millis) {
        Calendar calendar = koreanCalendar(millis);
        // Locale.US: 휴대폰 언어에 따라 아랍 숫자 등으로 바뀌지 않게 한다.
        return String.format(Locale.US, "%02d:%02d",
                calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE));
    }

    // Locale을 빼면 태국어 휴대폰에서 불교력(2569년)이 나온다.
    private static Calendar koreanCalendar(long millis) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"), Locale.US);
        calendar.setTimeInMillis(millis);
        return calendar;
    }
}
