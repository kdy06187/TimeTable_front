package com.example.timetable.viewmodel;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

/**
 * 입력 화면 하나의 저장·삭제 요청 진행 상태.
 * 화면이 회전 등으로 다시 만들어져도 이 객체는 그대로 남으므로, 응답은 여기에 기록하고
 * 지금 붙어 있는 화면이 관찰해서 버튼 잠금·닫기를 처리한다.
 */
public class RequestStateViewModel extends ViewModel {
    public enum State { IDLE, RUNNING, SUCCEEDED, FAILED }

    private final MutableLiveData<State> state = new MutableLiveData<>(State.IDLE);
    @Nullable
    private String successMessage;

    public LiveData<State> getState() {
        return state;
    }

    public boolean isRunning() {
        return state.getValue() == State.RUNNING;
    }

    @Nullable
    public String getSuccessMessage() {
        return successMessage;
    }

    public void start() {
        state.setValue(State.RUNNING);
    }

    public void succeed(@Nullable String message) {
        successMessage = message;
        state.setValue(State.SUCCEEDED);
    }

    public void fail() {
        state.setValue(State.FAILED);
    }

    // 실패를 처리한 뒤 되돌려 두어야, 다시 만들어진 화면이 같은 실패를 또 처리하지 않는다.
    public void reset() {
        state.setValue(State.IDLE);
    }
}
