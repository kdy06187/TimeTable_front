package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsModels.CourseModules;

/** 한 과목 학습 목록의 한 순간의 값. 바뀌지 않으며, 달라질 때마다 새로 만든다. */
public final class ModulesState {

    /** 어느 과목도 열려 있지 않음 */
    static final ModulesState NOT_OPENED = new ModulesState(null, false, null, false, null);

    private final Long courseId;
    private final boolean loaded;
    private final CourseModules data;
    private final boolean refreshing;
    private final String errorMessage;

    private ModulesState(Long courseId, boolean loaded, CourseModules data, boolean refreshing,
                         String errorMessage) {
        this.courseId = courseId;
        this.loaded = loaded;
        this.data = data;
        this.refreshing = refreshing;
        this.errorMessage = errorMessage;
    }

    static ModulesState notLoaded(Long courseId) {
        return new ModulesState(courseId, false, null, false, null);
    }

    /** @param cached 저장된 것이 없으면 null */
    ModulesState withCached(CourseModules cached) {
        return new ModulesState(courseId, true, cached, refreshing, errorMessage);
    }

    ModulesState startRefresh() {
        return new ModulesState(courseId, loaded, data, true, null);
    }

    ModulesState finished(CourseModules received, String error) {
        return new ModulesState(courseId, true, received, false, error);
    }

    /** 연 과목이 없으면 null. */
    public Long courseId() {
        return courseId;
    }

    /** false이면 data가 null이어도 자료가 없다는 뜻이 아니다. */
    public boolean loaded() {
        return loaded;
    }

    /** 받은 적이 없으면 null. */
    public CourseModules data() {
        return data;
    }

    public boolean refreshing() {
        return refreshing;
    }

    /** 없으면 null. */
    public String errorMessage() {
        return errorMessage;
    }
}
