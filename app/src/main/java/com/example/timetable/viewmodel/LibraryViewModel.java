package com.example.timetable.viewmodel;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.SavedStateHandleSupport;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.viewmodel.CreationExtras;

import com.example.timetable.ServiceLocator;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.ImportJob;
import com.example.timetable.library.ImportResult;
import com.example.timetable.library.LibraryException;
import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryState;
import com.example.timetable.library.LibraryTree;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.utils.LibraryText;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;

/** 자료함에서 지금 보는 폴더와 진행 중인 넣기를 기억한다. */
public class LibraryViewModel extends ViewModel {

    /** 넣는 중에 보일 값. */
    public static final class ImportProgress {
        private final int number;
        private final int total;
        private final boolean cancelling;

        ImportProgress(int number, int total, boolean cancelling) {
            this.number = number;
            this.total = total;
            this.cancelling = cancelling;
        }

        public String text() {
            return cancelling ? "그만두는 중" : total + "개 중 " + number + "번째 파일을 넣는 중";
        }

        public boolean cancelling() {
            return cancelling;
        }

        ImportProgress toCancelling() {
            return new ImportProgress(number, total, true);
        }
    }

    private static final String KEY_FOLDER = "library_folder";
    private static final String KEY_IMPORT_FOLDER = "library_import_folder";

    private final LibraryRepository repository;
    private final SavedStateHandle saved;
    private final LongSupplier clock;
    private final MutableLiveData<String> folderId;
    /** 넣는 중이 아니면 null. */
    private final MutableLiveData<ImportProgress> importProgress = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> deleteAgain = new MutableLiveData<>();
    private ImportJob importJob;

    public LibraryViewModel(LibraryRepository repository, SavedStateHandle saved,
                            LongSupplier clock) {
        this.repository = repository;
        this.saved = saved;
        this.clock = clock;
        this.folderId = new MutableLiveData<>(saved.get(KEY_FOLDER));
        repository.load();
    }

    public LiveData<LibraryState> getState() {
        return repository.state();
    }

    /** 지금 보는 폴더. 첫 화면이면 null. */
    public LiveData<String> getFolderId() {
        return folderId;
    }

    /** 넣는 중이 아니면 null. */
    public LiveData<ImportProgress> getImportProgress() {
        return importProgress;
    }

    public LiveData<Event<String>> getMessage() {
        return message;
    }

    /** 확인하는 사이에 안에 든 것이 바뀌어 다시 물어야 하는 항목. */
    public LiveData<Event<String>> getDeleteAgain() {
        return deleteAgain;
    }

    public LibraryScreen screen() {
        return screen(LmsLinks.NONE);
    }

    public LibraryScreen screen(LmsLinks links) {
        return LibraryScreen.of(repository.state().getValue(), folderId.getValue(),
                clock.getAsLong(), links);
    }

    /** 자료함을 읽지 못했으면 null. */
    public LibraryTree tree() {
        return repository.state().getValue().tree();
    }

    /** 읽은 자료함에 없는 항목이면 null. */
    public LibraryNode find(String nodeId) {
        LibraryTree tree = tree();
        return tree == null ? null : tree.find(nodeId);
    }

    public void retry() {
        repository.load();
    }

    public void dismissReport() {
        repository.dismissReport();
    }

    // ============================ 폴더 이동 ============================

    /** @param newFolderId 첫 화면이면 null */
    public void openFolder(String newFolderId) {
        saved.set(KEY_FOLDER, newFolderId);
        folderId.setValue(newFolderId);
    }

    public void goUp() {
        LibraryNode folder = find(folderId.getValue());
        openFolder(folder == null ? null : folder.parentId());
    }

    // ============================ 바꾸기 ============================

    /** 바로 고칠 수 있는 잘못이면 보일 문구를, 저장을 시작했으면 null을 준다. */
    public String createFolder(String parentId, String name) {
        return tryChange(tree -> tree.addFolder(parentId, name));
    }

    /** 바로 고칠 수 있는 잘못이면 보일 문구를, 저장을 시작했으면 null을 준다. */
    public String rename(String nodeId, String name) {
        return tryChange(tree -> tree.rename(nodeId, name));
    }

