package com.example.timetable.utils;

import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;
import com.example.timetable.entity.Schedule;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class DayTimelineTest {

    private static final String SPRING_2026 = "2026-1학기";

    @Test
    public void build_classDetail_includesRoomWhenPresentAndOmitsSeparatorWhenBlankOrNull() {
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        List<Course> courses = Arrays.asList(
                course(1L, SPRING_2026, "빈 강의실", "", new CourseTime(0, 1, 1)),
                course(2L, SPRING_2026, "공백 강의실", "   ", new CourseTime(0, 2, 1)),
                course(3L, SPRING_2026, "강의실 있음", " 공학관 301 ", new CourseTime(0, 3, 2)),
                course(4L, SPRING_2026, "null 강의실", null, new CourseTime(0, 5, 1)));

        DayTimeline timeline = DayTimeline.build(
                new CalendarDate(2026, 3, 9), courses, periods, PeriodTimeSettings.DEFAULT, null);

        assertEquals(4, timeline.placed.size());
        assertEquals("1교시 09:30~10:20", timeline.placed.get(0).entry.detail);
        assertEquals("2교시 10:30~11:20", timeline.placed.get(1).entry.detail);
        assertEquals("3~4교시 11:30~13:20 · 공학관 301", timeline.placed.get(2).entry.detail);
        assertEquals("5교시 13:30~14:20", timeline.placed.get(3).entry.detail);
        assertEquals(DayTimeline.Entry.Kind.CLASS, timeline.placed.get(0).entry.kind);
        assertNull(timeline.placed.get(0).entry.schedule);
    }

    @Test
    public void build_multiDaySchedule_splitsIntoStartDayMiddleAllDayAndEndDay() {
        Schedule trip = schedule(1L, "워크숍", "2026-12-24T14:00:00", "2026-12-26T15:30:00");
        List<Schedule> schedules = Collections.singletonList(trip);

        DayTimeline startDay = buildSchedulesOnly(new CalendarDate(2026, 12, 24), schedules);
        assertTrue(startDay.allDay.isEmpty());
        assertEquals(1, startDay.placed.size());
        DayTimeline.Entry startEntry = startDay.placed.get(0).entry;
        assertEquals(14 * 60, startEntry.startMinute);
        assertEquals(DayTimeline.MINUTES_PER_DAY, startEntry.endMinute);
        assertFalse(startEntry.fromPrevDay);
        assertTrue(startEntry.toNextDay);
        assertEquals("14:00~ (다음 날까지)", startEntry.detail);
        assertSame(trip, startEntry.schedule);

        DayTimeline middleDay = buildSchedulesOnly(new CalendarDate(2026, 12, 25), schedules);
        assertEquals(1, middleDay.allDay.size());
        assertTrue(middleDay.placed.isEmpty());
        DayTimeline.Entry middleEntry = middleDay.allDay.get(0);
        assertEquals(0, middleEntry.startMinute);
        assertEquals(DayTimeline.MINUTES_PER_DAY, middleEntry.endMinute);
        assertTrue(middleEntry.fromPrevDay);
        assertTrue(middleEntry.toNextDay);
        assertTrue(middleEntry.isAllDay());
        assertEquals("12/24 ~ 12/26", middleEntry.detail);

        DayTimeline endDay = buildSchedulesOnly(new CalendarDate(2026, 12, 26), schedules);
        assertTrue(endDay.allDay.isEmpty());
        assertEquals(1, endDay.placed.size());
        DayTimeline.Entry endEntry = endDay.placed.get(0).entry;
        assertEquals(0, endEntry.startMinute);
        assertEquals(15 * 60 + 30, endEntry.endMinute);
        assertTrue(endEntry.fromPrevDay);
        assertFalse(endEntry.toNextDay);
        assertEquals("~15:30 (전날부터)", endEntry.detail);

        assertTrue(buildSchedulesOnly(new CalendarDate(2026, 12, 23), schedules).isEmpty());
        assertTrue(buildSchedulesOnly(new CalendarDate(2026, 12, 27), schedules).isEmpty());
    }

    @Test
    public void build_multiDayScheduleStartingAtMidnight_placesFirstDayInAllDay() {
        Schedule conference = schedule(1L, "학회", "2026-12-24T00:00:00", "2026-12-26T15:30:00");

        DayTimeline firstDay = buildSchedulesOnly(
                new CalendarDate(2026, 12, 24), Collections.singletonList(conference));

        assertEquals(1, firstDay.allDay.size());
        assertTrue(firstDay.placed.isEmpty());
        DayTimeline.Entry entry = firstDay.allDay.get(0);
        assertEquals(0, entry.startMinute);
        assertEquals(DayTimeline.MINUTES_PER_DAY, entry.endMinute);
        assertFalse(entry.fromPrevDay);
        assertTrue(entry.toNextDay);
        assertEquals("12/24 ~ 12/26", entry.detail);
    }

    @Test
    public void build_singleDayScheduleCoveringWholeDay_placesAllDayChipWithSingleDate() {
        Schedule until2359 = schedule(1L, "크리스마스 이브", "2026-12-24T00:00:00", "2026-12-24T23:59:00");
        Schedule untilNextMidnight = schedule(2L, "종일 행사", "2026-12-24T00:00:00", "2026-12-25T00:00:00");

        DayTimeline day24 = buildSchedulesOnly(
                new CalendarDate(2026, 12, 24), Arrays.asList(until2359, untilNextMidnight));
        DayTimeline day25 = buildSchedulesOnly(
                new CalendarDate(2026, 12, 25), Collections.singletonList(untilNextMidnight));

        assertEquals(2, day24.allDay.size());
        assertTrue(day24.placed.isEmpty());
        assertEquals("12/24", day24.allDay.get(0).detail);
        assertEquals("12/24", day24.allDay.get(1).detail);
        assertTrue(day25.isEmpty());
    }

    @Test
    public void build_scheduleEndingAtNextDayMidnight_endsAt1440OnStartDayAndExcludesNextDay() {
        Schedule evening = schedule(1L, "야간 근무", "2026-12-24T14:00:00", "2026-12-25T00:00:00");
        List<Schedule> schedules = Collections.singletonList(evening);

        DayTimeline day24 = buildSchedulesOnly(new CalendarDate(2026, 12, 24), schedules);
        DayTimeline day25 = buildSchedulesOnly(new CalendarDate(2026, 12, 25), schedules);

        assertEquals(1, day24.placed.size());
        DayTimeline.Entry entry = day24.placed.get(0).entry;
        assertEquals(14 * 60, entry.startMinute);
        assertEquals(DayTimeline.MINUTES_PER_DAY, entry.endMinute);
        assertFalse(entry.toNextDay);
        assertEquals("14:00~24:00", entry.detail);
        assertTrue(day25.isEmpty());
    }

    @Test
    public void build_scheduleWithUnreadableTime_placesAllDayNeedsCheckOnEveryDayInRange() {
        Schedule broken = schedule(1L, "깨진 시각", "2026-12-24T25:00:00", "2026-12-26T10:00:00");
        List<Schedule> schedules = Collections.singletonList(broken);

        for (int day = 24; day <= 26; day++) {
            DayTimeline timeline = buildSchedulesOnly(new CalendarDate(2026, 12, day), schedules);

            assertEquals(1, timeline.allDay.size());
            assertTrue(timeline.placed.isEmpty());
            DayTimeline.Entry entry = timeline.allDay.get(0);
            assertTrue(entry.timeUnreadable);
            assertTrue(entry.isAllDay());
            assertEquals("시간 확인 필요", entry.detail);
        }
        assertTrue(buildSchedulesOnly(new CalendarDate(2026, 12, 23), schedules).isEmpty());
        assertTrue(buildSchedulesOnly(new CalendarDate(2026, 12, 27), schedules).isEmpty());
    }

    @Test
    public void build_scheduleWithReversedDates_placesAllDayNeedsCheckOnlyOnStartDate() {
        Schedule reversedDates = schedule(1L, "날짜 역전", "2026-12-26T10:00:00", "2026-12-24T15:00:00");
        List<Schedule> schedules = Collections.singletonList(reversedDates);

        DayTimeline startDate = buildSchedulesOnly(new CalendarDate(2026, 12, 26), schedules);
        assertEquals(1, startDate.allDay.size());
        assertTrue(startDate.placed.isEmpty());
        assertTrue(startDate.allDay.get(0).timeUnreadable);
        assertEquals("시간 확인 필요", startDate.allDay.get(0).detail);
        assertFalse(startDate.allDay.get(0).fromPrevDay);
        assertFalse(startDate.allDay.get(0).toNextDay);

        assertTrue(buildSchedulesOnly(new CalendarDate(2026, 12, 24), schedules).isEmpty());
        assertTrue(buildSchedulesOnly(new CalendarDate(2026, 12, 25), schedules).isEmpty());

        Schedule reversedSameDay = schedule(2L, "같은 날 역전", "2026-12-24T15:00:00", "2026-12-24T10:00:00");
        DayTimeline sameDay = buildSchedulesOnly(
                new CalendarDate(2026, 12, 24), Collections.singletonList(reversedSameDay));
        assertEquals(1, sameDay.allDay.size());
        assertEquals("시간 확인 필요", sameDay.allDay.get(0).detail);
    }

    @Test
    public void build_shortBlockNearMidnight_clampsDrawRangeTo1420Through1440() {
        Schedule nearMidnight = schedule(1L, "자정 직전", "2026-12-24T23:50:00", "2026-12-24T23:55:00");
        Schedule middayShort = schedule(2L, "짧은 일정", "2026-12-24T10:00:00", "2026-12-24T10:05:00");

        DayTimeline timeline = buildSchedulesOnly(
                new CalendarDate(2026, 12, 24), Arrays.asList(nearMidnight, middayShort));

        assertEquals(2, timeline.placed.size());
        assertEquals(10 * 60, timeline.placed.get(0).drawStartMinute);
        assertEquals(10 * 60 + 20, timeline.placed.get(0).drawEndMinute);

        DayTimeline.Placed last = timeline.placed.get(1);
        assertEquals(23 * 60 + 50, last.entry.startMinute);
        assertEquals(23 * 60 + 55, last.entry.endMinute);
        assertEquals(1420, last.drawStartMinute);
        assertEquals(1440, last.drawEndMinute);
    }

    @Test
    public void build_overlappingBlocks_assignsDistinctColumnsAndSharedColumnCount() {
        List<Schedule> schedules = Arrays.asList(
                schedule(1L, "A", "2026-12-24T10:00:00", "2026-12-24T12:00:00"),
                schedule(2L, "B", "2026-12-24T10:30:00", "2026-12-24T12:30:00"),
                schedule(3L, "C", "2026-12-24T11:00:00", "2026-12-24T13:00:00"));

        DayTimeline timeline = buildSchedulesOnly(new CalendarDate(2026, 12, 24), schedules);

        assertEquals(3, timeline.placed.size());
        assertPlacedColumn(timeline.placed.get(0), "A", 0, 3);
        assertPlacedColumn(timeline.placed.get(1), "B", 1, 3);
        assertPlacedColumn(timeline.placed.get(2), "C", 2, 3);
    }

    @Test
    public void build_nonOverlappingAndTouchingBlocks_eachGetsSingleColumn() {
        List<Schedule> schedules = Arrays.asList(
                schedule(1L, "A", "2026-12-24T09:00:00", "2026-12-24T10:00:00"),
                schedule(2L, "B", "2026-12-24T10:00:00", "2026-12-24T11:00:00"),
                schedule(3L, "C", "2026-12-24T13:00:00", "2026-12-24T14:00:00"));

        DayTimeline timeline = buildSchedulesOnly(new CalendarDate(2026, 12, 24), schedules);

        assertEquals(3, timeline.placed.size());
        assertPlacedColumn(timeline.placed.get(0), "A", 0, 1);
        assertPlacedColumn(timeline.placed.get(1), "B", 0, 1);
        assertPlacedColumn(timeline.placed.get(2), "C", 0, 1);
    }

    @Test
    public void build_whenEarlierColumnFreesUpInGroup_reusesLeftmostEmptyColumn() {
        List<Schedule> schedules = Arrays.asList(
                schedule(1L, "A", "2026-12-24T09:00:00", "2026-12-24T10:00:00"),
                schedule(2L, "B", "2026-12-24T09:30:00", "2026-12-24T12:00:00"),
                schedule(3L, "C", "2026-12-24T10:00:00", "2026-12-24T11:00:00"),
                schedule(4L, "D", "2026-12-24T14:00:00", "2026-12-24T15:00:00"));

        DayTimeline timeline = buildSchedulesOnly(new CalendarDate(2026, 12, 24), schedules);

        assertEquals(4, timeline.placed.size());
        assertPlacedColumn(timeline.placed.get(0), "A", 0, 2);
        assertPlacedColumn(timeline.placed.get(1), "B", 1, 2);
        assertPlacedColumn(timeline.placed.get(2), "C", 0, 2);
        assertPlacedColumn(timeline.placed.get(3), "D", 0, 1);
    }

    @Test
    public void build_countsAndIsEmpty_reflectClassesAllDayAndTimedSchedules() {
        Map<String, SemesterPeriod> periods = Collections.singletonMap(
                SPRING_2026, period(2026, 3, 2, 2026, 6, 19));
        Course splitCourse = course(1L, SPRING_2026, "데이터베이스", "201",
                new CourseTime(0, 1, 1),
                new CourseTime(0, 4, 1));
        List<Schedule> schedules = Arrays.asList(
                schedule(10L, "종일 일정", "2026-03-09T00:00:00", "2026-03-09T23:59:00"),
                schedule(11L, "오후 미팅", "2026-03-09T15:00:00", "2026-03-09T16:00:00"),
                schedule(12L, "다른 날", "2026-03-10T10:00:00", "2026-03-10T11:00:00"));

        DayTimeline populated = DayTimeline.build(
                new CalendarDate(2026, 3, 9), Collections.singletonList(splitCourse),
                periods, PeriodTimeSettings.DEFAULT, schedules);

        assertEquals(SPRING_2026, populated.semester);
        assertEquals(2, populated.classCount);
        assertEquals(2, populated.scheduleCount);
        assertEquals(1, populated.allDay.size());
        assertEquals(3, populated.placed.size());
        assertFalse(populated.isEmpty());

        DayTimeline allDayOnly = buildSchedulesOnly(
                new CalendarDate(2026, 3, 9), Collections.singletonList(schedules.get(0)));
        assertEquals(0, allDayOnly.classCount);
        assertEquals(1, allDayOnly.scheduleCount);
        assertFalse(allDayOnly.isEmpty());

        DayTimeline empty = DayTimeline.build(null, null, null, null, null);
        assertNull(empty.semester);
        assertEquals(0, empty.classCount);
        assertEquals(0, empty.scheduleCount);
        assertTrue(empty.isEmpty());
    }

    @Test
    public void firstScrollMinute_returnsThirtyMinutesBeforeEarliestOrDefaultAndClampsAtZero() {
        DayTimeline empty = buildSchedulesOnly(new CalendarDate(2026, 12, 24), Collections.<Schedule>emptyList());
        assertEquals(DayTimeline.DEFAULT_SCROLL_MINUTE, empty.firstScrollMinute());

        DayTimeline allDayOnly = buildSchedulesOnly(
                new CalendarDate(2026, 12, 24),
                Collections.singletonList(schedule(1L, "종일", "2026-12-24T00:00:00", "2026-12-24T23:59:00")));
        assertEquals(DayTimeline.DEFAULT_SCROLL_MINUTE, allDayOnly.firstScrollMinute());

        DayTimeline normal = buildSchedulesOnly(
                new CalendarDate(2026, 12, 24),
                Arrays.asList(
                        schedule(2L, "오후", "2026-12-24T14:00:00", "2026-12-24T15:00:00"),
                        schedule(3L, "오전", "2026-12-24T10:30:00", "2026-12-24T11:30:00")));
        assertEquals(10 * 60, normal.firstScrollMinute());

        DayTimeline veryEarly = buildSchedulesOnly(
                new CalendarDate(2026, 12, 24),
                Collections.singletonList(schedule(4L, "새벽", "2026-12-24T00:10:00", "2026-12-24T01:00:00")));
        assertEquals(0, veryEarly.firstScrollMinute());

        DayTimeline lateShort = buildSchedulesOnly(
                new CalendarDate(2026, 12, 24),
                Collections.singletonList(schedule(5L, "자정 직전", "2026-12-24T23:50:00", "2026-12-24T23:55:00")));
        assertEquals(1390, lateShort.firstScrollMinute());
    }

    private static DayTimeline buildSchedulesOnly(CalendarDate date, List<Schedule> schedules) {
        return DayTimeline.build(date, Collections.<Course>emptyList(),
                Collections.<String, SemesterPeriod>emptyMap(), PeriodTimeSettings.DEFAULT, schedules);
    }

    private static void assertPlacedColumn(DayTimeline.Placed placed, String title, int column, int columnCount) {
        assertEquals("title", title, placed.entry.title);
        assertEquals("column", column, placed.column);
        assertEquals("columnCount", columnCount, placed.columnCount);
    }

    private static SemesterPeriod period(int startY, int startM, int startD, int endY, int endM, int endD) {
        return new SemesterPeriod(new CalendarDate(startY, startM, startD), new CalendarDate(endY, endM, endD));
    }

    private static Course course(Long id, String semester, String title, String room, CourseTime... times) {
        return new Course(id, semester, title, "", room, 3, true, false, null, Arrays.asList(times));
    }

    private static Schedule schedule(Long id, String title, String startTime, String endTime) {
        return new Schedule(id, title, "", startTime, endTime);
    }
}
