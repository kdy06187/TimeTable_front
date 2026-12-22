package com.example.timetable.library;

import com.example.timetable.library.LibraryException.Reason;

/** 넣기 한 번의 결과. */
public final class ImportResult {
    private final int total;
    private final int added;
    private final boolean cancelled;
    private final Reason failure;
    private final String folderName;
    private final boolean folderWasGone;

    ImportResult(int total, int added, boolean cancelled, Reason failure, String folderName,
                 boolean folderWasGone) {
        this.total = total;
        this.added = added;
        this.cancelled = cancelled;
        this.failure = failure;
        this.folderName = folderName;
        this.folderWasGone = folderWasGone;
    }

    public int total() {
        return total;
    }

    public int added() {
        return added;
    }

    public boolean cancelled() {
        return cancelled;
    }

    /** 처음 실패한 파일의 까닭. 실패가 없으면 null. */
    public Reason failure() {
        return failure;
    }

    /** 실제로 넣은 폴더. 하나도 넣지 못했으면 null. */
    public String folderName() {
        return folderName;
    }

    /** 고른 폴더가 그 사이에 지워져 "기타"에 넣었는지. */
    public boolean folderWasGone() {
        return folderWasGone;
    }
}
