package com.example.timetable.viewmodel;

import com.example.timetable.library.LibraryNode;

/** 자료함 목록의 한 줄. */
public final class LibraryLine {

    public enum Type {
        /** 앱을 켤 때 바로잡은 일의 안내 */
        REPORT,
        COUNT,
        /** LMS 학습 목록 바로가기 */
        MODULES,
        NODE,
        EMPTY,
        /** 맨 아래 안내 */
        NOTE
    }

    private final Type type;
    private final String text;
    private final LibraryNode node;
    private final String taskName;

    private LibraryLine(Type type, String text, LibraryNode node, String taskName) {
        this.type = type;
        this.text = text;
        this.node = node;
        this.taskName = taskName;
    }

    static LibraryLine text(Type type, String text) {
        return new LibraryLine(type, text, null, null);
    }

    /** @param taskName 연결한 과제의 이름. 없거나 모르면 null */
    static LibraryLine node(LibraryNode node, String info, String taskName) {
        return new LibraryLine(Type.NODE, info, node, taskName);
    }

    public Type type() {
        return type;
    }

    /** NODE이면 이름 아래에 보일 설명. */
    public String text() {
        return text;
    }

    /** NODE가 아니면 null. */
    public LibraryNode node() {
        return node;
    }

    /** 연결한 과제의 이름. 없거나 모르면 null. */
    public String taskName() {
        return taskName;
    }
}
