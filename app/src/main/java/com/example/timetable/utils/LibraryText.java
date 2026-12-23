package com.example.timetable.utils;

import com.example.timetable.library.ImportResult;
import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryNames;
import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryState;
import com.example.timetable.library.LibraryTree.Sort;
import com.example.timetable.lms.LmsModels.Attachment;

import java.util.List;
import java.util.Locale;

/** 자료함 화면의 글자. */
public final class LibraryText {

    public static final String DAMAGED = "파일이 손상되었습니다";
    public static final String ONLY_ON_THIS_PHONE =
            "파일은 이 휴대폰 안에만 있습니다. 앱을 지우면 함께 사라집니다.";
    public static final String ONLY_FILES = "파일만 넣을 수 있습니다";
    public static final String SHARE_WAS_CUT =
            "넣기가 도중에 끊겼을 수 있습니다. 자료함에서 들어간 파일을 확인해 주세요.";

    private LibraryText() {
    }

    /** "95KB", "2.4MB" */
    public static String size(long bytes) {
        if (bytes < 1000) return bytes + "B";
        if (bytes < 1_000_000) return bytes / 1000 + "KB";
        if (bytes < 1_000_000_000) return String.format(Locale.US, "%.1fMB", bytes / 1e6);
        return String.format(Locale.US, "%.1fGB", bytes / 1e9);
    }

    /** "2.4MB · 12월 22일" */
    public static String fileInfo(LibraryNode file, long now) {
        return size(file.size()) + " · " + AssignmentText.date(file.addedAt(), now);
    }

    public static String sortName(Sort sort) {
        switch (sort) {
            case RECENT:
                return "최근순";
            case SIZE:
                return "큰 순";
            default:
                return "이름순";
        }
    }

    /** 화면 읽기용. "강의자료, 폴더, 3개" */
    public static String spoken(LibraryNode node, String info) {
        return spoken(node, info, null);
    }

    /**
     * 화면 읽기용. "보고서.docx, 파일, 340KB, 12월 21일, 연결한 과제 연결 리스트 구현"
     *
     * @param taskName 연결한 과제의 이름. 없으면 null
     */
    public static String spoken(LibraryNode node, String info, String taskName) {
        String kind = node.isFile() ? "파일" : "폴더";
        String task = taskName == null ? "" : ", 연결한 과제 " + taskName;
        return node.name() + ", " + kind + ", " + info.replace(" · ", ", ") + task;
    }

    /** 폴더 이름을 위에서부터 잇는다. "2026년 2학기 › 자료구조 › 과제" */
    public static String place(List<LibraryNode> folders) {
        StringBuilder text = new StringBuilder();
        for (LibraryNode folder : folders) {
            if (text.length() > 0) text.append(" › ");
            text.append(folder.name());
        }
        return text.toString();
    }

    /** 공지 첨부의 이름. 저장될 이름과 같게 다듬어, 글자 방향을 바꿔 확장자를 속이지 못하게 한다. */
    public static String attachmentName(Attachment attachment) {
        return LibraryNames.cleanIncoming(attachment.name());
    }

    /** 공지 첨부 하나를 받은 결과. */
    public static String received(ImportResult result) {
        if (result.added() > 0) {
            return result.folderWasGone()
                    ? "과목 폴더가 없어 자료함의 " + result.folderName() + "에 넣었습니다."
                    : "자료함의 " + result.folderName() + " 폴더에 넣었습니다.";
        }
        if (result.cancelled() || result.failure() == null) return "받기를 그만두었습니다.";
        String reason = result.failure() == Reason.NOT_READY
                ? "자료함을 읽지 못해 첨부 파일을 받지 않았습니다." : result.failure().message();
        return isLmsNeeded(result) ? reason + " LMS에서 열어 받아 주세요." : reason;
    }

    /** 앱에서는 받을 수 없어 LMS로 안내해야 하는지. 휴대폰 쪽 문제는 LMS에서 열어도 그대로다. */
    public static boolean isLmsNeeded(ImportResult result) {
        if (result.cancelled() || result.failure() == null) return false;
        switch (result.failure()) {
            case NOT_READY:
            case SAVE_FAILED:
            case NO_SPACE:
                return false;
            default:
                return true;
        }
    }

    /** @param count 지울 것과 그 안에 든 것까지 모두 몇 개인지 */
    public static String deleteQuestion(List<LibraryNode> nodes, int count) {
        String what = nodes.size() == 1 ? nodes.get(0).name() : nodes.size() + "개";
        String inside = count > nodes.size() ? " (안에 든 것까지 모두 " + count + "개)" : "";
        return what + inside
                + "\n\n자료함에서만 지워지고, LMS의 자료는 그대로입니다. 되돌릴 수 없습니다.";
    }

    /** 앱을 켤 때 바로잡은 일. 알릴 것이 없으면 null. */
    public static String report(LibraryState.Report report) {
        String broken = report.listWasBroken() ? brokenList(report) : null;
        String cut = report.importWasCut() ? cutImport(report) : null;
        if (broken == null) return cut;
        return cut == null ? broken : broken + "\n" + cut;
    }

    private static String brokenList(LibraryState.Report report) {
        if (report.recoveredFiles() > 0) return "목록이 손상되어 되찾은 파일을 기타에 모았습니다.";
        return report.restoredFromBackup()
                ? "목록이 손상되어 바로 앞에 저장한 목록으로 되돌렸습니다."
                : "목록이 손상되어 빈 자료함으로 시작합니다.";
    }

    private static String cutImport(LibraryState.Report report) {
        String done = report.importDone() == 0 ? "하나도 넣지 못했습니다."
                : report.importDone() + "개만 넣었습니다.";
        return "지난번에 넣기가 도중에 끊겨 " + report.importTotal() + "개 중 " + done;
    }

    public static String imported(ImportResult result) {
        if (result.cancelled()) {
            return "넣기를 그만두었습니다. " + result.total() + "개 중 " + result.added()
                    + "개를 넣었습니다.";
        }
        String failed = failedImport(result);
        if (result.added() == 0) return failed;

        String gone = result.folderWasGone() ? "고른 폴더가 없어져 " : "";
        String done = gone + result.folderName() + "에 " + result.added() + "개를 넣었습니다.";
        return failed == null ? done : done + " " + failed;
    }

    /** @param leftOut 개수가 넘어서 넣지 않은 수 */
    public static String shared(ImportResult result, int leftOut) {
        if (leftOut == 0 || result.cancelled()) return imported(result);
        return imported(result) + "\n\n한 번에 " + SharedFiles.MAX_FILES + "개까지 넣을 수 있어 "
                + leftOut + "개는 뺐습니다.";
    }

    /** @param name 하나일 때 보일 이름. 모르면 null */
    public static String sharedFiles(int count, String name) {
        return count == 1 && name != null ? name : "파일 " + count + "개";
    }

    /** 실패가 없으면 null. */
    private static String failedImport(ImportResult result) {
        if (result.failure() == null) return null;
        int failed = result.total() - result.added();
        return result.total() + "개 중 " + failed + "개를 넣지 못했습니다. "
                + result.failure().message();
    }
}
