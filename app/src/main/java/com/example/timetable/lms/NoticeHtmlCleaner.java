package com.example.timetable.lms;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 본문 HTML을 앞에서부터 한 번만 훑으며, 보이지 못하는 태그를 지우거나 글자로 바꾼다.
 * 본문에 수 MB짜리 그림이 글자로 들어 있을 수 있어, 이미 본 곳으로 되돌아가지 않는다.
 */
final class NoticeHtmlCleaner {

    private static final String IMAGE_TEXT = "[이미지]";
    private static final String LINE_BREAK = "<br>";

    private static final List<String> CODE_TAGS = Arrays.asList("script", "style");
    private static final List<String> IMAGE_TAGS = Arrays.asList("img", "image");
    private static final List<String> MEDIA_TAGS =
            Arrays.asList("iframe", "video", "audio", "object", "embed");
    private static final List<String> TABLE_TAGS = Arrays.asList("table", "caption", "colgroup",
            "col", "thead", "tbody", "tfoot", "tr", "td", "th");

    // 닫지 않으면 안드로이드의 HTML 해석기가 다음 문단에서 다시 여는 태그와, 자주 겹쳐 쓰는 a·font·span.
    private static final Set<String> FORMAT_TAGS = new HashSet<>(Arrays.asList(
            "a", "abbr", "acronym", "b", "bdo", "big", "blink", "cite", "code", "del", "dfn",
            "em", "font", "i", "ins", "kbd", "nobr", "q", "rb", "rbc", "rp", "rt", "rtc", "ruby",
            "s", "samp", "small", "span", "strike", "strong", "sub", "sup", "tt", "u", "var"));
    private static final Set<String> BLOCK_TAGS = new HashSet<>(Arrays.asList(
            "div", "blockquote", "center", "ul", "ol", "dl"));

    static final int MAX_OPEN_FORMATS = 20;
    static final int MAX_OPEN_BLOCKS = 30;
    /** 남긴 태그가 해석기 안에서 최대 몇 개로 불어나는지의 합. 겹친 서식이 없으면 태그 수와 같다. */
    static final int MAX_EXPANDED_TAGS = 5_000;
    static final int MAX_LENGTH = 200_000;
    /** 속성이 수만 개인 태그는 하나만 있어도 해석이 오래 걸린다. */
    static final int MAX_TAG_LENGTH = 10_000;

    private final String html;
    private final StringBuilder result = new StringBuilder();
    // 닫는 태그가 더 없다고 확인한 이름. 다시 끝까지 찾지 않게 한다.
    private final Set<String> neverClosedAgain = new HashSet<>();
    private final NestingLimit formats = new NestingLimit(MAX_OPEN_FORMATS);
    private final NestingLimit blocks = new NestingLimit(MAX_OPEN_BLOCKS);
    private int expandedTags;
    private boolean cut;
    private boolean unsupportedContent;

    NoticeHtmlCleaner(String html) {
        this.html = html;
    }

    /** 표, 그림, 동영상이 있었거나 너무 길어 잘랐는지. clean을 부른 뒤에 본다. */
    boolean hasUnsupportedContent() {
        return unsupportedContent || cut;
    }

    String clean() {
        int position = 0;
        while (position < html.length() && !cut) {
            int open = html.indexOf('<', position);
            if (open < 0) open = html.length();
            appendText(html, position, open);
            position = open < html.length() ? handleMarkup(open) : open;
        }
        return result.toString();
    }

    /** 한도를 넘으면 들어가는 데까지만 넣고, 그 뒤의 본문은 모두 버린다. */
    private void appendText(String text, int start, int end) {
        int room = MAX_LENGTH - result.length();
        if (end - start > room) cut = true;
        result.append(text, start, Math.min(end, start + room));
    }

    private void appendText(String text) {
        appendText(text, 0, text.length());
    }

    /** 반쪽짜리 태그가 남지 않도록 통째로 넣거나 거기서 자른다. */
    private void appendTag(String text, int start, int end) {
        expandedTags += 1 + formats.size();
        if (expandedTags > MAX_EXPANDED_TAGS || end - start > MAX_LENGTH - result.length()) {
            cut = true;
        } else {
            result.append(text, start, end);
        }
    }

    private void appendTag(String tag) {
        appendTag(tag, 0, tag.length());
    }

    /** '<' 하나를 처리하고 다음에 볼 자리를 돌려준다. */
    private int handleMarkup(int open) {
        // 빈 주석 "<!-->"도 있어서 "<!" 바로 뒤부터 끝을 찾는다.
        if (html.startsWith("<!--", open)) return after(html.indexOf("-->", open + 2), 3);

        char next = charAt(open + 1);
        if (next == '!' || next == '?') return after(html.indexOf('>', open), 1);

        boolean closing = next == '/';
        int nameStart = closing ? open + 2 : open + 1;
        if (!isLetter(charAt(nameStart))) {
            if (closing) return after(html.indexOf('>', open), 1);
            appendText("&lt;"); // "3 < 5"처럼 태그가 아닌 글자
            return open + 1;
        }

        int nameEnd = endOfName(nameStart);
        String name = html.substring(nameStart, nameEnd).toLowerCase(Locale.ROOT);
        int tagEnd = after(endOfTag(nameEnd), 1);
        return closing ? handleClosing(name, open, tagEnd) : handleOpening(name, open, tagEnd);
    }

