package com.example.timetable.utils;

import com.example.timetable.entity.Course;
import com.example.timetable.entity.Schedule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 하루 창에 보여 줄 내용을 한 번에 계산한다: 맨 위 "종일" 줄 항목과,
 * 시간 위치에 놓을 수업·일정 블록(겹치면 가로로 나란히 놓을 열 번호까지).
 * 안드로이드에 기대지 않는 순수 Java 클래스다. 시각은 자정부터의 분(0~1440)으로 다룬다.
 */
public final class DayTimeline {

    public static final int MINUTES_PER_DAY = 1440;
    /** 짧은 블록도 글자가 보이도록 그릴 때 보장하는 최소 길이. */
    public static final int MIN_VISIBLE_MINUTES = 20;
    public static final int DEFAULT_SCROLL_MINUTE = 9 * 60;

    private static final int SCROLL_MARGIN_MINUTES = 30;
    private static final String TIME_UNREADABLE_TEXT = "시간 확인 필요";

    /** 하루 창의 항목 하나(수업 또는 일정). */
    public static final class Entry {
        public enum Kind { CLASS, SCHEDULE }

        public final Kind kind;
        /** 과목 id 또는 일정 id */
        public final Long id;
        public final String title;
        public final String detail;
        /** 이 날 안의 구간(자정부터의 분) */
        public final int startMinute;
        public final int endMinute;
        public final boolean fromPrevDay;
        public final boolean toNextDay;
        /** 시각을 읽지 못한 일정. 종일 줄에 "시간 확인 필요"로 나온다. */
        public final boolean timeUnreadable;
        /** 일정이면 원본(수정 화면 진입용), 수업이면 null */
        public final Schedule schedule;

        Entry(Kind kind, Long id, String title, String detail, int startMinute, int endMinute,
              boolean fromPrevDay, boolean toNextDay, boolean timeUnreadable, Schedule schedule) {
            this.kind = kind;
            this.id = id;
            this.title = title;
            this.detail = detail;
            this.startMinute = startMinute;
            this.endMinute = endMinute;
            this.fromPrevDay = fromPrevDay;
            this.toNextDay = toNextDay;
            this.timeUnreadable = timeUnreadable;
            this.schedule = schedule;
        }

        /** 종일 줄에 넣을 항목인지. 수업은 하루를 다 채워도 시간 블록으로 둔다. */
        public boolean isAllDay() {
            if (kind == Kind.CLASS) return false;
            return timeUnreadable || coversWholeDay(startMinute, endMinute);
        }
    }

    /** 타임라인에 놓을 위치가 정해진 블록. 왼쪽 = column/columnCount, 폭 = 1/columnCount. */
    public static final class Placed {
        public final Entry entry;
        public final int column;
        public final int columnCount;
        /** 최소 높이와 하루 끝(1440) 맞춤을 반영한 그릴 구간 */
        public final int drawStartMinute;
        public final int drawEndMinute;

        Placed(Entry entry, int column, int columnCount, int drawStartMinute, int drawEndMinute) {
            this.entry = entry;
            this.column = column;
            this.columnCount = columnCount;
            this.drawStartMinute = drawStartMinute;
            this.drawEndMinute = drawEndMinute;
        }
    }

    /** 날짜가 속한 학기. 없으면 null. */
    public final String semester;
    public final List<Entry> allDay;
    public final List<Placed> placed;
    public final int classCount;
    /** 종일 줄 일정 + 시간 블록 일정 */
    public final int scheduleCount;

    private DayTimeline(String semester, List<Entry> allDay, List<Placed> placed,
                        int classCount, int scheduleCount) {
        this.semester = semester;
        this.allDay = Collections.unmodifiableList(allDay);
        this.placed = Collections.unmodifiableList(placed);
        this.classCount = classCount;
        this.scheduleCount = scheduleCount;
    }

    public boolean isEmpty() {
        return allDay.isEmpty() && placed.isEmpty();
    }

    /** 처음 스크롤 위치: 첫 블록 30분 앞(0 이상). 블록이 없으면 09:00. */
    public int firstScrollMinute() {
        if (placed.isEmpty()) return DEFAULT_SCROLL_MINUTE;
        int earliest = MINUTES_PER_DAY;
        for (Placed block : placed) {
            earliest = Math.min(earliest, block.drawStartMinute);
        }
        return Math.max(0, earliest - SCROLL_MARGIN_MINUTES);
    }

