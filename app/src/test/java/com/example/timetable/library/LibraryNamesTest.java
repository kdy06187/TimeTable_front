package com.example.timetable.library;

import com.example.timetable.library.LibraryException.Reason;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class LibraryNamesTest {

    // ============================ 밖에서 온 이름 다듬기 ============================

    @Test
    public void cleanIncoming_removesPathTraversalSlashesAndBackslashes() {
        String fromUnixPath = LibraryNames.cleanIncoming("../../secret.pdf");
        assertFalse(fromUnixPath.contains("/"));
        assertFalse(fromUnixPath.contains("\\"));
        assertTrue(fromUnixPath.endsWith(".pdf"));
        assertTrue(LibraryNames.isDiskName(LibraryNames.diskName("id-1", fromUnixPath)));

        String fromWindowsPath = LibraryNames.cleanIncoming("..\\..\\Windows\\note.txt");
        assertFalse(fromWindowsPath.contains("/"));
        assertFalse(fromWindowsPath.contains("\\"));
        assertTrue(fromWindowsPath.endsWith(".txt"));

        assertEquals(LibraryNames.NAMELESS_FILE, LibraryNames.cleanIncoming("../.."));
        assertEquals(LibraryNames.NAMELESS_FILE, LibraryNames.cleanIncoming("..\\.."));
    }

    @Test
    public void cleanIncoming_removesControlCharacters() {
        assertEquals("강의자료.pdf",
                LibraryNames.cleanIncoming("강의\u0000자료\n\r\t\u007F.pdf"));
        assertEquals(LibraryNames.NAMELESS_FILE,
                LibraryNames.cleanIncoming("\u0000\n\r\t"));
    }

    @Test
    public void cleanIncoming_removesDirectionCharacters() {
        // RLO(U+202E) 등 방향 문자로 확장자를 속이는 이름
        String spoofed = "report\u202Efdp.exe";
        assertEquals("reportfdp.exe", LibraryNames.cleanIncoming(spoofed));

        String withBidiControls = "\u200E\u200F\u202A\u202B\u202C\u202D\u2066\u2067\u2068\u2069문서.pdf";
        assertEquals("문서.pdf", LibraryNames.cleanIncoming(withBidiControls));
    }

    @Test
    public void cleanIncoming_longName_preservesExtensionWithin100Chars() {
        String exact100 = repeat('가', 96) + ".pdf";
        assertEquals(100, exact100.length());
        assertEquals(exact100, LibraryNames.cleanIncoming(exact100));

        String over100 = repeat('가', 120) + ".pdf";
        String cleaned = LibraryNames.cleanIncoming(over100);
        assertEquals(100, cleaned.length());
        assertTrue(cleaned.endsWith(".pdf"));
        assertEquals(repeat('가', 96) + ".pdf", cleaned);

        String over100NoExt = repeat('a', 130);
        String cleanedNoExt = LibraryNames.cleanIncoming(over100NoExt);
        assertEquals(100, cleanedNoExt.length());
        assertEquals(repeat('a', 100), cleanedNoExt);
    }

    @Test
    public void cleanIncoming_longNameWithEmojiAtBoundary_doesNotSplitSurrogatePair() {
        // 95자 + 이모지(2 char) + ".pdf"(4 char) = 101자 -> 이모지를 반으로 자르지 않아야 한다.
        String emoji = "\uD83D\uDCC4";
        String raw = repeat('a', 95) + emoji + ".pdf";
        String cleaned = LibraryNames.cleanIncoming(raw);

        assertTrue(cleaned.length() <= 100);
        assertTrue(cleaned.endsWith(".pdf"));
        assertEquals(repeat('a', 95) + ".pdf", cleaned);
    }

    @Test
    public void cleanIncoming_emptyWhitespaceOrOnlyDots_returnsNamelessFile() {
        assertEquals(LibraryNames.NAMELESS_FILE, LibraryNames.cleanIncoming(null));
        assertEquals(LibraryNames.NAMELESS_FILE, LibraryNames.cleanIncoming(""));
        assertEquals(LibraryNames.NAMELESS_FILE, LibraryNames.cleanIncoming("   "));
        assertEquals(LibraryNames.NAMELESS_FILE, LibraryNames.cleanIncoming("\u3000\u3000"));
        assertEquals(LibraryNames.NAMELESS_FILE, LibraryNames.cleanIncoming("."));
        assertEquals(LibraryNames.NAMELESS_FILE, LibraryNames.cleanIncoming(".."));
        assertEquals(LibraryNames.NAMELESS_FILE, LibraryNames.cleanIncoming("..."));
    }

    @Test
    public void cleanIncoming_leadingDotName_keptWhenNotOnlyDots() {
        assertEquals(".gitignore", LibraryNames.cleanIncoming("  .gitignore  "));
        assertEquals(".env.local", LibraryNames.cleanIncoming(".env.local"));
    }

    // ============================ 직접 입력 60자 경계 ============================

    @Test
    public void checkTyped_length60Boundary_accepts60AndRejects61() {
        String len60 = repeat('가', 60);
        assertEquals(len60, LibraryNames.checkTyped(len60, "", LibraryNames.MAX_TYPED_LENGTH));
        assertEquals(len60,
                LibraryNames.checkTyped("  " + len60 + "  ", "", LibraryNames.MAX_TYPED_LENGTH));
        assertEquals(len60 + ".pdf",
                LibraryNames.checkTyped(len60, ".pdf", LibraryNames.MAX_TYPED_LENGTH));

        String len61 = repeat('가', 61);
        assertThrowsReason(Reason.NAME_TOO_LONG,
                () -> LibraryNames.checkTyped(len61, "", LibraryNames.MAX_TYPED_LENGTH));
        assertThrowsReason(Reason.NAME_TOO_LONG,
                () -> LibraryNames.checkTyped(len61, ".pdf", LibraryNames.MAX_TYPED_LENGTH));
    }

    @Test
    public void checkTyped_emptySlashesAndOnlyDots_rejected() {
        assertThrowsReason(Reason.NAME_EMPTY,
                () -> LibraryNames.checkTyped("", "", LibraryNames.MAX_TYPED_LENGTH));
        assertThrowsReason(Reason.NAME_EMPTY,
                () -> LibraryNames.checkTyped("  \u3000  ", ".pdf", LibraryNames.MAX_TYPED_LENGTH));
        assertThrowsReason(Reason.NAME_EMPTY,
                () -> LibraryNames.checkTyped("\u0000\u202E", "", LibraryNames.MAX_TYPED_LENGTH));

        assertThrowsReason(Reason.NAME_INVALID,
                () -> LibraryNames.checkTyped("a/b", "", LibraryNames.MAX_TYPED_LENGTH));
        assertThrowsReason(Reason.NAME_INVALID,
                () -> LibraryNames.checkTyped("a\\b", "", LibraryNames.MAX_TYPED_LENGTH));
        assertThrowsReason(Reason.NAME_INVALID,
                () -> LibraryNames.checkTyped("../x", ".pdf", LibraryNames.MAX_TYPED_LENGTH));
        assertThrowsReason(Reason.NAME_INVALID,
                () -> LibraryNames.checkTyped(".", "", LibraryNames.MAX_TYPED_LENGTH));
        assertThrowsReason(Reason.NAME_INVALID,
                () -> LibraryNames.checkTyped("..", "", LibraryNames.MAX_TYPED_LENGTH));
    }

    // ============================ 점으로 시작하는 이름과 확장자 ============================

    @Test
    public void extensionAndWithoutExtension_handlesLeadingDotAndRegularNames() {
        assertEquals("", LibraryNames.extensionOf(".gitignore"));
        assertEquals(".gitignore", LibraryNames.withoutExtension(".gitignore"));

        assertEquals(".txt", LibraryNames.extensionOf(".hidden.txt"));
        assertEquals(".hidden", LibraryNames.withoutExtension(".hidden.txt"));

        assertEquals(".pdf", LibraryNames.extensionOf("강의자료.pdf"));
        assertEquals("강의자료", LibraryNames.withoutExtension("강의자료.pdf"));

        assertEquals("", LibraryNames.extensionOf("확장자없음"));
        assertEquals("확장자없음", LibraryNames.withoutExtension("확장자없음"));

        assertEquals("", LibraryNames.extensionOf("끝에점."));
        assertEquals("끝에점.", LibraryNames.withoutExtension("끝에점."));
    }

    // ============================ 디스크 이름 생성과 검사 ============================

    @Test
    public void isDiskName_acceptsSafeNamesAndRejectsTraversalLongAndKoreanExtensions() {
        assertTrue(LibraryNames.isDiskName("550e8400-e29b-41d4-a716-446655440000.pdf"));
        assertTrue(LibraryNames.isDiskName("abc123"));
        assertTrue(LibraryNames.isDiskName("abc123.1234567890"));
        assertTrue(LibraryNames.isDiskName(repeat('a', 64) + ".pdf"));

        assertFalse(LibraryNames.isDiskName(null));
        assertFalse(LibraryNames.isDiskName(""));
        assertFalse(LibraryNames.isDiskName("a/b.pdf"));
        assertFalse(LibraryNames.isDiskName("a\\b.pdf"));
        assertFalse(LibraryNames.isDiskName("../a.pdf"));
        assertFalse(LibraryNames.isDiskName(".."));
        assertFalse(LibraryNames.isDiskName("a..pdf"));
        assertFalse(LibraryNames.isDiskName(".pdf"));
        assertFalse(LibraryNames.isDiskName("abc."));
        assertFalse(LibraryNames.isDiskName("abc123.12345678901"));
        assertFalse(LibraryNames.isDiskName("abc123.한글"));
        assertFalse(LibraryNames.isDiskName(repeat('a', 65)));
    }

    @Test
    public void diskName_sanitizesExtensionAndAlwaysProducesValidDiskName() {
        assertEquals("id-1.pdf", LibraryNames.diskName("id-1", "강의.PDF"));
        assertEquals("id-1.abcdefghij", LibraryNames.diskName("id-1", "파일.abcdefghijklm"));
        assertEquals("id-1", LibraryNames.diskName("id-1", "파일.한글"));
        assertEquals("id-1", LibraryNames.diskName("id-1", ".gitignore"));
        assertEquals("id-1.pdf", LibraryNames.diskName("id-1", "../../secret.pdf"));

        assertTrue(LibraryNames.isDiskName(LibraryNames.diskName("id-1", "파일.한글")));
        assertTrue(LibraryNames.isDiskName(LibraryNames.diskName("id-1", "파일.abcdefghijklm")));
    }

    // ============================ (2) 붙이기 길이 경계 ============================

    @Test
    public void freeName_whenSuffixExceeds100_trimsStemKeepingSuffixAndExtension() {
        String base100 = repeat('a', 96) + ".pdf";
        assertEquals(100, base100.length());

        // 겹치지 않으면 원래 이름 그대로
        assertEquals(base100, LibraryNames.freeName(base100, Collections.emptySet()));

        // (2)를 붙이면 100자를 넘으므로 앞부분을 줄여 100자에 맞춘다.
        Set<String> taken = new HashSet<>(Collections.singletonList(base100));
        String second = LibraryNames.freeName(base100, taken);
        assertEquals(100, second.length());
        assertEquals(repeat('a', 92) + " (2).pdf", second);

        // (2)도 이미 있으면 (3)으로 넘어가고, 두 자릿수 (10)도 100자를 넘지 않는다.
        taken.add(second);
        String third = LibraryNames.freeName(base100, taken);
        assertEquals(100, third.length());
        assertEquals(repeat('a', 92) + " (3).pdf", third);

        for (int n = 3; n <= 9; n++) {
            taken.add(repeat('a', 92) + " (" + n + ").pdf");
        }
        String tenth = LibraryNames.freeName(base100, taken);
        assertEquals(100, tenth.length());
        assertEquals(repeat('a', 91) + " (10).pdf", tenth);

        // 96자는 (2)를 붙여 딱 100자이므로 잘리지 않고, 98자는 100자로 줄어든다.
        String base96 = repeat('b', 92) + ".pdf";
        assertEquals(repeat('b', 92) + " (2).pdf",
                LibraryNames.freeName(base96, Collections.singleton(base96)));

        String base98 = repeat('c', 94) + ".pdf";
        String second98 = LibraryNames.freeName(base98, Collections.singleton(base98));
        assertEquals(100, second98.length());
        assertEquals(repeat('c', 92) + " (2).pdf", second98);
    }

    @Test
    public void freeName_extensionless100Chars_trimsStemWithin100() {
        String base100 = repeat('가', 100);
        String second = LibraryNames.freeName(base100, Collections.singleton(base100));
        assertEquals(100, second.length());
        assertEquals(repeat('가', 96) + " (2)", second);
    }

    // ============================ 자연 정렬과 위험 확장자 ============================

    @Test
    public void compareNatural_comparesNumericSizeAndKoreanOrder() {
        assertTrue(LibraryNames.compareNatural("2주차", "10주차") < 0);
        assertTrue(LibraryNames.compareNatural("가나다", "나다라") < 0);
        assertTrue(LibraryNames.compareNatural("a", "B") < 0);
        assertEquals(0, LibraryNames.compareNatural("2주차", "2주차"));
    }

    @Test
    public void isRisky_flagsHtmlSvgApkOnly() {
        for (String name : Arrays.asList("a.html", "a.HTM", "a.xhtml", "a.svg", "a.APK")) {
            assertTrue(name, LibraryNames.isRisky(name));
        }
        for (String name : Arrays.asList("a.pdf", "a.txt", ".gitignore", "html")) {
            assertFalse(name, LibraryNames.isRisky(name));
        }
    }

    @Test
    public void isRisky_flagsShtmlXhtAndSvgz() {
        for (String name : Arrays.asList(
                "a.shtml", "a.SHTML", "a.xht", "a.XHT", "a.svgz", "a.SVGZ")) {
            assertTrue(name, LibraryNames.isRisky(name));
        }
    }

    @Test
    public void isRisky_usesDiskExtensionRuleForNonAlphanumericCharacters() {
        assertTrue(LibraryNames.isRisky("evil.apk\u200D"));
        assertTrue(LibraryNames.isRisky(LibraryNames.cleanIncoming("evil.apk\u200D")));
        assertTrue(LibraryNames.isRisky("x.ht_ml"));
        assertFalse(LibraryNames.isRisky("safe.pdf\u200D"));
        assertFalse(LibraryNames.isRisky("x.p_df"));
    }

    // ============================ 도우미 ============================

    private static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
    }

    private static void assertThrowsReason(Reason expected, Runnable action) {
        try {
            action.run();
            fail("예외가 나야 함: " + expected);
        } catch (LibraryException e) {
            assertEquals(expected, e.reason());
        }
    }
}
