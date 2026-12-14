package com.example.timetable.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class CalendarMonthTest {

    @Test
    public void constructor_withValidMonthBoundaries_storesYearAndMonth() {
        CalendarMonth january = new CalendarMonth(2026, 1);
        CalendarMonth december = new CalendarMonth(2026, 12);

        assertEquals(2026, january.getYear());
        assertEquals(1, january.getMonth());
        assertEquals(2026, december.getYear());
        assertEquals(12, december.getMonth());
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_withMonthZero_throwsIllegalArgumentException() {
        new CalendarMonth(2026, 0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_withMonthThirteen_throwsIllegalArgumentException() {
        new CalendarMonth(2026, 13);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_withNegativeMonth_throwsIllegalArgumentException() {
        new CalendarMonth(2026, -1);
    }

    @Test
    public void next_withinSameYear_advancesByOneMonthWithoutMutatingOriginal() {
        CalendarMonth original = new CalendarMonth(2026, 5);

        CalendarMonth next = original.next();

        assertEquals(new CalendarMonth(2026, 6), next);
        assertEquals(new CalendarMonth(2026, 5), original);
    }

    @Test
    public void previous_withinSameYear_movesBackByOneMonthWithoutMutatingOriginal() {
        CalendarMonth original = new CalendarMonth(2026, 5);

        CalendarMonth previous = original.previous();

        assertEquals(new CalendarMonth(2026, 4), previous);
        assertEquals(new CalendarMonth(2026, 5), original);
    }

    @Test
    public void next_fromDecember_movesToJanuaryOfNextYear() {
        CalendarMonth december = new CalendarMonth(2026, 12);

        assertEquals(new CalendarMonth(2027, 1), december.next());
    }

    @Test
    public void previous_fromJanuary_movesToDecemberOfPreviousYear() {
        CalendarMonth january = new CalendarMonth(2026, 1);

        assertEquals(new CalendarMonth(2025, 12), january.previous());
    }

    @Test
    public void next_fromJanuaryToMarch_movesMonthByMonthWithoutSkippingFebruary() {
        CalendarMonth january = new CalendarMonth(2026, 1);

        CalendarMonth february = january.next();
        CalendarMonth march = february.next();

        assertEquals(new CalendarMonth(2026, 2), february);
        assertEquals(new CalendarMonth(2026, 3), march);
    }

    @Test
    public void plusMonths_withPositiveDelta_advancesExpectedMonths() {
        CalendarMonth start = new CalendarMonth(2026, 3);

        assertEquals(new CalendarMonth(2026, 7), start.plusMonths(4));
    }

    @Test
    public void plusMonths_withNegativeDelta_movesBackExpectedMonths() {
        CalendarMonth start = new CalendarMonth(2026, 8);

        assertEquals(new CalendarMonth(2026, 3), start.plusMonths(-5));
    }

    @Test
    public void plusMonths_withZero_returnsEqualMonth() {
        CalendarMonth start = new CalendarMonth(2026, 10);

        assertEquals(new CalendarMonth(2026, 10), start.plusMonths(0));
    }

    @Test
    public void plusMonths_acrossMultipleYearsForward_calculatesYearAndMonthAccurately() {
        CalendarMonth start = new CalendarMonth(2026, 5);

        assertEquals(new CalendarMonth(2028, 6), start.plusMonths(25));
        assertEquals(new CalendarMonth(2029, 1), new CalendarMonth(2026, 12).plusMonths(25));
    }

    @Test
    public void plusMonths_acrossMultipleYearsBackward_calculatesYearAndMonthAccurately() {
        CalendarMonth start = new CalendarMonth(2026, 5);

        assertEquals(new CalendarMonth(2024, 4), start.plusMonths(-25));
        assertEquals(new CalendarMonth(2024, 12), new CalendarMonth(2026, 1).plusMonths(-13));
    }

    @Test
    public void equalsAndHashCode_sameYearAndMonth_areEqualWithSameHashCode() {
        CalendarMonth first = new CalendarMonth(2026, 9);
        CalendarMonth second = new CalendarMonth(2026, 9);

        assertTrue(first.equals(first));
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    public void equals_withDifferentYearOrMonthOrInvalidObject_returnsFalse() {
        CalendarMonth base = new CalendarMonth(2026, 9);

        assertNotEquals(base, new CalendarMonth(2025, 9));
        assertNotEquals(base, new CalendarMonth(2026, 10));
        assertFalse(base.equals(null));
        assertFalse(base.equals("2026-9"));
    }

    @Test
    public void contains_withDateInsideMonth_returnsTrue() {
        CalendarMonth december = new CalendarMonth(2026, 12);

        assertTrue(december.contains(new CalendarDate(2026, 12, 14)));
    }

    @Test
    public void contains_withFirstAndLastDayOfMonth_returnsTrue() {
        CalendarMonth december = new CalendarMonth(2026, 12);
        CalendarMonth leapFebruary = new CalendarMonth(2028, 2);

        assertTrue(december.contains(new CalendarDate(2026, 12, 1)));
        assertTrue(december.contains(new CalendarDate(2026, 12, 31)));
        assertTrue(leapFebruary.contains(new CalendarDate(2028, 2, 1)));
        assertTrue(leapFebruary.contains(new CalendarDate(2028, 2, 29)));
    }

    @Test
    public void contains_withPreviousOrNextMonthDate_returnsFalse() {
        CalendarMonth december = new CalendarMonth(2026, 12);
        CalendarMonth january = new CalendarMonth(2026, 1);

        assertFalse(december.contains(new CalendarDate(2026, 11, 30)));
        assertFalse(december.contains(new CalendarDate(2027, 1, 1)));
        assertFalse(january.contains(new CalendarDate(2025, 12, 31)));
        assertFalse(december.contains(new CalendarDate(2025, 12, 14)));
    }

    @Test
    public void contains_withNullDate_returnsFalse() {
        CalendarMonth december = new CalendarMonth(2026, 12);

        assertFalse(december.contains(null));
    }
}
