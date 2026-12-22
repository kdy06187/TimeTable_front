package com.example.timetable.viewmodel;

import com.example.timetable.lms.AssignmentRules;
import com.example.timetable.lms.LmsError;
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

    private boolean refreshButtonVisible;
    private boolean refreshProgressVisible;
    private boolean connectButtonVisible;
    private boolean filterVisible;
    private boolean centerProgressVisible;
    private boolean listVisible;
    private String centerMessage;
    private Action centerAction = Action.NONE;
    private String noticeMessage;
    private Action noticeAction = Action.NONE;
    private List<CourseAssignment> rows = Collections.emptyList();
    private List<CourseSection> sections = Collections.emptyList();
    private String emptyMessage;
    private String receivedText;

    private AssignmentScreen() {
    }

    public static AssignmentScreen of(Status status, AssignmentsState fullState,
                                      boolean onlyMissing, boolean disconnectIncomplete,
                                      long now) {
        // 목록, 빈 문구, 실패 안내, 받은 시각이 모두 같은 과목을 보도록 먼저 거른다.
        AssignmentsState state = fullState.onlyVisible(now);
        AssignmentScreen screen = new AssignmentScreen();
        switch (status) {
            case CHECKING:
                screen.centerProgressVisible = true;
                return screen;
            case NOT_CONNECTED:
                screen.showCenter("LMS를 연결하면 과제가 보입니다", Action.CONNECT);
                return screen;
            case NEEDS_RECONNECT:
                screen.showProblem(LmsError.Kind.TOKEN_EXPIRED.message(), Action.RECONNECT,
                        state, onlyMissing, now);
                break;
            case STORAGE_ERROR:
                screen.showProblem(LmsError.Kind.STORAGE.message(), Action.RELOAD_STATUS,
                        state, onlyMissing, now);
                break;
            default:
                if (disconnectIncomplete) {
                    // 다시 받지 않으므로 진행 표시 대신 할 일을 알려 준다.
                    screen.showCenter(LmsViewModel.DISCONNECT_INCOMPLETE, Action.NONE);
                } else {
                    screen.showConnected(state, onlyMissing, now);
                }
                break;
        }
        screen.connectButtonVisible = true;
        return screen;
    }

    // 자료가 있으면 목록 위 안내 줄에, 없으면 가운데에 보인다.
    private void showProblem(String message, Action action, AssignmentsState state,
                             boolean onlyMissing, long now) {
        if (hasList(state)) {
            showList(state, onlyMissing, now);
            showNotice(message, action);
        } else {
            showCenter(message, action);
        }
    }

    private void showConnected(AssignmentsState state, boolean onlyMissing, long now) {
        refreshButtonVisible = !state.refreshing();
        refreshProgressVisible = state.refreshing();

        String error = state.errorMessage();
        List<String> failed = unconfirmedCourseNames(state);
        if (hasList(state)) {
            showList(state, onlyMissing, now);
            if (state.refreshing()) return;
            if (error != null) {
                showNotice(error, Action.NONE); // 바로 위에 새로고침 버튼이 있다.
            } else if (!failed.isEmpty()) {
                showNotice(AssignmentText.failedCourses(failed), Action.REFRESH);
            }
        } else if (!state.refreshing() && error != null) {
            showCenter(error, Action.REFRESH);
        } else if (!state.refreshing() && !failed.isEmpty()) {
            showCenter(AssignmentText.failedCourses(failed), Action.REFRESH);
        } else {
            // 받는 중이거나, 연결은 확인했지만 받기가 시작되기 직전이다.
            centerProgressVisible = true;
        }
    }

    /** 이번에 실패했거나 한 번도 받지 못한 과목. */
    private static List<String> unconfirmedCourseNames(AssignmentsState state) {
        List<String> names = new ArrayList<>(state.failedCourseNames());
        if (state.data() == null) return names;
        for (String name : state.data().neverReceivedNames()) {
            if (!names.contains(name)) names.add(name);
        }
        return names;
    }

    private static boolean hasList(AssignmentsState state) {
        return state.data() != null && state.data().hasReceived();
    }

    private void showList(AssignmentsState state, boolean onlyMissing, long now) {
        AssignmentData data = state.data();
        listVisible = true;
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
        if (!unconfirmedCourseNames(state).isEmpty()) return null;
        return onlyMissing ? "안 낸 과제가 없습니다" : "과제가 없습니다";
    }

    private void showCenter(String message, Action action) {
        centerMessage = message;
        centerAction = action;
    }

    private void showNotice(String message, Action action) {
        noticeMessage = message;
        noticeAction = action;
    }

    public boolean refreshButtonVisible() {
        return refreshButtonVisible;
    }

    public boolean refreshProgressVisible() {
        return refreshProgressVisible;
    }

    /** 위쪽 줄의 [LMS 연결]. */
    public boolean connectButtonVisible() {
        return connectButtonVisible;
    }

    public boolean filterVisible() {
        return filterVisible;
    }

    public boolean centerProgressVisible() {
        return centerProgressVisible;
    }

    /** 가운데 문구가 없으면 null. */
    public String centerMessage() {
        return centerMessage;
    }

    public Action centerAction() {
        return centerAction;
    }

    /** false이면 안내 줄, 과제, 받은 시각이 모두 없다. */
    public boolean listVisible() {
        return listVisible;
    }

    /** 안내 줄이 없으면 null. */
    public String noticeMessage() {
        return noticeMessage;
    }

    public Action noticeAction() {
        return noticeAction;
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
