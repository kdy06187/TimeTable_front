package com.example.timetable.lms;

import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.CourseSection;
import com.example.timetable.lms.LmsModels.Submission;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 과제의 제출 상태, 정렬, 개수 규칙. */
public final class AssignmentRules {

    public enum Status { EXCUSED, GRADED, LATE, SUBMITTED, NO_SUBMISSION, MISSING }

    private static final int UPCOMING = 0;
    private static final int OVERDUE = 1;
    private static final int NO_DUE_DATE = 2;

    private AssignmentRules() {
    }

    // 여러 조건에 함께 맞을 수 있어 순서가 곧 우선순위다.
    public static Status statusOf(Assignment assignment) {
        Submission submission = assignment.submission();
        if (submission.excused()) return Status.EXCUSED;
        if ("graded".equals(submission.workflowState())) return Status.GRADED;
        if (submission.submittedAt() != null) {
            return submission.late() ? Status.LATE : Status.SUBMITTED;
        }
        if (needsNoSubmission(assignment.submissionTypes())) return Status.NO_SUBMISSION;
        return Status.MISSING;
    }

    private static boolean needsNoSubmission(List<String> submissionTypes) {
        // 제출 방식을 알 수 없으면 놓치지 않도록 미제출로 본다.
        if (submissionTypes.isEmpty()) return false;
        for (String type : submissionTypes) {
            if (!type.equals("none") && !type.equals("not_graded")) return false;
        }
        return true;
    }

    /** 마감 시각이 바로 지금이면 지난 것으로 본다. */
    public static boolean isOverdue(Assignment assignment, long now) {
        return assignment.dueAt() != null && assignment.dueAt() <= now;
    }

    /** 마감 안 지난 것(가까운 순), 지난 것(최근 순), 마감일 없는 것 순서. */
    public static List<CourseAssignment> sorted(List<CourseAssignment> all, boolean onlyMissing,
                                                long now) {
        List<CourseAssignment> result = new ArrayList<>();
        for (CourseAssignment item : all) {
            if (!onlyMissing || statusOf(item.assignment()) == Status.MISSING) result.add(item);
        }
        Collections.sort(result, byDueDate(now));
        return result;
    }

    private static Comparator<CourseAssignment> byDueDate(long now) {
        return (a, b) -> {
            int group = groupOf(a.assignment(), now);
            int byGroup = Integer.compare(group, groupOf(b.assignment(), now));
            if (byGroup != 0) return byGroup;

            int byDue = compareDue(a.assignment(), b.assignment(), group);
            if (byDue != 0) return byDue;

            // 마감이 같을 때 새로 받을 때마다 순서가 바뀌지 않게 한다.
            int byCourse = a.courseName().compareTo(b.courseName());
            if (byCourse != 0) return byCourse;
            return Long.compare(a.assignment().id(), b.assignment().id());
        };
    }

    private static int groupOf(Assignment assignment, long now) {
        if (assignment.dueAt() == null) return NO_DUE_DATE;
        return isOverdue(assignment, now) ? OVERDUE : UPCOMING;
    }

    private static int compareDue(Assignment a, Assignment b, int group) {
        if (group == NO_DUE_DATE) return 0;
        int earlierFirst = Long.compare(a.dueAt(), b.dueAt());
        return group == UPCOMING ? earlierFirst : -earlierFirst;
    }

    /** 아직 낼 수 있는 미제출 과제 수. 마감일이 없는 것은 세지 않는다. */
    public static int countUpcomingMissing(List<CourseAssignment> all, long now) {
        int count = 0;
        for (CourseAssignment item : all) {
            if (isUpcomingMissing(item.assignment(), now)) count++;
        }
        return count;
    }

    static boolean isUpcomingMissing(Assignment assignment, long now) {
        return groupOf(assignment, now) == UPCOMING && statusOf(assignment) == Status.MISSING;
    }

    /** 과목별로 묶는다. 마감이 가까운 과제가 있는 과목이 먼저이고, 과제가 없는 과목은 나오지 않는다. */
    public static List<CourseSection> sections(List<CourseAssignment> all, long now) {
        // 이름이 같은 과목이 있을 수 있어 번호로 묶는다.
        Map<Long, List<CourseAssignment>> byCourse = new LinkedHashMap<>();
        for (CourseAssignment item : sorted(all, false, now)) {
            List<CourseAssignment> group = byCourse.get(item.courseId());
            if (group == null) {
                group = new ArrayList<>();
                byCourse.put(item.courseId(), group);
            }
            group.add(item);
        }

        List<CourseSection> sections = new ArrayList<>();
        for (List<CourseAssignment> group : byCourse.values()) {
            CourseAssignment first = group.get(0);
            sections.add(new CourseSection(first.courseId(), first.courseName(), group));
        }
        Collections.sort(sections, byNearestDue(now));
        return sections;
    }

    private static Comparator<CourseSection> byNearestDue(long now) {
        return (a, b) -> {
            int byDue = Long.compare(nearestDue(a, now), nearestDue(b, now));
            if (byDue != 0) return byDue;
            int byName = a.courseName().compareTo(b.courseName());
            if (byName != 0) return byName;
            return Long.compare(a.courseId(), b.courseId());
        };
    }

    // 섹션 안은 이미 정렬되어 있어, 마감이 안 지난 과제가 있다면 맨 앞이 가장 가깝다.
    private static long nearestDue(CourseSection section, long now) {
        Assignment first = section.assignments().get(0).assignment();
        return groupOf(first, now) == UPCOMING ? first.dueAt() : Long.MAX_VALUE;
    }
}
