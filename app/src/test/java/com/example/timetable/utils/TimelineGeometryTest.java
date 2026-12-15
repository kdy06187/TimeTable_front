package com.example.timetable.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TimelineGeometryTest {

    @Test
    public void yOfMinute_withinDay_convertsMinutesProportionallyToPixels() {
        assertEquals(0, TimelineGeometry.yOfMinute(0, 60));
        assertEquals(60, TimelineGeometry.yOfMinute(60, 60));
        assertEquals(60, TimelineGeometry.yOfMinute(30, 120));
        assertEquals(90, TimelineGeometry.yOfMinute(90, 60));
        assertEquals(1440, TimelineGeometry.yOfMinute(1440, 60));
        assertEquals(2160, TimelineGeometry.yOfMinute(1440, 90));
    }

    @Test
    public void yOfMinute_outOfRange_clampsNegativeToZeroAndPastEndTo1440() {
        assertEquals(0, TimelineGeometry.yOfMinute(-1, 60));
        assertEquals(0, TimelineGeometry.yOfMinute(-120, 90));
        assertEquals(TimelineGeometry.yOfMinute(1440, 60), TimelineGeometry.yOfMinute(1500, 60));
        assertEquals(2160, TimelineGeometry.yOfMinute(1500, 90));
    }

    @Test
    public void columnLeft_threeColumns_dividesAreaByColumnRatioAndReachesRightEdge() {
        assertEquals(0, TimelineGeometry.columnLeft(300, 0, 3));
        assertEquals(100, TimelineGeometry.columnLeft(300, 1, 3));
        assertEquals(200, TimelineGeometry.columnLeft(300, 2, 3));
        assertEquals(300, TimelineGeometry.columnLeft(300, 3, 3));

        // 3으로 나누어떨어지지 않아도 마지막 열 오른쪽 끝(column == columnCount)은 영역 폭과 같다.
        assertEquals(0, TimelineGeometry.columnLeft(100, 0, 3));
        assertEquals(33, TimelineGeometry.columnLeft(100, 1, 3));
        assertEquals(66, TimelineGeometry.columnLeft(100, 2, 3));
        assertEquals(100, TimelineGeometry.columnLeft(100, 3, 3));
    }

    @Test
    public void columnLeft_nonPositiveColumnCount_returnsZero() {
        assertEquals(0, TimelineGeometry.columnLeft(300, 1, 0));
        assertEquals(0, TimelineGeometry.columnLeft(300, 1, -3));
    }

    @Test
    public void labelColumnWidth_whenTextWithPaddingIsSmallerThanMin_enforcesMinWidth() {
        assertEquals(56, TimelineGeometry.labelColumnWidth(20f, 8, 56));
        assertEquals(56, TimelineGeometry.labelColumnWidth(40f, 8, 56));
    }

    @Test
    public void labelColumnWidth_whenTextWithPaddingExceedsMin_ceilsTextWidthAndAddsBothPaddings() {
        assertEquals(65, TimelineGeometry.labelColumnWidth(48.1f, 8, 56));
        assertEquals(80, TimelineGeometry.labelColumnWidth(60f, 10, 56));
    }

    @Test
    public void titleMaxLines_clampsToOneOrTwoBasedOnAvailableHeight() {
        assertEquals(1, TimelineGeometry.titleMaxLines(0, 20));
        assertEquals(1, TimelineGeometry.titleMaxLines(-10, 20));
        assertEquals(1, TimelineGeometry.titleMaxLines(19, 20));
        assertEquals(1, TimelineGeometry.titleMaxLines(20, 20));
        assertEquals(1, TimelineGeometry.titleMaxLines(39, 20));
        assertEquals(2, TimelineGeometry.titleMaxLines(40, 20));
        assertEquals(2, TimelineGeometry.titleMaxLines(100, 20));
    }

    @Test
    public void titleMaxLines_nonPositiveLineHeight_returnsOne() {
        assertEquals(1, TimelineGeometry.titleMaxLines(100, 0));
        assertEquals(1, TimelineGeometry.titleMaxLines(100, -20));
    }

    @Test
    public void showsDetail_exactBoundaryAndAbove_returnsTrue() {
        assertTrue(TimelineGeometry.showsDetail(80, 40, 80, 40));
        assertTrue(TimelineGeometry.showsDetail(120, 60, 80, 40));
    }

    @Test
    public void showsDetail_belowWidthOrHeightThreshold_returnsFalse() {
        assertFalse(TimelineGeometry.showsDetail(79, 40, 80, 40));
        assertFalse(TimelineGeometry.showsDetail(80, 39, 80, 40));
        assertFalse(TimelineGeometry.showsDetail(79, 39, 80, 40));
    }
}
