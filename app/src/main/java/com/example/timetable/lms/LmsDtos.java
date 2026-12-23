package com.example.timetable.lms;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** LMS 응답 모양. 앱이 쓰는 값만 적어 나머지 개인정보는 읽지 않는다. */
final class LmsDtos {

    private LmsDtos() {
    }

    static final class User {
        Long id;
    }

    static final class Course {
        Long id;
        String name;
        /** true이면 수강 기간이 아니라 볼 수 없는 과목. 이때는 이름도 오지 않는다. */
        @SerializedName("access_restricted_by_date")
        Boolean accessRestrictedByDate;
        Term term;
    }

    static final class Term {
        Long id;
        String name;
        @SerializedName("start_at")
        String startAt;
        @SerializedName("end_at")
        String endAt;
    }

    static final class Assignment {
        Long id;
        String name;
        /** 설명 HTML */
        String description;
        @SerializedName("due_at")
        String dueAt;
        @SerializedName("html_url")
        String htmlUrl;
        @SerializedName("submission_types")
        List<String> submissionTypes;
        Submission submission;
    }

    static final class Notice {
        Long id;
        String title;
        /** 본문 HTML */
        String message;
        @SerializedName("posted_at")
        String postedAt;
        @SerializedName("html_url")
        String htmlUrl;
        List<Attachment> attachments;
    }

    static final class Attachment {
        Long id;
        @SerializedName("display_name")
        String displayName;
        String filename;
        /** 바이트 수 */
        Long size;
        String url;
    }

    /** 학습 목록의 묶음 하나. 보통 한 주차다. */
    static final class Module {
        Long id;
        String name;
    }

    static final class Submission {
        @SerializedName("workflow_state")
        String workflowState;
        @SerializedName("submitted_at")
        String submittedAt;
        Boolean late;
        Boolean excused;
    }
}
