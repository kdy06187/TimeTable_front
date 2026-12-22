package com.example.timetable.utils;

import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.NoticeSection;

/** 공지 화면의 글자. 시각은 모두 한국 시각이고, 올해가 아닐 때만 연도를 붙인다. */
public final class NoticeText {

    private static final String NO_POSTED_DATE = "게시일 없음";

    private NoticeText() {
    }

    /** "12월 21일(월) 22:10" */
    public static String posted(Long postedAt, long now) {
        return postedAt == null ? NO_POSTED_DATE : AssignmentText.dateTime(postedAt, now);
    }

    /** 과목 제목 줄의 "3개" */
    public static String sectionCount(NoticeSection section) {
        return section.notices().size() + "개";
    }

    /** 화면 읽기용. "자료구조, 공지 3개" */
    public static String spokenSection(NoticeSection section) {
        return section.courseName() + ", 공지 " + sectionCount(section);
    }

    /** 화면 읽기용. "중간고사 안내, 자료구조, 12월 21일 월요일 22시 10분" */
    public static String spoken(CourseNotice item, long now) {
        Long postedAt = item.notice().postedAt();
        String posted = postedAt == null
                ? NO_POSTED_DATE : AssignmentText.spokenDateTime(postedAt, now);
        return item.notice().title() + ", " + item.courseName() + ", " + posted;
    }
}
