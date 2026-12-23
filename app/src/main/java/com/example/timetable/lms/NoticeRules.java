package com.example.timetable.lms;

import com.example.timetable.lms.LmsModels.Attachment;
import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.Notice;
import com.example.timetable.lms.LmsModels.NoticeSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import okhttp3.HttpUrl;

/** 공지를 보이는 순서와, 공지 본문·과제 설명·링크를 안전하게 보이는 규칙. */
public final class NoticeRules {

    private static final HttpUrl LMS_BASE = HttpUrl.get(LmsUrls.PRODUCTION_BASE);

    // 너무 긴 주소를 다른 앱에 넘기면 안드로이드의 전달 한도를 넘어 앱이 꺼진다.
    private static final int MAX_LINK_LENGTH = 8_000;

    private NoticeRules() {
    }

    /** 최신순. 게시일이 없으면 맨 뒤, 시각이 같으면 번호가 큰 것 먼저. */
    public static List<CourseNotice> sorted(List<CourseNotice> notices) {
        List<CourseNotice> result = new ArrayList<>(notices);
        result.sort(NoticeRules::compareNewestFirst);
        return result;
    }

    /** 과목별로 묶는다. 가장 새 공지가 있는 과목이 먼저이고, 공지가 없는 과목은 나오지 않는다. */
    public static List<NoticeSection> sections(List<CourseNotice> notices) {
        // 이름이 같은 과목이 있을 수 있어 번호로 묶는다.
        // 최신순으로 넣으므로 과목이 처음 나온 순서가 곧 섹션 순서가 된다.
        Map<Long, List<CourseNotice>> byCourse = new LinkedHashMap<>();
        for (CourseNotice item : sorted(notices)) {
            List<CourseNotice> group = byCourse.get(item.courseId());
            if (group == null) {
                group = new ArrayList<>();
                byCourse.put(item.courseId(), group);
            }
            group.add(item);
        }

        List<NoticeSection> sections = new ArrayList<>();
        for (List<CourseNotice> group : byCourse.values()) {
            CourseNotice first = group.get(0);
            sections.add(new NoticeSection(first.courseId(), first.courseName(), group));
        }
        return sections;
    }

    private static int compareNewestFirst(CourseNotice a, CourseNotice b) {
        Long postedA = a.notice().postedAt();
        Long postedB = b.notice().postedAt();
        if (postedA == null && postedB != null) return 1;
        if (postedA != null && postedB == null) return -1;

        int byTime = postedA == null ? 0 : Long.compare(postedB, postedA);
        return byTime != 0 ? byTime : Long.compare(b.notice().id(), a.notice().id());
    }

    /** 첨부가 있는데 앱에서 받게 해 줄 수 없는 것이 있는지. 그러면 LMS로 안내해야 한다. */
    public static boolean hasUnlistedAttachment(Notice notice) {
        if (!notice.hasAttachment()) return false;
        if (notice.attachments().isEmpty()) return true;
        for (Attachment attachment : notice.attachments()) {
            if (attachment.url() == null) return true;
        }
        return false;
    }

    /**
     * 휴대폰 화면에 보일 HTML만 남긴다.
     *
     * @param hasAttachment 앱에서 보여 줄 수 없는 첨부가 있는지
     */
    public static CleanedBody clean(String html, boolean hasAttachment) {
        NoticeHtmlCleaner cleaner = new NoticeHtmlCleaner(html);
        String cleaned = cleaner.clean();
        return new CleanedBody(cleaned, hasAttachment || cleaner.hasUnsupportedContent());
    }

    /** 브라우저로 열어도 되는 완성된 주소. 열면 안 되면 null. */
    public static String openableLink(String href) {
        return openableLink(href, LMS_BASE);
    }

    static String openableLink(String href, HttpUrl base) {
        if (href == null) return null;
        String address = href.trim();
        // 본문 안의 다른 곳으로 가는 링크("#참고")는 완성하면 엉뚱한 LMS 첫 화면이 된다.
        if (address.isEmpty() || address.startsWith("#")) return null;

        // resolve는 http·https가 아닌 주소(javascript:, intent: 등)에 null을 준다.
        HttpUrl url = base.resolve(address);
        if (url == null || LmsUrls.hasUserInfo(url)) return null;
        String completed = url.toString();
        return completed.length() <= MAX_LINK_LENGTH ? completed : null;
    }

    public static final class CleanedBody {
        private final String html;
        private final boolean needsLms;

        private CleanedBody(String html, boolean needsLms) {
            this.html = html;
            this.needsLms = needsLms;
        }

        public String html() {
            return html;
        }

        /** 앱에서 다 보여 주지 못해 LMS 페이지로 안내해야 하면 true. */
        public boolean needsLms() {
            return needsLms;
        }
    }
}
