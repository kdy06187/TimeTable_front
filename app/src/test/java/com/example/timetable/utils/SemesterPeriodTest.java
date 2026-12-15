package com.example.timetable.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SemesterPeriodTest {

    private static final List<String> ORDER = Arrays.asList(
            "1학년 1학기", "1학년 2학기", "2학년 1학기", "2학년 2학기"
    );

    private static CalendarDate date(int year, int month, int day) {
        return new CalendarDate(year, month, day);
    }

    private static SemesterPeriod period(CalendarDate start, CalendarDate end) {
        return new SemesterPeriod(start, end);
    }

    // ============================ 생성자 ============================

    @Test
    public void constructor_validRange_storesStartAndEnd() {
        CalendarDate start = date(2026, 3, 2);
        CalendarDate end = date(2026, 6, 19);

        SemesterPeriod result = new SemesterPeriod(start, end);

        assertEquals(start, result.getStart());
        assertEquals(end, result.getEnd());
    }

    @Test
    public void constructor_sameStartAndEnd_isAllowed() {
        CalendarDate sameDay = date(2026, 3, 2);

        SemesterPeriod result = new SemesterPeriod(sameDay, sameDay);

        assertEquals(sameDay, result.getStart());
        assertEquals(sameDay, result.getEnd());
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_nullStart_throwsIllegalArgumentException() {
        new SemesterPeriod(null, date(2026, 6, 19));
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_nullEnd_throwsIllegalArgumentException() {
        new SemesterPeriod(date(2026, 3, 2), null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructor_endBeforeStart_throwsIllegalArgumentException() {
        new SemesterPeriod(date(2026, 6, 19), date(2026, 6, 18));
    }

    // ============================ contains ============================

    @Test
    public void contains_dateInsidePeriod_returnsTrue() {
        SemesterPeriod spring = period(date(2026, 3, 2), date(2026, 6, 19));

        assertTrue(spring.contains(date(2026, 4, 15)));
    }

    @Test
    public void contains_firstAndLastDay_returnsTrue() {
        SemesterPeriod spring = period(date(2026, 3, 2), date(2026, 6, 19));

        assertTrue(spring.contains(date(2026, 3, 2)));
        assertTrue(spring.contains(date(2026, 6, 19)));
    }

    @Test
    public void contains_singleDayPeriod_onlyContainsThatDay() {
        SemesterPeriod oneDay = period(date(2026, 3, 2), date(2026, 3, 2));

        assertTrue(oneDay.contains(date(2026, 3, 2)));
        assertFalse(oneDay.contains(date(2026, 3, 1)));
        assertFalse(oneDay.contains(date(2026, 3, 3)));
    }

    @Test
    public void contains_oneDayBeforeStartOrAfterEnd_returnsFalse() {
        SemesterPeriod spring = period(date(2026, 3, 2), date(2026, 6, 19));

        assertFalse(spring.contains(date(2026, 3, 1)));
        assertFalse(spring.contains(date(2026, 6, 20)));
    }

    @Test
    public void contains_nullDate_returnsFalse() {
        SemesterPeriod spring = period(date(2026, 3, 2), date(2026, 6, 19));

        assertFalse(spring.contains(null));
    }

    // ============================ overlaps ============================

    @Test
    public void overlaps_partiallyOverlappingOrContained_returnsTrue() {
        SemesterPeriod spring = period(date(2026, 3, 2), date(2026, 6, 19));
        SemesterPeriod partial = period(date(2026, 6, 1), date(2026, 8, 31));
        SemesterPeriod inner = period(date(2026, 4, 1), date(2026, 5, 1));

        assertTrue(spring.overlaps(partial));
        assertTrue(partial.overlaps(spring));
        assertTrue(spring.overlaps(inner));
        assertTrue(inner.overlaps(spring));
    }

    @Test
    public void overlaps_sameBoundaryDay_returnsTrue() {
        SemesterPeriod first = period(date(2026, 3, 2), date(2026, 6, 19));
        SemesterPeriod second = period(date(2026, 6, 19), date(2026, 12, 18));

        assertTrue(first.overlaps(second));
        assertTrue(second.overlaps(first));
    }

    @Test
    public void overlaps_separatedByOneDay_returnsFalse() {
        SemesterPeriod first = period(date(2026, 3, 2), date(2026, 6, 19));
        SemesterPeriod second = period(date(2026, 6, 20), date(2026, 12, 18));

        assertFalse(first.overlaps(second));
        assertFalse(second.overlaps(first));
    }

    @Test
    public void overlaps_disjointPeriods_returnsFalse() {
        SemesterPeriod spring = period(date(2026, 3, 2), date(2026, 6, 19));
        SemesterPeriod fall = period(date(2026, 9, 1), date(2026, 12, 18));

        assertFalse(spring.overlaps(fall));
        assertFalse(fall.overlaps(spring));
    }

    // ============================ format / displayText ============================

    @Test
    public void format_returnsCompactStoredString() {
        SemesterPeriod spring = period(date(2026, 3, 2), date(2026, 6, 19));

        assertEquals("2026-03-02~2026-06-19", spring.format());
    }

    @Test
    public void displayText_returnsSpacedDisplayString() {
        SemesterPeriod spring = period(date(2026, 3, 2), date(2026, 6, 19));

        assertEquals("2026-03-02 ~ 2026-06-19", spring.displayText());
    }

    @Test
    public void formatAndDisplayText_singleDayPeriod_formatsSameDateTwice() {
        SemesterPeriod oneDay = period(date(2026, 3, 2), date(2026, 3, 2));

        assertEquals("2026-03-02~2026-03-02", oneDay.format());
        assertEquals("2026-03-02 ~ 2026-03-02", oneDay.displayText());
    }

    // ============================ parse ============================

    @Test
    public void parse_validStoredString_returnsExpectedPeriod() {
        SemesterPeriod parsed = SemesterPeriod.parse("2026-03-02~2026-06-19");

        assertEquals(period(date(2026, 3, 2), date(2026, 6, 19)), parsed);
    }

    @Test
    public void parse_sameStartAndEnd_returnsSingleDayPeriod() {
        SemesterPeriod parsed = SemesterPeriod.parse("2026-03-02~2026-03-02");

        assertEquals(period(date(2026, 3, 2), date(2026, 3, 2)), parsed);
    }

    @Test
    public void parse_leapYearDate_returnsPeriod() {
        SemesterPeriod parsed = SemesterPeriod.parse("2024-02-29~2024-06-20");

        assertEquals(period(date(2024, 2, 29), date(2024, 6, 20)), parsed);
    }

    @Test
    public void parse_null_returnsNull() {
        assertNull(SemesterPeriod.parse(null));
    }

    @Test
    public void parse_lengthNot21_returnsNull() {
        assertNull(SemesterPeriod.parse(""));
        assertNull(SemesterPeriod.parse("2026-03-02~2026-06-1"));
        assertNull(SemesterPeriod.parse("2026-03-02 ~ 2026-06-19"));
        assertNull(SemesterPeriod.parse("2026-03-02~2026-06-19 "));
    }

    @Test
    public void parse_invalidFormatOrSeparator_returnsNull() {
        assertNull(SemesterPeriod.parse("2026-03-02-2026-06-19"));
        assertNull(SemesterPeriod.parse("2026/03/02~2026/06/19"));
        assertNull(SemesterPeriod.parse("abcd-03-02~2026-06-19"));
    }

    @Test
    public void parse_nonExistentDate_returnsNull() {
        assertNull(SemesterPeriod.parse("2026-02-29~2026-06-19"));
        assertNull(SemesterPeriod.parse("2026-03-02~2026-04-31"));
        assertNull(SemesterPeriod.parse("2026-02-30~2026-06-19"));
    }

    @Test
    public void parse_endBeforeStart_returnsNull() {
        assertNull(SemesterPeriod.parse("2026-06-19~2026-03-02"));
    }

    // ============================ equals / hashCode ============================

    @Test
    public void equalsAndHashCode_sameDates_areEqualAndShareHashCode() {
        SemesterPeriod first = period(date(2026, 3, 2), date(2026, 6, 19));
        SemesterPeriod second = period(date(2026, 3, 2), date(2026, 6, 19));

        assertEquals(first, first);
        assertEquals(first, second);
        assertEquals(second, first);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    public void equals_differentStartOrEnd_returnsFalse() {
        SemesterPeriod base = period(date(2026, 3, 2), date(2026, 6, 19));
        SemesterPeriod diffStart = period(date(2026, 3, 3), date(2026, 6, 19));
        SemesterPeriod diffEnd = period(date(2026, 3, 2), date(2026, 6, 20));

        assertNotEquals(base, diffStart);
        assertNotEquals(base, diffEnd);
    }

    @Test
    public void equals_nullOrDifferentType_returnsFalse() {
        SemesterPeriod spring = period(date(2026, 3, 2), date(2026, 6, 19));

        assertFalse(spring.equals(null));
        assertFalse(spring.equals("2026-03-02~2026-06-19"));
    }

    // ============================ validate ============================

    @Test
    public void validate_startOrEndNull_returnsIncompleteWithMessage() {
        Map<String, SemesterPeriod> saved = Collections.emptyMap();

        SemesterPeriod.Validation missingStart = SemesterPeriod.validate(
                "1학년 1학기", null, date(2026, 6, 19), saved, ORDER);
        SemesterPeriod.Validation missingEnd = SemesterPeriod.validate(
                "1학년 1학기", date(2026, 3, 2), null, saved, ORDER);
        SemesterPeriod.Validation missingBoth = SemesterPeriod.validate(
                "1학년 1학기", null, null, saved, ORDER);

        for (SemesterPeriod.Validation result : Arrays.asList(missingStart, missingEnd, missingBoth)) {
            assertFalse(result.isOk());
            assertEquals(SemesterPeriod.Problem.INCOMPLETE, result.problem);
            assertEquals("개강일과 종강일을 모두 골라 주세요.", result.message);
            assertTrue(result.overlapping.isEmpty());
        }
    }

    @Test
    public void validate_endBeforeStart_returnsEndBeforeStartWithMessage() {
        SemesterPeriod.Validation result = SemesterPeriod.validate(
                "1학년 1학기",
                date(2026, 6, 19),
                date(2026, 6, 18),
                Collections.emptyMap(),
                ORDER
        );

        assertFalse(result.isOk());
        assertEquals(SemesterPeriod.Problem.END_BEFORE_START, result.problem);
        assertEquals("종강일은 개강일 이후여야 합니다.", result.message);
        assertTrue(result.overlapping.isEmpty());
    }

    @Test
    public void validate_noOverlap_returnsOkWithNullMessage() {
        Map<String, SemesterPeriod> saved = Collections.singletonMap(
                "1학년 1학기", period(date(2026, 3, 2), date(2026, 6, 19))
        );

        SemesterPeriod.Validation result = SemesterPeriod.validate(
                "1학년 2학기",
                date(2026, 9, 1),
                date(2026, 12, 18),
                saved,
                ORDER
        );

        assertTrue(result.isOk());
        assertNull(result.problem);
        assertNull(result.message);
        assertTrue(result.overlapping.isEmpty());
    }

    @Test
    public void validate_adjacentByOneDayAndSameDayPeriod_returnsOk() {
        Map<String, SemesterPeriod> saved = Collections.singletonMap(
                "1학년 1학기", period(date(2026, 3, 2), date(2026, 6, 19))
        );

        SemesterPeriod.Validation result = SemesterPeriod.validate(
                "1학년 2학기",
                date(2026, 6, 20),
                date(2026, 6, 20),
                saved,
                ORDER
        );

        assertTrue(result.isOk());
        assertNull(result.message);
    }

    @Test
    public void validate_sameSemesterSavedValue_isIgnored() {
        Map<String, SemesterPeriod> saved = Collections.singletonMap(
                "1학년 1학기", period(date(2026, 3, 2), date(2026, 6, 19))
        );

        SemesterPeriod.Validation result = SemesterPeriod.validate(
                "1학년 1학기",
                date(2026, 3, 2),
                date(2026, 6, 25),
                saved,
                ORDER
        );

        assertTrue(result.isOk());
        assertNull(result.problem);
        assertNull(result.message);
    }

    @Test
    public void validate_overlapsEarlierSemester_suggestsStartAfterOtherEnd() {
        Map<String, SemesterPeriod> saved = Collections.singletonMap(
                "1학년 1학기", period(date(2026, 3, 2), date(2026, 6, 19))
        );

        SemesterPeriod.Validation result = SemesterPeriod.validate(
                "1학년 2학기",
                date(2026, 6, 1),
                date(2026, 12, 18),
                saved,
                ORDER
        );

        assertFalse(result.isOk());
        assertEquals(SemesterPeriod.Problem.OVERLAPS, result.problem);
        assertEquals(Collections.singletonList("1학년 1학기"), result.overlapping);
        assertEquals(
                "1학년 1학기와 기간이 겹칩니다. 개강일을 2026-06-20 이후로 골라 주세요.",
                result.message
        );
    }

    @Test
    public void validate_overlapsLaterSemester_suggestsEndBeforeOtherStart() {
        Map<String, SemesterPeriod> saved = Collections.singletonMap(
                "1학년 2학기", period(date(2026, 9, 1), date(2026, 12, 18))
        );

        SemesterPeriod.Validation result = SemesterPeriod.validate(
                "1학년 1학기",
                date(2026, 3, 2),
                date(2026, 9, 10),
                saved,
                ORDER
        );

        assertFalse(result.isOk());
        assertEquals(SemesterPeriod.Problem.OVERLAPS, result.problem);
        assertEquals(Collections.singletonList("1학년 2학기"), result.overlapping);
        assertEquals(
                "1학년 2학기와 기간이 겹칩니다. 종강일을 2026-08-31 이전으로 골라 주세요.",
                result.message
        );
    }

    @Test
    public void validate_singleBoundaryDayOverlap_returnsOverlaps() {
        Map<String, SemesterPeriod> saved = Collections.singletonMap(
                "1학년 1학기", period(date(2026, 3, 2), date(2026, 6, 19))
        );

        SemesterPeriod.Validation touchEnd = SemesterPeriod.validate(
                "1학년 2학기",
                date(2026, 6, 19),
                date(2026, 12, 18),
                saved,
                ORDER
        );
        assertEquals(SemesterPeriod.Problem.OVERLAPS, touchEnd.problem);
        assertEquals(
                "1학년 1학기와 기간이 겹칩니다. 개강일을 2026-06-20 이후로 골라 주세요.",
                touchEnd.message
        );

        SemesterPeriod.Validation touchStart = SemesterPeriod.validate(
                "1학년 2학기",
                date(2026, 1, 1),
                date(2026, 3, 2),
                saved,
                ORDER
        );
        assertEquals(SemesterPeriod.Problem.OVERLAPS, touchStart.problem);
        assertEquals(
                "1학년 1학기와 기간이 겹칩니다. 종강일을 2026-03-01 이전으로 골라 주세요.",
                touchStart.message
        );
    }

    @Test
    public void validate_overlapsMultipleSemesters_returnsGeneralOverlapMessage() {
        Map<String, SemesterPeriod> saved = new HashMap<>();
        saved.put("1학년 2학기", period(date(2026, 9, 1), date(2026, 12, 18)));
        saved.put("1학년 1학기", period(date(2026, 3, 2), date(2026, 6, 19)));

        SemesterPeriod.Validation result = SemesterPeriod.validate(
                "2학년 1학기",
                date(2026, 5, 1),
                date(2026, 10, 1),
                saved,
                ORDER
        );

        assertFalse(result.isOk());
        assertEquals(SemesterPeriod.Problem.OVERLAPS, result.problem);
        assertEquals(Arrays.asList("1학년 1학기", "1학년 2학기"), result.overlapping);
        assertEquals(
                "1학년 1학기, 1학년 2학기와 기간이 겹칩니다. 다른 학기와 겹치지 않게 골라 주세요.",
                result.message
        );
    }

    @Test
    public void validate_overlappingList_ordersByOrderThenOutOfOrderAlphabetically() {
        Map<String, SemesterPeriod> saved = new LinkedHashMap<>();
        saved.put("특별학기", period(date(2026, 4, 1), date(2026, 5, 1)));
        saved.put("2학년 1학기", period(date(2026, 4, 1), date(2026, 5, 1)));
        saved.put("계절", period(date(2026, 4, 1), date(2026, 5, 1)));
        saved.put("1학년 1학기", period(date(2026, 4, 1), date(2026, 5, 1)));

        SemesterPeriod.Validation result = SemesterPeriod.validate(
                "1학년 2학기",
                date(2026, 3, 1),
                date(2026, 6, 1),
                saved,
                ORDER
        );

        assertEquals(SemesterPeriod.Problem.OVERLAPS, result.problem);
        assertEquals(
                Arrays.asList("1학년 1학기", "2학년 1학기", "계절", "특별학기"),
                result.overlapping
        );
        assertEquals(
                "1학년 1학기, 2학년 1학기, 계절, 특별학기와 기간이 겹칩니다. 다른 학기와 겹치지 않게 골라 주세요.",
                result.message
        );
    }

    @Test
    public void validate_nullSavedOrNullEntriesInSaved_handledSafely() {
        SemesterPeriod.Validation withNullMap = SemesterPeriod.validate(
                "1학년 1학기", date(2026, 3, 2), date(2026, 6, 19), null, ORDER);
        assertTrue(withNullMap.isOk());

        Map<String, SemesterPeriod> savedWithNulls = new HashMap<>();
        savedWithNulls.put(null, period(date(2026, 3, 2), date(2026, 6, 19)));
        savedWithNulls.put("1학년 2학기", null);

        SemesterPeriod.Validation withNullEntries = SemesterPeriod.validate(
                "1학년 1학기", date(2026, 3, 2), date(2026, 6, 19), savedWithNulls, ORDER);
        assertTrue(withNullEntries.isOk());
    }
}
