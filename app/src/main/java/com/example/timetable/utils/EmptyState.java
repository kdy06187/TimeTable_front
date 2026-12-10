package com.example.timetable.utils;

import java.util.List;

/** 목록 화면의 "비어 있음" 안내를 띄울지 정한다. */
public final class EmptyState {
    private EmptyState() {}

    // 조회 전·조회 실패일 때 빈 목록은 "정말 0개"가 아니므로 안내를 띄우지 않는다.
    public static boolean shouldShow(Boolean hasLoaded, List<?> items) {
        boolean loaded = Boolean.TRUE.equals(hasLoaded);
        boolean empty = items == null || items.isEmpty();
        return loaded && empty;
    }
}
