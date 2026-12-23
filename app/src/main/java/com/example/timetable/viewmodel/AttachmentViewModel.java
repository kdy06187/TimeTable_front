package com.example.timetable.viewmodel;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.ServiceLocator;
import com.example.timetable.library.AttachmentSource;
import com.example.timetable.library.ImportJob;
import com.example.timetable.library.ImportResult;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.lms.LmsModels.Attachment;
import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsRepository;

/** 공지 첨부를 받아 자료함에 넣는 일을 기억한다. 화면을 돌리거나 나가도 이어진다. */
public class AttachmentViewModel extends ViewModel {

    private final LmsRepository lms;
    private final LibraryRepository library;
    private final MutableLiveData<AttachmentState> state =
            new MutableLiveData<>(AttachmentState.IDLE);
    // 연결을 해제하는 길이 여러 곳이라 저장소가 알려 주는 것을 듣는다.
    private final Runnable disconnectListener = this::forget;
    private ImportJob job;
    // 받기를 시작하거나 잊을 때마다 1 오른다. 잊은 받기의 결과가 늦게 와도 보이지 않게 한다.
    private int receiveNumber;

    public AttachmentViewModel(LmsRepository lms, LibraryRepository library) {
        this.lms = lms;
        this.library = library;
        lms.addDisconnectListener(disconnectListener);
    }

    public LiveData<AttachmentState> getState() {
        return state;
    }

    /** 이미 받는 중이면 아무 일도 하지 않는다. */
    public void receive(CourseNotice item, Attachment attachment) {
        if (state.getValue().isReceiving()) return;
        int number = ++receiveNumber;
        state.setValue(AttachmentState.receiving(item.notice().id()));
        job = library.importToCourse(new AttachmentSource(lms.downloadOf(attachment)),
                item.courseId(), new LibraryRepository.ImportListener() {
                    @Override
                    public void onProgress(int number, int total) {
                    }

                    @Override
                    public void onFinished(ImportResult result) {
                        if (number != receiveNumber) return;
                        state.setValue(state.getValue().toFinished(result));
                    }
                });
    }

    public void cancel() {
        AttachmentState current = state.getValue();
        if (!current.isReceiving() || current.isCancelling()) return;
        state.setValue(current.toCancelling());
        job.cancel();
    }

    /** 공지를 닫으면 지난 결과를 지운다. 받는 중이면 그대로 둔다. */
    public void clearResult() {
        if (!state.getValue().isReceiving()) state.setValue(AttachmentState.IDLE);
    }

    // 예전 연결에서 하던 일과 그 결과를 모두 버린다.
    private void forget() {
        boolean receiving = state.getValue().isReceiving();
        receiveNumber++;
        state.setValue(AttachmentState.IDLE);
        if (receiving) job.cancel();
    }

    @Override
    protected void onCleared() {
        lms.removeDisconnectListener(disconnectListener);
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context context;

        public Factory(Context context) {
            this.context = context.getApplicationContext();
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            return modelClass.cast(new AttachmentViewModel(
                    ServiceLocator.lmsRepository(context),
                    ServiceLocator.libraryRepository(context)));
        }
    }
}
