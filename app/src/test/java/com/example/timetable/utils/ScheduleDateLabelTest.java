package com.example.timetable.utils;

import org.junit.Test;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;

public class ScheduleDateLabelTest {

    private static Calendar dateOf(int year, int monthOneBased, int day) {
        Calendar cal = Calendar.getInstance();
        cal.clear();
        cal.set(year, monthOneBased - 1, day, 12, 0, 0);
        return cal;
    }

    @Test
    public void of_sameYear_omitsYear() {
        Calendar date = dateOf(2026, 12, 21);

        assertEquals("12. 21. (월)", ScheduleDateLabel.of(date, 2026));
    }

    @Test
    public void of_differentYear_includesYear() {
        Calendar date = dateOf(2027, 1, 2);

        assertEquals("2027. 1. 2. (토)", ScheduleDateLabel.of(date, 2026));
    }

    @Test
    public void of_whenCurrentYearChanges_updatesOutputAccordingly() {
        Calendar dec2026 = dateOf(2026, 12, 21);
        Calendar jan2027 = dateOf(2027, 1, 2);

        assertEquals("12. 21. (월)", ScheduleDateLabel.of(dec2026, 2026));
        assertEquals("2026. 12. 21. (월)", ScheduleDateLabel.of(dec2026, 2027));
        assertEquals("2027. 1. 2. (토)", ScheduleDateLabel.of(jan2027, 2026));
        assertEquals("1. 2. (토)", ScheduleDateLabel.of(jan2027, 2027));
    }

    @Test
    public void of_singleDigitMonthAndDay_doesNotZeroPad() {
        Calendar date = dateOf(2026, 3, 5);

        assertEquals("3. 5. (목)", ScheduleDateLabel.of(date, 2026));
        assertEquals("2026. 3. 5. (목)", ScheduleDateLabel.of(date, 2025));
    }

    @Test
    public void of_whenDefaultLocaleIsEnglish_stillFormatsKoreanDayOfWeek() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.ENGLISH);

            assertEquals("12. 21. (월)", ScheduleDateLabel.of(dateOf(2026, 12, 21), 2026));
            assertEquals("2027. 1. 2. (토)", ScheduleDateLabel.of(dateOf(2027, 1, 2), 2026));
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    public void of_doesNotMutateInputCalendar() {
        Calendar date = Calendar.getInstance();
        date.clear();
        date.set(2026, Calendar.DECEMBER, 21, 15, 42, 33);
        date.set(Calendar.MILLISECOND, 456);

        long beforeMillis = date.getTimeInMillis();
        TimeZone beforeTimeZone = date.getTimeZone();
        int beforeYear = date.get(Calendar.YEAR);
        int beforeMonth = date.get(Calendar.MONTH);
        int beforeDay = date.get(Calendar.DAY_OF_MONTH);
        int beforeHour = date.get(Calendar.HOUR_OF_DAY);
        int beforeMinute = date.get(Calendar.MINUTE);
        int beforeSecond = date.get(Calendar.SECOND);
        int beforeMillisecond = date.get(Calendar.MILLISECOND);

        ScheduleDateLabel.of(date, 2026);
        ScheduleDateLabel.of(date, 2025);

        assertEquals(beforeMillis, date.getTimeInMillis());
        assertEquals(beforeTimeZone, date.getTimeZone());
        assertEquals(beforeYear, date.get(Calendar.YEAR));
        assertEquals(beforeMonth, date.get(Calendar.MONTH));
        assertEquals(beforeDay, date.get(Calendar.DAY_OF_MONTH));
        assertEquals(beforeHour, date.get(Calendar.HOUR_OF_DAY));
        assertEquals(beforeMinute, date.get(Calendar.MINUTE));
        assertEquals(beforeSecond, date.get(Calendar.SECOND));
        assertEquals(beforeMillisecond, date.get(Calendar.MILLISECOND));
    }
}
