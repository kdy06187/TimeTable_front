package com.example.timetable.viewmodel;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.ServiceLocator;
import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsRepository;

/** LMS 연결 상태를 과제 탭과 연결 화면이 함께 본다. 토큰은 저장소로 넘기기만 하고 여기에 두지 않는다. */
public class LmsViewModel extends ViewModel {

    public enum Work { NONE, CONNECTING, DISCONNECTING }

    static final String DISCONNECT_INCOMPLETE = "일부를 지우지 못했습니다. 다시 시도해 주세요.";
    static final String TOKEN_STILL_IN_LMS =
            "LMS에 만든 토큰은 남아 있습니다. LMS 설정에서도 삭제해 주세요.";

    private final LmsRepository repository;
    private final MutableLiveData<LmsRepository.Status> status =
            new MutableLiveData<>(LmsRepository.Status.CHECKING);
    private final MutableLiveData<Work> work = new MutableLiveData<>(Work.NONE);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<String> notice = new MutableLiveData<>();
    // 다 지우지 못했어도 상태는 미연결로 읽힐 수 있어, 해제 버튼을 계속 보일지 따로 기억한다.
    private final MutableLiveData<Boolean> disconnectIncomplete = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Boolean>> connectedEvent = new MutableLiveData<>();

    public LmsViewModel(LmsRepository repository) {
        this.repository = repository;
        repository.loadStatus(status::setValue);
    }

    public LiveData<LmsRepository.Status> getStatus() {
        return status;
    }

    public LiveData<Work> getWork() {
        return work;
    }

    /** 보일 오류가 없으면 null. */
    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    /** 오류가 아닌 안내. 없으면 null. */
    public LiveData<String> getNotice() {
        return notice;
    }

    public LiveData<Boolean> getDisconnectIncomplete() {
        return disconnectIncomplete;
    }

    public LiveData<Event<Boolean>> getConnectedEvent() {
        return connectedEvent;
    }

    public void refreshStatus() {
        if (isWorking() || status.getValue() == LmsRepository.Status.CHECKING) return;
        clearMessages();
        status.setValue(LmsRepository.Status.CHECKING);
        repository.loadStatus(status::setValue);
    }

    public void connect(String token) {
        if (isWorking()) return;
        startWork(Work.CONNECTING);
        repository.connect(token, new LmsRepository.ConnectCallback() {
            @Override
            public void onSuccess() {
                finishWork(() -> {
                    disconnectIncomplete.setValue(false);
                    connectedEvent.setValue(new Event<>(true));
                });
            }

            @Override
            public void onFailure(LmsError.Kind kind) {
                finishWork(() -> errorMessage.setValue(kind.message()));
            }

            @Override
            public void onCancelled() {
                finishWork(() -> { });
            }
        });
    }

    public void disconnect() {
        if (isWorking()) return;
        startWork(Work.DISCONNECTING);
        repository.disconnect(allDeleted -> finishWork(() -> {
            disconnectIncomplete.setValue(!allDeleted);
            if (allDeleted) {
                notice.setValue(TOKEN_STILL_IN_LMS);
            } else {
                errorMessage.setValue(DISCONNECT_INCOMPLETE);
            }
        }));
    }

    public void showNotice(String message) {
        notice.setValue(message);
    }

    /** 지난번 오류와 안내 문구를 지운다. */
    public void clearMessages() {
        errorMessage.setValue(null);
        notice.setValue(null);
    }

    private boolean isWorking() {
        return work.getValue() != Work.NONE;
    }

    private void startWork(Work next) {
        clearMessages();
        work.setValue(next);
    }

    // 새 상태를 읽은 뒤에 잠금을 푼다. 먼저 풀면 예전 상태의 버튼이 잠깐 눌린다.
    private void finishWork(Runnable showResult) {
        repository.loadStatus(newStatus -> {
            status.setValue(newStatus);
            work.setValue(Work.NONE);
            showResult.run();
        });
    }

    /** 어느 화면이 먼저 만들어져도 같은 방법으로 만들어지도록 LMS 화면은 모두 이것을 쓴다. */
    public static final class Factory implements ViewModelProvider.Factory {
        private final Context context;

        public Factory(Context context) {
            this.context = context.getApplicationContext();
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            return modelClass.cast(new LmsViewModel(ServiceLocator.lmsRepository(context)));
        }
    }
}
