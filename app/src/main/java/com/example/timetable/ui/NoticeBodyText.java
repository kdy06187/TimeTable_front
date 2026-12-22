package com.example.timetable.ui;

import android.text.SpannableStringBuilder;
import android.text.style.BackgroundColorSpan;
import android.text.style.BulletSpan;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.URLSpan;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.text.HtmlCompat;

import com.example.timetable.lms.NoticeRules;

import java.util.function.Consumer;

/** 정리한 공지 HTML을 TextView에 넣을 글자로 바꾼다. */
public final class NoticeBodyText {

    private NoticeBodyText() {
    }

    /**
     * @param bulletGap 목록의 점과 글자 사이 간격(px)
     * @param openLink  열어도 되는 링크를 눌렀을 때 완성된 주소를 받는다
     */
    public static CharSequence of(String cleanedHtml, int bulletGap,
                                  Consumer<String> openLink) {
        SpannableStringBuilder text = new SpannableStringBuilder(
                HtmlCompat.fromHtml(cleanedHtml, HtmlCompat.FROM_HTML_MODE_COMPACT));
        // LMS는 흰 배경에 맞춘 색을 쓰므로 그대로 두면 다크 모드에서 글자가 안 보인다.
        removeSpans(text, ForegroundColorSpan.class);
        removeSpans(text, BackgroundColorSpan.class);
        replaceLinks(text, openLink);
        widenBullets(text, bulletGap);
        trim(text);
        return text;
    }

    private static void removeSpans(SpannableStringBuilder text, Class<?> type) {
        for (Object span : text.getSpans(0, text.length(), type)) {
            text.removeSpan(span);
        }
    }

    // URLSpan은 어떤 주소든 검사 없이 열기 때문에 모두 떼고, 안전한 것만 다시 붙인다.
    private static void replaceLinks(SpannableStringBuilder text, Consumer<String> openLink) {
        for (URLSpan span : text.getSpans(0, text.length(), URLSpan.class)) {
            int start = text.getSpanStart(span);
            int end = text.getSpanEnd(span);
            int flags = text.getSpanFlags(span);
            text.removeSpan(span);

            String url = NoticeRules.openableLink(span.getURL());
            if (url != null) text.setSpan(new LinkSpan(url, openLink), start, end, flags);
        }
    }

    // fromHtml의 간격은 2px뿐이라 점과 글자가 붙어 보인다. 둘째 줄부터의 들여쓰기도 이 값을 따른다.
    private static void widenBullets(SpannableStringBuilder text, int bulletGap) {
        for (BulletSpan span : text.getSpans(0, text.length(), BulletSpan.class)) {
            int start = text.getSpanStart(span);
            int end = text.getSpanEnd(span);
            int flags = text.getSpanFlags(span);
            text.removeSpan(span);
            text.setSpan(new BulletSpan(bulletGap), start, end, flags);
        }
    }

    private static void trim(SpannableStringBuilder text) {
        int end = text.length();
        while (end > 0 && isBlank(text.charAt(end - 1))) end--;
        text.delete(end, text.length());

        int start = 0;
        while (start < text.length() && isBlank(text.charAt(start))) start++;
        text.delete(0, start);
    }

    // LMS 편집기는 빈 줄에 &nbsp;를 넣는데, isWhitespace는 이것을 빈칸으로 보지 않는다.
    private static boolean isBlank(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private static final class LinkSpan extends ClickableSpan {
        private final String url;
        private final Consumer<String> openLink;

        LinkSpan(String url, Consumer<String> openLink) {
            this.url = url;
            this.openLink = openLink;
        }

        @Override
        public void onClick(@NonNull View widget) {
            openLink.accept(url);
        }
    }
}
