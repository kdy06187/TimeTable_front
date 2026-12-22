package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.NoticeData;
import com.example.timetable.lms.LmsModels.NoticeSection;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.lms.NoticeRules;
import com.example.timetable.utils.AssignmentText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 공지 탭에 무엇을 보일지 정한 결과. 안드로이드 없이 계산만 하고, 그리기는 화면이 한다. */
public final class NoticeScreen {

    private final LmsTabFrame frame;
    private List<NoticeSection> sections = Collections.emptyList();
    private String emptyMessage;
    private String receivedText;

    private NoticeScreen(LmsTabFrame frame) {
        this.frame = frame;
    }

    public static NoticeScreen of(Status status, NoticesState fullState,
                                  boolean disconnectIncomplete, long now) {
        // 목록, 빈 문구, 실패 안내, 받은 시각이 모두 같은 과목을 보도록 먼저 거른다.
        NoticesState state = fullState.onlyVisible(now);
        NoticeScreen screen = new NoticeScreen(LmsTabFrame.of(
                status, state, disconnectIncomplete, "LMS를 연결하면 공지가 보입니다"));
        if (screen.frame.listVisible()) screen.fillList(state, now);
        return screen;
    }

    private void fillList(NoticesState state, long now) {
        NoticeData data = state.data();
        sections = NoticeRules.sections(data.allNotices());
        receivedText = AssignmentText.received(data.oldestFetchedAt(), now);
        if (sections.isEmpty()) emptyMessage = emptyMessageOf(state);
    }

    private static String emptyMessageOf(NoticesState state) {
        if (state.data().courses().isEmpty()) return "활성 과목이 없습니다";
        // 확인하지 못한 과목에 공지가 있을 수 있어 "없습니다"라고 하지 않는다.
        return state.unconfirmedCourseNames().isEmpty() ? "공지가 없습니다" : null;
    }

    /** 위쪽 버튼, 가운데 문구, 안내 줄. */
    public LmsTabFrame frame() {
        return frame;
    }

    /** 과목별로 묶은 공지들. */
    public List<NoticeSection> sections() {
        return sections;
    }

    /** 모두 펼쳤을 때 화면에 나오는 순서 그대로의 공지들. */
    public List<CourseNotice> rows() {
        List<CourseNotice> rows = new ArrayList<>();
        for (NoticeSection section : sections) {
            rows.addAll(section.notices());
        }
        return rows;
    }

    /** 공지가 있거나, 없다고 말할 수 없으면 null. */
    public String emptyMessage() {
        return emptyMessage;
    }

    /** 목록이 없으면 null. */
    public String receivedText() {
        return receivedText;
    }
}