    // 이름 창을 닫기 전에 알려 주려고 지금 보이는 나무로 먼저 해 본다. 진짜 바꾸기는 저장소가 한다.
    private String tryChange(UnaryOperator<LibraryTree> change) {
        LibraryTree tree = tree();
        if (tree == null) return Reason.NOT_READY.message();
        try {
            change.apply(tree);
        } catch (LibraryException e) {
            return e.reason().message();
        }
        repository.change(change, new ShowResult(null));
        return null;
    }

    public void move(String nodeId, String targetId) {
        LibraryNode target = find(targetId);
        if (target == null) {
            showMessage(Reason.NOT_FOUND.message());
            return;
        }
        repository.change(tree -> tree.move(Collections.singleton(nodeId), targetId),
                new ShowResult(target.name() + " 폴더로 옮겼습니다"));
    }

    /** 고르는 사이에 파일이 다른 과목으로 옮겨졌으면 연결하지 않는다. */
    public void linkTask(String fileId, CourseAssignment task) {
        repository.change(tree -> {
            LibraryNode course = tree.courseOf(fileId);
            if (course == null || course.lmsId() != task.courseId()) {
                throw new LibraryException(Reason.NOT_FOUND);
            }
            return tree.linkTask(fileId, task.assignment().id());
        }, new ShowResult("과제에 연결했습니다"));
    }

    public void unlinkTask(String fileId) {
        repository.change(tree -> tree.linkTask(fileId, null),
                new ShowResult("과제 연결을 풀었습니다"));
    }

    /** @param confirmedCount 확인 창에 보인 개수 */
    public void delete(String nodeId, int confirmedCount) {
        repository.change(tree -> tree.delete(Collections.singleton(nodeId), confirmedCount),
                new ShowResult("삭제했습니다") {
                    @Override
                    public void onFailure(Reason reason) {
                        if (reason == Reason.COUNT_CHANGED) {
                            deleteAgain.setValue(new Event<>(nodeId));
                        } else {
                            super.onFailure(reason);
                        }
                    }
                });
    }

    // ============================ 넣기 ============================

    /** 파일 선택 창을 열기 직전에 부른다. 그 사이에 앱이 종료돼도 넣을 폴더를 잊지 않는다. */
    public void chooseImportFolder(String targetId) {
        saved.set(KEY_IMPORT_FOLDER, targetId);
    }

    public void importFiles(List<FileSource> sources) {
        if (sources.isEmpty() || importProgress.getValue() != null) return;
        importProgress.setValue(new ImportProgress(1, sources.size(), false));
        importJob = repository.importFiles(sources, saved.get(KEY_IMPORT_FOLDER),
                new LibraryRepository.ImportListener() {
                    @Override
                    public void onProgress(int number, int total) {
                        boolean cancelling = importProgress.getValue().cancelling();
                        importProgress.setValue(new ImportProgress(number, total, cancelling));
                    }

                    @Override
                    public void onFinished(ImportResult result) {
                        importProgress.setValue(null);
                        showMessage(LibraryText.imported(result));
                    }
                });
    }

    public void cancelImport() {
        ImportProgress progress = importProgress.getValue();
        if (progress == null) return;
        importProgress.setValue(progress.toCancelling());
        importJob.cancel();
    }

    // ============================ 열기 ============================

    /** 열 수 없는 파일이면 안내하고 null을 준다. */
    public File fileToOpen(LibraryNode node) {
        File file = repository.fileOf(node);
        if (file != null && !repository.state().getValue().isDamaged(node)) return file;
        showMessage(LibraryText.DAMAGED);
        return null;
    }

    private void showMessage(String text) {
        message.setValue(new Event<>(text));
    }

    /** 성공하면 정해 둔 문구를, 실패하면 까닭을 보인다. */
    private class ShowResult implements LibraryRepository.ResultCallback {
        private final String successMessage;

        /** @param successMessage 화면만 봐도 알 수 있으면 null */
        ShowResult(String successMessage) {
            this.successMessage = successMessage;
        }

        @Override
        public void onSuccess() {
            if (successMessage != null) showMessage(successMessage);
        }

        @Override
        public void onFailure(Reason reason) {
            showMessage(reason.message());
        }
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context context;

        public Factory(Context context) {
            this.context = context.getApplicationContext();
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass,
                                              @NonNull CreationExtras extras) {
            return modelClass.cast(new LibraryViewModel(
                    ServiceLocator.libraryRepository(context),
                    SavedStateHandleSupport.createSavedStateHandle(extras),
                    System::currentTimeMillis));
        }
    }
}
