package com.example.timetable.lms;

import java.util.ArrayList;
import java.util.List;

/** notices.json의 모양. 빠진 값을 0이나 false로 착각하지 않도록 null이 될 수 있는 타입으로 읽는다. */
final class NoticesJson {

    private static final int VERSION = 1;

    Integer version;
    Long fetchedAt;
    List<CourseJson> courses;

    static NoticesJson of(LmsModels.NoticeData data) {
        NoticesJson json = new NoticesJson();
        json.version = VERSION;
        json.fetchedAt = data.fetchedAt();
        json.courses = new ArrayList<>();
        for (LmsModels.NoticeCourse course : data.courses()) {
            json.courses.add(CourseJson.of(course));
        }
        return json;
    }

    boolean isComplete() {
        if (version == null || version != VERSION || fetchedAt == null || courses == null) {
            return false;
        }
        for (CourseJson course : courses) {
            if (course == null || !course.isComplete()) return false;
        }
        return true;
    }

    LmsModels.NoticeData toData() {
        List<LmsModels.NoticeCourse> result = new ArrayList<>();
        for (CourseJson course : courses) {
            result.add(course.toCourse());
        }
        return new LmsModels.NoticeData(fetchedAt, result);
    }

    static final class CourseJson {
        Long id;
        String name;
        // 학기는 모를 수 있는 값이라 빠져도 깨진 파일로 보지 않는다.
        LmsCacheStore.TermJson term;
        Long fetchedAt;
        List<NoticeJson> notices;

        static CourseJson of(LmsModels.NoticeCourse course) {
            CourseJson json = new CourseJson();
            json.id = course.id();
            json.name = course.name();
            json.term = LmsCacheStore.TermJson.of(course.term());
            json.fetchedAt = course.fetchedAt();
            json.notices = new ArrayList<>();
            for (LmsModels.Notice notice : course.notices()) {
                json.notices.add(NoticeJson.of(notice));
            }
            return json;
        }

        boolean isComplete() {
            if (id == null || name == null || fetchedAt == null || notices == null) return false;
            for (NoticeJson notice : notices) {
                if (notice == null || !notice.isComplete()) return false;
            }
            return true;
        }

        LmsModels.NoticeCourse toCourse() {
            List<LmsModels.Notice> result = new ArrayList<>();
            for (NoticeJson notice : notices) {
                result.add(notice.toNotice());
            }
            LmsModels.Term knownTerm = term == null ? LmsModels.Term.UNKNOWN : term.toTerm();
            return new LmsModels.NoticeCourse(id, name, knownTerm, fetchedAt, result);
        }
    }

    static final class NoticeJson {
        Long id;
        String title;
        String messageHtml;
        Boolean hasAttachment;
        // 아래 셋은 원래 없을 수 있는 값이라 빠져도 깨진 파일로 보지 않는다.
        Long postedAt;
        String htmlUrl;
        /** 예전 앱이 저장한 파일에는 없다. */
        List<AttachmentJson> attachments;

        static NoticeJson of(LmsModels.Notice notice) {
            NoticeJson json = new NoticeJson();
            json.id = notice.id();
            json.title = notice.title();
            json.messageHtml = notice.messageHtml();
            json.hasAttachment = notice.hasAttachment();
            json.postedAt = notice.postedAt();
            json.htmlUrl = notice.htmlUrl();
            json.attachments = new ArrayList<>();
            for (LmsModels.Attachment attachment : notice.attachments()) {
                json.attachments.add(AttachmentJson.of(attachment));
            }
            return json;
        }

        boolean isComplete() {
            if (id == null || title == null || messageHtml == null || hasAttachment == null) {
                return false;
            }
            if (attachments == null) return true;
            for (AttachmentJson attachment : attachments) {
                if (attachment == null || !attachment.isComplete()) return false;
            }
            return true;
        }

        LmsModels.Notice toNotice() {
            List<LmsModels.Attachment> result = new ArrayList<>();
            if (attachments != null) {
                for (AttachmentJson attachment : attachments) result.add(attachment.toAttachment());
            }
            return new LmsModels.Notice(
                    id, title, postedAt, messageHtml, hasAttachment, htmlUrl, result);
        }
    }

    static final class AttachmentJson {
        Long id;
        String name;
        // 아래 둘은 원래 없을 수 있는 값이라 빠져도 깨진 파일로 보지 않는다.
        Long size;
        String url;

        static AttachmentJson of(LmsModels.Attachment attachment) {
            AttachmentJson json = new AttachmentJson();
            json.id = attachment.id();
            json.name = attachment.name();
            json.size = attachment.size();
            json.url = attachment.url();
            return json;
        }

        boolean isComplete() {
            return id != null && name != null;
        }

        LmsModels.Attachment toAttachment() {
            return new LmsModels.Attachment(id, name, size, url);
        }
    }
}
