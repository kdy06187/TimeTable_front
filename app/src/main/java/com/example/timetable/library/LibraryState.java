package com.example.timetable.library;

import java.util.Collections;
import java.util.Set;

/** 자료함 화면들이 함께 보는 한 순간의 값. */
public final class LibraryState {

    public enum Phase {
        LOADING,
        READY,
        /** 입출력 오류. 파일이 없는 것이 아니라 있는지 모르는 것이다. */
        READ_ERROR,
        /** 더 새로운 앱이 저장한 목록이라 이 앱은 읽을 수 없음 */
        NEWER_VERSION
    }

    /** 앱을 켤 때 바로잡은 일 가운데 사용자에게 알릴 것. */
    public static final class Report {
        static final Report NOTHING = new Report(false, false, 0, 0, 0);

        private final boolean listWasBroken;
        private final boolean restoredFromBackup;
        private final int recoveredFiles;
        private final int importTotal;
        private final int importDone;

        Report(boolean listWasBroken, boolean restoredFromBackup, int recoveredFiles,
               int importTotal, int importDone) {
            this.listWasBroken = listWasBroken;
            this.restoredFromBackup = restoredFromBackup;
            this.recoveredFiles = recoveredFiles;
            this.importTotal = importTotal;
            this.importDone = importDone;
        }

        public boolean listWasBroken() {
            return listWasBroken;
        }

        /** 바로 앞의 목록으로 되돌렸는지. 그것도 쓸 수 없었으면 false이고 빈 목록에서 시작했다. */
        public boolean restoredFromBackup() {
            return restoredFromBackup;
        }

        /** "되찾은 파일" 폴더에 넣은 수. */
        public int recoveredFiles() {
            return recoveredFiles;
        }

        /** 지난번에 넣기가 도중에 끊겼는지. */
        public boolean importWasCut() {
            return importDone < importTotal;
        }

        public int importTotal() {
            return importTotal;
        }

        public int importDone() {
            return importDone;
        }
    }

    public static final LibraryState LOADING = withoutTree(Phase.LOADING);

    private final Phase phase;
    private final LibraryTree tree;
    private final Set<String> damagedIds;
    private final Report report;

    private LibraryState(Phase phase, LibraryTree tree, Set<String> damagedIds, Report report) {
        this.phase = phase;
        this.tree = tree;
        this.damagedIds = damagedIds;
        this.report = report;
    }

    static LibraryState withoutTree(Phase phase) {
        return new LibraryState(phase, null, Collections.emptySet(), Report.NOTHING);
    }

    static LibraryState ready(LibraryTree tree, Set<String> damagedIds, Report report) {
        return new LibraryState(Phase.READY, tree, damagedIds, report);
    }

    LibraryState withTree(LibraryTree newTree) {
        return new LibraryState(phase, newTree, damagedIds, report);
    }

    LibraryState withoutReport() {
        return new LibraryState(phase, tree, damagedIds, Report.NOTHING);
    }

    public Phase phase() {
        return phase;
    }

    /** READY가 아니면 null. */
    public LibraryTree tree() {
        return tree;
    }

    /** 내용이 없거나 크기가 목록과 다른 파일인지. */
    public boolean isDamaged(LibraryNode node) {
        return damagedIds.contains(node.id());
    }

    public Report report() {
        return report;
    }
}
