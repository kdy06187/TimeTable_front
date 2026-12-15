package com.example.timetable.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class SemesterPeriodStoreTest {

    private static CalendarDate date(int year, int month, int day) {
        return new CalendarDate(year, month, day);
    }

    @Test
    public void keyOf_koreanAndSpaceSemester_prependsPeriodPrefix() {
        assertEquals("period:3학년 1학기", SemesterPeriodStore.keyOf("3학년 1학기"));
    }

    @Test
    public void keyOf_emptySemester_returnsPrefixOnly() {
        assertEquals("period:", SemesterPeriodStore.keyOf(""));
    }

    @Test
    public void fromPrefs_validEntries_restoresPeriodsBySemesterName() {
        SemesterPeriod spring = new SemesterPeriod(date(2026, 3, 2), date(2026, 6, 19));
        SemesterPeriod fall = new SemesterPeriod(date(2026, 9, 1), date(2026, 12, 18));

        Map<String, Object> raw = new HashMap<>();
        raw.put(SemesterPeriodStore.keyOf("3학년 1학기"), spring.format());
        raw.put(SemesterPeriodStore.keyOf("3학년 2학기"), fall.format());

        Map<String, SemesterPeriod> restored = SemesterPeriodStore.fromPrefs(raw);

        assertEquals(2, restored.size());
        assertEquals(spring, restored.get("3학년 1학기"));
        assertEquals(fall, restored.get("3학년 2학기"));
    }

    @Test
    public void fromPrefs_singleDayPeriod_isRestored() {
        SemesterPeriod oneDay = new SemesterPeriod(date(2026, 3, 2), date(2026, 3, 2));
        Map<String, Object> raw = Collections.singletonMap("period:1학년 1학기", oneDay.format());

        Map<String, SemesterPeriod> restored = SemesterPeriodStore.fromPrefs(raw);

        assertEquals(1, restored.size());
        assertEquals(oneDay, restored.get("1학년 1학기"));
    }

    @Test
    public void fromPrefs_nullOrEmptyMap_returnsEmptyMap() {
        assertTrue(SemesterPeriodStore.fromPrefs(null).isEmpty());
        assertTrue(SemesterPeriodStore.fromPrefs(Collections.emptyMap()).isEmpty());
    }

    @Test
    public void fromPrefs_keysWithoutPrefix_areIgnored() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("3학년 1학기", "2026-03-02~2026-06-19");
        raw.put("other:3학년 2학기", "2026-09-01~2026-12-18");
        raw.put("", "2026-03-02~2026-06-19");
        raw.put(null, "2026-03-02~2026-06-19");

        Map<String, SemesterPeriod> restored = SemesterPeriodStore.fromPrefs(raw);

        assertTrue(restored.isEmpty());
    }

    @Test
    public void fromPrefs_nonStringValues_areExcluded() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("period:1학년 1학기", 20260302);
        raw.put("period:1학년 2학기", Boolean.TRUE);
        raw.put("period:2학년 1학기", null);

        Map<String, SemesterPeriod> restored = SemesterPeriodStore.fromPrefs(raw);

        assertTrue(restored.isEmpty());
    }

    @Test
    public void fromPrefs_corruptedValues_areExcludedWhileValidValuesRemain() {
        SemesterPeriod valid = new SemesterPeriod(date(2026, 3, 2), date(2026, 6, 19));
        Map<String, Object> raw = new HashMap<>();
        raw.put("period:1학년 1학기", valid.format());
        raw.put("period:1학년 2학기", "not-a-period");
        raw.put("period:2학년 1학기", "2026-02-29~2026-06-19");
        raw.put("period:2학년 2학기", "2026-06-19~2026-03-02");
        raw.put("period:3학년 1학기", "2026-03-02 ~ 2026-06-19");

        Map<String, SemesterPeriod> restored = SemesterPeriodStore.fromPrefs(raw);

        assertEquals(1, restored.size());
        assertEquals(valid, restored.get("1학년 1학기"));
    }
}
