package com.example.timetable.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CalendarCellHeightTest {

    private static final float[] DENSITIES = {0.75f, 1f, 1.5f, 2f, 2.625f, 3f, 3.5f};
    private static final float BAR_TOP_DP = 30f;
    private static final int MIN_BAR_HEIGHT_DP = 15;
    private static final int MAX_BAR_HEIGHT_DP = 24;
    private static final float BAR_SPACING_DP = 3f;
    private static final float BOTTOM_GAP_DP = 2f;

    @Test
    public void minCellHeight_returnsExactIntegerWhenSumHasNoFraction() {
        // 30 + 15*2 + 3 + 2 = 65
        assertEquals(65, CalendarBarLayout.minCellHeight(30f, 15f, 3f, 2f));
        // 60 + 36*2 + 6 + 4 = 142
        assertEquals(142, CalendarBarLayout.minCellHeight(60f, 36f, 6f, 4f));
        // 소수 입력이라도 합이 정수로 떨어지면 올리지 않는다: 30.5 + 15.25*2 + 3.5 + 2.5 = 67.0
        assertEquals(67, CalendarBarLayout.minCellHeight(30.5f, 15.25f, 3.5f, 2.5f));
        // 아래 여백이 0일 때: 30 + 20*2 + 3 + 0 = 73
        assertEquals(73, CalendarBarLayout.minCellHeight(30f, 20f, 3f, 0f));
    }

    @Test
    public void minCellHeight_roundsUpAnyFractionalPixel() {
        // 아주 작은 소수가 남아도 반올림이나 버림이 아니라 올림한다: 30 + 15*2 + 3 + 2.01 = 65.01
        assertEquals(66, CalendarBarLayout.minCellHeight(30f, 15f, 3f, 2.01f));
        // 30 + 15.125*2 + 3 + 2 = 65.25
        assertEquals(66, CalendarBarLayout.minCellHeight(30f, 15.125f, 3f, 2f));
        // 45 + 22.5*2 + 4.5 + 3 = 97.5
        assertEquals(98, CalendarBarLayout.minCellHeight(45f, 22.5f, 4.5f, 3f));
        // 22.5 + 11.25*2 + 2.25 + 1.5 = 48.75
        assertEquals(49, CalendarBarLayout.minCellHeight(22.5f, 11.25f, 2.25f, 1.5f));
        // 78.75 + 39.375*2 + 7.875 + 5.25 = 170.625
        assertEquals(171, CalendarBarLayout.minCellHeight(78.75f, 39.375f, 7.875f, 5.25f));
    }

    @Test
    public void minCellHeight_alwaysFitsAtLeastTwoLevelsAcrossDensitiesAndBarHeights() {
        for (float density : DENSITIES) {
            float barTop = BAR_TOP_DP * density;
            float barSpacing = BAR_SPACING_DP * density;
            float bottomGap = BOTTOM_GAP_DP * density;

            for (int barHeightDp = MIN_BAR_HEIGHT_DP; barHeightDp <= MAX_BAR_HEIGHT_DP; barHeightDp++) {
                float barHeight = barHeightDp * density;
                int cellHeight = CalendarBarLayout.minCellHeight(barTop, barHeight, barSpacing, bottomGap);
                int levels = CalendarBarLayout.maxLevels(cellHeight, barTop, barHeight, barSpacing);

                assertTrue("density=" + density + ", barHeightDp=" + barHeightDp + ", levels=" + levels,
                        levels >= 2);
            }
        }
    }

    @Test
    public void minCellHeight_accommodatesSecondBarBottomPlusBottomGapWithinCell() {
        for (float density : DENSITIES) {
            float barTop = BAR_TOP_DP * density;
            float barSpacing = BAR_SPACING_DP * density;
            float bottomGap = BOTTOM_GAP_DP * density;

            for (int barHeightDp = MIN_BAR_HEIGHT_DP; barHeightDp <= MAX_BAR_HEIGHT_DP; barHeightDp++) {
                float barHeight = barHeightDp * density;
                int cellHeight = CalendarBarLayout.minCellHeight(barTop, barHeight, barSpacing, bottomGap);
                float firstBarBottom = barTop + barHeight;
                float secondBarTop = firstBarBottom + barSpacing;
                float secondBarBottom = secondBarTop + barHeight;

                assertTrue("density=" + density + ", barHeightDp=" + barHeightDp,
                        secondBarBottom + bottomGap <= cellHeight);
            }
        }
    }

    @Test
    public void minCellHeight_dropsToOneLevelWhenReducedByOnePixelWithZeroBottomGap() {
        int fractionalCellHeight = CalendarBarLayout.minCellHeight(30f, 16.005f, 3f, 0f);
        assertEquals(66, fractionalCellHeight);
        assertEquals(2, CalendarBarLayout.maxLevels(fractionalCellHeight, 30f, 16.005f, 3f));
        assertEquals(1, CalendarBarLayout.maxLevels(fractionalCellHeight - 1, 30f, 16.005f, 3f));

        for (float density : DENSITIES) {
            float barTop = BAR_TOP_DP * density;
            float barSpacing = BAR_SPACING_DP * density;

            for (int barHeightDp = MIN_BAR_HEIGHT_DP; barHeightDp <= MAX_BAR_HEIGHT_DP; barHeightDp++) {
                float barHeight = barHeightDp * density;
                int cellHeight = CalendarBarLayout.minCellHeight(barTop, barHeight, barSpacing, 0f);

                assertEquals("density=" + density + ", barHeightDp=" + barHeightDp,
                        2, CalendarBarLayout.maxLevels(cellHeight, barTop, barHeight, barSpacing));
                assertEquals("density=" + density + ", barHeightDp=" + barHeightDp,
                        1, CalendarBarLayout.maxLevels(cellHeight - 1, barTop, barHeight, barSpacing));
            }
        }
    }
}
