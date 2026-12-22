package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.NoticeSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** 공지 목록의 한 줄. 접힌 과목을 반영해 어떤 줄이 어떤 순서로 보일지도 여기서 정한다. */
public final class NoticeLine {

    /** MESSAGE는 목록 맨 위의 오류·안내 줄이고, NOTICE가 공지 하나다. */
    public enum Type { MESSAGE, SECTION, NOTICE, EMPTY, RECEIVED }

    private final Type type;
    private final Object content;
    private final boolean collapsed;

    private NoticeLine(Type type, Object content, boolean collapsed) {
        this.type = type;
        this.content = content;
        this.collapsed = collapsed;
    }

    /** @param collapsedCourseIds 접은 과목의 번호 */
    public static List<NoticeLine> of(NoticeScreen screen, Set<Long> collapsedCourseIds) {
        if (!screen.frame().listVisible()) return Collections.emptyList();

        List<NoticeLine> lines = new ArrayList<>();
        String message = screen.frame().noticeMessage();
        if (message != null) add(lines, Type.MESSAGE, message);
        for (NoticeSection section : screen.sections()) {
            boolean collapsed = collapsedCourseIds.contains(section.courseId());
            lines.add(new NoticeLine(Type.SECTION, section, collapsed));
            if (!collapsed) addNotices(lines, section.notices());
        }
        if (screen.emptyMessage() != null) add(lines, Type.EMPTY, screen.emptyMessage());
        add(lines, Type.RECEIVED, screen.receivedText());
        return lines;
    }

    private static void addNotices(List<NoticeLine> lines, List<CourseNotice> items) {
        for (CourseNotice item : items) {
            add(lines, Type.NOTICE, item);
        }
    }

    private static void add(List<NoticeLine> lines, Type type, Object content) {
        lines.add(new NoticeLine(type, content, false));
    }

    public Type type() {
        return type;
    }

    /** SECTION일 때만 부른다. */
    public NoticeSection section() {
        return (NoticeSection) content;
    }

    /** NOTICE일 때만 부른다. */
    public CourseNotice notice() {
        return (CourseNotice) content;
    }

    /** MESSAGE, EMPTY, RECEIVED일 때만 부른다. */
    public String text() {
        return (String) content;
    }

    /** SECTION이 접혀 있으면 true. 다른 줄은 늘 false. */
    public boolean collapsed() {
        return collapsed;
    }

    /** 같은 NoticeScreen으로 만든 두 목록에서 같은 줄인지. */
    public boolean isSameLine(NoticeLine other) {
        return type == other.type && content == other.content;
    }
}
