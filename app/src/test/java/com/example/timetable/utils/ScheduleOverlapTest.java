package com.example.timetable.utils;

import com.example.timetable.entity.Schedule;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ScheduleOverlapTest {

    // --- parseToMillis ---

    @Test
    public void parseToMillis_withSecondsAndWithoutSeconds_returnSameValue() {
        Long withSeconds = ScheduleOverlap.parseToMillis("2026-03-25T09:00:00");
        Long withoutSeconds = ScheduleOverlap.parseToMillis("2026-03-25T09:00");

        assertNotNull(withSeconds);
        assertEquals(withSeconds, withoutSeconds);
    }

    @Test
    public void parseToMillis_withNonZeroSeconds_reflectsSecondsOffset() {
        Long base = ScheduleOverlap.parseToMillis("2026-03-25T09:00:00");
        Long later = ScheduleOverlap.parseToMillis("2026-03-25T09:00:30");

        assertNotNull(base);
        assertNotNull(later);
        assertEquals(30_000L, later - base);
    }

    @Test
    public void parseToMillis_withValidBoundaryDateTimes_succeeds() {
        assertNotNull(ScheduleOverlap.parseToMillis("2026-01-01T00:00:00"));
        assertNotNull(ScheduleOverlap.parseToMillis("2024-02-29T23:59:59"));
        assertNotNull(ScheduleOverlap.parseToMillis("2026-12-31T23:59"));
    }

    @Test
    public void parseToMillis_withNullOrEmptyOrBlank_returnsNull() {
        assertNull(ScheduleOverlap.parseToMillis(null));
        assertNull(ScheduleOverlap.parseToMillis(""));
        assertNull(ScheduleOverlap.parseToMillis("   "));
    }

    @Test
    public void parseToMillis_withMalformedFormat_returnsNull() {
        assertNull(ScheduleOverlap.parseToMillis("2026-03-25 09:00:00"));
        assertNull(ScheduleOverlap.parseToMillis("2026-03-25"));
        assertNull(ScheduleOverlap.parseToMillis("2026-3-25T09:00"));
        assertNull(ScheduleOverlap.parseToMillis("2026-03-25T09:00:00Z"));
        assertNull(ScheduleOverlap.parseToMillis("2026-03-25T09:00:00.000"));
        assertNull(ScheduleOverlap.parseToMillis("2026-03-25T09:00:00extra"));
        assertNull(ScheduleOverlap.parseToMillis("not-a-datetime"));
    }

    @Test
    public void parseToMillis_withNonExistentDateOrOutOfRangeTime_returnsNull() {
        assertNull(ScheduleOverlap.parseToMillis("2026-02-29T09:00:00"));
        assertNull(ScheduleOverlap.parseToMillis("2026-02-30T09:00:00"));
        assertNull(ScheduleOverlap.parseToMillis("2026-04-31T09:00:00"));
        assertNull(ScheduleOverlap.parseToMillis("2026-13-01T09:00:00"));
        assertNull(ScheduleOverlap.parseToMillis("2026-00-10T09:00:00"));
        assertNull(ScheduleOverlap.parseToMillis("2026-03-25T24:00:00"));
        assertNull(ScheduleOverlap.parseToMillis("2026-03-25T25:00:00"));
        assertNull(ScheduleOverlap.parseToMillis("2026-03-25T09:60:00"));
        assertNull(ScheduleOverlap.parseToMillis("2026-03-25T09:00:60"));
    }

    // --- overlaps ---

    @Test
    public void overlaps_whenPartiallyOverlapping_returnsTrue() {
        Schedule a = schedule(1L, "A", "2026-03-25T09:00:00", "2026-03-25T10:30:00");
        Schedule b = schedule(2L, "B", "2026-03-25T10:00:00", "2026-03-25T11:00:00");

        assertTrue(ScheduleOverlap.overlaps(a, b));
        assertTrue(ScheduleOverlap.overlaps(b, a));
    }

    @Test
    public void overlaps_whenOneContainsAnotherOrIdentical_returnsTrue() {
        Schedule outer = schedule(1L, "전체", "2026-03-25T09:00:00", "2026-03-25T12:00:00");
        Schedule inner = schedule(2L, "내부", "2026-03-25T10:00", "2026-03-25T11:00");
        Schedule same = schedule(3L, "동일", "2026-03-25T09:00", "2026-03-25T12:00");

        assertTrue(ScheduleOverlap.overlaps(outer, inner));
        assertTrue(ScheduleOverlap.overlaps(inner, outer));
        assertTrue(ScheduleOverlap.overlaps(outer, same));
    }

    @Test
    public void overlaps_whenOverlappingByOneSecond_returnsTrue() {
        Schedule a = schedule(1L, "A", "2026-03-25T09:00:00", "2026-03-25T10:00:01");
        Schedule b = schedule(2L, "B", "2026-03-25T10:00:00", "2026-03-25T11:00:00");

        assertTrue(ScheduleOverlap.overlaps(a, b));
    }

    @Test
    public void overlaps_whenTouchingAtEndAndStart_returnsFalse() {
        Schedule first = schedule(1L, "앞 일정", "2026-03-25T09:00:00", "2026-03-25T10:00:00");
        Schedule second = schedule(2L, "뒤 일정", "2026-03-25T10:00:00", "2026-03-25T11:00:00");

        assertFalse(ScheduleOverlap.overlaps(first, second));
        assertFalse(ScheduleOverlap.overlaps(second, first));
    }

    @Test
    public void overlaps_whenTouchingAtMidnight_returnsFalse() {
        Schedule late = schedule(1L, "야간", "2026-03-25T23:00:00", "2026-03-26T00:00:00");
        Schedule early = schedule(2L, "새벽", "2026-03-26T00:00:00", "2026-03-26T01:00:00");

        assertFalse(ScheduleOverlap.overlaps(late, early));
    }

    @Test
    public void overlaps_whenSeparateTimes_returnsFalse() {
        Schedule morning = schedule(1L, "오전", "2026-03-25T09:00:00", "2026-03-25T10:00:00");
        Schedule afternoon = schedule(2L, "오후", "2026-03-25T13:00:00", "2026-03-25T14:00:00");

        assertFalse(ScheduleOverlap.overlaps(morning, afternoon));
    }

    @Test
    public void overlaps_whenZeroMinuteScheduleInsideAnother_returnsFalse() {
        Schedule zeroMinute = schedule(1L, "0분", "2026-03-25T09:00:00", "2026-03-25T09:00:00");
        Schedule enclosing = schedule(2L, "포함", "2026-03-25T08:30:00", "2026-03-25T09:30:00");

        assertFalse(ScheduleOverlap.overlaps(zeroMinute, enclosing));
        assertFalse(ScheduleOverlap.overlaps(enclosing, zeroMinute));
    }

    @Test
    public void overlaps_whenBothZeroMinuteAtSameTime_returnsFalse() {
        Schedule a = schedule(1L, "0분A", "2026-03-25T09:00:00", "2026-03-25T09:00:00");
        Schedule b = schedule(2L, "0분B", "2026-03-25T09:00:00", "2026-03-25T09:00:00");

        assertFalse(ScheduleOverlap.overlaps(a, b));
    }

    @Test
    public void overlaps_whenReversedOrInvalidTime_returnsFalse() {
        Schedule reversed = schedule(1L, "역전", "2026-03-25T11:00:00", "2026-03-25T10:00:00");
        Schedule broken = schedule(2L, "깨짐", "2026-02-30T09:00:00", "2026-03-25T11:00:00");
        Schedule valid = schedule(3L, "정상", "2026-03-25T09:30:00", "2026-03-25T11:30:00");

        assertFalse(ScheduleOverlap.overlaps(reversed, valid));
        assertFalse(ScheduleOverlap.overlaps(valid, reversed));
        assertFalse(ScheduleOverlap.overlaps(broken, valid));
        assertFalse(ScheduleOverlap.overlaps(valid, broken));
    }

    // --- findOverlaps ---

    @Test
    public void findOverlaps_withMultipleOverlappingSchedules_returnsAllInOrder() {
        Schedule target = schedule(null, "새 일정", "2026-03-25T10:00:00", "2026-03-25T13:00:00");
        Schedule before = schedule(1L, "앞", "2026-03-25T08:00:00", "2026-03-25T10:00:00");
        Schedule first = schedule(2L, "첫째", "2026-03-25T09:30:00", "2026-03-25T10:30:00");
        Schedule second = schedule(3L, "둘째", "2026-03-25T11:00", "2026-03-25T12:00");
        Schedule third = schedule(4L, "셋째", "2026-03-25T12:30:00", "2026-03-25T14:00:00");
        Schedule after = schedule(5L, "뒤", "2026-03-25T13:00:00", "2026-03-25T15:00:00");

        List<Schedule> result = ScheduleOverlap.findOverlaps(
                target, Arrays.asList(before, first, second, third, after));

        assertEquals(Arrays.asList(first, second, third), result);
    }

    @Test
    public void findOverlaps_whenEditingExistingSchedule_excludesSameId() {
        Schedule target = schedule(10L, "수정 중", "2026-03-25T09:00:00", "2026-03-25T11:00:00");
        Schedule self = schedule(10L, "자기 자신", "2026-03-25T09:00:00", "2026-03-25T11:00:00");
        Schedule other = schedule(11L, "다른 일정", "2026-03-25T10:00:00", "2026-03-25T12:00:00");

        List<Schedule> result = ScheduleOverlap.findOverlaps(target, Arrays.asList(self, other));

        assertEquals(Collections.singletonList(other), result);
    }

    @Test
    public void findOverlaps_whenTargetIdIsNull_comparesAllSchedulesIncludingNullId() {
        // 생성 모드에서는 id가 null인 기존 항목도 자기 자신으로 제외하지 않는다.
        Schedule target = schedule(null, "생성 중", "2026-03-25T09:00:00", "2026-03-25T11:00:00");
        Schedule nullIdOther = schedule(null, "임시 일정", "2026-03-25T09:30:00", "2026-03-25T10:30:00");
        Schedule savedOther = schedule(1L, "저장된 일정", "2026-03-25T10:00:00", "2026-03-25T12:00:00");

        List<Schedule> result = ScheduleOverlap.findOverlaps(
                target, Arrays.asList(nullIdOther, savedOther));

        assertEquals(Arrays.asList(nullIdOther, savedOther), result);
    }

    @Test
    public void findOverlaps_whenListIsNullOrEmpty_returnsEmptyList() {
        Schedule target = schedule(null, "새 일정", "2026-03-25T09:00:00", "2026-03-25T10:00:00");

        assertTrue(ScheduleOverlap.findOverlaps(target, null).isEmpty());
        assertTrue(ScheduleOverlap.findOverlaps(target, Collections.emptyList()).isEmpty());
    }

    @Test
    public void findOverlaps_whenTargetIsNullOrHasBrokenTime_returnsEmptyList() {
        Schedule existing = schedule(1L, "기존", "2026-03-25T09:00:00", "2026-03-25T10:00:00");
        Schedule brokenTarget = schedule(null, "깨진 대상", "invalid", "2026-03-25T10:00:00");

        assertTrue(ScheduleOverlap.findOverlaps(null, Collections.singletonList(existing)).isEmpty());
        assertTrue(ScheduleOverlap.findOverlaps(brokenTarget, Collections.singletonList(existing)).isEmpty());
    }

    @Test
    public void findOverlaps_skipsNullAndBrokenTimeEntriesInList() {
        Schedule target = schedule(null, "새 일정", "2026-03-25T09:00:00", "2026-03-25T11:00:00");
        Schedule nullStart = schedule(1L, "시작없음", null, "2026-03-25T10:00:00");
        Schedule malformedEnd = schedule(2L, "형식오류", "2026-03-25T09:00:00", "2026-03-25 10:00");
        Schedule nonExistentDate = schedule(3L, "없는날짜", "2026-02-30T09:00:00", "2026-03-25T10:00:00");
        Schedule validOverlap = schedule(4L, "정상겹침", "2026-03-25T10:00:00", "2026-03-25T12:00:00");

        List<Schedule> result = ScheduleOverlap.findOverlaps(
                target, Arrays.asList(null, nullStart, malformedEnd, nonExistentDate, validOverlap));

        assertEquals(Collections.singletonList(validOverlap), result);
    }

    // --- describe ---

    @Test
    public void describe_whenSameDay_omitsEndDate() {
        Schedule sameDay = schedule(1L, "팀 회의", "2026-03-25T09:00:00", "2026-03-25T10:00:00");

        assertEquals("팀 회의 · 3/25 09:00~10:00", ScheduleOverlap.describe(sameDay));
    }

    @Test
    public void describe_whenWithoutSeconds_formatsSameLine() {
        Schedule withoutSeconds = schedule(1L, "스터디", "2026-03-25T09:05", "2026-03-25T10:30");

        assertEquals("스터디 · 3/25 09:05~10:30", ScheduleOverlap.describe(withoutSeconds));
    }

    @Test
    public void describe_whenEndsOnDifferentDay_includesEndDate() {
        Schedule overnight = schedule(1L, "야간 작업", "2026-03-25T23:00:00", "2026-03-26T01:00:00");

        assertEquals("야간 작업 · 3/25 23:00~3/26 01:00", ScheduleOverlap.describe(overnight));
    }

    @Test
    public void describe_atDayAndYearBoundaries_distinguishesSameDayAndNextDay() {
        Schedule fullDay = schedule(1L, "종일", "2026-03-25T00:00:00", "2026-03-25T23:59:00");
        Schedule crossMidnight = schedule(2L, "자정", "2026-03-25T23:59:00", "2026-03-26T00:00:00");
        Schedule crossYear = schedule(3L, "송년", "2026-12-31T23:00:00", "2027-01-01T01:00:00");

        assertEquals("종일 · 3/25 00:00~23:59", ScheduleOverlap.describe(fullDay));
        assertEquals("자정 · 3/25 23:59~3/26 00:00", ScheduleOverlap.describe(crossMidnight));
        assertEquals("송년 · 12/31 23:00~1/1 01:00", ScheduleOverlap.describe(crossYear));
    }

    @Test
    public void describe_whenTimeIsInvalid_returnsTitleOnly() {
        Schedule brokenStart = schedule(1L, "깨진 일정", "invalid", "2026-03-25T10:00:00");
        Schedule nullEnd = schedule(2L, "종료 없음", "2026-03-25T09:00:00", null);

        assertEquals("깨진 일정", ScheduleOverlap.describe(brokenStart));
        assertEquals("종료 없음", ScheduleOverlap.describe(nullEnd));
    }

    @Test
    public void describe_whenTitleIsNull_usesEmptyTitle() {
        Schedule validTime = schedule(1L, null, "2026-03-25T09:00:00", "2026-03-25T10:00:00");
        Schedule brokenTime = schedule(2L, null, null, null);

        assertEquals(" · 3/25 09:00~10:00", ScheduleOverlap.describe(validTime));
        assertEquals("", ScheduleOverlap.describe(brokenTime));
    }

    // --- parseDateTime ---

    @Test
    public void parseDateTime_withValidDateTimes_returnsExpectedDateAndMinute() {
        ScheduleOverlap.DateTime withSeconds = ScheduleOverlap.parseDateTime("2026-03-25T14:30:00");
        ScheduleOverlap.DateTime withoutSeconds = ScheduleOverlap.parseDateTime("2026-03-25T09:05");
        ScheduleOverlap.DateTime midnight = ScheduleOverlap.parseDateTime("2026-01-01T00:00:00");
        ScheduleOverlap.DateTime leapDayEnd = ScheduleOverlap.parseDateTime("2024-02-29T23:59:00");

        assertNotNull(withSeconds);
        assertEquals(new CalendarDate(2026, 3, 25), withSeconds.date);
        assertEquals(14 * 60 + 30, withSeconds.minuteOfDay);

        assertNotNull(withoutSeconds);
        assertEquals(new CalendarDate(2026, 3, 25), withoutSeconds.date);
        assertEquals(9 * 60 + 5, withoutSeconds.minuteOfDay);

        assertNotNull(midnight);
        assertEquals(new CalendarDate(2026, 1, 1), midnight.date);
        assertEquals(0, midnight.minuteOfDay);

        assertNotNull(leapDayEnd);
        assertEquals(new CalendarDate(2024, 2, 29), leapDayEnd.date);
        assertEquals(23 * 60 + 59, leapDayEnd.minuteOfDay);
    }

    @Test
    public void parseDateTime_withNonZeroSeconds_discardsSeconds() {
        ScheduleOverlap.DateTime afternoon = ScheduleOverlap.parseDateTime("2026-03-25T14:00:30");
        ScheduleOverlap.DateTime midnightWithSeconds = ScheduleOverlap.parseDateTime("2026-12-25T00:00:59");

        assertNotNull(afternoon);
        assertEquals(new CalendarDate(2026, 3, 25), afternoon.date);
        assertEquals(14 * 60, afternoon.minuteOfDay);

        assertNotNull(midnightWithSeconds);
        assertEquals(new CalendarDate(2026, 12, 25), midnightWithSeconds.date);
        assertEquals(0, midnightWithSeconds.minuteOfDay);
    }

    @Test
    public void parseDateTime_withOutOfRangeTime_returnsNull() {
        assertNull(ScheduleOverlap.parseDateTime("2026-03-25T24:00:00"));
        assertNull(ScheduleOverlap.parseDateTime("2026-03-25T24:00"));
        assertNull(ScheduleOverlap.parseDateTime("2026-03-25T25:00:00"));
        assertNull(ScheduleOverlap.parseDateTime("2026-03-25T09:60:00"));
        assertNull(ScheduleOverlap.parseDateTime("2026-03-25T09:60"));
        assertNull(ScheduleOverlap.parseDateTime("2026-03-25T09:00:60"));
    }

    @Test
    public void parseDateTime_withNonExistentDate_returnsNull() {
        assertNull(ScheduleOverlap.parseDateTime("2026-02-29T09:00:00"));
        assertNull(ScheduleOverlap.parseDateTime("2026-02-30T09:00:00"));
        assertNull(ScheduleOverlap.parseDateTime("2026-04-31T09:00:00"));
        assertNull(ScheduleOverlap.parseDateTime("2026-13-01T09:00:00"));
        assertNull(ScheduleOverlap.parseDateTime("2026-00-10T09:00:00"));
    }

    @Test
    public void parseDateTime_withNullOrMalformedFormat_returnsNull() {
        assertNull(ScheduleOverlap.parseDateTime(null));
        assertNull(ScheduleOverlap.parseDateTime(""));
        assertNull(ScheduleOverlap.parseDateTime("   "));
        assertNull(ScheduleOverlap.parseDateTime("2026-03-25"));
        assertNull(ScheduleOverlap.parseDateTime("2026-03-25 09:00:00"));
        assertNull(ScheduleOverlap.parseDateTime("2026-03-25T09:00:00Z"));
        assertNull(ScheduleOverlap.parseDateTime("not-a-datetime"));
    }

    private static Schedule schedule(Long id, String title, String startTime, String endTime) {
        return new Schedule(id, title, "", startTime, endTime);
    }
}
