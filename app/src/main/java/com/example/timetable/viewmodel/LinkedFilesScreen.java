package com.example.timetable.viewmodel;

import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryState;
import com.example.timetable.library.LibraryState.Phase;
import com.example.timetable.library.LibraryTree;
import com.example.timetable.utils.LibraryText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 과제 상세 화면에 보일, 그 과제에 연결한 자료함 파일. */
public final class LinkedFilesScreen {

    public static final class Row {
        private final LibraryNode file;
        private final String info;

        private Row(LibraryNode file, String info) {
            this.file = file;
            this.info = info;
        }

        public LibraryNode file() {
            return file;
        }

        /** 파일이 든 곳. 열 수 없는 파일이면 그 까닭. */
        public String info() {
            return info;
        }
    }

    private final String message;
    private final List<Row> rows;
    private final String courseFolderId;

    private LinkedFilesScreen(String message, List<Row> rows, String courseFolderId) {
        this.message = message;
        this.rows = Collections.unmodifiableList(rows);
        this.courseFolderId = courseFolderId;
    }

    public static LinkedFilesScreen of(LibraryState state, long courseId, long taskId) {
        if (state.phase() == Phase.LOADING) return withoutFiles("자료함을 읽는 중입니다");
        if (state.phase() != Phase.READY) return withoutFiles("자료함을 읽지 못했습니다");

        LibraryTree tree = state.tree();
        List<Row> rows = new ArrayList<>();
        for (LibraryNode file : tree.filesForTask(taskId)) {
            String info = state.isDamaged(file) ? LibraryText.DAMAGED
                    : LibraryText.place(tree.pathOf(file.parentId()));
            rows.add(new Row(file, info));
        }
        LibraryNode course = tree.findCourse(courseId);
        return new LinkedFilesScreen(rows.isEmpty() ? "연결한 파일이 없습니다" : null, rows,
                course == null ? null : course.id());
    }

    private static LinkedFilesScreen withoutFiles(String message) {
        return new LinkedFilesScreen(message, Collections.emptyList(), null);
    }

    /** 파일 대신 보일 문구. 파일이 있으면 null. */
    public String message() {
        return message;
    }

    public List<Row> rows() {
        return rows;
    }

    /** [자료함에서 보기]로 열 과목 폴더. 없으면 null. */
    public String courseFolderId() {
        return courseFolderId;
    }
}
