package com.example.timetable.lms;

import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.CourseInfo;
import com.example.timetable.lms.LmsModels.NoticeCourse;
import com.example.timetable.lms.LmsModels.NoticeData;

import java.util.ArrayList;
import java.util.List;

/** 받은 자료에서 사용자에게 보일 과목만 고른다. 지난 학기 것은 아직 낼 과제만 남기고 공지는 숨긴다. */
public final class CurrentTermFilter {

    private CurrentTermFilter() {
    }

    /** 현재 학기를 정한 과목은 늘 남으므로, 받은 과목이 있으면 결과도 비지 않는다. */
    public static AssignmentData visible(AssignmentData data, long now) {
        Long currentStart = currentTermStart(data.courses(), now);
        if (currentStart == null) return data;

        List<Course> visible = new ArrayList<>();
        for (Course course : data.courses()) {
            // 한 번도 받지 못한 과목은 낼 과제가 있는지 알 수 없어, 지난 학기라도 숨기지 않는다.
            if (!isPastTerm(course, currentStart) || !course.isReceived()) {
                visible.add(course);
                continue;
            }
            List<Assignment> remaining = upcomingMissing(course.assignments(), now);
            if (!remaining.isEmpty()) {
                visible.add(course.withAssignments(course.fetchedAt(), remaining));
            }
        }
        return new AssignmentData(data.fetchedAt(), visible);
    }

    /** 한 번도 받지 못한 과목은 과제와 똑같이 지난 학기라도 숨기지 않는다. */
    public static NoticeData visibleNotices(NoticeData data, long now) {
        Long currentStart = currentTermStart(data.courses(), now);
        if (currentStart == null) return data;

        List<NoticeCourse> visible = new ArrayList<>();
        for (NoticeCourse course : data.courses()) {
            if (!isPastTerm(course, currentStart) || !course.isReceived()) visible.add(course);
        }
        return new NoticeData(data.fetchedAt(), visible);
    }

    // 끝나는 날은 보지 않는다. 방학에도 새 학기가 시작되기 전까지는 마지막 학기를 보인다.
    private static Long currentTermStart(List<? extends CourseInfo> courses, long now) {
        Long latest = null;
        for (CourseInfo course : courses) {
            Long start = course.term().startAt();
            boolean started = start != null && start <= now;
            if (started && (latest == null || start > latest)) latest = start;
        }
        return latest;
    }

    private static boolean isPastTerm(CourseInfo course, long currentStart) {
        Long start = course.term().startAt();
        return start != null && start < currentStart;
    }

    private static List<Assignment> upcomingMissing(List<Assignment> assignments, long now) {
        List<Assignment> result = new ArrayList<>();
        for (Assignment assignment : assignments) {
            if (AssignmentRules.isUpcomingMissing(assignment, now)) result.add(assignment);
        }
        return result;
    }
}
