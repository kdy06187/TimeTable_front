package com.example.timetable.viewmodel;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.ServiceLocator;
import com.example.timetable.lms.AssignmentRules;
import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsModels;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.utils.CalendarDate;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** LMS 연결 상태와 과제 자료를 과제 탭, 상세 화면, 연결 화면이 함께 본다. 토큰은 저장소로 넘기기만 하고 여기에 두지 않는다. */
public class LmsViewModel extends ViewModel {

    public enum Work { NONE, CONNECTING, DISCONNECTING }

    public static final String DISCONNECT_INCOMPLETE = "일부를 지우지 못했습니다. 다시 시도해 주세요.";
    static final String TOKEN_STILL_IN_LMS =
            "LMS에 만든 토큰은 남아 있습니다. LMS 설정에서도 삭제해 주세요.";

    private static final long AUTO_REFRESH_PAUSE_MILLIS = 5 * 60 * 1000L;

    private final LmsRepository repository;
    private final MutableLiveData<LmsRepository.Status> status =
            new MutableLiveData<>(LmsRepository.Status.CHECKING);
    private final MutableLiveData<Work> work = new MutableLiveData<>(Work.NONE);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<String> notice = new MutableLiveData<>();
    // 다 지우지 못했어도 상태는 미연결로 읽힐 수 있어, 해제 버튼을 계속 보일지 따로 기억한다.
    private final MutableLiveData<Boolean> disconnectIncomplete = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Boolean>> connectedEvent = new MutableLiveData<>();

    private final MutableLiveData<AssignmentsState> assignments =
            new MutableLiveData<>(AssignmentsState.NOT_LOADED);
    private final MutableLiveData<Boolean> onlyMissing = new MutableLiveData<>(true);
    private final MutableLiveData<Set<Long>> collapsedCourseIds =
            new MutableLiveData<>(Collections.emptySet());
    private final MutableLiveData<Integer> upcomingMissingCount = new MutableLiveData<>(0);
    // 연결이나 해제로 자료를 비울 때마다 1 오른다. 그 전에 부른 결과가 늦게 와서 되살리지 않게 한다.
    private int assignmentsVersion;
    // LMS가 요청을 받지 못한다고 답한 시각. 쉬지 않아도 되면 null.
    private Long autoRefreshPausedAt;

    public LmsViewModel(LmsRepository repository) {
        this.repository = repository;
        loadSaved();
    }

    // 자료를 먼저 읽어야 상태가 왔을 때 새로 받을지 정할 수 있다.
    private void loadSaved() {
        loadCachedAssignments();
        repository.loadStatus(this::onStatusLoaded);
    }

