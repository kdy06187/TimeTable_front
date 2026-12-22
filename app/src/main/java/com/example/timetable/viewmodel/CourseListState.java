package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsModels.FetchedCourses;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 과제나 공지 화면들이 함께 보는 한 순간의 값. 바뀌지 않으며, 달라질 때마다 새로 만든다.
 *
 * @param <D> 받은 자료
 * @param <S> 이 클래스를 물려받은 자신. 바꾼 값을 같은 타입으로 돌려주기 위해 쓴다.
 */
public abstract class CourseListState<D extends FetchedCourses<?>, S> {

    private final boolean loaded;
    private final D data;
    private final boolean refreshing;
    private final String errorMessage;
    private final List<String> failedCourseNames;

    CourseListState(boolean loaded, D data, boolean refreshing, String errorMessage,
                    List<String> failedCourseNames) {
        this.loaded = loaded;
        this.data = data;
        this.refreshing = refreshing;
        this.errorMessage = errorMessage;
        this.failedCourseNames = Collections.unmodifiableList(new ArrayList<>(failedCourseNames));
    }

    abstract S create(boolean loaded, D data, boolean refreshing, String errorMessage,
                      List<String> failedCourseNames);

    /** 지금 보일 과목만 남긴 자료. */
    abstract D visible(D data, long now);

    /** false이면 data가 null이어도 자료가 없다는 뜻이 아니다. */
    public boolean loaded() {
        return loaded;
    }

    /** 받은 적이 없으면 null. */
    public D data() {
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

    /** 보여 줄 목록이 있는지. 0건이어도 제대로 받았으면 있는 것이다. */
    boolean hasList() {
        return data != null && data.hasReceived();
    }

    /** 이번에 실패했거나 한 번도 받지 못한 과목. */
    List<String> unconfirmedCourseNames() {
        List<String> names = new ArrayList<>(failedCourseNames);
        if (data == null) return names;
        for (String name : data.neverReceivedNames()) {
            if (!names.contains(name)) names.add(name);
        }
        return names;
    }

    S withCached(D cached) {
        List<String> failed =
                cached == null ? Collections.emptyList() : cached.neverReceivedNames();
        return create(true, cached, refreshing, errorMessage, failed);
    }

    /** 지금 보일 것만 남긴 상태. 시간이 지나면 달라지므로 그릴 때마다 새로 구한다. */
    S onlyVisible(long now) {
        D visibleData = data == null ? null : visible(data, now);
        return create(loaded, visibleData, refreshing, errorMessage, failedCourseNames);
    }

    S withoutError() {
        return create(loaded, data, refreshing, null, failedCourseNames);
    }

    // 실패한 과목은 남겨 둔다. 지우면 받는 동안 "안 낸 과제가 없습니다"가 잠깐 보인다.
    S startRefresh() {
        return create(loaded, data, true, null, failedCourseNames);
    }
}
