package com.example.timetable.lms;

import com.example.timetable.utils.CalendarDate;

import org.junit.Test;

import java.text.ParseException;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class LmsTimeTest {

    @Test
    public void koreanDateAndTime_convertsUtcMidnightBoundary() throws Exception {
        long beforeMidnight = LmsTime.parse("2026-12-21T14:59:00Z");
        assertEquals(dateOf(2026, Calendar.DECEMBER, 21), LmsTime.koreanDate(beforeMidnight));
        assertEquals("23:59", LmsTime.koreanTime(beforeMidnight));

        long midnight = LmsTime.parse("2026-12-21T15:00:00Z");
        assertEquals(dateOf(2026, Calendar.DECEMBER, 22), LmsTime.koreanDate(midnight));
        assertEquals("00:00", LmsTime.koreanTime(midnight));
    }

    @Test
    public void koreanDateAndTime_rollsOverToNextYearAtYearEnd() throws Exception {
        long yearEnd = LmsTime.parse("2026-12-31T15:00:00Z");
        assertEquals(dateOf(2027, Calendar.JANUARY, 1), LmsTime.koreanDate(yearEnd));
        assertEquals("00:00", LmsTime.koreanTime(yearEnd));
    }

    @Test
    public void parse_handlesNegativeWholeHourAndHalfHourOffsets() throws Exception {
        long expectedMillis = LmsTime.parse("2026-12-21T14:59:00Z");

        long minusSix = LmsTime.parse("2026-12-21T08:59:00-06:00");
        assertEquals(expectedMillis, minusSix);
        assertEquals(dateOf(2026, Calendar.DECEMBER, 21), LmsTime.koreanDate(minusSix));
        assertEquals("23:59", LmsTime.koreanTime(minusSix));

        long minusThreeThirty = LmsTime.parse("2026-12-21T11:29:00-03:30");
        assertEquals(expectedMillis, minusThreeThirty);
        assertEquals(dateOf(2026, Calendar.DECEMBER, 21), LmsTime.koreanDate(minusThreeThirty));
        assertEquals("23:59", LmsTime.koreanTime(minusThreeThirty));
    }

    @Test
    public void parseAndFormat_areIndependentOfDefaultTimeZone() throws Exception {
        TimeZone original = TimeZone.getDefault();
        long expectedMillis = LmsTime.parse("2026-12-21T14:59:00Z");
        CalendarDate expectedDate = dateOf(2026, Calendar.DECEMBER, 21);
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
            long nyMillis = LmsTime.parse("2026-12-21T14:59:00Z");
            assertEquals(expectedMillis, nyMillis);
            assertEquals(expectedDate, LmsTime.koreanDate(nyMillis));
            assertEquals("23:59", LmsTime.koreanTime(nyMillis));

            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Honolulu"));
            long hiMillis = LmsTime.parse("2026-12-21T14:59:00Z");
            assertEquals(expectedMillis, hiMillis);
            assertEquals(expectedDate, LmsTime.koreanDate(hiMillis));
            assertEquals("23:59", LmsTime.koreanTime(hiMillis));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void parseAndFormat_areIndependentOfArabicAndThaiLocales() throws Exception {
        Locale original = Locale.getDefault();
        long expectedMillis = LmsTime.parse("2026-12-21T14:59:00Z");
        CalendarDate expectedDate = dateOf(2026, Calendar.DECEMBER, 21);
        try {
            for (Locale locale : new Locale[]{new Locale("ar", "EG"), new Locale("th", "TH")}) {
                Locale.setDefault(locale);
                long millis = LmsTime.parse("2026-12-21T14:59:00Z");
                assertEquals(expectedMillis, millis);
                assertEquals(expectedDate, LmsTime.koreanDate(millis));
                assertEquals("23:59", LmsTime.koreanTime(millis));
            }
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    public void parse_rejectsInvalidDatesTrailingCharactersNullAndEmpty() {
        String[] invalidInputs = {
                null,
                "",
                "   ",
                "2026-13-01T00:00:00Z",
                "2026-02-30T00:00:00Z",
                "2026-12-21T25:00:00Z",
                "2026-12-21T14:59:00Zextra",
                "2026-12-21T14:59:00Z ",
                "2026-12-21T14:59:00+09:00!"
        };

        for (String input : invalidInputs) {
            try {
                LmsTime.parse(input);
                fail("ParseException should be thrown for: " + input);
            } catch (ParseException expected) {
                // expected
            }
        }
    }

    private static CalendarDate dateOf(int year, int month, int day) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"), Locale.US);
        calendar.set(year, month, day, 12, 0, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return CalendarDate.of(calendar);
    }
}
