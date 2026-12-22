package com.example.timetable.viewmodel;

import com.example.timetable.lms.AssignmentRules;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.CourseSection;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.utils.AssignmentText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 과제 탭에 무엇을 보일지 정한 결과. 안드로이드 없이 계산만 하고, 그리기는 화면이 한다. */
public final class AssignmentScreen {

    /** 가운데 문구나 안내 줄에 붙는 버튼. */
    public enum Action {
        NONE(null),
        CONNECT("LMS 연결"),
        RECONNECT("다시 연결"),
        REFRESH("다시 시도"),
        RELOAD_STATUS("다시 시도");

        private final String label;

        Action(String label) {
            this.label = label;
        }

        /** NONE이면 null. */
        public String label() {
            return label;
        }
    }

    private final LmsTabFrame frame;
    private boolean filterVisible;
    private List<CourseAssignment> rows = Collections.emptyList();
    private List<CourseSection> sections = Collections.emptyList();
    private String emptyMessage;
    private String receivedText;

    private AssignmentScreen(LmsTabFrame frame) {
        this.frame = frame;
    }

    public static AssignmentScreen of(Status status, AssignmentsState fullState,
                                      boolean onlyMissing, boolean disconnectIncomplete,
                                      long now) {
        // 목록, 빈 문구, 실패 안내, 받은 시각이 모두 같은 과목을 보도록 먼저 거른다.
        AssignmentsState state = fullState.onlyVisible(now);
        AssignmentScreen screen = new AssignmentScreen(LmsTabFrame.of(
                status, state, disconnectIncomplete, "LMS를 연결하면 과제가 보입니다"));
        if (screen.frame.listVisible()) screen.fillList(state, onlyMissing, now);
        return screen;
    }

    private void fillList(AssignmentsState state, boolean onlyMissing, long now) {
        AssignmentData data = state.data();
        filterVisible = !data.courses().isEmpty();
        receivedText = AssignmentText.received(data.oldestFetchedAt(), now);
        if (onlyMissing) {
            rows = AssignmentRules.sorted(data.allAssignments(), true, now);
        } else {
            sections = AssignmentRules.sections(data.allAssignments(), now);
            rows = rowsOf(sections);
        }
        if (rows.isEmpty()) emptyMessage = emptyMessageOf(state, onlyMissing);
    }

    private static List<CourseAssignment> rowsOf(List<CourseSection> sections) {
        List<CourseAssignment> rows = new ArrayList<>();
        for (CourseSection section : sections) {
            rows.addAll(section.assignments());
        }
        return rows;
    }

    private static String emptyMessageOf(AssignmentsState state, boolean onlyMissing) {
        if (state.data().courses().isEmpty()) return "활성 과목이 없습니다";
        // 확인하지 못한 과목에 과제가 있을 수 있어 "없습니다"라고 하지 않는다.
        if (!state.unconfirmedCourseNames().isEmpty()) return null;
        return onlyMissing ? "안 낸 과제가 없습니다" : "과제가 없습니다";
    }

    /** 공지 탭과 함께 쓰는 부분: 위쪽 버튼, 가운데 문구, 안내 줄. */
    public LmsTabFrame frame() {
        return frame;
    }

    public boolean refreshButtonVisible() {
        return frame.refreshButtonVisible();
    }

    public boolean refreshProgressVisible() {
        return frame.refreshProgressVisible();
    }

    /** 위쪽 줄의 [LMS 연결]. */
    public boolean connectButtonVisible() {
        return frame.connectButtonVisible();
    }

    public boolean filterVisible() {
        return filterVisible;
    }

    public boolean centerProgressVisible() {
        return frame.centerProgressVisible();
    }

    /** 가운데 문구가 없으면 null. */
    public String centerMessage() {
        return frame.centerMessage();
    }

    public Action centerAction() {
        return frame.centerAction();
    }

    /** false이면 안내 줄, 과제, 받은 시각이 모두 없다. */
    public boolean listVisible() {
        return frame.listVisible();
    }

    /** 안내 줄이 없으면 null. */
    public String noticeMessage() {
        return frame.noticeMessage();
    }

    public Action noticeAction() {
        return frame.noticeAction();
    }

    /** 화면에 나오는 순서 그대로의 과제들. */
    public List<CourseAssignment> rows() {
        return rows;
    }

    /** rows()를 과목별로 나눈 것. "미제출만"에서는 나누지 않으므로 비어 있다. */
    public List<CourseSection> sections() {
        return sections;
    }

    /** 과제가 있거나, 없다고 말할 수 없으면 null. */
    public String emptyMessage() {
        return emptyMessage;
    }

    public String receivedText() {
        return receivedText;
    }
}
