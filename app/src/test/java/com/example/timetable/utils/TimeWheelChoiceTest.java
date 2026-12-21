package com.example.timetable.utils;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TimeWheelChoiceTest {

    private static boolean contains(int[] values, int target) {
        for (int value : values) {
            if (value == target) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void hourOfDay_am12Pm12Pm11_mapsToExpected24HourValues() {
        assertEquals(0, TimeWheelChoice.hourOfDay(0, 0));
        assertEquals(12, TimeWheelChoice.hourOfDay(1, 0));
        assertEquals(23, TimeWheelChoice.hourOfDay(1, 11));
    }

    @Test
    public void hourOfDay_all24HoursRoundTripWithHalfOfAndHourIndexOf_returnsOriginalHour() {
        for (int hourOfDay = 0; hourOfDay < 24; hourOfDay++) {
            int half = TimeWheelChoice.halfOf(hourOfDay);
            int hourIndex = TimeWheelChoice.hourIndexOf(hourOfDay);

            assertEquals(hourOfDay < 12 ? 0 : 1, half);
            assertEquals(hourOfDay % 12, hourIndex);
            assertEquals(hourOfDay, TimeWheelChoice.hourOfDay(half, hourIndex));
        }
    }

    @Test
    public void hourLabels_returns12Through11InOrder() {
        String[] labels = TimeWheelChoice.hourLabels();

        assertEquals(12, labels.length);
        assertArrayEquals(
                new String[]{"12", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11"},
                labels
        );
    }

    @Test
    public void minuteChoices_fiveMinuteMultiples_returnsStandard12Choices() {
        int[] expected = new int[]{0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55};

        assertArrayEquals(expected, TimeWheelChoice.minuteChoices(0));
        assertArrayEquals(expected, TimeWheelChoice.minuteChoices(5));
        assertArrayEquals(expected, TimeWheelChoice.minuteChoices(55));
    }

    @Test
    public void minuteChoices_minute22_insertsBetween20And25() {
        int[] actual = TimeWheelChoice.minuteChoices(22);

        assertEquals(13, actual.length);
        assertArrayEquals(
                new int[]{0, 5, 10, 15, 20, 22, 25, 30, 35, 40, 45, 50, 55},
                actual
        );
    }

    @Test
    public void minuteChoices_minute1_insertsRightAfterZero() {
        int[] actual = TimeWheelChoice.minuteChoices(1);

        assertEquals(13, actual.length);
        assertArrayEquals(
                new int[]{0, 1, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55},
                actual
        );
    }

    @Test
    public void minuteChoices_minute59_appendsAtEnd() {
        int[] actual = TimeWheelChoice.minuteChoices(59);

        assertEquals(13, actual.length);
        assertArrayEquals(
                new int[]{0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 59},
                actual
        );
    }

    @Test
    public void minuteChoices_allMinutes0To59_strictlyAscendingWithoutDuplicatesAndContainsCurrent() {
        for (int minute = 0; minute < 60; minute++) {
            int[] choices = TimeWheelChoice.minuteChoices(minute);

            assertEquals(minute % 5 == 0 ? 12 : 13, choices.length);
            assertTrue(contains(choices, minute));
            for (int i = 1; i < choices.length; i++) {
                assertTrue(choices[i - 1] < choices[i]);
            }
        }
    }
}
