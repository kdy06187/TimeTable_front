package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsModels.CourseNotice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 공지 목록의 한 줄. 어떤 줄이 어떤 순서로 보일지도 여기서 정한다. */
public final class NoticeLine {

    /** MESSAGE는 목록 맨 위의 오류·안내 줄이고, NOTICE가 공지 하나다. */
    public enum Type { MESSAGE, NOTICE, EMPTY, RECEIVED }

    private final Type type;
    private final Object content;

    private NoticeLine(Type type, Object content) {
        this.type = type;
        this.content = content;
    }

    public static List<NoticeLine> of(NoticeScreen screen) {
        if (!screen.frame().listVisible()) return Collections.emptyList();

        List<NoticeLine> lines = new ArrayList<>();
        String message = screen.frame().noticeMessage();
        if (message != null) lines.add(new NoticeLine(Type.MESSAGE, message));
        for (CourseNotice item : screen.rows()) {
            lines.add(new NoticeLine(Type.NOTICE, item));
        }
        if (screen.emptyMessage() != null) {
            lines.add(new NoticeLine(Type.EMPTY, screen.emptyMessage()));
        }
        lines.add(new NoticeLine(Type.RECEIVED, screen.receivedText()));
        return lines;
    }

    public Type type() {
        return type;
    }

    /** NOTICE일 때만 부른다. */
    public CourseNotice notice() {
        return (CourseNotice) content;
    }

    /** NOTICE가 아닐 때만 부른다. */
    public String text() {
        return (String) content;
    }
}
