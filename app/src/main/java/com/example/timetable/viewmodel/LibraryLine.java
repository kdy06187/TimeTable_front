package com.example.timetable.viewmodel;

import com.example.timetable.library.LibraryNode;

/** 자료함 목록의 한 줄. */
public final class LibraryLine {

    public enum Type {
        /** 앱을 켤 때 바로잡은 일의 안내 */
        REPORT,
        COUNT,
        NODE,
        EMPTY,
        /** 맨 아래 안내 */
        NOTE
    }

    private final Type type;
    private final String text;
    private final LibraryNode node;

    private LibraryLine(Type type, String text, LibraryNode node) {
        this.type = type;
        this.text = text;
        this.node = node;
    }

    static LibraryLine text(Type type, String text) {
        return new LibraryLine(type, text, null);
    }

    static LibraryLine node(LibraryNode node, String info) {
        return new LibraryLine(Type.NODE, info, node);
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
}
