package com.example.timetable.viewmodel;

import com.example.timetable.lms.AssignmentRules;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsRepository.Status;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 자료함이 LMS에서 받은 자료 가운데 알아야 하는 것: 과제 이름과, 학습 목록을 열 수 있는 과목. */
public final class LmsLinks {

    /** LMS 자료가 없을 때. */
    public static final LmsLinks NONE = new LmsLinks(null, null, 0);

    private final AssignmentData all;
    private final AssignmentData withModules;
    private final long now;
    private final Map<Long, String> taskNames = new HashMap<>();

    private LmsLinks(AssignmentData all, AssignmentData withModules, long now) {
        this.all = all;
        this.withModules = withModules;
        this.now = now;
        if (all == null) return;
        for (Course course : all.courses()) {
            for (Assignment task : course.assignments()) {
                taskNames.put(task.id(), task.name());
            }
        }
    }

    static LmsLinks of(Status status, boolean disconnectIncomplete, AssignmentsState state,
                       long now) {
        boolean connected = status == Status.CONNECTED && !disconnectIncomplete;
        return new LmsLinks(state.data(),
                connected ? state.onlyVisible(now).data() : null, now);
    }

    public boolean hasModules(long courseId) {
        return withModules != null && withModules.findCourse(courseId) != null;
    }

    /** LMS에서 사라졌거나 아직 모르는 과제이면 null. */
    public String taskName(long taskId) {
        return taskNames.get(taskId);
    }

    /** 그 과목의 모든 과제. 제출했거나 마감이 지난 것도 들어 있다. */
    public List<CourseAssignment> tasksOf(long courseId) {
        if (all == null) return Collections.emptyList();
        List<CourseAssignment> result = new ArrayList<>();
        for (CourseAssignment item : all.allAssignments()) {
            if (item.courseId() == courseId) result.add(item);
        }
        return AssignmentRules.sorted(result, false, now);
    }
}
