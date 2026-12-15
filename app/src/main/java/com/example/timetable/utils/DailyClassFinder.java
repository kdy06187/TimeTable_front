package com.example.timetable.utils;

import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 날짜 하나를 넣으면 그 날 열리는 수업 목록(교시·시각 포함)을 돌려준다.
 * 날짜가 학기 기간 안에 있어야 그 학기 과목이 나온다. 안드로이드에 기대지 않는 순수 Java 클래스다.
 */
public final class DailyClassFinder {

    private DailyClassFinder() {
    }

    /** 그 날 한 과목의 수업 한 덩어리. 연속 교시는 하나로 합쳐져 있다. */
    public static final class ClassBlock {
        public final Long courseId;
        public final String title;
        public final String room;
        public final String semester;
        /** 끝 교시 포함. 예: 3~4교시면 3, 4 */
        public final int startPeriod;
        public final int endPeriod;
        /** 자정부터의 분. 예: 690(11:30), 800(13:20) */
        public final int startMinute;
        public final int endMinute;

        ClassBlock(Course course, int startPeriod, int endPeriod, int startMinute, int endMinute) {
            this.courseId = course.getId();
            this.title = course.getTitle();
            this.room = course.getRoom();
            this.semester = course.getSemester();
            this.startPeriod = startPeriod;
            this.endPeriod = endPeriod;
            this.startMinute = startMinute;
            this.endMinute = endMinute;
        }

        /** "3~4교시 11:30~13:20", 한 교시면 "2교시 10:30~11:20". */
        public String label() {
            String periods = startPeriod == endPeriod
                    ? startPeriod + "교시"
                    : startPeriod + "~" + endPeriod + "교시";
            return periods + " "
                    + PeriodTimeCalculator.formatTime(startMinute) + "~"
                    + PeriodTimeCalculator.formatTime(endMinute);
        }
    }

    /** 날짜가 속한 학기 이름. 없으면 null, 여러 개면 이름 사전순 첫째. */
    public static String semesterOn(CalendarDate date, Map<String, SemesterPeriod> periods) {
        List<String> names = new ArrayList<>(semestersOn(date, periods));
        if (names.isEmpty()) return null;
        Collections.sort(names);
        return names.get(0);
    }

    /**
     * 그 날 수업 목록. 시작 시각 → 과목명 순.
     * 입력이 null이거나 비어 있으면 빈 목록(예외 없음). settings가 null이면 기본 교시 시각을 쓴다.
     */
    public static List<ClassBlock> classesOn(CalendarDate date, List<Course> courses,
                                             Map<String, SemesterPeriod> periods,
                                             PeriodTimeSettings settings) {
        List<ClassBlock> result = new ArrayList<>();
        if (date == null || courses == null) return result;

        Set<String> semesters = semestersOn(date, periods);
        if (semesters.isEmpty()) return result;

        PeriodTimeSettings times = settings == null ? PeriodTimeSettings.DEFAULT : settings;
        int weekday = date.dayOfWeekMondayZero();
        for (Course course : courses) {
            if (!isShownInSemesters(course, semesters)) continue;
            for (int[] range : mergeRanges(periodRangesOn(course, weekday))) {
                result.add(toBlock(course, range, times));
            }
        }
        Collections.sort(result, BY_START_THEN_TITLE);
        return result;
    }

    /**
     * 날짜를 기간 안에 품은 학기 이름 모두. 정상 저장이라면 0~1개지만,
     * 겹친 기간이 들어와도 수업을 숨기지 않으려고 전부 돌려준다.
     */
    static Set<String> semestersOn(CalendarDate date, Map<String, SemesterPeriod> periods) {
        Set<String> names = new HashSet<>();
        if (date == null || periods == null) return names;

        for (Map.Entry<String, SemesterPeriod> entry : periods.entrySet()) {
            SemesterPeriod period = entry.getValue();
            if (entry.getKey() != null && period != null && period.contains(date)) {
                names.add(entry.getKey());
            }
        }
        return names;
    }

    // 학기 이름 완전 일치 + 오프라인 + 시간 정보가 있는 과목만 그 날 수업 후보다.
    static boolean isShownInSemesters(Course course, Set<String> semesters) {
        if (course == null || course.getSemester() == null) return false;
        if (!semesters.contains(course.getSemester())) return false;
        if (course.isOnline()) return false;
        List<CourseTime> times = course.getTimes();
        return times != null && !times.isEmpty();
    }

    /**
     * 그 요일의 교시 구간 {시작 교시, 끝 교시} 목록.
     * CourseTime.endTime은 끝 교시가 아니라 "몇 교시 동안"이라 끝 = 시작 + 교시 수 - 1.
     * 범위를 벗어난 시간은 그 시간만 건너뛴다.
     */
    static List<int[]> periodRangesOn(Course course, int weekday) {
        List<int[]> ranges = new ArrayList<>();
        for (CourseTime time : course.getTimes()) {
            if (time == null || time.getDayOfWeek() != weekday) continue;
            int start = time.getStartTime();
            int count = time.getEndTime();
            if (!isValidPeriodRange(start, count)) continue;
            ranges.add(new int[]{start, start + count - 1});
        }
        return ranges;
    }

    // start + count를 바로 더하면 아주 큰 값에서 넘칠 수 있어 남은 교시 수와 비교한다.
    static boolean isValidPeriodRange(int startPeriod, int periodCount) {
        if (startPeriod < 1 || periodCount < 1) return false;
        if (startPeriod > PeriodTimeCalculator.PERIOD_COUNT) return false;
        return periodCount <= PeriodTimeCalculator.PERIOD_COUNT - startPeriod + 1;
    }

    /**
     * 교시 구간을 시작 교시 순으로 정렬한 뒤, 이어지거나 겹치면 하나로 합친다.
     * 예: [3,4]+[5,5] → [3,5], [3,5]+[4,4] → [3,5](끝은 더 큰 쪽), [1,1]+[3,3] → 그대로 둘.
     */
    static List<int[]> mergeRanges(List<int[]> ranges) {
        List<int[]> sorted = new ArrayList<>(ranges);
        Collections.sort(sorted, (a, b) -> Integer.compare(a[0], b[0]));

        List<int[]> merged = new ArrayList<>();
        for (int[] range : sorted) {
            int[] last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            if (last != null && range[0] <= last[1] + 1) {
                last[1] = Math.max(last[1], range[1]);
            } else {
                merged.add(new int[]{range[0], range[1]});
            }
        }
        return merged;
    }

    private static ClassBlock toBlock(Course course, int[] range, PeriodTimeSettings times) {
        int first = times.getFirstStartMinute();
        int length = times.getClassMinutes();
        int rest = times.getBreakMinutes();
        int startMinute = PeriodTimeCalculator.startMinuteOf(range[0], first, length, rest);
        int endMinute = PeriodTimeCalculator.endMinuteOf(range[1], first, length, rest);
        return new ClassBlock(course, range[0], range[1], startMinute, endMinute);
    }

    private static final Comparator<ClassBlock> BY_START_THEN_TITLE = (a, b) -> {
        if (a.startMinute != b.startMinute) return Integer.compare(a.startMinute, b.startMinute);
        return compareText(a.title, b.title);
    };

    // 제목이 없는 과목은 맨 뒤로 보낸다.
    static int compareText(String a, String b) {
        if (a == null) return b == null ? 0 : 1;
        if (b == null) return -1;
        return a.compareTo(b);
    }
}
