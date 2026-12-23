package com.example.timetable.viewmodel;

import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryState;
import com.example.timetable.library.LibraryTree;
import com.example.timetable.utils.LibraryText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 자료함에 무엇을 보일지 정한 결과. 안드로이드 없이 계산만 하고, 그리기는 화면이 한다. */
public final class LibraryScreen {

    public static final String TITLE = "자료함";

    private final LibraryState.Phase phase;
    private String title = TITLE;
    private List<LibraryNode> path = Collections.emptyList();
    private List<LibraryLine> lines = Collections.emptyList();
    private boolean canAddFolder;

    private LibraryScreen(LibraryState.Phase phase) {
        this.phase = phase;
    }

    /** @param folderId 첫 화면이면 null. 없는 폴더이면 첫 화면을 보인다 */
    public static LibraryScreen of(LibraryState state, String folderId, long now) {
        return of(state, folderId, now, LmsLinks.NONE);
    }

    /** @param folderId 첫 화면이면 null. 없는 폴더이면 첫 화면을 보인다 */
    public static LibraryScreen of(LibraryState state, String folderId, long now,
                                   LmsLinks links) {
        LibraryScreen screen = new LibraryScreen(state.phase());
        if (state.phase() == LibraryState.Phase.READY) {
            screen.fill(state, state.tree().find(folderId), now, links);
        }
        return screen;
    }

    private void fill(LibraryState state, LibraryNode folder, long now, LmsLinks links) {
        LibraryTree tree = state.tree();
        String folderId = folder == null ? null : folder.id();
        if (folder != null) {
            title = folder.name();
            path = tree.pathOf(folderId);
            canAddFolder = folder.canHold();
        }
        lines = linesOf(state, folder, tree.children(folderId), now, links);
    }

    /** @param folder 첫 화면이면 null */
    private static List<LibraryLine> linesOf(LibraryState state, LibraryNode folder,
                                             List<LibraryNode> children, long now,
                                             LmsLinks links) {
        List<LibraryLine> lines = new ArrayList<>();
        String report = LibraryText.report(state.report());
        if (report != null) lines.add(LibraryLine.text(LibraryLine.Type.REPORT, report));

        if (!children.isEmpty()) {
            lines.add(LibraryLine.text(LibraryLine.Type.COUNT, children.size() + "개"));
        }
        if (folder != null && folder.lmsId() != null && links.hasModules(folder.lmsId())) {
            lines.add(LibraryLine.text(LibraryLine.Type.MODULES, "바로가기 · LMS에서 엽니다"));
        }
        for (LibraryNode child : children) {
            String taskName = child.taskId() == null ? null : links.taskName(child.taskId());
            lines.add(LibraryLine.node(child, infoOf(state, child, now), taskName));
        }
        if (children.isEmpty()) {
            lines.add(LibraryLine.text(LibraryLine.Type.EMPTY, "폴더가 비어 있습니다"));
        }
        if (folder == null) {
            lines.add(LibraryLine.text(LibraryLine.Type.NOTE, LibraryText.ONLY_ON_THIS_PHONE));
        }
        return lines;
    }

    private static String infoOf(LibraryState state, LibraryNode node, long now) {
        if (state.isDamaged(node)) return LibraryText.DAMAGED;
        if (node.isFile()) return LibraryText.fileInfo(node, now);
        return state.tree().children(node.id()).size() + "개";
    }

    public String title() {
        return title;
    }

    /** 첫 화면 바로 아래 폴더부터 지금 폴더까지. 첫 화면이면 비어 있다. */
    public List<LibraryNode> path() {
        return path;
    }

    public List<LibraryLine> lines() {
        return lines;
    }

    public boolean canAddFolder() {
        return canAddFolder;
    }

    public boolean listVisible() {
        return phase == LibraryState.Phase.READY;
    }

    public boolean progressVisible() {
        return phase == LibraryState.Phase.LOADING;
    }

    /** 목록 대신 보일 문구. 없으면 null. */
    public String centerMessage() {
        switch (phase) {
            case READ_ERROR:
                return "자료함을 읽지 못했습니다. 파일은 지우지 않았습니다.";
            case NEWER_VERSION:
                return "더 새로운 앱에서 저장한 자료함입니다. 앱을 새 버전으로 바꿔 주세요.";
            default:
                return null;
        }
    }

    public boolean retryVisible() {
        return phase == LibraryState.Phase.READ_ERROR;
    }
}
