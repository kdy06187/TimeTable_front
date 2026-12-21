package com.example.timetable.utils;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;

public class ScheduleStartMoveTest {

    private static long utcMillis(int year, int monthOneBased, int day, int hour, int minute) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.clear();
        cal.set(year, monthOneBased - 1, day, hour, minute, 0);
        return cal.getTimeInMillis();
    }

    @Test
    public void startHourFor_onTheHour_returnsSameHour() {
        assertEquals(10, ScheduleDefaultTime.startHourFor(10, 0));
        assertEquals(0, ScheduleDefaultTime.startHourFor(0, 0));
        assertEquals(23, ScheduleDefaultTime.startHourFor(23, 0));
    }

    @Test
    public void startHourFor_afterTheHour_roundsUpToNextHour() {
        assertEquals(11, ScheduleDefaultTime.startHourFor(10, 1));
        assertEquals(1, ScheduleDefaultTime.startHourFor(0, 1));
        assertEquals(23, ScheduleDefaultTime.startHourFor(22, 59));
    }

    @Test
    public void startHourFor_past23Hours_clampsAt23() {
        assertEquals(23, ScheduleDefaultTime.startHourFor(23, 0));
        assertEquals(23, ScheduleDefaultTime.startHourFor(23, 1));
        assertEquals(23, ScheduleDefaultTime.startHourFor(23, 59));
    }

    @Test
    public void movedEndMillis_moveStartForward_preservesDuration() {
        long oldStart = utcMillis(2026, 5, 15, 10, 0);
        long oldEnd = utcMillis(2026, 5, 15, 11, 30);
        long newStart = utcMillis(2026, 5, 15, 14, 0);
        long expectedEnd = utcMillis(2026, 5, 15, 15, 30);

        long actualEnd = ScheduleDefaultTime.movedEndMillis(oldStart, oldEnd, newStart);

        assertEquals(expectedEnd, actualEnd);
        assertEquals(oldEnd - oldStart, actualEnd - newStart);
    }

    @Test
    public void movedEndMillis_moveStartBackward_preservesDuration() {
        long oldStart = utcMillis(2026, 5, 15, 14, 0);
        long oldEnd = utcMillis(2026, 5, 15, 15, 30);
        long newStart = utcMillis(2026, 5, 15, 9, 15);
        long expectedEnd = utcMillis(2026, 5, 15, 10, 45);

        long actualEnd = ScheduleDefaultTime.movedEndMillis(oldStart, oldEnd, newStart);

        assertEquals(expectedEnd, actualEnd);
        assertEquals(oldEnd - oldStart, actualEnd - newStart);
    }

    @Test
    public void movedEndMillis_crossingMidnight_preservesDuration() {
        long oldStart = utcMillis(2026, 5, 15, 10, 0);
        long oldEnd = utcMillis(2026, 5, 15, 12, 0);
        long newStart = utcMillis(2026, 5, 15, 23, 0);
        long expectedEnd = utcMillis(2026, 5, 16, 1, 0);

        long actualEnd = ScheduleDefaultTime.movedEndMillis(oldStart, oldEnd, newStart);

        assertEquals(expectedEnd, actualEnd);
        assertEquals(oldEnd - oldStart, actualEnd - newStart);
    }

    @Test
    public void movedEndMillis_crossingYearEnd_preservesDuration() {
        long oldStart = utcMillis(2026, 12, 31, 10, 0);
        long oldEnd = utcMillis(2026, 12, 31, 12, 30);
        long newStart = utcMillis(2026, 12, 31, 23, 0);
        long expectedEnd = utcMillis(2027, 1, 1, 1, 30);

        long actualEnd = ScheduleDefaultTime.movedEndMillis(oldStart, oldEnd, newStart);

        assertEquals(expectedEnd, actualEnd);
        assertEquals(oldEnd - oldStart, actualEnd - newStart);
    }

    @Test
    public void movedEndMillis_zeroDuration_returnsNewStart() {
        long oldStart = utcMillis(2026, 5, 15, 10, 0);
        long oldEnd = utcMillis(2026, 5, 15, 10, 0);
        long newStart = utcMillis(2026, 5, 15, 16, 45);

        assertEquals(newStart, ScheduleDefaultTime.movedEndMillis(oldStart, oldEnd, newStart));
    }

    @Test
    public void movedEndMillis_endBeforeStart_returnsNewStart() {
        long oldStart = utcMillis(2026, 5, 15, 12, 0);
        long oldEnd = utcMillis(2026, 5, 15, 10, 0);
        long newStart = utcMillis(2026, 5, 15, 15, 0);

        assertEquals(newStart, ScheduleDefaultTime.movedEndMillis(oldStart, oldEnd, newStart));
    }

    @Test
    public void movedEndMillis_multiDaySchedule_preservesFullDuration() {
        long oldStart = utcMillis(2026, 5, 10, 9, 0);
        long oldEnd = utcMillis(2026, 5, 13, 18, 30);
        long newStart = utcMillis(2026, 5, 20, 11, 0);
        long expectedEnd = utcMillis(2026, 5, 23, 20, 30);

        long actualEnd = ScheduleDefaultTime.movedEndMillis(oldStart, oldEnd, newStart);

        assertEquals(expectedEnd, actualEnd);
        assertEquals(oldEnd - oldStart, actualEnd - newStart);
    }
}
