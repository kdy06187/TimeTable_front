package com.example.timetable.viewmodel;

import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryState;
import com.example.timetable.utils.SharedFiles;

import java.util.Collection;

/** 고르는 중에 보일 개수와, 고른 것으로 할 수 있는 일. */
public final class LibraryPicking {

    private final int count;
    private final boolean hasDamaged;
    private final boolean hasFolder;
    private final boolean saving;

    private LibraryPicking(int count, boolean hasDamaged, boolean hasFolder, boolean saving) {
        this.count = count;
        this.hasDamaged = hasDamaged;
        this.hasFolder = hasFolder;
        this.saving = saving;
    }

    static LibraryPicking of(LibraryState state, Collection<LibraryNode> picked) {
        return of(state, picked, false);
    }

    /** @param saving 고른 것을 옮기거나 지우는 중인지. 그동안은 버튼을 모두 끈다 */
    static LibraryPicking of(LibraryState state, Collection<LibraryNode> picked,
                             boolean saving) {
        boolean hasDamaged = false;
        boolean hasFolder = false;
        for (LibraryNode node : picked) {
            if (state.isDamaged(node)) hasDamaged = true;
            if (!node.isFile()) hasFolder = true;
        }
        return new LibraryPicking(picked.size(), hasDamaged, hasFolder, saving);
    }

    public int count() {
        return count;
    }

    public String title() {
        return count + "개 고름";
    }

    public boolean canMove() {
        return canDelete() && !hasDamaged;
    }

    public boolean canShare() {
        return canMove() && !hasFolder && count <= SharedFiles.MAX_FILES;
    }

    public boolean canDelete() {
        return count > 0 && !saving;
    }

    /** 고른 것 때문에 꺼진 버튼이 있는 까닭. 없으면 null. */
    public String notice() {
        if (hasDamaged) return "손상된 파일은 삭제만 할 수 있습니다. 옮기거나 공유하려면 빼 주세요.";
        if (hasFolder) return "폴더는 공유할 수 없습니다. 파일만 골라 주세요.";
        if (count > SharedFiles.MAX_FILES) {
            return "한 번에 " + SharedFiles.MAX_FILES + "개까지 공유할 수 있습니다.";
        }
        return null;
    }
}
