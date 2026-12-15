package com.example.timetable.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 한 학기의 개강일~종강일(양 끝 포함). 바뀌지 않는 값이다.
 * 저장 문자열 변환과 저장 전 검사(validate)도 이 클래스가 맡는다.
 */
public final class SemesterPeriod {

    private static final String SEPARATOR = "~";
    private static final char SEPARATOR_CHAR = '~';
    // "2026-03-02~2026-06-19"
    private static final int STORED_LENGTH = 21;

    private final CalendarDate start;
    private final CalendarDate end;

    /** 종강일이 개강일보다 빠르면 IllegalArgumentException. 같은 날(하루짜리)은 허용한다. */
    public SemesterPeriod(CalendarDate start, CalendarDate end) {
        if (start == null || end == null) {
            throw new IllegalArgumentException("start and end are required");
        }
        if (end.compareTo(start) < 0) {
            throw new IllegalArgumentException("end is before start");
        }
        this.start = start;
        this.end = end;
    }

    public CalendarDate getStart() {
        return start;
    }

    public CalendarDate getEnd() {
        return end;
    }

    public boolean contains(CalendarDate date) {
        if (date == null) return false;
        return start.compareTo(date) <= 0 && date.compareTo(end) <= 0;
    }

    /** 하루라도 같은 날이 있으면 겹친다(한쪽 종강일 = 다른 쪽 개강일도 겹침). */
    public boolean overlaps(SemesterPeriod other) {
        if (other == null) return false;
        return start.compareTo(other.end) <= 0 && other.start.compareTo(end) <= 0;
    }

    /** 저장용 "2026-03-02~2026-06-19" */
    public String format() {
        return start.format() + SEPARATOR + end.format();
    }

    /** 목록 표시용 "2026-03-02 ~ 2026-06-19" */
    public String displayText() {
        return start.format() + " " + SEPARATOR + " " + end.format();
    }

