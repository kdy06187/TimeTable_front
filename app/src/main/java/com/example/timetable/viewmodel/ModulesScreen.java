package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsModels.Module;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.utils.AssignmentText;

import java.util.Collections;
import java.util.List;

/** 학습 목록 화면에 무엇을 보일지 정한 결과. 안드로이드 없이 계산만 한다. */
public final class ModulesScreen {

    private boolean progressVisible;
    private String centerMessage;
    private String noticeMessage;
    private boolean retryVisible;
    private List<Module> modules = Collections.emptyList();
    private boolean listVisible;
    private String receivedText;

    private ModulesScreen() {
    }

    public static ModulesScreen of(Status status, ModulesState state, long now) {
        ModulesScreen screen = new ModulesScreen();
        if (status == Status.NOT_CONNECTED) {
            screen.centerMessage = "LMS를 연결하면 학습 목록이 보입니다";
            return screen;
        }
        String problem = problemOf(status, state);
        if (state.data() != null) {
            screen.showList(state, now);
            screen.noticeMessage = problem;
            screen.retryVisible = problem != null && canRetry(status, state);
        } else if (status == Status.CHECKING || !state.loaded() || state.refreshing()) {
            screen.progressVisible = true;
        } else {
            // 비어 있는 것과 받지 못한 것은 다르므로 다른 문구를 쓴다.
            screen.centerMessage = problem != null ? problem : "학습 목록을 아직 받지 못했습니다.";
            screen.retryVisible = canRetry(status, state);
        }
        return screen;
    }

    private void showList(ModulesState state, long now) {
        listVisible = true;
        modules = state.data().modules();
        receivedText = AssignmentText.received(state.data().fetchedAt(), now);
    }

    /** 없으면 null. */
    private static String problemOf(Status status, ModulesState state) {
        if (status == Status.NEEDS_RECONNECT) return LmsError.Kind.TOKEN_EXPIRED.message();
        if (status == Status.STORAGE_ERROR) return LmsError.Kind.STORAGE.message();
        return state.errorMessage();
    }

    private static boolean canRetry(Status status, ModulesState state) {
        return status == Status.CONNECTED && !state.refreshing();
    }

    public boolean progressVisible() {
        return progressVisible;
    }

    /** 목록 대신 보일 문구. 없으면 null. */
    public String centerMessage() {
        return centerMessage;
    }

    /** 예전에 받은 목록 위에 보일 문구. 없으면 null. */
    public String noticeMessage() {
        return noticeMessage;
    }

    /** 가운데 문구나 목록 위 안내에 [다시 시도]를 붙일지. */
    public boolean retryVisible() {
        return retryVisible;
    }

    public boolean listVisible() {
        return listVisible;
    }

    public List<Module> modules() {
        return modules;
    }

    /** 제대로 받았는데 목록이 비었는지. */
    public boolean emptyVisible() {
        return listVisible && modules.isEmpty();
    }

    /** 목록이 보이지 않으면 null. */
    public String receivedText() {
        return receivedText;
    }
}
