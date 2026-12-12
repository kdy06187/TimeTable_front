package com.example.timetable.utils;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;

public class ScheduleDefaultTimeTest {

    private static final long ONE_HOUR_MILLIS = TimeUnit.HOURS.toMillis(1);

    private static long utcMillis(int year, int monthOneBased, int day, int hour, int minute, int second) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.clear();
        cal.set(year, monthOneBased - 1, day, hour, minute, second);
        return cal.getTimeInMillis();
    }

    @Test
    public void endMillisFor_normalMiddayTime_addsExactlyOneHour() {
        long start = utcMillis(2026, 5, 15, 10, 30, 0);
        long expected = utcMillis(2026, 5, 15, 11, 30, 0);

        long actual = ScheduleDefaultTime.endMillisFor(start);

        assertEquals(expected, actual);
        assertEquals(ONE_HOUR_MILLIS, actual - start);
    }

    @Test
    public void endMillisFor_crossingMidnight_advancesToNextDay() {
        long start = utcMillis(2026, 5, 15, 23, 30, 0);
        long expected = utcMillis(2026, 5, 16, 0, 30, 0);

        assertEquals(expected, ScheduleDefaultTime.endMillisFor(start));

        long startAt23Exact = utcMillis(2026, 5, 15, 23, 0, 0);
        long expectedMidnight = utcMillis(2026, 5, 16, 0, 0, 0);
        assertEquals(expectedMidnight, ScheduleDefaultTime.endMillisFor(startAt23Exact));
    }

    @Test
    public void endMillisFor_crossingMonthEnd_advancesToNextMonth() {
        long jan31Start = utcMillis(2026, 1, 31, 23, 45, 0);
        long feb1Expected = utcMillis(2026, 2, 1, 0, 45, 0);
        assertEquals(feb1Expected, ScheduleDefaultTime.endMillisFor(jan31Start));

        long apr30Start = utcMillis(2026, 4, 30, 23, 10, 30);
        long may1Expected = utcMillis(2026, 5, 1, 0, 10, 30);
        assertEquals(may1Expected, ScheduleDefaultTime.endMillisFor(apr30Start));
    }

    @Test
    public void endMillisFor_crossingFebruaryEnd_handlesCommonAndLeapYear() {
        long commonYearStart = utcMillis(2026, 2, 28, 23, 15, 0);
        long commonYearExpected = utcMillis(2026, 3, 1, 0, 15, 0);
        assertEquals(commonYearExpected, ScheduleDefaultTime.endMillisFor(commonYearStart));

        long leapYearStart = utcMillis(2024, 2, 29, 23, 30, 0);
        long leapYearExpected = utcMillis(2024, 3, 1, 0, 30, 0);
        assertEquals(leapYearExpected, ScheduleDefaultTime.endMillisFor(leapYearStart));
    }

    @Test
    public void endMillisFor_crossingYearEnd_advancesToNextYear() {
        long start = utcMillis(2026, 12, 31, 23, 30, 0);
        long expected = utcMillis(2027, 1, 1, 0, 30, 0);

        assertEquals(expected, ScheduleDefaultTime.endMillisFor(start));
    }

    @Test
    public void endMillisFor_epochZero_returnsOneHourInMillis() {
        assertEquals(ONE_HOUR_MILLIS, ScheduleDefaultTime.endMillisFor(0L));
    }

    @Test
    public void endMillisFor_negativeMillisBeforeEpoch_stillAddsExactlyOneHour() {
        assertEquals(0L, ScheduleDefaultTime.endMillisFor(-ONE_HOUR_MILLIS));
        assertEquals(ONE_HOUR_MILLIS - 1L, ScheduleDefaultTime.endMillisFor(-1L));
    }
}
