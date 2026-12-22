package com.example.timetable.viewmodel;

import com.example.timetable.lms.CurrentTermFilter;
import com.example.timetable.lms.LmsModels.AssignmentData;

import java.util.Collections;
import java.util.List;

/** 과제 화면들이 함께 보는 한 순간의 값. */
public final class AssignmentsState extends CourseListState<AssignmentData, AssignmentsState> {

    /** 휴대폰에 저장된 자료를 아직 읽지 않음 */
    static final AssignmentsState NOT_LOADED =
            new AssignmentsState(false, null, false, null, Collections.emptyList());
    /** 읽었거나 지워서, 자료가 없다는 것을 아는 상태 */
    static final AssignmentsState EMPTY =
            new AssignmentsState(true, null, false, null, Collections.emptyList());

    public AssignmentsState(boolean loaded, AssignmentData data, boolean refreshing,
                            String errorMessage, List<String> failedCourseNames) {
        super(loaded, data, refreshing, errorMessage, failedCourseNames);
    }

    @Override
    AssignmentsState create(boolean loaded, AssignmentData data, boolean refreshing,
                            String errorMessage, List<String> failedCourseNames) {
        return new AssignmentsState(loaded, data, refreshing, errorMessage, failedCourseNames);
    }

    @Override
    AssignmentData visible(AssignmentData data, long now) {
        return CurrentTermFilter.visible(data, now);
    }
}
