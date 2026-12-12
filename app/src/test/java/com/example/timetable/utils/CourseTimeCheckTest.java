package com.example.timetable.utils;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CourseTimeCheckTest {

    @Test
    public void isMissingTimes_offlineCourseWithMultipleTimes_returnsFalse() {
        assertFalse(CourseTimeCheck.isMissingTimes(false, 2));
        assertFalse(CourseTimeCheck.isMissingTimes(false, 5));
    }

    @Test
    public void isMissingTimes_onlineCourseWithZeroOrMoreTimes_returnsFalse() {
        assertFalse(CourseTimeCheck.isMissingTimes(true, 0));
        assertFalse(CourseTimeCheck.isMissingTimes(true, 1));
        assertFalse(CourseTimeCheck.isMissingTimes(true, 3));
    }

    @Test
    public void isMissingTimes_offlineCourseBoundaryZeroAndOne_rejectsZeroAllowsOne() {
        assertTrue(CourseTimeCheck.isMissingTimes(false, 0));
        assertFalse(CourseTimeCheck.isMissingTimes(false, 1));
    }

    @Test
    public void isMissingTimes_negativeTimeCount_rejectsOfflineAndAllowsOnline() {
        assertTrue(CourseTimeCheck.isMissingTimes(false, -1));
        assertTrue(CourseTimeCheck.isMissingTimes(false, Integer.MIN_VALUE));
        assertFalse(CourseTimeCheck.isMissingTimes(true, -1));
    }

    @Test
    public void isEndBeforeStart_endAfterStart_returnsFalse() {
        assertFalse(CourseTimeCheck.isEndBeforeStart(1, 3));
        assertFalse(CourseTimeCheck.isEndBeforeStart(2, 5));
    }

    @Test
    public void isEndBeforeStart_endBeforeStart_returnsTrue() {
        assertTrue(CourseTimeCheck.isEndBeforeStart(4, 1));
        assertTrue(CourseTimeCheck.isEndBeforeStart(6, 3));
    }

    @Test
    public void isEndBeforeStart_boundarySameAndAdjacentPeriods_allowsSameOrLaterRejectsEarlier() {
        assertFalse(CourseTimeCheck.isEndBeforeStart(1, 1));
        assertFalse(CourseTimeCheck.isEndBeforeStart(5, 5));
        assertFalse(CourseTimeCheck.isEndBeforeStart(1, 2));
        assertTrue(CourseTimeCheck.isEndBeforeStart(2, 1));
    }

    @Test
    public void isEndBeforeStart_nonPositiveInvalidPeriods_comparesNumericOrder() {
        assertTrue(CourseTimeCheck.isEndBeforeStart(1, 0));
        assertTrue(CourseTimeCheck.isEndBeforeStart(0, -1));
        assertFalse(CourseTimeCheck.isEndBeforeStart(0, 0));
        assertFalse(CourseTimeCheck.isEndBeforeStart(-2, -1));
    }
}
