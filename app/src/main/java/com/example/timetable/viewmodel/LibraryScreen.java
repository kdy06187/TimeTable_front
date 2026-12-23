package com.example.timetable.viewmodel;

import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryState;
import com.example.timetable.library.LibraryTree;
import com.example.timetable.library.LibraryTree.Sort;
import com.example.timetable.utils.LibraryText;
import com.example.timetable.utils.LibraryViewOptions;

import java.util.ArrayList;
import java.util.Collection;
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
    private boolean grid;
    private boolean canPick;
    private LibraryPicking picking;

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
        return of(state, folderId, now, links, LibraryViewOptions.DEFAULT, null);
    }

    /**
     * @param folderId  첫 화면이면 null. 없는 폴더이면 첫 화면을 보인다
     * @param pickedIds 고른 항목. 고르는 중이 아니면 null. 지금 폴더에 없는 것이 섞여 있어도 된다
     */
    public static LibraryScreen of(LibraryState state, String folderId, long now,
                                   LmsLinks links, LibraryViewOptions options,
                                   Collection<String> pickedIds) {
        return of(state, folderId, now, links, options, pickedIds, false);
    }

    /**
     * @param folderId     첫 화면이면 null. 없는 폴더이면 첫 화면을 보인다
     * @param pickedIds    고른 항목. 고르는 중이 아니면 null. 지금 폴더에 없는 것이 섞여 있어도 된다
     * @param savingPicked 고른 것을 옮기거나 지우는 중인지
     */
    public static LibraryScreen of(LibraryState state, String folderId, long now,
                                   LmsLinks links, LibraryViewOptions options,
                                   Collection<String> pickedIds, boolean savingPicked) {
        LibraryScreen screen = new LibraryScreen(state.phase());
        screen.grid = options.isGrid();
        if (state.phase() == LibraryState.Phase.READY) {
            LibraryNode folder = state.tree().find(folderId);
            // 첫 화면에는 고를 수 있는 항목이 없다. 보던 폴더가 없어져 첫 화면이 된 때도 같다.
            Collection<String> picked = folder == null ? null : pickedIds;
            screen.fill(state, folder, now, links, options, picked, savingPicked);
        }
        return screen;
    }

    private void fill(LibraryState state, LibraryNode folder, long now, LmsLinks links,
                      LibraryViewOptions options, Collection<String> pickedIds,
                      boolean savingPicked) {
        LibraryTree tree = state.tree();
        String folderId = folder == null ? null : folder.id();
        if (folder != null) {
            title = folder.name();
            path = tree.pathOf(folderId);
            canAddFolder = folder.canHold();
        }
        List<LibraryNode> children = tree.children(folderId, options.sort());
        for (LibraryNode child : children) canPick |= child.isEditable();
        if (pickedIds != null) {
            picking = LibraryPicking.of(state, pickedAmong(children, pickedIds),
                    savingPicked);
        }
        lines = linesOf(state, folder, children, now, links, options, pickedIds);
    }

    /** 고를 수 있는 항목 가운데 고른 것을 보이는 순서로. 사라진 항목은 빠진다. */
    static List<LibraryNode> pickedAmong(List<LibraryNode> children,
                                         Collection<String> pickedIds) {
        List<LibraryNode> picked = new ArrayList<>();
        for (LibraryNode child : children) {
            if (child.isEditable() && pickedIds.contains(child.id())) picked.add(child);
        }
        return picked;
    }

    /** @param folder 첫 화면이면 null */
    private static List<LibraryLine> linesOf(LibraryState state, LibraryNode folder,
                                             List<LibraryNode> children, long now,
                                             LmsLinks links, LibraryViewOptions options,
                                             Collection<String> pickedIds) {
        boolean grid = options.isGrid();
        List<LibraryLine> lines = new ArrayList<>();
        String report = LibraryText.report(state.report());
        if (report != null) lines.add(LibraryLine.text(LibraryLine.Type.REPORT, report));

        if (!children.isEmpty()) {
            lines.add(LibraryLine.count(children.size() + "개", sortFor(children, options)));
        }
        boolean hasModules = folder != null && folder.lmsId() != null
                && links.hasModules(folder.lmsId());
        if (hasModules && pickedIds == null) {
            lines.add(LibraryLine.text(LibraryLine.Type.MODULES,
                    grid ? "바로가기" : "바로가기 · LMS에서 엽니다"));
        }
        for (LibraryNode child : children) {
            String taskName = child.taskId() == null ? null : links.taskName(child.taskId());
            lines.add(LibraryLine.node(child, infoOf(state, child, now, grid), taskName,
                    pickOf(child, pickedIds)));
        }
        if (children.isEmpty()) {
            lines.add(LibraryLine.text(LibraryLine.Type.EMPTY, "폴더가 비어 있습니다"));
        }
        if (folder == null) {
            lines.add(LibraryLine.text(LibraryLine.Type.NOTE, LibraryText.ONLY_ON_THIS_PHONE));
        }
        return lines;
    }

    /** 순서를 바꿔 볼 파일이 둘은 있어야 한다. 아니면 null. */
    private static Sort sortFor(List<LibraryNode> children, LibraryViewOptions options) {
        int files = 0;
        for (LibraryNode child : children) {
            if (child.isFile()) files++;
        }
        return files >= 2 ? options.sort() : null;
    }

    private static LibraryLine.Pick pickOf(LibraryNode node, Collection<String> pickedIds) {
        if (pickedIds == null || !node.isEditable()) return LibraryLine.Pick.NONE;
        return pickedIds.contains(node.id()) ? LibraryLine.Pick.ON : LibraryLine.Pick.OFF;
    }

    private static String infoOf(LibraryState state, LibraryNode node, long now, boolean grid) {
        if (state.isDamaged(node)) return LibraryText.DAMAGED;
        if (node.isFile()) {
            return grid ? LibraryText.size(node.size()) : LibraryText.fileInfo(node, now);
        }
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

    /** 아이콘 보기인지. */
    public boolean isGrid() {
        return grid;
    }

    /** 지금 폴더에 여러 개 고르기를 할 수 있는 항목이 있는지. */
    public boolean canPick() {
        return canPick;
    }

    /** 고르는 중이 아니면 null. */
    public LibraryPicking picking() {
        return picking;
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
