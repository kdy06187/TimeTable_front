package com.example.timetable.utils;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ColorPaletteTest {

    // 색 번호 1~8만 유효하고 0과 범위 밖 값은 유효하지 않다.
    @Test
    public void isValid_acceptsOneThroughEightAndRejectsOthers() {
        assertFalse(ColorPalette.isValid(-1));
        assertFalse(ColorPalette.isValid(ColorPalette.NONE));
        for (int n = 1; n <= ColorPalette.SIZE; n++) {
            assertTrue(ColorPalette.isValid(n));
        }
        assertFalse(ColorPalette.isValid(ColorPalette.SIZE + 1));
    }

    // 사용 중인 색이 없거나 목록이 null이면 첫 번째 색(1)을 고른다.
    @Test
    public void pickForCourse_returnsOneWhenNothingUsed() {
        assertEquals(1, ColorPalette.pickForCourse(Collections.<Integer>emptyList()));
        assertEquals(1, ColorPalette.pickForCourse(null));
    }

    // 1번과 2번 색을 쓰고 있으면 다음 빈 색인 3번을 고른다.
    @Test
    public void pickForCourse_returnsThreeWhenOneAndTwoUsed() {
        assertEquals(3, ColorPalette.pickForCourse(Arrays.asList(1, 2)));
    }

    // 1번과 3번 색을 쓰고 있으면 비어 있는 2번을 먼저 고른다.
    @Test
    public void pickForCourse_picksUnusedGapBeforeHigherNumbers() {
        assertEquals(2, ColorPalette.pickForCourse(Arrays.asList(1, 3)));
    }

    // 8개 색을 모두 쓰고 있으면 가장 적게 쓴 번호 중 가장 작은 번호를 고른다.
    @Test
    public void pickForCourse_picksSmallestAmongLeastUsedWhenAllEightUsed() {
        List<Integer> allOnce = Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8);
        assertEquals(1, ColorPalette.pickForCourse(allOnce));

        List<Integer> someTwice = Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 1, 2, 4);
        assertEquals(3, ColorPalette.pickForCourse(someTwice));
    }

    // 색 없음(0), null, 범위 밖 값이 목록에 섞여 있어도 안전하게 무시하고 고른다.
    @Test
    public void pickForCourse_ignoresNoneNullAndOutOfRangeValues() {
        List<Integer> onlyInvalid = Arrays.asList(ColorPalette.NONE, null, -3, 9, 100);
        assertEquals(1, ColorPalette.pickForCourse(onlyInvalid));

        List<Integer> mixed = Arrays.asList(ColorPalette.NONE, 1, null, -1, 2, 9, ColorPalette.NONE);
        assertEquals(3, ColorPalette.pickForCourse(mixed));
    }

    // 같은 학기 과목 여러 개에 차례로 색을 배정하면 서로 다른 색이 배정된다.
    @Test
    public void pickForCourse_assignsDistinctColorsToMultipleCoursesInSameSemester() {
        List<Integer> used = new ArrayList<>();
        Set<Integer> unique = new HashSet<>();

        for (int i = 0; i < ColorPalette.SIZE; i++) {
            int picked = ColorPalette.pickForCourse(used);
            assertTrue(ColorPalette.isValid(picked));
            assertTrue(unique.add(picked));
            used.add(picked);
        }

        assertEquals(ColorPalette.SIZE, unique.size());
    }

    // 일정 색을 처음 고르거나 이전 값이 범위 밖이면 1번을 돌려준다.
    @Test
    public void nextForSchedule_returnsOneWhenFirstOrOutOfRange() {
        assertEquals(1, ColorPalette.nextForSchedule(ColorPalette.NONE));
        assertEquals(1, ColorPalette.nextForSchedule(-1));
        assertEquals(1, ColorPalette.nextForSchedule(ColorPalette.SIZE + 1));
    }

    // 마지막 일정 색이 1~7이면 다음 번호(n+1)를 돌려준다.
    @Test
    public void nextForSchedule_returnsNextNumberForOneThroughSeven() {
        for (int last = 1; last < ColorPalette.SIZE; last++) {
            assertEquals(last + 1, ColorPalette.nextForSchedule(last));
        }
    }

    // 마지막 일정 색이 8이면 1번으로 돌아간다.
    @Test
    public void nextForSchedule_wrapsToOneAfterEight() {
        assertEquals(1, ColorPalette.nextForSchedule(ColorPalette.SIZE));
    }

    // 색이 없는 과목만 새로 채우고 이미 유효한 색이 있는 과목은 바꾸지 않는다.
    @Test
    public void assignMissingCourseColors_fillsOnlyMissingWithoutChangingExisting() {
        List<Long> courseIds = Arrays.asList(10L, 20L, 30L, 40L);
        Map<Long, Integer> saved = new HashMap<>();
        saved.put(10L, 1);
        saved.put(30L, 3);

        Map<Long, Integer> assigned = ColorPalette.assignMissingCourseColors(courseIds, saved);

        assertEquals(2, assigned.size());
        assertFalse(assigned.containsKey(10L));
        assertFalse(assigned.containsKey(30L));
        assertEquals(Integer.valueOf(2), assigned.get(20L));
        assertEquals(Integer.valueOf(4), assigned.get(40L));
        assertEquals(2, saved.size());
        assertEquals(Integer.valueOf(1), saved.get(10L));
        assertEquals(Integer.valueOf(3), saved.get(30L));
    }

    // 저장된 색이 하나도 없는 8개 이하 과목에 색을 채우면 결과끼리 서로 겹치지 않는다.
    @Test
    public void assignMissingCourseColors_assignsDistinctColorsWhenNoneSaved() {
        List<Long> courseIds = Arrays.asList(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L);

        Map<Long, Integer> assigned = ColorPalette.assignMissingCourseColors(
                courseIds, Collections.<Long, Integer>emptyMap());

        assertEquals(ColorPalette.SIZE, assigned.size());
        Set<Integer> unique = new HashSet<>();
        for (Integer color : assigned.values()) {
            assertTrue(ColorPalette.isValid(color));
            assertTrue(unique.add(color));
        }
    }

    // 8개 이하 과목의 색을 채울 때 기존 색과 새로 채운 색이 서로 겹치지 않는다.
    @Test
    public void assignMissingCourseColors_assignsNonOverlappingColorsUpToEightCourses() {
        List<Long> courseIds = Arrays.asList(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L);
        Map<Long, Integer> saved = new HashMap<>();
        saved.put(2L, 3);
        saved.put(5L, 7);

        Map<Long, Integer> assigned = ColorPalette.assignMissingCourseColors(courseIds, saved);

        assertEquals(6, assigned.size());
        Set<Integer> allColors = new HashSet<>(saved.values());
        for (Integer color : assigned.values()) {
            assertTrue(ColorPalette.isValid(color));
            assertTrue(allColors.add(color));
        }
        assertEquals(ColorPalette.SIZE, allColors.size());
    }

    // 저장된 값이 색 없음(0)이거나 범위 밖이면 색이 없는 것으로 보고 새 색을 채운다.
    @Test
    public void assignMissingCourseColors_treatsNoneAndInvalidSavedValuesAsMissing() {
        List<Long> courseIds = Arrays.asList(1L, 2L, 3L);
        Map<Long, Integer> saved = new HashMap<>();
        saved.put(1L, ColorPalette.NONE);
        saved.put(2L, 9);
        saved.put(3L, 2);

        Map<Long, Integer> assigned = ColorPalette.assignMissingCourseColors(courseIds, saved);

        assertEquals(2, assigned.size());
        assertFalse(assigned.containsKey(3L));
        assertEquals(Integer.valueOf(1), assigned.get(1L));
        assertEquals(Integer.valueOf(3), assigned.get(2L));
    }

    // 모든 과목에 이미 유효한 색이 있으면 새로 채울 항목 없이 빈 결과를 돌려준다.
    @Test
    public void assignMissingCourseColors_returnsEmptyWhenAllCoursesAlreadyHaveColors() {
        List<Long> courseIds = Arrays.asList(1L, 2L);
        Map<Long, Integer> saved = new HashMap<>();
        saved.put(1L, 4);
        saved.put(2L, 6);

        Map<Long, Integer> assigned = ColorPalette.assignMissingCourseColors(courseIds, saved);

        assertTrue(assigned.isEmpty());
    }
}
