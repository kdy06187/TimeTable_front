package com.example.timetable.viewmodel;

import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryTree.Sort;

import java.util.Objects;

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

    /** 고르기 표시. */
    public enum Pick {
        /** 고르는 중이 아니거나 고를 수 없는 줄 */
        NONE,
        OFF,
        ON
    }

    private final Type type;
    private final String text;
    private final LibraryNode node;
    private final String taskName;
    private final Pick pick;
    private final Sort sort;

    private LibraryLine(Type type, String text, LibraryNode node, String taskName, Pick pick,
                        Sort sort) {
        this.type = type;
        this.text = text;
        this.node = node;
        this.taskName = taskName;
        this.pick = pick;
        this.sort = sort;
    }

    static LibraryLine text(Type type, String text) {
        return new LibraryLine(type, text, null, null, Pick.NONE, null);
    }

    /** @param sort 정렬 버튼을 보이지 않으려면 null */
    static LibraryLine count(String text, Sort sort) {
        return new LibraryLine(Type.COUNT, text, null, null, Pick.NONE, sort);
    }

    /** @param taskName 연결한 과제의 이름. 없거나 모르면 null */
    static LibraryLine node(LibraryNode node, String info, String taskName, Pick pick) {
        return new LibraryLine(Type.NODE, info, node, taskName, pick, null);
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

    public Pick pick() {
        return pick;
    }

    /** COUNT 줄의 정렬 버튼에 보일 순서. 버튼이 없으면 null. */
    public Sort sort() {
        return sort;
    }

    /** 아이콘 보기에서 한 칸이 아니라 한 줄을 다 쓰는지. */
    public boolean isFullWidth() {
        return type != Type.NODE && type != Type.MODULES;
    }

    /** 내용은 달라졌더라도 목록에서 같은 줄인지. */
    public boolean isSameLine(LibraryLine other) {
        if (type != other.type) return false;
        return node == null || node.id().equals(other.node.id());
    }

    /** 다시 그리지 않아도 되는지. 항목은 바뀌면 새 객체가 되므로 객체가 같은지만 본다. */
    public boolean hasSameContent(LibraryLine other) {
        return node == other.node && pick == other.pick && sort == other.sort
                && Objects.equals(text, other.text) && Objects.equals(taskName, other.taskName);
    }
}
