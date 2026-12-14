package com.example.timetable.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CalendarDateTest {

    // --- constructor ---

    @Test
    public void constructor_withValidDate_storesYearMonthAndDay() {
        CalendarDate date = new CalendarDate(2026, 3, 2);
        CalendarDate yearStart = new CalendarDate(2026, 1, 1);
        CalendarDate yearEnd = new CalendarDate(2026, 12, 31);

        assertEquals(2026, date.getYear());
        assertEquals(3, date.getMonth());
        assertEquals(2, date.getDay());
        assertEquals(1, yearStart.getMonth());
        assertEquals(1, yearStart.getDay());
        assertEquals(12, yearEnd.getMonth());
        assertEquals(31, yearEnd.getDay());
    }

    @Test
    public void constructor_withLeapYearFebruaryTwentyNinth_succeeds() {
        CalendarDate leap2028 = new CalendarDate(2028, 2, 29);
        CalendarDate leap2000 = new CalendarDate(2000, 2, 29);

        assertEquals(2028, leap2028.getYear());
        assertEquals(2, leap2028.getMonth());
        assertEquals(29, leap2028.getDay());
        assertEquals(2000, leap2000.getYear());
        assertEquals(2, leap2000.getMonth());
        assertEquals(29, leap2000.getDay());
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_withCommonYearFebruaryTwentyNinth_throwsIllegalArgumentException() {
        new CalendarDate(2026, 2, 29);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_withCenturyNonLeapYearFebruaryTwentyNinth_throwsIllegalArgumentException() {
        new CalendarDate(2100, 2, 29);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_withFebruaryThirtieth_throwsIllegalArgumentException() {
        new CalendarDate(2026, 2, 30);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_withMonthThirteen_throwsIllegalArgumentException() {
        new CalendarDate(2026, 13, 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_withMonthZero_throwsIllegalArgumentException() {
        new CalendarDate(2026, 0, 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_withDayZero_throwsIllegalArgumentException() {
        new CalendarDate(2026, 3, 0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_withAprilThirtyFirst_throwsIllegalArgumentException() {
        new CalendarDate(2026, 4, 31);
    }

    // --- parse ---

    @Test
    public void parse_withDateOnlyString_returnsCalendarDate() {
        assertEquals(new CalendarDate(2026, 3, 2), CalendarDate.parse("2026-03-02"));
        assertEquals(new CalendarDate(2028, 2, 29), CalendarDate.parse("2028-02-29"));
    }

    @Test
    public void parse_withTimestampString_readsFirstTenCharactersOnly() {
        assertEquals(new CalendarDate(2026, 3, 2), CalendarDate.parse("2026-03-02T10:00:00"));
        assertEquals(new CalendarDate(2026, 12, 31), CalendarDate.parse("2026-12-31 23:59:59+09:00"));
    }

    @Test
    public void parse_withNullShortOrMalformedString_returnsNull() {
        assertNull(CalendarDate.parse(null));
        assertNull(CalendarDate.parse(""));
        assertNull(CalendarDate.parse("2026-3-2"));
        assertNull(CalendarDate.parse("2026-03-0"));
        assertNull(CalendarDate.parse("2026/03/02"));
        assertNull(CalendarDate.parse("not-a-date"));
        assertNull(CalendarDate.parse("2026-03-ab"));
    }

    @Test
    public void parse_withNonExistentDate_returnsNull() {
        assertNull(CalendarDate.parse("2026-02-29"));
        assertNull(CalendarDate.parse("2026-02-30"));
        assertNull(CalendarDate.parse("2026-13-01"));
        assertNull(CalendarDate.parse("2026-00-10"));
        assertNull(CalendarDate.parse("2026-03-00"));
        assertNull(CalendarDate.parse("2026-04-31"));
    }

    // --- plusDays ---

    @Test
    public void plusDays_withinSameMonth_returnsNewDateWithoutMutatingOriginal() {
        CalendarDate original = new CalendarDate(2026, 3, 2);

        assertEquals(new CalendarDate(2026, 3, 7), original.plusDays(5));
        assertEquals(new CalendarDate(2026, 3, 2), original.plusDays(0));
        assertEquals(new CalendarDate(2026, 3, 2), original);
    }

    @Test
    public void plusDays_acrossYearEnd_advancesToNextYearJanuaryFirst() {
        assertEquals(new CalendarDate(2027, 1, 1), new CalendarDate(2026, 12, 31).plusDays(1));
    }

    @Test
    public void plusDays_acrossEndOfFebruaryInCommonAndLeapYear_handlesMonthTransition() {
        assertEquals(new CalendarDate(2026, 3, 1), new CalendarDate(2026, 2, 28).plusDays(1));
        assertEquals(new CalendarDate(2028, 2, 29), new CalendarDate(2028, 2, 28).plusDays(1));
        assertEquals(new CalendarDate(2028, 3, 1), new CalendarDate(2028, 2, 29).plusDays(1));
    }

    @Test
    public void plusDays_withNegativeDays_movesBackwardAcrossMonthAndYearBoundaries() {
        assertEquals(new CalendarDate(2026, 3, 7), new CalendarDate(2026, 3, 10).plusDays(-3));
        assertEquals(new CalendarDate(2025, 12, 31), new CalendarDate(2026, 1, 1).plusDays(-1));
        assertEquals(new CalendarDate(2026, 2, 28), new CalendarDate(2026, 3, 1).plusDays(-1));
        assertEquals(new CalendarDate(2028, 2, 29), new CalendarDate(2028, 3, 1).plusDays(-1));
    }

    // --- dayOfWeekMondayZero ---

    @Test
    public void dayOfWeekMondayZero_forFullWeekMondayThroughSunday_returnsZeroThroughSix() {
        // 2026-12-14(월) ~ 2026-12-20(일)
        assertEquals(0, new CalendarDate(2026, 12, 14).dayOfWeekMondayZero());
        assertEquals(1, new CalendarDate(2026, 12, 15).dayOfWeekMondayZero());
        assertEquals(2, new CalendarDate(2026, 12, 16).dayOfWeekMondayZero());
        assertEquals(3, new CalendarDate(2026, 12, 17).dayOfWeekMondayZero());
        assertEquals(4, new CalendarDate(2026, 12, 18).dayOfWeekMondayZero());
        assertEquals(5, new CalendarDate(2026, 12, 19).dayOfWeekMondayZero());
        assertEquals(6, new CalendarDate(2026, 12, 20).dayOfWeekMondayZero());
        assertEquals(1, new CalendarDate(2028, 2, 29).dayOfWeekMondayZero());
    }

    // --- format ---

    @Test
    public void format_padsMonthAndDayToTwoDigits() {
        assertEquals("2026-03-02", new CalendarDate(2026, 3, 2).format());
        assertEquals("2026-12-31", new CalendarDate(2026, 12, 31).format());
        assertEquals("2026-01-09", new CalendarDate(2026, 1, 9).toString());
    }

    // --- compareTo / equals / hashCode ---

    @Test
    public void compareToEqualsAndHashCode_forSameDate_areConsistent() {
        CalendarDate first = new CalendarDate(2026, 3, 2);
        CalendarDate second = new CalendarDate(2026, 3, 2);

        assertTrue(first.equals(first));
        assertEquals(first, second);
        assertEquals(second, first);
        assertEquals(first.hashCode(), second.hashCode());
        assertEquals(0, first.compareTo(second));
        assertEquals(0, second.compareTo(first));
    }

    @Test
    public void compareToAndEquals_forDifferentDates_ordersByYearMonthAndDay() {
        CalendarDate earlierYear = new CalendarDate(2025, 12, 31);
        CalendarDate yearStart = new CalendarDate(2026, 1, 1);
        CalendarDate febEnd = new CalendarDate(2026, 2, 28);
        CalendarDate marFirst = new CalendarDate(2026, 3, 1);
        CalendarDate marSecond = new CalendarDate(2026, 3, 2);

        assertTrue(earlierYear.compareTo(yearStart) < 0);
        assertTrue(yearStart.compareTo(earlierYear) > 0);
        assertNotEquals(earlierYear, yearStart);

        assertTrue(febEnd.compareTo(marFirst) < 0);
        assertTrue(marFirst.compareTo(febEnd) > 0);
        assertNotEquals(febEnd, marFirst);

        assertTrue(marFirst.compareTo(marSecond) < 0);
        assertTrue(marSecond.compareTo(marFirst) > 0);
        assertNotEquals(marFirst, marSecond);
    }

    @Test
    public void equals_withNullOrDifferentType_returnsFalse() {
        CalendarDate date = new CalendarDate(2026, 3, 2);

        assertFalse(date.equals(null));
        assertFalse(date.equals("2026-03-02"));
    }

    @Test(expected = NullPointerException.class)
    public void compareTo_withNull_throwsNullPointerException() {
        new CalendarDate(2026, 3, 2).compareTo(null);
    }
}