    private int handleOpening(String name, int open, int tagEnd) {
        if (CODE_TAGS.contains(name)) {
            int close = findClosing(name, tagEnd);
            return close < 0 ? html.length() : after(endOfTag(close), 1);
        }
        if (IMAGE_TAGS.contains(name)) {
            unsupportedContent = true;
            appendText(IMAGE_TEXT);
        } else if (MEDIA_TAGS.contains(name)) {
            unsupportedContent = true;
            return skipMedia(name, tagEnd);
        } else if (TABLE_TAGS.contains(name)) {
            unsupportedContent = true;
            // </td>와 </tr>는 생략할 수 있어서 여는 태그를 기준으로 띄운다.
            if (name.equals("tr")) appendTag(LINE_BREAK);
            if (name.equals("td") || name.equals("th")) appendText(" ");
        } else if (tagEnd - open > MAX_TAG_LENGTH) {
            return tagEnd; // 태그만 버리고 안의 글자는 남긴다.
        } else if (FORMAT_TAGS.contains(name)) {
            // 링크 안에는 링크가 없다. 브라우저처럼 앞의 것을 먼저 닫는다.
            if (name.equals("a") && formats.close(name)) appendTag("</a>");
            // 버려도 안의 글자는 그대로 남는다.
            if (formats.open(name)) appendTag(html, open, tagEnd);
        } else if (BLOCK_TAGS.contains(name) && !blocks.open(name)) {
            appendTag(LINE_BREAK); // 상자는 버려도 앞뒤 글자가 붙지 않게 한다.
        } else {
            appendTag(html, open, tagEnd);
        }
        return tagEnd;
    }

    private int handleClosing(String name, int open, int tagEnd) {
        if (name.equals("table")) {
            appendTag(LINE_BREAK);
        } else if (FORMAT_TAGS.contains(name)) {
            if (formats.close(name)) appendTag(html, open, tagEnd);
        } else if (BLOCK_TAGS.contains(name)) {
            if (blocks.close(name)) appendTag(html, open, tagEnd);
        } else if (!isRemoved(name)) {
            appendTag(html, open, tagEnd);
        }
        return tagEnd;
    }

    private static boolean isRemoved(String name) {
        return CODE_TAGS.contains(name) || IMAGE_TAGS.contains(name)
                || MEDIA_TAGS.contains(name) || TABLE_TAGS.contains(name);
    }

    // 안의 글자는 동영상을 못 보일 때 쓰는 안내라 함께 지운다.
    // 닫는 태그가 없으면 뒤의 본문까지 사라지지 않도록 여는 태그만 지운다.
    private int skipMedia(String name, int tagEnd) {
        int close = name.equals("embed") ? -1 : findClosing(name, tagEnd);
        return close < 0 ? tagEnd : after(endOfTag(close), 1);
    }

    /** 닫는 태그에서 이름이 끝나는 자리. 없으면 -1. */
    private int findClosing(String name, int from) {
        if (neverClosedAgain.contains(name)) return -1;
        int close = html.indexOf("</", from);
        while (close >= 0) {
            int nameEnd = close + 2 + name.length();
            boolean sameName = html.regionMatches(true, close + 2, name, 0, name.length());
            if (sameName && (nameEnd >= html.length() || isNameEnd(html.charAt(nameEnd)))) {
                return nameEnd;
            }
            close = html.indexOf("</", close + 2);
        }
        neverClosedAgain.add(name);
        return -1;
    }

    private int endOfName(int start) {
        int end = start;
        while (end < html.length() && !isNameEnd(html.charAt(end))) end++;
        return end;
    }

    private static boolean isNameEnd(char c) {
        return c == '>' || c == '/' || Character.isWhitespace(c);
    }

    /** 태그를 닫는 '>'의 자리. 따옴표로 감싼 값 안의 '>'는 건너뛴다. 없으면 -1. */
    private int endOfTag(int from) {
        boolean valueStarts = false;
        for (int i = from; i < html.length(); i++) {
            char c = html.charAt(i);
            if (c == '>') return i;
            if (valueStarts && (c == '"' || c == '\'')) {
                i = html.indexOf(c, i + 1);
                if (i < 0) return -1;
                valueStarts = false;
            } else if (c == '=') {
                valueStarts = true;
            } else if (!Character.isWhitespace(c)) {
                valueStarts = false;
            }
        }
        return -1;
    }

    // 끝을 찾지 못했으면(-1) 브라우저처럼 나머지를 모두 그 태그의 일부로 본다.
    private int after(int found, int length) {
        return found < 0 ? html.length() : found + length;
    }

    /** 글자가 끝났으면 0. */
    private char charAt(int index) {
        return index < html.length() ? html.charAt(index) : 0;
    }

    private static boolean isLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }
}
