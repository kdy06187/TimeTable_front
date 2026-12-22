package com.example.timetable.utils;

import com.example.timetable.entity.Course;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsTime;

import java.util.ArrayList;
import java.util.List;

/**
 * 하루 창(날짜를 누르면 뜨는 아래 창)의 문구와 "보일지 말지" 판단.
 * 화면 코드에서 떼어 두어 단위 테스트할 수 있다.
 */
public final class DaySheetRules {

    private static final String[] WEEKDAYS_FROM_MONDAY = {"월", "화", "수", "목", "금", "토", "일"};

    private DaySheetRules() {
    }

    /** "12월 14일 (월)" */
    public static String title(CalendarDate date) {
        String weekday = WEEKDAYS_FROM_MONDAY[date.dayOfWeekMondayZero()];
        return date.getMonth() + "월 " + date.getDay() + "일 (" + weekday + ")";
    }

    /**
     * "2학년 2학기 · 수업 3개 · 일정 2개". 학기가 없으면 학기 부분을 뺀다.
     * 과목을 아직 못 불러왔으면 수업 개수 대신 "수업 불러오는 중".
     */
    public static String subtitle(String semester, int classCount, int scheduleCount, boolean coursesLoaded) {
        String classPart = coursesLoaded ? "수업 " + classCount + "개" : "수업 불러오는 중";
        String counts = classPart + " · 일정 " + scheduleCount + "개";
        if (semester == null) return counts;
        return semester + " · " + counts;
    }

    /** 마감이 있을 때만 끝에 " · 마감 1개"를 붙인다. */
    public static String subtitle(String semester, int classCount, int scheduleCount,
                                  boolean coursesLoaded, int deadlineCount) {
        String text = subtitle(semester, classCount, scheduleCount, coursesLoaded);
        return deadlineCount == 0 ? text : text + " · 마감 " + deadlineCount + "개";
    }

    /** "23:59 마감 · 자료구조 · 실습 보고서 · 미제출". 마감일이 있는 과제만 넘긴다. */
    public static String deadlineLine(CourseAssignment item, long now) {
        Assignment assignment = item.assignment();
        return LmsTime.koreanTime(assignment.dueAt()) + " 마감 · " + item.courseName()
                + " · " + assignment.name() + " · " + AssignmentText.status(assignment, now);
    }

    /** 타임라인은 수업·일정이 없다고 확인되었을 때만 숨긴다. 아직 못 불러왔으면 보인다. */
    public static boolean showsTimeline(boolean timelineEmpty, Boolean coursesLoaded, Boolean schedulesLoaded) {
        return !showsEmptyState(timelineEmpty, coursesLoaded, schedulesLoaded);
    }

    /** 낼 과제가 있는 날에 "쉬는 날입니다"라고 하지 않도록 마감도 없을 때만 안내한다. */
    public static boolean showsEmptyState(boolean timelineEmpty, Boolean coursesLoaded,
                                          Boolean schedulesLoaded, int deadlineCount) {
        return deadlineCount == 0 && showsEmptyState(timelineEmpty, coursesLoaded, schedulesLoaded);
    }

    /** 빈 안내는 정말 비었을 때만: 수업과 일정 목록을 둘 다 불러온 뒤에도 아무것도 없을 때. */
    public static boolean showsEmptyState(boolean timelineEmpty, Boolean coursesLoaded, Boolean schedulesLoaded) {
        return timelineEmpty
                && Boolean.TRUE.equals(coursesLoaded)
                && Boolean.TRUE.equals(schedulesLoaded);
    }

    /** "학기 기간이 없어 수업은 표시되지 않습니다." 안내: 날짜가 어느 학기 기간에도 없고, 과목은 하나라도 있을 때. */
    public static boolean showsNoPeriodNotice(String semester, List<Course> courses) {
        return semester == null && courses != null && !courses.isEmpty();
    }

    /** 스크린 리더가 읽을 블록 설명. 예: "수업, 자료구조, 3~4교시 11:30~13:20 · 공학관 301" */
    public static String blockDescription(DayTimeline.Entry entry) {
        String kind = entry.kind == DayTimeline.Entry.Kind.CLASS ? "수업" : "일정";
        StringBuilder text = new StringBuilder(kind).append(", ").append(textOrEmpty(entry.title));
        if (entry.detail != null && !entry.detail.isEmpty()) {
            text.append(", ").append(entry.detail);
        }
        return text.toString();
    }

    /** 길게 누르면 뜨는 전체 문구: 제목, 다음 줄에 상세. 블록이 좁아 줄여 보인 글자를 다 읽을 수 있게 한다. */
    public static String blockFullText(DayTimeline.Entry entry) {
        String title = textOrEmpty(entry.title);
        if (entry.detail == null || entry.detail.isEmpty()) return title;
        return title + "\n" + entry.detail;
    }

    /** semester 학기의 과목만. 학기 이름이 비어 있는 과목은 건너뛴다. */
    public static List<Course> coursesOf(String semester, List<Course> courses) {
        List<Course> result = new ArrayList<>();
        if (semester == null || courses == null) return result;
        for (Course course : courses) {
            if (course != null && semester.equals(course.getSemester())) result.add(course);
        }
        return result;
    }

    private static String textOrEmpty(String text) {
        return text != null ? text : "";
    }
}
