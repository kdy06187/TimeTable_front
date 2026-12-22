package com.example.timetable.viewmodel;

import com.example.timetable.lms.CurrentTermFilter;
import com.example.timetable.lms.LmsModels.NoticeData;

import java.util.Collections;
import java.util.List;

/** 공지 화면들이 함께 보는 한 순간의 값. */
public final class NoticesState extends CourseListState<NoticeData, NoticesState> {

    /** 휴대폰에 저장된 자료를 아직 읽지 않음 */
    static final NoticesState NOT_LOADED =
            new NoticesState(false, null, false, null, Collections.emptyList());
    /** 읽었거나 지워서, 자료가 없다는 것을 아는 상태 */
    static final NoticesState EMPTY =
            new NoticesState(true, null, false, null, Collections.emptyList());

    public NoticesState(boolean loaded, NoticeData data, boolean refreshing,
                        String errorMessage, List<String> failedCourseNames) {
        super(loaded, data, refreshing, errorMessage, failedCourseNames);
    }

    @Override
    NoticesState create(boolean loaded, NoticeData data, boolean refreshing,
                        String errorMessage, List<String> failedCourseNames) {
        return new NoticesState(loaded, data, refreshing, errorMessage, failedCourseNames);
    }

    @Override
    NoticeData visible(NoticeData data, long now) {
        return CurrentTermFilter.visibleNotices(data, now);
    }
}
