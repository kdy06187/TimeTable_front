package com.example.timetable.utils;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CalendarBarLayoutTest {

    // --- layout ---

    @Test
    public void layout_whenSpanningYearEndInDecember_splitsIntoTwoWeeksWithSecondContinued() {
        // 2026-12-01은 화요일(col 2): 24일은 4줄 목(4), 27~31일은 5줄 일(0)~목(4)
        CalendarBarLayout.Result result = CalendarBarLayout.layout(
                2026, 12, "2026-12-24T09:00:00", "2027-01-02T18:00:00");

        assertFalse(result.isEmpty());
        assertEquals(24, result.firstDay);
        assertEquals(31, result.lastDay);
        assertEquals(2, result.segments.size());
        assertSegment(result.segments.get(0), 4, 4, 6, false);
        assertSegment(result.segments.get(1), 5, 0, 4, true);
    }

    @Test
    public void layout_whenSpanningYearEndInJanuary_clipsToFirstTwoDaysAndMarksContinued() {
        // 2027-01-01은 금요일(col 5): 1~2일은 1줄 금(5)~토(6)
        CalendarBarLayout.Result result = CalendarBarLayout.layout(
                2027, 1, "2026-12-24T09:00:00", "2027-01-02T18:00:00");

        assertFalse(result.isEmpty());
        assertEquals(1, result.firstDay);
        assertEquals(2, result.lastDay);
        assertEquals(1, result.segments.size());
        assertSegment(result.segments.get(0), 1, 5, 6, true);
    }

    @Test
    public void layout_whenScheduleDoesNotOverlapMonth_returnsEmptyResult() {
        CalendarBarLayout.Result beforeMonth = CalendarBarLayout.layout(
                2026, 11, "2026-12-24T09:00:00", "2027-01-02T18:00:00");
        CalendarBarLayout.Result afterMonth = CalendarBarLayout.layout(
                2027, 2, "2026-12-24T09:00:00", "2027-01-02T18:00:00");

        assertEmpty(beforeMonth);
        assertEmpty(afterMonth);
    }

    @Test
    public void layout_whenSpanningFirstThroughTwentiethInDecember_coversRowsOneThroughFourWithoutGaps() {
        CalendarBarLayout.Result result = CalendarBarLayout.layout(
                2026, 12, "2026-12-01T09:00:00", "2026-12-20T18:00:00");

        assertFalse(result.isEmpty());
        assertEquals(1, result.firstDay);
        assertEquals(20, result.lastDay);
        assertEquals(4, result.segments.size());
        assertSegment(result.segments.get(0), 1, 2, 6, false);
        assertSegment(result.segments.get(1), 2, 0, 6, true);
        assertSegment(result.segments.get(2), 3, 0, 6, true);
        assertSegment(result.segments.get(3), 4, 0, 0, true);
    }

    @Test
    public void layout_whenSingleDaySchedule_returnsSingleCellSegmentNotContinued() {
        CalendarBarLayout.Result withTime = CalendarBarLayout.layout(
                2026, 12, "2026-12-15T09:00:00", "2026-12-15T11:30:00");
        CalendarBarLayout.Result dateOnly = CalendarBarLayout.layout(
                2026, 12, "2026-12-15", "2026-12-15");

        assertFalse(withTime.isEmpty());
        assertEquals(15, withTime.firstDay);
        assertEquals(15, withTime.lastDay);
        assertEquals(1, withTime.segments.size());
        assertSegment(withTime.segments.get(0), 3, 2, 2, false);

        assertEquals(15, dateOnly.firstDay);
        assertEquals(15, dateOnly.lastDay);
        assertEquals(1, dateOnly.segments.size());
        assertSegment(dateOnly.segments.get(0), 3, 2, 2, false);
    }

    @Test
    public void layout_whenCrossingLeapDayInFebruary_includesTwentyNinthAsLastDay() {
        // 2028-02-01은 화요일(col 2): 28~29일은 5줄 월(1)~화(2)
        CalendarBarLayout.Result result = CalendarBarLayout.layout(
                2028, 2, "2028-02-28T10:00:00", "2028-03-01T15:00:00");

        assertFalse(result.isEmpty());
        assertEquals(28, result.firstDay);
        assertEquals(29, result.lastDay);
        assertEquals(1, result.segments.size());
        assertSegment(result.segments.get(0), 5, 1, 2, false);
    }

    @Test
    public void layout_whenEndDateIsBeforeStartDate_returnsEmptyResult() {
        assertEmpty(CalendarBarLayout.layout(2026, 12, "2026-12-20T09:00:00", "2026-12-10T09:00:00"));
        assertEmpty(CalendarBarLayout.layout(2026, 12, "2027-01-01T00:00:00", "2026-12-31T23:59:00"));
    }

    @Test
    public void layout_whenDateDoesNotExist_returnsEmptyResult() {
        assertEmpty(CalendarBarLayout.layout(2026, 2, "2026-02-30T09:00:00", "2026-03-02T10:00:00"));
        assertEmpty(CalendarBarLayout.layout(2026, 2, "2026-02-28T09:00:00", "2026-02-29T10:00:00"));
        assertEmpty(CalendarBarLayout.layout(2026, 4, "2026-04-30T09:00:00", "2026-04-31T10:00:00"));
        assertEmpty(CalendarBarLayout.layout(2026, 12, "2026-13-01T09:00:00", "2026-13-02T10:00:00"));
        assertEmpty(CalendarBarLayout.layout(2026, 1, "2026-00-10T09:00:00", "2026-01-10T10:00:00"));
    }

    @Test
    public void layout_whenDateStringIsNullShortOrMalformed_returnsEmptyResultWithoutThrowing() {
        assertEmpty(CalendarBarLayout.layout(2026, 12, null, "2026-12-15T10:00:00"));
        assertEmpty(CalendarBarLayout.layout(2026, 12, "2026-12-15T09:00:00", null));
        assertEmpty(CalendarBarLayout.layout(2026, 12, null, null));
        assertEmpty(CalendarBarLayout.layout(2026, 12, "", "2026-12-15"));
        assertEmpty(CalendarBarLayout.layout(2026, 12, "2026-12-1", "2026-12-15"));
        assertEmpty(CalendarBarLayout.layout(2026, 12, "2026-12-15", "2026"));
        assertEmpty(CalendarBarLayout.layout(2026, 12, "2026/12/15", "2026/12/16"));
        assertEmpty(CalendarBarLayout.layout(2026, 12, "not-a-date", "2026-12-15"));
    }

    @Test
    public void layout_whenMonthNeedsSixthRow_placesDayThirtyOneOnRowSix() {
        // 2026-05-01은 금요일(col 5): 30일은 5줄 토(6), 31일은 6줄 일(0)
        CalendarBarLayout.Result singleDay = CalendarBarLayout.layout(
                2026, 5, "2026-05-31T09:00:00", "2026-05-31T18:00:00");

        assertFalse(singleDay.isEmpty());
        assertEquals(31, singleDay.firstDay);
        assertEquals(31, singleDay.lastDay);
        assertEquals(1, singleDay.segments.size());
        assertSegment(singleDay.segments.get(0), 6, 0, 0, false);

        CalendarBarLayout.Result crossingIntoRowSix = CalendarBarLayout.layout(
                2026, 5, "2026-05-30T09:00:00", "2026-05-31T18:00:00");

        assertEquals(30, crossingIntoRowSix.firstDay);
        assertEquals(31, crossingIntoRowSix.lastDay);
        assertEquals(2, crossingIntoRowSix.segments.size());
        assertSegment(crossingIntoRowSix.segments.get(0), 5, 6, 6, false);
        assertSegment(crossingIntoRowSix.segments.get(1), 6, 0, 0, true);
    }

    @Test
    public void layout_whenScheduleCoversEntireMonthFromPreviousToNextMonth_coversAllRowsAndMarksFirstContinued() {
        CalendarBarLayout.Result fiveRowMonth = CalendarBarLayout.layout(
                2026, 12, "2026-11-25T00:00:00", "2027-01-05T23:59:00");

        assertFalse(fiveRowMonth.isEmpty());
        assertEquals(1, fiveRowMonth.firstDay);
        assertEquals(31, fiveRowMonth.lastDay);
        assertEquals(5, fiveRowMonth.segments.size());
        assertSegment(fiveRowMonth.segments.get(0), 1, 2, 6, true);
        assertSegment(fiveRowMonth.segments.get(1), 2, 0, 6, true);
        assertSegment(fiveRowMonth.segments.get(2), 3, 0, 6, true);
        assertSegment(fiveRowMonth.segments.get(3), 4, 0, 6, true);
        assertSegment(fiveRowMonth.segments.get(4), 5, 0, 4, true);

        CalendarBarLayout.Result sixRowMonth = CalendarBarLayout.layout(
                2026, 5, "2026-04-28T00:00:00", "2026-06-03T23:59:00");

        assertEquals(1, sixRowMonth.firstDay);
        assertEquals(31, sixRowMonth.lastDay);
        assertEquals(6, sixRowMonth.segments.size());
        assertSegment(sixRowMonth.segments.get(0), 1, 5, 6, true);
        assertSegment(sixRowMonth.segments.get(1), 2, 0, 6, true);
        assertSegment(sixRowMonth.segments.get(2), 3, 0, 6, true);
        assertSegment(sixRowMonth.segments.get(3), 4, 0, 6, true);
        assertSegment(sixRowMonth.segments.get(4), 5, 0, 6, true);
        assertSegment(sixRowMonth.segments.get(5), 6, 0, 0, true);
    }

    @Test
    public void layout_whenScheduleStartsOnFirstDayAndExtendsPastMonth_marksFirstSegmentNotContinued() {
        CalendarBarLayout.Result result = CalendarBarLayout.layout(
                2026, 12, "2026-12-01T00:00:00", "2027-01-05T23:59:00");

        assertEquals(1, result.firstDay);
        assertEquals(31, result.lastDay);
        assertEquals(5, result.segments.size());
        assertSegment(result.segments.get(0), 1, 2, 6, false);
        assertSegment(result.segments.get(1), 2, 0, 6, true);
        assertSegment(result.segments.get(2), 3, 0, 6, true);
        assertSegment(result.segments.get(3), 4, 0, 6, true);
        assertSegment(result.segments.get(4), 5, 0, 4, true);
    }

    // --- firstDayOffset / daysInMonth ---

    @Test
    public void firstDayOffset_forRepresentativeMonths_matchesRealCalendarWeekdays() {
        assertEquals(0, CalendarBarLayout.firstDayOffset(2026, 11)); // 일요일
        assertEquals(1, CalendarBarLayout.firstDayOffset(2026, 6));  // 월요일
        assertEquals(2, CalendarBarLayout.firstDayOffset(2026, 12)); // 화요일
        assertEquals(3, CalendarBarLayout.firstDayOffset(2026, 4));  // 수요일
        assertEquals(4, CalendarBarLayout.firstDayOffset(2026, 1));  // 목요일
        assertEquals(5, CalendarBarLayout.firstDayOffset(2026, 5));  // 금요일
        assertEquals(5, CalendarBarLayout.firstDayOffset(2027, 1));  // 금요일
        assertEquals(6, CalendarBarLayout.firstDayOffset(2026, 8));  // 토요일
        assertEquals(2, CalendarBarLayout.firstDayOffset(2028, 2));  // 화요일
    }

    @Test
    public void daysInMonth_forCommonAndLeapYears_returnsActualMonthLength() {
        assertEquals(31, CalendarBarLayout.daysInMonth(2026, 1));
        assertEquals(28, CalendarBarLayout.daysInMonth(2026, 2));
        assertEquals(29, CalendarBarLayout.daysInMonth(2028, 2));
        assertEquals(28, CalendarBarLayout.daysInMonth(2100, 2));
        assertEquals(29, CalendarBarLayout.daysInMonth(2000, 2));
        assertEquals(30, CalendarBarLayout.daysInMonth(2026, 4));
        assertEquals(31, CalendarBarLayout.daysInMonth(2026, 12));
    }

    // --- cellOf ---

    @Test
    public void cellOf_withMidMonthDate_returnsExpectedRowAndColumn() {
        // 2026-12-01은 화요일(col 2): 14일은 3줄 월요일(col 1)
        assertArrayEquals(new int[]{3, 1}, CalendarBarLayout.cellOf(2026, 12, 14));
    }

    @Test
    public void cellOf_withFirstAndLastDayBoundaries_returnsExpectedPositions() {
        assertArrayEquals(new int[]{1, 2}, CalendarBarLayout.cellOf(2026, 12, 1));
        assertArrayEquals(new int[]{5, 4}, CalendarBarLayout.cellOf(2026, 12, 31));
        assertArrayEquals(new int[]{1, 0}, CalendarBarLayout.cellOf(2026, 11, 1));
        assertArrayEquals(new int[]{1, 6}, CalendarBarLayout.cellOf(2026, 11, 7));
        assertArrayEquals(new int[]{2, 0}, CalendarBarLayout.cellOf(2026, 11, 8));
        assertArrayEquals(new int[]{5, 2}, CalendarBarLayout.cellOf(2028, 2, 29));
    }

    @Test
    public void cellOf_whenMonthNeedsSixthRow_placesDayThirtyOneOnRowSixColumnZero() {
        // 2026-05-01은 금요일(col 5): 31일은 6줄 일요일(col 0)
        assertArrayEquals(new int[]{6, 0}, CalendarBarLayout.cellOf(2026, 5, 31));
    }

    @Test(expected = IllegalArgumentException.class)
    public void cellOf_withDayZero_throwsIllegalArgumentException() {
        CalendarBarLayout.cellOf(2026, 12, 0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void cellOf_withNegativeDay_throwsIllegalArgumentException() {
        CalendarBarLayout.cellOf(2026, 12, -1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void cellOf_withDayThirtyTwo_throwsIllegalArgumentException() {
        CalendarBarLayout.cellOf(2026, 12, 32);
    }

    @Test(expected = IllegalArgumentException.class)
    public void cellOf_withCommonYearFebruaryTwentyNinth_throwsIllegalArgumentException() {
        CalendarBarLayout.cellOf(2026, 2, 29);
    }

    @Test(expected = IllegalArgumentException.class)
    public void cellOf_withAprilThirtyFirst_throwsIllegalArgumentException() {
        CalendarBarLayout.cellOf(2026, 4, 31);
    }

    // --- midnight end rule ---

    @Test
    public void layout_whenEndingAtNextDayMidnight_excludesNextDayCell() {
        // 2026-12-24는 4줄 목(4)
        CalendarBarLayout.Result withSeconds = CalendarBarLayout.layout(
                2026, 12, "2026-12-24T10:00:00", "2026-12-25T00:00:00");
        CalendarBarLayout.Result withoutSeconds = CalendarBarLayout.layout(
                2026, 12, "2026-12-24T10:00", "2026-12-25T00:00");

        assertFalse(withSeconds.isEmpty());
        assertEquals(24, withSeconds.firstDay);
        assertEquals(24, withSeconds.lastDay);
        assertEquals(1, withSeconds.segments.size());
        assertSegment(withSeconds.segments.get(0), 4, 4, 4, false);

        assertEquals(24, withoutSeconds.firstDay);
        assertEquals(24, withoutSeconds.lastDay);
        assertEquals(1, withoutSeconds.segments.size());
        assertSegment(withoutSeconds.segments.get(0), 4, 4, 4, false);
    }

    @Test
    public void layout_whenEndingAtNextDayMidnightWithSeconds_excludesNextDayCell() {
        CalendarBarLayout.Result result = CalendarBarLayout.layout(
                2026, 12, "2026-12-24T10:00:00", "2026-12-25T00:00:30");

        assertFalse(result.isEmpty());
        assertEquals(24, result.firstDay);
        assertEquals(24, result.lastDay);
        assertEquals(1, result.segments.size());
        assertSegment(result.segments.get(0), 4, 4, 4, false);
    }

    @Test
    public void layout_whenSameDayZeroToZeroMidnight_keepsSingleDayCell() {
        CalendarBarLayout.Result result = CalendarBarLayout.layout(
                2026, 12, "2026-12-24T00:00:00", "2026-12-24T00:00:00");

        assertFalse(result.isEmpty());
        assertEquals(24, result.firstDay);
        assertEquals(24, result.lastDay);
        assertEquals(1, result.segments.size());
        assertSegment(result.segments.get(0), 4, 4, 4, false);
    }

    @Test
    public void layout_whenEndingAtOneMinutePastNextDayMidnight_includesNextDayCell() {
        CalendarBarLayout.Result result = CalendarBarLayout.layout(
                2026, 12, "2026-12-24T10:00:00", "2026-12-25T00:01:00");

        assertFalse(result.isEmpty());
        assertEquals(24, result.firstDay);
        assertEquals(25, result.lastDay);
        assertEquals(1, result.segments.size());
        assertSegment(result.segments.get(0), 4, 4, 5, false);
    }

    @Test
    public void layout_whenEndingAtNextYearMidnight_excludesJanuaryFirst() {
        CalendarBarLayout.Result december = CalendarBarLayout.layout(
                2026, 12, "2026-12-31T10:00:00", "2027-01-01T00:00:00");
        CalendarBarLayout.Result january = CalendarBarLayout.layout(
                2027, 1, "2026-12-31T10:00:00", "2027-01-01T00:00:00");

        assertFalse(december.isEmpty());
        assertEquals(31, december.firstDay);
        assertEquals(31, december.lastDay);
        assertEquals(1, december.segments.size());
        assertSegment(december.segments.get(0), 5, 4, 4, false);
        assertEmpty(january);
    }

    private static void assertSegment(
            CalendarBarLayout.Segment actual, int row, int startCol, int endCol, boolean continued) {
        assertEquals("row", row, actual.row);
        assertEquals("startCol", startCol, actual.startCol);
        assertEquals("endCol", endCol, actual.endCol);
        assertEquals("continued", continued, actual.continued);
    }

    private static void assertEmpty(CalendarBarLayout.Result result) {
        assertTrue(result.isEmpty());
        assertTrue(result.segments.isEmpty());
        assertEquals(0, result.firstDay);
        assertEquals(0, result.lastDay);
    }
}