    private void onStatusLoaded(LmsRepository.Status newStatus) {
        status.setValue(newStatus);
        refreshIfStale();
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

    public LiveData<AssignmentsState> getAssignments() {
        return assignments;
    }

    /** true이면 미제출만, false이면 전체를 보인다. */
    public LiveData<Boolean> getOnlyMissing() {
        return onlyMissing;
    }

    /** 과목별 보기에서 접은 과목의 번호. 저장하지 않으므로 앱을 새로 켜면 모두 펼쳐진다. */
    public LiveData<Set<Long>> getCollapsedCourseIds() {
        return collapsedCourseIds;
    }

    /** 과제 탭에 붙일 숫자. */
    public LiveData<Integer> getUpcomingMissingCount() {
        return upcomingMissingCount;
    }

    /** 지금 보일 과제의 마감을 한국 날짜별로 묶은 것. 자료가 없으면 비어 있다. */
    public Map<CalendarDate, List<LmsModels.CourseAssignment>> deadlinesByDate() {
        LmsModels.AssignmentData data = assignments.getValue().onlyVisible(now()).data();
        if (data == null) return Collections.emptyMap();
        return AssignmentRules.byDueDate(data.allAssignments());
    }

    public long now() {
        return repository.now();
    }

    public void refreshStatus() {
        if (isWorking() || status.getValue() == LmsRepository.Status.CHECKING) return;
        clearMessages();
        autoRefreshPausedAt = null;
        assignments.setValue(assignments.getValue().withoutError());
        status.setValue(LmsRepository.Status.CHECKING);
        repository.loadStatus(this::onStatusLoaded);
    }

    public void connect(String token) {
        if (isWorking()) return;
        startWork(Work.CONNECTING);
        repository.connect(token, new LmsRepository.ConnectCallback() {
            @Override
            public void onSuccess() {
                // 다른 사람의 토큰일 수 있어 메모리의 자료를 버리고 저장된 것을 다시 읽는다.
                resetAssignments(AssignmentsState.NOT_LOADED);
                loadCachedAssignments();
                finishWork(() -> {
                    disconnectIncomplete.setValue(false);
                    connectedEvent.setValue(new Event<>(true));
                    refreshAssignments();
                });
            }

            @Override
            public void onFailure(LmsError.Kind kind) {
                // 저장하다 실패하면 예전 사용자의 자료가 이미 지워졌을 수 있다.
                if (kind == LmsError.Kind.SAVE_FAILED) loadCachedAssignments();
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
        resetAssignments(AssignmentsState.EMPTY);
        collapsedCourseIds.setValue(Collections.emptySet());
        repository.disconnect(allDeleted -> finishWork(() -> {
            disconnectIncomplete.setValue(!allDeleted);
            if (allDeleted) {
                notice.setValue(TOKEN_STILL_IN_LMS);
            } else {
                errorMessage.setValue(DISCONNECT_INCOMPLETE);
            }
        }));
    }

    // ============================ 과제 ============================

    public void setOnlyMissing(boolean value) {
        if (onlyMissing.getValue() != value) onlyMissing.setValue(value);
    }

    /** 펼친 과목은 접고, 접은 과목은 펼친다. */
    public void toggleCourseCollapsed(long courseId) {
        Set<Long> next = new HashSet<>(collapsedCourseIds.getValue());
        if (!next.remove(courseId)) next.add(courseId);
        collapsedCourseIds.setValue(Collections.unmodifiableSet(next));
    }

    /** 앱이나 탭을 열 때 부른다. 받은 지 30분이 지났고, LMS 오류로 쉬는 중이 아닐 때만 받는다. */
    public void refreshIfStale() {
        // 새로 받지 않아도 그 사이에 마감이 지났을 수 있다.
        updateMissingCount();
        if (isAutoRefreshPaused()) return;
        LmsModels.AssignmentData data = assignments.getValue().data();
        if (canRefresh() && (data == null || repository.isStale(data))) startRefresh(false);
    }

    private boolean isAutoRefreshPaused() {
        if (autoRefreshPausedAt == null) return false;
        long elapsed = now() - autoRefreshPausedAt;
        // 휴대폰 시계를 되돌리면 음수가 된다. 그때는 쉬지 않아야 오래 막히지 않는다.
        return elapsed >= 0 && elapsed < AUTO_REFRESH_PAUSE_MILLIS;
    }

    // 바로 다시 요청하면 LMS에 부담만 주는 오류들이다.
    private static boolean needsPause(LmsError.Kind error) {
        return error == LmsError.Kind.TOO_MANY
                || error == LmsError.Kind.SERVER
                || error == LmsError.Kind.BAD_RESPONSE;
    }

    /** 새로고침 버튼. 쉬는 중에도 받는다. */
    public void refreshAssignments() {
        if (canRefresh()) startRefresh(true);
    }

    private boolean canRefresh() {
        // 해제하다 일부가 남으면 "연결됨"으로 읽힐 수 있지만, 사용자는 이미 끊으려 했으므로 받지 않는다.
        return status.getValue() == LmsRepository.Status.CONNECTED
                && !isWorking()
                && !Boolean.TRUE.equals(disconnectIncomplete.getValue())
                && !assignments.getValue().refreshing();
    }

    private void startRefresh(boolean force) {
        int startVersion = assignmentsVersion;
        assignments.setValue(assignments.getValue().startRefresh());
        repository.refreshAssignments(force, new LmsRepository.RefreshCallback() {
            @Override
            public void onFinished(LmsRepository.RefreshResult result) {
                if (startVersion == assignmentsVersion) showResult(result);
            }

            @Override
            public void onCancelled() {
                if (startVersion != assignmentsVersion) return;
                // 이 화면이 모르는 사이에 연결이 바뀐 것이므로 처음부터 다시 읽는다.
                resetAssignments(AssignmentsState.NOT_LOADED);
                loadSaved();
            }
        });
    }

    private void showResult(LmsRepository.RefreshResult result) {
        if (status.getValue() != result.status()) status.setValue(result.status());
        autoRefreshPausedAt = needsPause(result.error()) ? (Long) now() : null;
        String message = result.error() == null ? null : result.error().message();
        setAssignments(new AssignmentsState(true, result.data(), false,
                message, result.failedCourseNames()));
    }

    private void loadCachedAssignments() {
        int startVersion = assignmentsVersion;
        repository.loadCachedAssignments(cached -> {
            if (startVersion == assignmentsVersion) {
                setAssignments(assignments.getValue().withCached(cached));
            }
        });
    }

    private void resetAssignments(AssignmentsState state) {
        assignmentsVersion++;
        autoRefreshPausedAt = null;
        setAssignments(state);
    }

    private void setAssignments(AssignmentsState state) {
        assignments.setValue(state);
        updateMissingCount();
    }

    private void updateMissingCount() {
        long now = now();
        LmsModels.AssignmentData data = assignments.getValue().onlyVisible(now).data();
        int count = data == null ? 0
                : AssignmentRules.countUpcomingMissing(data.allAssignments(), now);
        if (upcomingMissingCount.getValue() != count) upcomingMissingCount.setValue(count);
    }

    // ============================ 문구와 작업 상태 ============================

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
