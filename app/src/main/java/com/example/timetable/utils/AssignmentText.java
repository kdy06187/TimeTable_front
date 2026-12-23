package com.example.timetable.utils;

import com.example.timetable.lms.AssignmentRules;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.CourseSection;
import com.example.timetable.lms.LmsTime;

import java.util.List;

/** 과제 화면의 글자. 시각은 모두 한국 시각이고, 올해가 아닐 때만 연도를 붙인다. */
public final class AssignmentText {

    private static final String WEEKDAYS = "월화수목금토일";

    private AssignmentText() {
    }

    /** "12월 24일(목) 23:59 마감" */
    public static String due(Long dueAt, long now) {
        return dueAt == null ? "마감일 없음" : dateTime(dueAt, now) + " 마감";
    }

    /** "12월 24일(목) 23:59" */
    public static String dateTime(long millis, long now) {
        return date(millis, now) + "(" + weekday(millis) + ") " + LmsTime.koreanTime(millis);
    }

    /** "12월 22일 09:30에 LMS에서 받음" */
    public static String received(long fetchedAt, long now) {
        return date(fetchedAt, now) + " " + LmsTime.koreanTime(fetchedAt) + "에 LMS에서 받음";
    }

    public static String status(Assignment assignment, long now) {
        switch (AssignmentRules.statusOf(assignment)) {
            case EXCUSED:
                return "채점됨(면제)";
            case GRADED:
                return "채점됨";
            case LATE:
                return "지각";
            case SUBMITTED:
                return "제출";
            case NO_SUBMISSION:
                return "제출 없는 과제";
            default:
                return AssignmentRules.isOverdue(assignment, now) ? "미제출(마감 지남)" : "미제출";
        }
    }

    /** 과제를 고르는 목록의 한 줄. 이름이 같은 과제를 구별하도록 상태와 마감을 붙인다. */
    public static String choice(Assignment assignment, long now) {
        return assignment.name() + "\n" + status(assignment, now) + " · "
                + due(assignment.dueAt(), now);
    }

    /** 과제 설명 위에 보일 LMS 안내. 필요 없으면 null. */
    public static String descriptionGuide(Assignment assignment, boolean needsLms) {
        // 설명이 없는 것과 아직 모르는 것은 다르다.
        if (assignment.descriptionHtml() == null) {
            return "과제 설명을 아직 받지 않았습니다. LMS에서 확인해 주세요.";
        }
        return needsLms ? "일부 내용은 LMS에서 볼 수 있습니다" : null;
    }

    /** 화면 읽기용. "실습 보고서, 자료구조, 미제출, 12월 24일 목요일 23시 59분 마감" */
    public static String spoken(CourseAssignment item, long now) {
        Assignment assignment = item.assignment();
        return assignment.name() + ", " + item.courseName() + ", "
                + status(assignment, now) + ", " + spokenDue(assignment.dueAt(), now);
    }

    /** 달력 칸의 합친 칩. 과목명 칩이 함께 보이면 "외 2개", 합친 칩뿐이면 "마감 3개" */
    public static String combinedChip(AssignmentRules.Chips chips) {
        String prefix = chips.separateCount() > 0 ? "외 " : "마감 ";
        return prefix + chips.combinedCount() + "개";
    }

    /** "25개" */
    public static String sectionCount(CourseSection section) {
        return section.assignments().size() + "개";
    }

    /** 화면 읽기용. "자료구조, 과제 25개" */
    public static String spokenSection(CourseSection section) {
        return section.courseName() + ", 과제 " + sectionCount(section);
    }

    private static String spokenDue(Long dueAt, long now) {
        return dueAt == null ? due(null, now) : spokenDateTime(dueAt, now) + " 마감";
    }

    /** 화면 읽기용. "12월 24일 목요일 23시 59분" */
    static String spokenDateTime(long millis, long now) {
        String[] hourAndMinute = LmsTime.koreanTime(millis).split(":");
        return date(millis, now) + " " + weekday(millis) + "요일 "
                + Integer.parseInt(hourAndMinute[0]) + "시 "
                + Integer.parseInt(hourAndMinute[1]) + "분";
    }

    /** "2개 과목을 불러오지 못했습니다: 자료구조, 창의설계" */
    public static String failedCourses(List<String> names) {
        StringBuilder text = new StringBuilder();
        text.append(names.size()).append("개 과목을 불러오지 못했습니다: ");
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) text.append(", ");
            text.append(names.get(i));
        }
        return text.toString();
    }

    /** "12월 22일" */
    static String date(long millis, long now) {
        CalendarDate date = LmsTime.koreanDate(millis);
        boolean thisYear = date.getYear() == LmsTime.koreanDate(now).getYear();
        String year = thisYear ? "" : date.getYear() + "년 ";
        return year + date.getMonth() + "월 " + date.getDay() + "일";
    }

    private static char weekday(long millis) {
        return WEEKDAYS.charAt(LmsTime.koreanDate(millis).dayOfWeekMondayZero());
    }
}