    /** 그 날의 수업과 일정을 모아 하루 창 내용을 만든다. 어떤 입력이 null이어도 예외 없이 빈 부분으로 둔다. */
    public static DayTimeline build(CalendarDate date, List<Course> courses,
                                    Map<String, SemesterPeriod> periods,
                                    PeriodTimeSettings settings, List<Schedule> schedules) {
        String semester = DailyClassFinder.semesterOn(date, periods);
        List<Entry> allDay = new ArrayList<>();
        List<Entry> timed = new ArrayList<>();

        List<DailyClassFinder.ClassBlock> classes =
                DailyClassFinder.classesOn(date, courses, periods, settings);
        for (DailyClassFinder.ClassBlock block : classes) {
            timed.add(classEntry(block));
        }

        int scheduleCount = 0;
        if (date != null && schedules != null) {
            for (Schedule schedule : schedules) {
                Entry entry = entryOn(date, schedule);
                if (entry == null) continue;
                scheduleCount++;
                if (entry.isAllDay()) {
                    allDay.add(entry);
                } else {
                    timed.add(entry);
                }
            }
        }
        return new DayTimeline(semester, allDay, place(timed), classes.size(), scheduleCount);
    }

    // ============================ 수업 항목 ============================

    static Entry classEntry(DailyClassFinder.ClassBlock block) {
        return new Entry(Entry.Kind.CLASS, block.courseId, block.title, classDetail(block),
                block.startMinute, block.endMinute, false, false, false, null);
    }

    /** "3~4교시 11:30~13:20 · 공학관 301". 강의실이 비었거나 공백뿐이면 강의실 부분을 뺀다. */
    static String classDetail(DailyClassFinder.ClassBlock block) {
        String label = block.label();
        if (block.room == null || block.room.trim().isEmpty()) return label;
        return label + " · " + block.room.trim();
    }

    // ============================ 일정 나누기 ============================

    /**
     * 일정이 date에 차지하는 구간. 이 날에 걸치지 않으면 null.
     * 시각을 읽을 수 없거나 끝이 시작보다 이르면 날짜만 보고 종일 줄 항목("시간 확인 필요")으로 만든다.
     */
    static Entry entryOn(CalendarDate date, Schedule schedule) {
        if (date == null || schedule == null) return null;

        ScheduleOverlap.DateTime start = ScheduleOverlap.parseDateTime(schedule.getStartTime());
        ScheduleOverlap.DateTime end = ScheduleOverlap.parseDateTime(schedule.getEndTime());
        if (start == null || end == null || end.isBefore(start)) {
            return unreadableEntryOn(date, schedule);
        }

        CalendarDate first = start.date;
        CalendarDate last = ScheduleOverlap.lastDate(start, end);
        if (date.compareTo(first) < 0 || date.compareTo(last) > 0) return null;

        boolean fromPrevDay = date.compareTo(first) > 0;
        boolean toNextDay = date.compareTo(last) < 0;
        int startMinute = fromPrevDay ? 0 : start.minuteOfDay;
        int endMinute = toNextDay ? MINUTES_PER_DAY : endMinuteOnLastDay(last, end);

        String detail = coversWholeDay(startMinute, endMinute)
                ? dateRangeText(first, last)
                : timeRangeText(startMinute, endMinute, fromPrevDay, toNextDay);
        return scheduleEntry(schedule, detail, startMinute, endMinute,
                fromPrevDay, toNextDay, false);
    }

    // 다음 날 00:00에 끝나면 마지막 날을 하루 앞으로 당겼으므로, 그 날은 하루 끝(1440)까지다.
    static int endMinuteOnLastDay(CalendarDate last, ScheduleOverlap.DateTime end) {
        boolean trimmed = !last.equals(end.date);
        return trimmed ? MINUTES_PER_DAY : end.minuteOfDay;
    }

    /**
     * 시각이 깨진 일정: 앞 10자리 날짜로 범위를 잡는다.
     * 끝 날짜를 못 읽거나 시작보다 이르면 시작 날짜 하루만. 시작 날짜도 못 읽으면 null.
     */
    static Entry unreadableEntryOn(CalendarDate date, Schedule schedule) {
        CalendarDate first = CalendarDate.parse(schedule.getStartTime());
        if (first == null) return null;
        CalendarDate end = CalendarDate.parse(schedule.getEndTime());
        CalendarDate last = (end == null || end.compareTo(first) < 0) ? first : end;
        if (date.compareTo(first) < 0 || date.compareTo(last) > 0) return null;

        boolean fromPrevDay = date.compareTo(first) > 0;
        boolean toNextDay = date.compareTo(last) < 0;
        return scheduleEntry(schedule, TIME_UNREADABLE_TEXT, 0, MINUTES_PER_DAY,
                fromPrevDay, toNextDay, true);
    }

    private static Entry scheduleEntry(Schedule schedule, String detail, int startMinute, int endMinute,
                                       boolean fromPrevDay, boolean toNextDay, boolean timeUnreadable) {
        return new Entry(Entry.Kind.SCHEDULE, schedule.getId(), schedule.getTitle(), detail,
                startMinute, endMinute, fromPrevDay, toNextDay, timeUnreadable, schedule);
    }

    /** 0분에 시작해 23:59 이후까지 가면 하루 전체를 덮는다고 본다. */
    static boolean coversWholeDay(int startMinute, int endMinute) {
        return startMinute == 0 && endMinute >= MINUTES_PER_DAY - 1;
    }