    /** 저장 문자열을 읽는다. null·형식 오류·없는 날짜·종강일 < 개강일이면 null(= 미설정). */
    public static SemesterPeriod parse(String text) {
        if (text == null || text.length() != STORED_LENGTH) return null;
        if (text.charAt(10) != SEPARATOR_CHAR) return null;

        CalendarDate start = CalendarDate.parse(text.substring(0, 10));
        CalendarDate end = CalendarDate.parse(text.substring(11));
        if (start == null || end == null || end.compareTo(start) < 0) return null;
        return new SemesterPeriod(start, end);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof SemesterPeriod)) return false;
        SemesterPeriod that = (SemesterPeriod) other;
        return start.equals(that.start) && end.equals(that.end);
    }

    @Override
    public int hashCode() {
        return 31 * start.hashCode() + end.hashCode();
    }

    @Override
    public String toString() {
        return format();
    }

    // ============================ 저장 전 검사 ============================

    public enum Problem { INCOMPLETE, END_BEFORE_START, OVERLAPS }

    /** 검사 결과. problem이 null이면 저장해도 된다. */
    public static final class Validation {
        public final Problem problem;
        /** OVERLAPS일 때 겹친 학기 이름(학기 순서대로). 그 밖에는 빈 목록. */
        public final List<String> overlapping;
        /** 화면에 보여 줄 안내 문구. 통과면 null. */
        public final String message;

        private Validation(Problem problem, List<String> overlapping, String message) {
            this.problem = problem;
            this.overlapping = Collections.unmodifiableList(overlapping);
            this.message = message;
        }

        public boolean isOk() {
            return problem == null;
        }

        private static Validation ok() {
            return new Validation(null, new ArrayList<>(), null);
        }

        private static Validation fail(Problem problem, String message) {
            return new Validation(problem, new ArrayList<>(), message);
        }
    }

    /**
     * 새로 저장하려는 기간을 검사한다. 같은 학기의 기존 값은 수정 대상이라 비교하지 않는다.
     *
     * @param saved 저장된 전체(학기 이름 → 기간)
     * @param order 학기 표시 순서. 겹친 학기를 이 순서로 나열한다
     */
    public static Validation validate(String semester, CalendarDate start, CalendarDate end,
                                      Map<String, SemesterPeriod> saved, List<String> order) {
        if (start == null || end == null) {
            return Validation.fail(Problem.INCOMPLETE, "개강일과 종강일을 모두 골라 주세요.");
        }
        if (end.compareTo(start) < 0) {
            return Validation.fail(Problem.END_BEFORE_START, "종강일은 개강일 이후여야 합니다.");
        }

        SemesterPeriod candidate = new SemesterPeriod(start, end);
        List<String> overlapping = findOverlapping(semester, candidate, saved, order);
        if (overlapping.isEmpty()) return Validation.ok();

        String message = overlapMessage(candidate, overlapping, saved, order);
        return new Validation(Problem.OVERLAPS, overlapping, message);
    }

    // 학기 순서 목록에 있는 이름을 먼저, 목록 밖 이름은 가나다순으로 뒤에 둔다.
    static List<String> findOverlapping(String semester, SemesterPeriod candidate,
                                        Map<String, SemesterPeriod> saved, List<String> order) {
        List<String> inOrder = new ArrayList<>();
        List<String> others = new ArrayList<>();
        if (saved == null) return inOrder;

        for (Map.Entry<String, SemesterPeriod> entry : saved.entrySet()) {
            String name = entry.getKey();
            SemesterPeriod period = entry.getValue();
            if (name == null || period == null || name.equals(semester)) continue;
            if (!candidate.overlaps(period)) continue;

            if (order != null && order.contains(name)) {
                inOrder.add(name);
            } else {
                others.add(name);
            }
        }
        if (order != null) {
            Collections.sort(inOrder, (a, b) -> Integer.compare(order.indexOf(a), order.indexOf(b)));
        }
        Collections.sort(others);
        inOrder.addAll(others);
        return inOrder;
    }

    // 겹친 학기가 하나면 어느 날짜로 옮기면 되는지까지 알려 준다.
    static String overlapMessage(SemesterPeriod candidate, List<String> overlapping,
                                 Map<String, SemesterPeriod> saved, List<String> order) {
        String lead = joinNames(overlapping)
                + particleWaGwa(overlapping.get(overlapping.size() - 1))
                + " 기간이 겹칩니다. ";
        if (overlapping.size() > 1) {
            return lead + "다른 학기와 겹치지 않게 골라 주세요.";
        }

        SemesterPeriod other = saved.get(overlapping.get(0));
        // 상대 학기가 먼저 시작하면 개강일을 그 뒤로, 나중에 시작하면 종강일을 그 앞으로 옮기라고 한다.
        if (other.start.compareTo(candidate.start) <= 0) {
            return lead + "개강일을 " + other.end.plusDays(1).format() + " 이후로 골라 주세요.";
        }
        return lead + "종강일을 " + other.start.plusDays(-1).format() + " 이전으로 골라 주세요.";
    }

    // String.join은 API 26부터라 minSdk 24에서는 직접 잇는다.
    private static String joinNames(List<String> names) {
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) joined.append(", ");
            joined.append(names.get(i));
        }
        return joined.toString();
    }

    /** 이름 뒤에 붙일 "와/과". 마지막 글자가 한글이 아니면 받침을 알 수 없어 "와(과)". */
    static String particleWaGwa(String name) {
        if (name == null || name.isEmpty()) return "와(과)";
        char last = name.charAt(name.length() - 1);
        // 완성형 한글(가~힣)은 28자마다 받침 없는 글자가 온다. 나머지가 0이 아니면 받침이 있다.
        if (last < '가' || last > '힣') return "와(과)";
        boolean hasFinalConsonant = (last - '가') % 28 != 0;
        return hasFinalConsonant ? "과" : "와";
    }
}
