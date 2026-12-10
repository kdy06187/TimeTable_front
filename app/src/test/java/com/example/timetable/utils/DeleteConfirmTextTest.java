package com.example.timetable.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class DeleteConfirmTextTest {

    @Test
    public void courseTitle_returnsExpectedConfirmationTitle() {
        assertEquals("과목을 삭제할까요?", DeleteConfirmText.courseTitle());
    }

    @Test
    public void courseMessage_withNormalName_wrapsNameInSingleQuotes() {
        assertEquals(
                "'자료구조' 과목이 시간표와 학점 계산에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.courseMessage("자료구조")
        );
    }

    @Test
    public void courseMessage_withNullName_usesFallbackSubject() {
        assertEquals(
                "이 과목이 시간표와 학점 계산에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.courseMessage(null)
        );
    }

    @Test
    public void courseMessage_withEmptyName_usesFallbackSubject() {
        assertEquals(
                "이 과목이 시간표와 학점 계산에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.courseMessage("")
        );
    }

    @Test
    public void courseMessage_withWhitespaceOnlyName_usesFallbackSubject() {
        assertEquals(
                "이 과목이 시간표와 학점 계산에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.courseMessage("   \t\n  ")
        );
    }

    @Test
    public void courseMessage_withLeadingAndTrailingWhitespace_trimsName() {
        assertEquals(
                "'자료구조' 과목이 시간표와 학점 계산에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.courseMessage("  자료구조\t\n ")
        );
    }

    @Test
    public void courseMessage_withSingleQuoteInName_preservesInnerSingleQuote() {
        assertEquals(
                "'C's 프로그래밍' 과목이 시간표와 학점 계산에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.courseMessage("C's 프로그래밍")
        );
    }

    @Test
    public void scheduleTitle_returnsExpectedConfirmationTitle() {
        assertEquals("일정을 삭제할까요?", DeleteConfirmText.scheduleTitle());
    }

    @Test
    public void scheduleMessage_withNormalTitle_wrapsTitleInSingleQuotes() {
        assertEquals(
                "'중간고사' 일정이 캘린더에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.scheduleMessage("중간고사")
        );
    }

    @Test
    public void scheduleMessage_withNullTitle_usesFallbackSubject() {
        assertEquals(
                "이 일정이 캘린더에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.scheduleMessage(null)
        );
    }

    @Test
    public void scheduleMessage_withEmptyTitle_usesFallbackSubject() {
        assertEquals(
                "이 일정이 캘린더에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.scheduleMessage("")
        );
    }

    @Test
    public void scheduleMessage_withWhitespaceOnlyTitle_usesFallbackSubject() {
        assertEquals(
                "이 일정이 캘린더에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.scheduleMessage("   \t\n  ")
        );
    }

    @Test
    public void scheduleMessage_withLeadingAndTrailingWhitespace_trimsTitle() {
        assertEquals(
                "'중간고사' 일정이 캘린더에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.scheduleMessage("  중간고사\t\n ")
        );
    }

    @Test
    public void scheduleMessage_withSingleQuoteInTitle_preservesInnerSingleQuote() {
        assertEquals(
                "'팀장's 미팅' 일정이 캘린더에서 사라지며 되돌릴 수 없습니다.",
                DeleteConfirmText.scheduleMessage("팀장's 미팅")
        );
    }
}
