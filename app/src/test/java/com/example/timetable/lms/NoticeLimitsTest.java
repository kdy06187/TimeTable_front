package com.example.timetable.lms;

import com.example.timetable.lms.NoticeRules.CleanedBody;

import org.junit.Test;

import java.util.Arrays;

import okhttp3.HttpUrl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NoticeLimitsTest {

    @Test
    public void clean_keepsTwentyNestedFormatTagsAndDropsTwentyFirstWhileKeepingText() {
        String twentyBold = repeat("<b>", 20) + "본문" + repeat("</b>", 20);
        CleanedBody exactBold = NoticeRules.clean(twentyBold, false);
        assertEquals(twentyBold, exactBold.html());
        assertFalse(exactBold.needsLms());

        String[] formatNames = {"b", "i", "span"};
        String twentyMixed = nestedTags(formatNames, 20, "혼합");
        CleanedBody exactMixed = NoticeRules.clean(twentyMixed, false);
        assertEquals(twentyMixed, exactMixed.html());
        assertFalse(exactMixed.needsLms());

        String twentyOneBold = repeat("<b>", 21) + "본문" + repeat("</b>", 21);
        CleanedBody overBold = NoticeRules.clean(twentyOneBold, false);
        assertEquals(twentyBold, overBold.html());
        assertFalse(overBold.needsLms());

        String twentyBoldWithSpan = repeat("<b>", 20) + "<span>본문</span>" + repeat("</b>", 20);
        CleanedBody overMixed = NoticeRules.clean(twentyBoldWithSpan, false);
        assertEquals(twentyBold, overMixed.html());
        assertFalse(overMixed.needsLms());

        String reopenAfterClose = repeat("<b>", 20) + "앞</b><i>뒤</i>" + repeat("</b>", 19);
        CleanedBody reopened = NoticeRules.clean(reopenAfterClose, false);
        assertEquals(reopenAfterClose, reopened.html());
        assertFalse(reopened.needsLms());
    }

    @Test
    public void clean_limitsOpenBlockTagsToThirtyWhileKeepingTextAndNotNeedingLms() {
        String[] blockNames = {"div", "blockquote", "ul"};
        String thirtyMixed = nestedTags(blockNames, 30, "내용");
        CleanedBody exactMixed = NoticeRules.clean(thirtyMixed, false);
        assertEquals(thirtyMixed, exactMixed.html());
        assertFalse(exactMixed.needsLms());

        String thirtyOneDivs = repeat("<div>", 31) + "내용" + repeat("</div>", 31);
        CleanedBody overDivs = NoticeRules.clean(thirtyOneDivs, false);
        assertEquals(30, countOccurrences(overDivs.html(), "<div>"));
        assertEquals(30, countOccurrences(overDivs.html(), "</div>"));
        assertTrue(overDivs.html().contains("내용"));
        assertFalse(overDivs.needsLms());

        String thirtyDivsWithBlockquote =
                repeat("<div>", 30) + "<blockquote>내용</blockquote>" + repeat("</div>", 30);
        CleanedBody overMixed = NoticeRules.clean(thirtyDivsWithBlockquote, false);
        assertEquals(30, countOccurrences(overMixed.html(), "<div>"));
        assertEquals(30, countOccurrences(overMixed.html(), "</div>"));
        assertFalse(overMixed.html().contains("<blockquote>"));
        assertFalse(overMixed.html().contains("</blockquote>"));
        assertTrue(overMixed.html().contains("내용"));
        assertFalse(overMixed.needsLms());

        String reopenAfterClose = repeat("<div>", 30) + "앞</div><ul>뒤</ul>" + repeat("</div>", 29);
        CleanedBody reopened = NoticeRules.clean(reopenAfterClose, false);
        assertEquals(reopenAfterClose, reopened.html());
        assertFalse(reopened.needsLms());
    }

    @Test(timeout = 2000)
    public void clean_cutsUnclosedFormatFloodBeforeParagraphsWithinTagLimitAndTwoSeconds() {
        String input = repeat("<i>", 2_000) + repeat("<p>a", 2_000);

        CleanedBody cleaned = NoticeRules.clean(input, false);

        assertTrue(cleaned.needsLms());
        assertTrue(cleaned.html().length() < input.length());
        assertTrue(countOccurrences(cleaned.html(), "<p>a") < 2_000);
        assertTrue(countTags(cleaned.html()) <= 5_000);
    }

    @Test(timeout = 2000)
    public void clean_cutsClosedNestedFormatFloodAroundParagraphsWithinTagLimitAndTwoSeconds() {
        String input = repeat("<b>", 2_000) + repeat("<p>a</p>", 2_000) + repeat("</b>", 2_000);

        CleanedBody cleaned = NoticeRules.clean(input, false);

        assertTrue(cleaned.needsLms());
        assertTrue(cleaned.html().length() < input.length());
        assertTrue(countOccurrences(cleaned.html(), "<p>a</p>") < 2_000);
        assertTrue(countTags(cleaned.html()) <= 5_000);
    }

    @Test
    public void clean_cutsBodyOverMaxLengthAndKeepsBodyJustUnderOrAtMaxLength() {
        String justUnder = repeat('a', 199_999);
        CleanedBody underResult = NoticeRules.clean(justUnder, false);
        assertEquals(justUnder, underResult.html());
        assertFalse(underResult.needsLms());

        String exactLimit = repeat('a', 200_000);
        CleanedBody exactResult = NoticeRules.clean(exactLimit, false);
        assertEquals(exactLimit, exactResult.html());
        assertFalse(exactResult.needsLms());

        String overLimit = repeat('a', 200_001);
        CleanedBody overResult = NoticeRules.clean(overLimit, false);
        assertEquals(200_000, overResult.html().length());
        assertTrue(overResult.needsLms());

        String tagAtBoundary = repeat('a', 199_998) + "<b>끝</b>";
        CleanedBody boundaryResult = NoticeRules.clean(tagAtBoundary, false);
        assertTrue(boundaryResult.html().length() <= 200_000);
        assertFalse(boundaryResult.html().contains("<b"));
        assertTrue(boundaryResult.needsLms());
    }

    @Test
    public void clean_dropsSingleOpeningTagOverTenThousandCharsAndKeepsFollowingText() {
        String spanPrefix = "<span data-x=\"";
        String suffix = "\">";

        String exactTag = spanPrefix
                + repeat('a', 10_000 - spanPrefix.length() - suffix.length())
                + suffix;
        assertEquals(10_000, exactTag.length());
        String exactInput = exactTag + "유지</span>";
        CleanedBody exactResult = NoticeRules.clean(exactInput, false);
        assertEquals(exactInput, exactResult.html());
        assertFalse(exactResult.needsLms());

        String overSpanTag = spanPrefix
                + repeat('a', 10_001 - spanPrefix.length() - suffix.length())
                + suffix;
        assertEquals(10_001, overSpanTag.length());
        CleanedBody overSpanResult = NoticeRules.clean(overSpanTag + "뒤의 글자</span>", false);
        assertEquals("뒤의 글자", overSpanResult.html());
        assertFalse(overSpanResult.needsLms());

        String pPrefix = "<p data-x=\"";
        String overPTag = pPrefix
                + repeat('a', 10_001 - pPrefix.length() - suffix.length())
                + suffix;
        assertEquals(10_001, overPTag.length());
        CleanedBody overPResult = NoticeRules.clean(overPTag + "뒤의 글자</p>", false);
        assertFalse(overPResult.html().contains("data-x"));
        assertTrue(overPResult.html().contains("뒤의 글자"));
        assertFalse(overPResult.needsLms());
    }

    @Test
    public void clean_keepsTextAroundClosingTagOverTenThousandChars() {
        String closePrefix = "</p data-x=\"";
        String suffix = "\">";
        String overClosingTag = closePrefix
                + repeat('a', 10_001 - closePrefix.length() - suffix.length())
                + suffix;
        assertEquals(10_001, overClosingTag.length());

        CleanedBody cleaned = NoticeRules.clean("<p>앞" + overClosingTag + "뒤의 글자", false);

        assertTrue(cleaned.html().contains("앞"));
        assertTrue(cleaned.html().contains("뒤의 글자"));
        assertFalse(cleaned.needsLms());
    }

    @Test
    public void clean_keepsThreeHundredNormalParagraphsWithSpanStrongAndLink() {
        StringBuilder body = new StringBuilder();
        for (int i = 1; i <= 300; i++) {
            body.append("<p><span>문단 ").append(i).append("</span> ")
                    .append("<strong>핵심</strong> ")
                    .append("<a href=\"https://example.com/notice/").append(i)
                    .append("\">링크</a></p>");
        }
        String input = body.toString();

        CleanedBody cleaned = NoticeRules.clean(input, false);

        assertEquals(input, cleaned.html());
        assertFalse(cleaned.needsLms());
    }

    @Test
    public void clean_preservesTextWithoutExceptionOnUnclosedOrMisnestedTags() {
        CleanedBody unclosed = NoticeRules.clean("<div><b><i><span>열리기만 한 글자", false);
        assertTrue(unclosed.html().contains("열리기만 한 글자"));
        assertFalse(unclosed.needsLms());

        CleanedBody orphanClosing = NoticeRules.clean("</b></i></span></div></p>고아 닫기 뒤 글자", false);
        assertTrue(orphanClosing.html().contains("고아 닫기 뒤 글자"));
        assertFalse(orphanClosing.needsLms());

        CleanedBody misnested = NoticeRules.clean(
                "<b><i>교차1</b>교차2</i><div><span>상자교차</div>끝</span>", false);
        assertTrue(misnested.html().contains("교차1"));
        assertTrue(misnested.html().contains("교차2"));
        assertTrue(misnested.html().contains("상자교차"));
        assertTrue(misnested.html().contains("끝"));
        assertFalse(misnested.needsLms());

        CleanedBody deepMisnested = NoticeRules.clean(
                repeat("<b>", 25) + "중간" + repeat("</i>", 5)
                        + repeat("<div>", 35) + "마지막</b>", false);
        assertTrue(deepMisnested.html().contains("중간"));
        assertTrue(deepMisnested.html().contains("마지막"));
        assertFalse(deepMisnested.needsLms());
    }

    @Test
    public void openableLink_allowsCompletedUrlOfExactlyEightThousandCharsAndRejectsEightThousandAndOne() {
        String absPrefix = "https://example.com/";
        String abs8000 = absPrefix + repeat('a', 8_000 - absPrefix.length());
        String abs8001 = absPrefix + repeat('a', 8_001 - absPrefix.length());
        assertEquals(8_000, abs8000.length());
        assertEquals(8_001, abs8001.length());
        assertEquals(abs8000, NoticeRules.openableLink(abs8000));
        assertNull(NoticeRules.openableLink(abs8001));

        HttpUrl base = HttpUrl.get("https://fake.lms.example/");
        String basePrefix = "https://fake.lms.example/";
        String rel8000 = "/" + repeat('a', 8_000 - basePrefix.length());
        String rel8001 = "/" + repeat('a', 8_001 - basePrefix.length());
        String expectedRel8000 = basePrefix + repeat('a', 8_000 - basePrefix.length());
        assertEquals(8_000, expectedRel8000.length());
        assertEquals(expectedRel8000, NoticeRules.openableLink(rel8000, base));
        assertNull(NoticeRules.openableLink(rel8001, base));

        String defaultRoot = NoticeRules.openableLink("/");
        assertNotNull(defaultRoot);
        String defaultRel8000 = "/" + repeat('a', 8_000 - defaultRoot.length());
        String defaultRel8001 = "/" + repeat('a', 8_001 - defaultRoot.length());
        String expectedDefault8000 = defaultRoot + repeat('a', 8_000 - defaultRoot.length());
        assertEquals(8_000, expectedDefault8000.length());
        assertEquals(expectedDefault8000, NoticeRules.openableLink(defaultRel8000));
        assertNull(NoticeRules.openableLink(defaultRel8001));
    }

    private static String nestedTags(String[] tagNames, int depth, String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) {
            sb.append('<').append(tagNames[i % tagNames.length]).append('>');
        }
        sb.append(text);
        for (int i = depth - 1; i >= 0; i--) {
            sb.append("</").append(tagNames[i % tagNames.length]).append('>');
        }
        return sb.toString();
    }

    private static String repeat(char c, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, c);
        return new String(chars);
    }

    private static String repeat(String text, int count) {
        StringBuilder sb = new StringBuilder(text.length() * count);
        for (int i = 0; i < count; i++) {
            sb.append(text);
        }
        return sb.toString();
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    private static int countTags(String html) {
        int count = 0;
        for (int i = 0; i < html.length(); i++) {
            if (html.charAt(i) == '<') count++;
        }
        return count;
    }
}
