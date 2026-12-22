package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.CourseSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** 과제 목록의 한 줄. 접힌 과목을 반영해 어떤 줄이 어떤 순서로 보일지도 여기서 정한다. */
public final class AssignmentLine {

    public enum Type { NOTICE, SECTION, ASSIGNMENT, EMPTY, RECEIVED }

    private final Type type;
    private final Object content;
    private final boolean collapsed;

    private AssignmentLine(Type type, Object content, boolean collapsed) {
        this.type = type;
        this.content = content;
        this.collapsed = collapsed;
    }

    /** @param collapsedCourseIds 접은 과목의 번호. 과목별로 나누지 않은 목록에는 영향이 없다. */
    public static List<AssignmentLine> of(AssignmentScreen screen, Set<Long> collapsedCourseIds) {
        if (!screen.listVisible()) return Collections.emptyList();

        List<AssignmentLine> lines = new ArrayList<>();
        if (screen.noticeMessage() != null) add(lines, Type.NOTICE, screen.noticeMessage());
        if (screen.sections().isEmpty()) {
            addAssignments(lines, screen.rows());
        } else {
            for (CourseSection section : screen.sections()) {
                boolean collapsed = collapsedCourseIds.contains(section.courseId());
                lines.add(new AssignmentLine(Type.SECTION, section, collapsed));
                if (!collapsed) addAssignments(lines, section.assignments());
            }
        }
        if (screen.emptyMessage() != null) add(lines, Type.EMPTY, screen.emptyMessage());
        add(lines, Type.RECEIVED, screen.receivedText());
        return lines;
    }

    private static void addAssignments(List<AssignmentLine> lines, List<CourseAssignment> items) {
        for (CourseAssignment item : items) {
            add(lines, Type.ASSIGNMENT, item);
        }
    }

    private static void add(List<AssignmentLine> lines, Type type, Object content) {
        lines.add(new AssignmentLine(type, content, false));
    }

    public Type type() {
        return type;
    }

    /** SECTION일 때만 부른다. */
    public CourseSection section() {
        return (CourseSection) content;
    }

    /** ASSIGNMENT일 때만 부른다. */
    public CourseAssignment assignment() {
        return (CourseAssignment) content;
    }

    /** NOTICE, EMPTY, RECEIVED일 때만 부른다. */
    public String text() {
        return (String) content;
    }

    /** SECTION이 접혀 있으면 true. 다른 줄은 늘 false. */
    public boolean collapsed() {
        return collapsed;
    }

    /** 같은 AssignmentScreen으로 만든 두 목록에서 같은 줄인지. */
    public boolean isSameLine(AssignmentLine other) {
        return type == other.type && content == other.content;
    }
}
