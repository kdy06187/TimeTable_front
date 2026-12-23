package com.example.timetable.viewmodel;

import com.example.timetable.library.ImportResult;
import com.example.timetable.utils.LibraryText;

/** 공지 첨부 받기의 한 순간. 한 번에 하나만 받는다. */
public final class AttachmentState {

    private enum Phase { IDLE, RECEIVING, CANCELLING, FINISHED }

    static final AttachmentState IDLE = new AttachmentState(Phase.IDLE, 0, null, false);

    private final Phase phase;
    private final long noticeId;
    private final String resultText;
    private final boolean lmsNeeded;

    private AttachmentState(Phase phase, long noticeId, String resultText, boolean lmsNeeded) {
        this.phase = phase;
        this.noticeId = noticeId;
        this.resultText = resultText;
        this.lmsNeeded = lmsNeeded;
    }

    static AttachmentState receiving(long noticeId) {
        return new AttachmentState(Phase.RECEIVING, noticeId, null, false);
    }

    AttachmentState toCancelling() {
        return new AttachmentState(Phase.CANCELLING, noticeId, null, false);
    }

    AttachmentState toFinished(ImportResult result) {
        return new AttachmentState(Phase.FINISHED, noticeId,
                LibraryText.received(result), LibraryText.isLmsNeeded(result));
    }

    /** 그만두는 중에도 끝날 때까지는 받는 중이다. */
    public boolean isReceiving() {
        return phase == Phase.RECEIVING || phase == Phase.CANCELLING;
    }

    public boolean isCancelling() {
        return phase == Phase.CANCELLING;
    }

    /** 받는 중에 보일 문구. 받는 중이 아니면 null. */
    public String progressText(long shownNoticeId) {
        if (!isReceiving()) return null;
        if (isCancelling()) return "그만두는 중";
        return noticeId == shownNoticeId ? "첨부 파일을 받는 중"
                : "다른 공지의 첨부 파일을 받는 중";
    }

    /** 그 공지에서 마지막으로 받은 결과. 없으면 null. */
    public String resultText(long shownNoticeId) {
        return phase == Phase.FINISHED && noticeId == shownNoticeId ? resultText : null;
    }

    /** 결과와 함께 [LMS에서 열기]를 보일지. */
    public boolean isLmsNeeded(long shownNoticeId) {
        return resultText(shownNoticeId) != null && lmsNeeded;
    }
}
