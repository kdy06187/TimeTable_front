package com.example.timetable.viewmodel;

import com.example.timetable.lms.CurrentTermFilter;
import com.example.timetable.lms.LmsModels.AssignmentData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 과제 화면들이 함께 보는 한 순간의 값. 바뀌지 않으며, 달라질 때마다 새로 만든다. */
public final class AssignmentsState {

    /** 휴대폰에 저장된 자료를 아직 읽지 않음 */
    static final AssignmentsState NOT_LOADED =
            new AssignmentsState(false, null, false, null, Collections.emptyList());
    /** 읽었거나 지워서, 자료가 없다는 것을 아는 상태 */
    static final AssignmentsState EMPTY =
            new AssignmentsState(true, null, false, null, Collections.emptyList());

    private final boolean loaded;
    private final AssignmentData data;
    private final boolean refreshing;
    private final String errorMessage;
    private final List<String> failedCourseNames;

    public AssignmentsState(boolean loaded, AssignmentData data, boolean refreshing,
                            String errorMessage, List<String> failedCourseNames) {
        this.loaded = loaded;
        this.data = data;
        this.refreshing = refreshing;
        this.errorMessage = errorMessage;
        this.failedCourseNames = Collections.unmodifiableList(new ArrayList<>(failedCourseNames));
    }

    /** false이면 data가 null이어도 자료가 없다는 뜻이 아니다. */
    public boolean loaded() {
        return loaded;
    }

    /** 받은 적이 없으면 null. */
    public AssignmentData data() {
        return data;
    }

    public boolean refreshing() {
        return refreshing;
    }

    /** 없으면 null. */
    public String errorMessage() {
        return errorMessage;
    }

    /** 받는 중에는 지난번에 실패한 과목이 그대로 들어 있다. */
    public List<String> failedCourseNames() {
        return failedCourseNames;
    }

    AssignmentsState withCached(AssignmentData cached) {
        List<String> failed =
                cached == null ? Collections.emptyList() : cached.neverReceivedNames();
        return new AssignmentsState(true, cached, refreshing, errorMessage, failed);
    }

    /** 지금 보일 과목과 과제만 남긴 것. 시간이 지나면 달라지므로 그릴 때마다 새로 구한다. */
    AssignmentsState onlyVisible(long now) {
        if (data == null) return this;
        return new AssignmentsState(loaded, CurrentTermFilter.visible(data, now), refreshing,
                errorMessage, failedCourseNames);
    }

    AssignmentsState withoutError() {
        return new AssignmentsState(loaded, data, refreshing, null, failedCourseNames);
    }

    // 실패한 과목은 남겨 둔다. 지우면 받는 동안 "안 낸 과제가 없습니다"가 잠깐 보인다.
    AssignmentsState startRefresh() {
        return new AssignmentsState(loaded, data, true, null, failedCourseNames);
    }
}