    /** "14:00~15:30", 전날부터면 "~15:30 (전날부터)", 다음 날로 이어지면 "14:00~ (다음 날까지)". */
    static String timeRangeText(int startMinute, int endMinute, boolean fromPrevDay, boolean toNextDay) {
        String from = PeriodTimeCalculator.formatTime(startMinute);
        String to = PeriodTimeCalculator.formatTime(endMinute);
        if (fromPrevDay) return "~" + to + " (전날부터)";
        if (toNextDay) return from + "~ (다음 날까지)";
        return from + "~" + to;
    }

    /** 종일 칩 부제목 "12/24 ~ 1/2". 하루짜리면 "12/24". */
    static String dateRangeText(CalendarDate first, CalendarDate last) {
        String from = first.getMonth() + "/" + first.getDay();
        if (first.equals(last)) return from;
        return from + " ~ " + last.getMonth() + "/" + last.getDay();
    }

    // ============================ 열 배치 ============================

    /**
     * 블록들의 그릴 구간과 열을 정한다.
     * 서로 이어서 겹치는 블록을 한 묶음으로 보고, 묶음 안에서 비어 있는 가장 왼쪽 열에 넣는다.
     * 묶음의 열 수가 그 묶음 블록들의 columnCount가 된다(제한 없음).
     */
    static List<Placed> place(List<Entry> timed) {
        List<Slot> slots = new ArrayList<>();
        if (timed == null) return new ArrayList<>();
        for (Entry entry : timed) {
            if (entry != null) slots.add(new Slot(entry));
        }
        Collections.sort(slots, DRAW_ORDER);

        List<Placed> result = new ArrayList<>();
        List<Slot> group = new ArrayList<>();
        List<Integer> columnEnds = new ArrayList<>();
        int groupEnd = 0;
        for (Slot slot : slots) {
            if (!group.isEmpty() && slot.drawStart >= groupEnd) {
                finishGroup(group, columnEnds.size(), result);
                group.clear();
                columnEnds.clear();
            }
            slot.column = pickColumn(columnEnds, slot.drawStart);
            if (slot.column == columnEnds.size()) {
                columnEnds.add(slot.drawEnd);
            } else {
                columnEnds.set(slot.column, slot.drawEnd);
            }
            groupEnd = group.isEmpty() ? slot.drawEnd : Math.max(groupEnd, slot.drawEnd);
            group.add(slot);
        }
        finishGroup(group, columnEnds.size(), result);
        return result;
    }

    /** 그릴 끝: 최소 높이를 보장하되 하루 끝(1440)을 넘지 않는다. */
    static int drawEndOf(int startMinute, int endMinute) {
        int wanted = Math.max(endMinute, startMinute + MIN_VISIBLE_MINUTES);
        return Math.min(MINUTES_PER_DAY, wanted);
    }

    /** 그릴 시작: 자정 직전 짧은 블록은 1440에서 잘린 만큼 위로 올린다(23:50~23:55 → 1420~1440). */
    static int drawStartOf(int startMinute, int drawEnd) {
        return Math.min(startMinute, drawEnd - MIN_VISIBLE_MINUTES);
    }

    /** 마지막 블록이 start 이전에 끝난 가장 왼쪽 열. 없으면 새 열 번호(= 지금 열 수). */
    static int pickColumn(List<Integer> columnEnds, int start) {
        for (int column = 0; column < columnEnds.size(); column++) {
            // 맞닿음(끝 = 시작)은 겹침이 아니라 같은 열을 다시 쓸 수 있다.
            if (columnEnds.get(column) <= start) return column;
        }
        return columnEnds.size();
    }

    private static void finishGroup(List<Slot> group, int columnCount, List<Placed> result) {
        for (Slot slot : group) {
            result.add(new Placed(slot.entry, slot.column, columnCount, slot.drawStart, slot.drawEnd));
        }
    }

    /** 배치 계산 중에만 쓰는 작업용 칸. */
    private static final class Slot {
        final Entry entry;
        final int drawStart;
        final int drawEnd;
        int column;

        Slot(Entry entry) {
            this.entry = entry;
            this.drawEnd = drawEndOf(entry.startMinute, entry.endMinute);
            this.drawStart = drawStartOf(entry.startMinute, drawEnd);
        }
    }

    // 시작 → 긴 것 먼저 → 수업 먼저 → 제목
    private static final Comparator<Slot> DRAW_ORDER = (a, b) -> {
        if (a.drawStart != b.drawStart) return Integer.compare(a.drawStart, b.drawStart);
        if (a.drawEnd != b.drawEnd) return Integer.compare(b.drawEnd, a.drawEnd);
        if (a.entry.kind != b.entry.kind) return a.entry.kind == Entry.Kind.CLASS ? -1 : 1;
        return DailyClassFinder.compareText(a.entry.title, b.entry.title);
    };
}
