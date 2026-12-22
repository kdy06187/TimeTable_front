package com.example.timetable.lms;

import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.Notice;
import com.example.timetable.lms.NoticeRules.CleanedBody;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import okhttp3.HttpUrl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NoticeRulesTest {

    @Test
    public void sorted_ordersNewestFirstWithNullPostedAtLastAndHigherIdFirstOnTie() {
        CourseNotice oldest = courseNotice(1L, 1000L);
        CourseNotice tiedSmallId = courseNotice(2L, 3000L);
        CourseNotice tiedLargeId = courseNotice(5L, 3000L);
        CourseNotice middle = courseNotice(3L, 2000L);
        CourseNotice nullSmallId = courseNotice(10L, null);
        CourseNotice nullLargeId = courseNotice(20L, null);

        List<CourseNotice> input = Arrays.asList(
                oldest, nullSmallId, tiedSmallId, middle, nullLargeId, tiedLargeId);
        List<CourseNotice> sorted = NoticeRules.sorted(input);

        assertEquals(Arrays.asList(5L, 2L, 3L, 1L, 20L, 10L), idsOf(sorted));
        assertEquals(1L, input.get(0).notice().id());
    }

    @Test
    public void clean_removesScriptAndStyleContentIncludingUnclosedAndUppercase() {
        CleanedBody basic = NoticeRules.clean(
                "<p>앞</p><script>alert('x')</script><STYLE type=\"text/css\">body{color:red}</STYLE><p>뒤</p>",
                false);
        assertEquals("<p>앞</p><p>뒤</p>", basic.html());
        assertFalse(basic.needsLms());

        CleanedBody unclosedScript = NoticeRules.clean("앞<SCRIPT>alert(1)<p>사라짐", false);
        assertEquals("앞", unclosedScript.html());
        assertFalse(unclosedScript.needsLms());

        CleanedBody unclosedStyle = NoticeRules.clean("앞<style>p{color:black}뒤", false);
        assertEquals("앞", unclosedStyle.html());
        assertFalse(unclosedStyle.needsLms());

        CleanedBody similarClosingName = NoticeRules.clean(
                "앞<script>a</scriptfoo>b</script>뒤", false);
        assertEquals("앞뒤", similarClosingName.html());
        assertFalse(similarClosingName.needsLms());
    }

    @Test
    public void clean_handlesMultilineTagsAndGreaterThanInsideQuotes() {
        CleanedBody multilineImg = NoticeRules.clean(
                "앞<img\n  src=\"a.png\"\n  alt=\"1 > 0\"\n>뒤", false);
        assertEquals("앞[이미지]뒤", multilineImg.html());
        assertTrue(multilineImg.needsLms());

        CleanedBody multilineScript = NoticeRules.clean(
                "앞<script\n  data-x=\"a > b\"\n>evil()</script>뒤", false);
        assertEquals("앞뒤", multilineScript.html());
        assertFalse(multilineScript.needsLms());

        CleanedBody singleQuoted = NoticeRules.clean("<p title='x > y'>유지</p>", false);
        assertEquals("<p title='x > y'>유지</p>", singleQuoted.html());
        assertFalse(singleQuoted.needsLms());

        CleanedBody doubleQuoted = NoticeRules.clean(
                "<a href=\"https://example.com\" title=\"a > b\">링크</a>", false);
        assertEquals("<a href=\"https://example.com\" title=\"a > b\">링크</a>", doubleQuoted.html());
        assertFalse(doubleQuoted.needsLms());
    }

    @Test
    public void clean_removesHtmlCommentsIncludingEmptyAndUnclosed() {
        CleanedBody normal = NoticeRules.clean("앞<!-- 숨긴 글 -->뒤", false);
        assertEquals("앞뒤", normal.html());
        assertFalse(normal.needsLms());

        CleanedBody multiline = NoticeRules.clean("앞<!--\n여러 줄\n주석\n-->뒤", false);
        assertEquals("앞뒤", multiline.html());

        CleanedBody empty = NoticeRules.clean("앞<!-->뒤", false);
        assertEquals("앞뒤", empty.html());

        CleanedBody unclosed = NoticeRules.clean("앞<!-- 닫히지 않은 주석", false);
        assertEquals("앞", unclosed.html());
        assertFalse(unclosed.needsLms());
    }

    @Test
    public void clean_replacesImagesWithMarkerAndMarksNeedsLms() {
        CleanedBody img = NoticeRules.clean("<p>사진: <img src=\"a.png\" alt=\"사진\"></p>", false);
        assertEquals("<p>사진: [이미지]</p>", img.html());
        assertTrue(img.needsLms());

        CleanedBody uppercaseAndSelfClosing = NoticeRules.clean(
                "<IMG src=\"b.jpg\"/><IMAGE href=\"c.svg\">", false);
        assertEquals("[이미지][이미지]", uppercaseAndSelfClosing.html());
        assertTrue(uppercaseAndSelfClosing.needsLms());
    }

    @Test
    public void clean_separatesTableCellsAndRowsAndMarksNeedsLms() {
        CleanedBody cleaned = NoticeRules.clean(
                "<table><tr><th>과목</th><th>점수</th></tr><tr><td>자료구조</td><td>95</td></tr></table>",
                false);

        assertTrue(cleaned.needsLms());
        assertFalse(cleaned.html().contains("<table"));
        assertFalse(cleaned.html().contains("<tr"));
        assertFalse(cleaned.html().contains("<td"));
        assertFalse(cleaned.html().contains("<th"));
        assertTrue(cleaned.html().contains("과목 점수"));
        assertTrue(cleaned.html().contains("자료구조 95"));
        assertTrue(cleaned.html().contains("<br>"));
        assertFalse(cleaned.html().contains("과목점수"));
        assertFalse(cleaned.html().contains("자료구조95"));
    }

    @Test
    public void clean_removesMediaTagsAndMarksNeedsLms() {
        CleanedBody iframe = NoticeRules.clean(
                "앞<iframe src=\"https://example.com\">대체문구</iframe>뒤", false);
        assertEquals("앞뒤", iframe.html());
        assertTrue(iframe.needsLms());

        CleanedBody video = NoticeRules.clean("앞<VIDEO src=\"a.mp4\">안내</VIDEO>뒤", false);
        assertEquals("앞뒤", video.html());
        assertTrue(video.needsLms());

        CleanedBody audio = NoticeRules.clean("앞<audio src=\"a.mp3\">안내</audio>뒤", false);
        assertEquals("앞뒤", audio.html());
        assertTrue(audio.needsLms());

        CleanedBody object = NoticeRules.clean("앞<object data=\"a.swf\">안내</object>뒤", false);
        assertEquals("앞뒤", object.html());
        assertTrue(object.needsLms());

        CleanedBody embed = NoticeRules.clean("앞<embed src=\"a.swf\">뒤", false);
        assertEquals("앞뒤", embed.html());
        assertTrue(embed.needsLms());

        CleanedBody unclosedVideo = NoticeRules.clean("앞<video src=\"a.mp4\">뒤", false);
        assertEquals("앞뒤", unclosedVideo.html());
        assertTrue(unclosedVideo.needsLms());
    }

    @Test
    public void clean_preservesComparisonWithLessThanSign() {
        CleanedBody spaced = NoticeRules.clean("3 < 5 이고 2 < 4", false);
        assertEquals("3 &lt; 5 이고 2 &lt; 4", spaced.html());
        assertFalse(spaced.needsLms());

        CleanedBody tight = NoticeRules.clean("x <5", false);
        assertEquals("x &lt;5", tight.html());
        assertFalse(tight.needsLms());
    }

    @Test
    public void clean_attachmentOnlyNeedsLmsWhilePlainTextDoesNot() {
        String plain = "<p>일반 공지입니다. <b>굵게</b></p>";

        CleanedBody withoutAttachment = NoticeRules.clean(plain, false);
        assertEquals(plain, withoutAttachment.html());
        assertFalse(withoutAttachment.needsLms());

        CleanedBody withAttachment = NoticeRules.clean(plain, true);
        assertEquals(plain, withAttachment.html());
        assertTrue(withAttachment.needsLms());

        CleanedBody emptyWithAttachment = NoticeRules.clean("", true);
        assertEquals("", emptyWithAttachment.html());
        assertTrue(emptyWithAttachment.needsLms());

        CleanedBody emptyWithoutAttachment = NoticeRules.clean("", false);
        assertEquals("", emptyWithoutAttachment.html());
        assertFalse(emptyWithoutAttachment.needsLms());
    }

    @Test(timeout = 5000)
    public void clean_multiMegabyteInputFinishesWithinFiveSeconds() {
        int payloadSize = 3 * 1024 * 1024;
        StringBuilder large = new StringBuilder(payloadSize + 200_000);
        large.append("<p>시작</p><img src=\"data:image/png;base64,");
        char[] chunk = new char[4096];
        Arrays.fill(chunk, 'A');
        for (int written = 0; written < payloadSize; written += chunk.length) {
            large.append(chunk);
        }
        large.append("\">");
        // 닫히지 않은 태그가 반복되어도 끝까지 되풀이해 찾지 않아야 한다.
        for (int i = 0; i < 20_000; i++) {
            large.append("<iframe src=\"x\">");
        }
        large.append("<p>끝</p>");

        CleanedBody cleaned = NoticeRules.clean(large.toString(), false);

        assertEquals("<p>시작</p>[이미지]<p>끝</p>", cleaned.html());
        assertTrue(cleaned.needsLms());
    }

    @Test
    public void openableLink_allowsHttpHttpsAndResolvesRelativeAndProtocolRelativeUrls() {
        HttpUrl base = HttpUrl.get("https://fake.lms.example/");

        assertEquals("http://example.com/a",
                NoticeRules.openableLink("http://example.com/a", base));
        assertEquals("https://example.com/a?b=1#c",
                NoticeRules.openableLink("https://example.com/a?b=1#c", base));
        assertEquals("https://example.com/trimmed",
                NoticeRules.openableLink("  https://example.com/trimmed  ", base));
        assertEquals("https://fake.lms.example/courses/1",
                NoticeRules.openableLink("/courses/1", base));
        assertEquals("https://evil.com/",
                NoticeRules.openableLink("//evil.com", base));
        assertEquals("https://evil.com/path",
                NoticeRules.openableLink("//evil.com/path", base));

        String expectedDefault = HttpUrl.get(LmsRepository.PRODUCTION_BASE_URL)
                .resolve("/courses/1").toString();
        assertEquals(expectedDefault, NoticeRules.openableLink("/courses/1"));
        assertEquals("https://evil.com/", NoticeRules.openableLink("//evil.com"));
    }

    @Test
    public void openableLink_rejectsUserInfoUnsafeSchemesBlankAndFragments() {
        HttpUrl base = HttpUrl.get("https://fake.lms.example/");

        List<String> rejected = Arrays.asList(
                "https://lms.suwon.ac.kr@evil.com",
                "https://user:pass@example.com/path",
                "http://:pass@example.com",
                "//user@evil.com/path",
                "javascript:alert(1)",
                "JAVASCRIPT:alert(1)",
                "intent://scan/#Intent;scheme=zxing;end",
                "mailto:test@example.com",
                "tel:010-1234-5678",
                "file:///etc/passwd",
                "data:text/html,hi",
                null,
                "",
                "   ",
                "#",
                "#section",
                "  #top  "
        );

        for (String href : rejected) {
            assertNull("거절되어야 하는 주소: " + href, NoticeRules.openableLink(href, base));
            assertNull("기본 기준 주소에서도 거절되어야 함: " + href, NoticeRules.openableLink(href));
        }
    }

    private static CourseNotice courseNotice(long id, Long postedAt) {
        Notice notice = new Notice(id, "공지 " + id, postedAt, "<p>본문</p>", false, null);
        return new CourseNotice(10L, "자료구조", notice);
    }

    private static List<Long> idsOf(List<CourseNotice> notices) {
        if (notices.isEmpty()) return Collections.emptyList();
        Long[] ids = new Long[notices.size()];
        for (int i = 0; i < notices.size(); i++) {
            ids[i] = notices.get(i).notice().id();
        }
        return Arrays.asList(ids);
    }
}
