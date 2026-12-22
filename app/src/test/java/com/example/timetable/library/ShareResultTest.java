package com.example.timetable.library;

import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.utils.LibraryText;
import com.example.timetable.utils.SharedFiles;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ShareResultTest {

    @Test
    public void needsConfirm_allSucceededWithinLimit_returnsFalse() {
        ImportResult result = new ImportResult(2, 2, false, null, "자료구조", false);

        assertFalse(SharedFiles.needsConfirm(result, 0));
    }

    @Test
    public void needsConfirm_partialFailure_returnsTrue() {
        ImportResult result = new ImportResult(3, 2, false, Reason.READ_FAILED, "자료구조", false);

        assertTrue(SharedFiles.needsConfirm(result, 0));
    }

    @Test
    public void needsConfirm_allFailed_returnsTrue() {
        ImportResult result = new ImportResult(2, 0, false, Reason.READ_FAILED, null, false);

        assertTrue(SharedFiles.needsConfirm(result, 0));
    }

    @Test
    public void needsConfirm_overTwentyLimit_returnsTrue() {
        ImportResult result = new ImportResult(20, 20, false, null, "자료구조", false);

        assertTrue(SharedFiles.needsConfirm(result, 3));
    }

    @Test
    public void needsConfirm_folderWasGone_returnsTrue() {
        ImportResult result = new ImportResult(1, 1, false, null, "기타", true);

        assertTrue(SharedFiles.needsConfirm(result, 0));
    }

    @Test
    public void needsConfirm_cancelled_returnsFalseEvenWithOtherFlags() {
        ImportResult simpleCancel = new ImportResult(3, 1, true, null, "자료구조", false);
        ImportResult cancelWithExtras = new ImportResult(
                20, 2, true, Reason.READ_FAILED, "기타", true);

        assertFalse(SharedFiles.needsConfirm(simpleCancel, 0));
        assertFalse(SharedFiles.needsConfirm(cancelWithExtras, 5));
    }

    @Test
    public void sharedText_withoutLeftOut_formatsSuccessPartialAllFailedAndGoneFolder() {
        ImportResult success = new ImportResult(2, 2, false, null, "자료구조", false);
        ImportResult folderGone = new ImportResult(1, 1, false, null, "기타", true);
        ImportResult partial = new ImportResult(3, 2, false, Reason.READ_FAILED, "자료구조", false);
        ImportResult allFailed = new ImportResult(2, 0, false, Reason.READ_FAILED, null, false);

        assertEquals("자료구조에 2개를 넣었습니다.", LibraryText.shared(success, 0));
        assertEquals("고른 폴더가 없어져 기타에 1개를 넣었습니다.",
                LibraryText.shared(folderGone, 0));
        assertEquals(
                "자료구조에 2개를 넣었습니다. 3개 중 1개를 넣지 못했습니다. "
                        + Reason.READ_FAILED.message(),
                LibraryText.shared(partial, 0));
        assertEquals(
                "2개 중 2개를 넣지 못했습니다. " + Reason.READ_FAILED.message(),
                LibraryText.shared(allFailed, 0));
    }

    @Test
    public void sharedText_withLeftOut_appendsExcludedCountNotice() {
        ImportResult success = new ImportResult(20, 20, false, null, "자료구조", false);
        ImportResult partial = new ImportResult(
                20, 18, false, Reason.READ_FAILED, "자료구조", false);
        ImportResult allFailed = new ImportResult(
                20, 0, false, Reason.READ_FAILED, null, false);

        assertEquals(
                "자료구조에 20개를 넣었습니다.\n\n한 번에 20개까지 넣을 수 있어 3개는 뺐습니다.",
                LibraryText.shared(success, 3));
        assertEquals(
                "자료구조에 18개를 넣었습니다. 20개 중 2개를 넣지 못했습니다. "
                        + Reason.READ_FAILED.message()
                        + "\n\n한 번에 20개까지 넣을 수 있어 2개는 뺐습니다.",
                LibraryText.shared(partial, 2));
        assertEquals(
                "20개 중 20개를 넣지 못했습니다. " + Reason.READ_FAILED.message()
                        + "\n\n한 번에 20개까지 넣을 수 있어 4개는 뺐습니다.",
                LibraryText.shared(allFailed, 4));
    }

    @Test
    public void sharedText_cancelled_omitsLeftOutNotice() {
        ImportResult cancelled = new ImportResult(20, 2, true, null, "자료구조", false);

        assertEquals("넣기를 그만두었습니다. 20개 중 2개를 넣었습니다.",
                LibraryText.shared(cancelled, 0));
        assertEquals("넣기를 그만두었습니다. 20개 중 2개를 넣었습니다.",
                LibraryText.shared(cancelled, 5));
    }

    @Test
    public void sharedFilesText_showsNameOnlyForSingleKnownFileAndCountOtherwise() {
        assertEquals("강의노트.pdf", LibraryText.sharedFiles(1, "강의노트.pdf"));
        assertEquals("파일 1개", LibraryText.sharedFiles(1, null));
        assertEquals("파일 3개", LibraryText.sharedFiles(3, null));
        assertEquals("파일 3개", LibraryText.sharedFiles(3, "강의노트.pdf"));
    }
}
