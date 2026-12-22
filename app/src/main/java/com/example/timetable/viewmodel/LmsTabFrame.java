package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.utils.AssignmentText;
import com.example.timetable.viewmodel.AssignmentScreen.Action;

import java.util.List;

/** 과제 탭과 공지 탭이 똑같이 정하는 부분: 위쪽 버튼, 가운데 문구, 안내 줄, 목록을 보일지. */
public final class LmsTabFrame {

    private boolean refreshButtonVisible;
    private boolean refreshProgressVisible;
    private boolean connectButtonVisible;
    private boolean centerProgressVisible;
    private boolean listVisible;
    private String centerMessage;
    private Action centerAction = Action.NONE;
    private String noticeMessage;
    private Action noticeAction = Action.NONE;

    private LmsTabFrame() {
    }

    /** @param state 지금 보일 과목만 남긴 것 */
    static LmsTabFrame of(Status status, CourseListState<?, ?> state,
                          boolean disconnectIncomplete, String notConnectedMessage) {
        LmsTabFrame frame = new LmsTabFrame();
        switch (status) {
            case CHECKING:
                frame.centerProgressVisible = true;
                return frame;
            case NOT_CONNECTED:
                frame.showCenter(notConnectedMessage, Action.CONNECT);
                return frame;
            case NEEDS_RECONNECT:
                frame.showProblem(LmsError.Kind.TOKEN_EXPIRED.message(), Action.RECONNECT, state);
                break;
            case STORAGE_ERROR:
                frame.showProblem(LmsError.Kind.STORAGE.message(), Action.RELOAD_STATUS, state);
                break;
            default:
                if (disconnectIncomplete) {
                    // 다시 받지 않으므로 진행 표시 대신 할 일을 알려 준다.
                    frame.showCenter(LmsViewModel.DISCONNECT_INCOMPLETE, Action.NONE);
                } else {
                    frame.showConnected(state);
                }
                break;
        }
        frame.connectButtonVisible = true;
        return frame;
    }

    // 자료가 있으면 목록 위 안내 줄에, 없으면 가운데에 보인다.
    private void showProblem(String message, Action action, CourseListState<?, ?> state) {
        if (state.hasList()) {
            listVisible = true;
            showNotice(message, action);
        } else {
            showCenter(message, action);
        }
    }

    private void showConnected(CourseListState<?, ?> state) {
        refreshButtonVisible = !state.refreshing();
        refreshProgressVisible = state.refreshing();

        String error = state.errorMessage();
        List<String> failed = state.unconfirmedCourseNames();
        if (state.hasList()) {
            listVisible = true;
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

    /** false이면 안내 줄, 목록, 받은 시각이 모두 없다. */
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
}
