package com.example.timetable.library;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryState.Phase;
import com.example.timetable.lms.CurrentTermFilter;
import com.example.timetable.lms.LmsModels.AssignmentData;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;

/**
 * 자료함을 읽고 바꾸는 유일한 창구. 공개 메서드는 화면 스레드에서 부르고 결과도 그리로 온다.
 * 목록은 목록 스레드에서만 바꾸고, 오래 걸리는 복사는 복사 스레드에서 한다.
 */
public final class LibraryRepository {

    public interface ResultCallback {
        void onSuccess();

        void onFailure(Reason reason);
    }

    public interface ImportListener {
        /** @param number 지금 넣는 파일이 몇 번째인지. 1부터 센다 */
        void onProgress(int number, int total);

        void onFinished(ImportResult result);
    }

    /** 휴대폰에 저장해 둔 LMS 과목. 요청을 보내지 않는다. */
    public interface SavedCourses {
        /** 저장된 것이 없으면 null을 준다. */
        void load(Consumer<AssignmentData> onLoaded);
    }

    private static final ResultCallback IGNORE_RESULT = new ResultCallback() {
        @Override
        public void onSuccess() {
        }

        @Override
        public void onFailure(Reason reason) {
        }
    };

    private final LibraryStore store;
    private final FileImporter importer;
    private final SavedCourses savedCourses;
    private final Executor listThread;
    private final Executor copyThread;
    private final Executor main;
    private final LongSupplier clock;
    private final MutableLiveData<LibraryState> state =
            new MutableLiveData<>(LibraryState.LOADING);
    // 목록 스레드에서만 쓴다. 처음 읽기가 성공하기 전에는 null이다.
    private LibraryTree tree;

    /**
     * @param listThread 스레드가 하나인 실행기
     * @param copyThread 스레드가 하나인 다른 실행기. 복사 중에 목록 스레드를 기다리므로 같으면 멈춘다
     */
    public LibraryRepository(LibraryStore store, FileImporter importer, SavedCourses savedCourses,
                             Executor listThread, Executor copyThread, Executor main,
                             LongSupplier clock) {
        this.store = store;
        this.importer = importer;
        this.savedCourses = savedCourses;
        this.listThread = listThread;
        this.copyThread = copyThread;
        this.main = main;
        this.clock = clock;
    }

    public LiveData<LibraryState> state() {
        return state;
    }

    // ============================ 읽기 ============================

    /** 처음 한 번만 읽는다. 읽지 못했을 때는 다시 부르면 다시 읽는다. */
    public void load() {
        if (state.getValue().phase() == Phase.READ_ERROR) state.setValue(LibraryState.LOADING);
        listThread.execute(() -> {
            if (tree != null) return;
            LibraryState loaded = store.load();
            tree = loaded.tree();
            main.execute(() -> {
                state.setValue(loaded);
                if (loaded.phase() == Phase.READY) savedCourses.load(this::syncCourses);
            });
        });
    }

    /** 앱을 켤 때 바로잡은 일의 안내를 사용자가 확인했다. */
    public void dismissReport() {
        state.setValue(state.getValue().withoutReport());
    }

    /** 파일의 내용이 있는 곳. 목록에 적힌 이름을 믿을 수 없으면 null. */
    public File fileOf(LibraryNode node) {
        return store.fileOf(node);
    }

    // ============================ 바꾸기 ============================

    /** 저장에 성공해야 화면의 나무도 바뀐다. */
    public void change(UnaryOperator<LibraryTree> change, ResultCallback callback) {
        listThread.execute(() -> {
            Reason failure = applyAndSave(change);
            main.execute(() -> {
                if (failure == null) {
                    callback.onSuccess();
                } else {
                    callback.onFailure(failure);
                }
            });
        });
    }

    /**
     * 과목 폴더를 맞춘다. 아직 자료함을 읽지 않았으면 아무 일도 하지 않는다.
     * 처음 읽은 직후에 저장된 과목으로 다시 맞추기 때문이다.
     */
    public void syncCourses(AssignmentData data) {
        if (data == null) return;
        change(current -> current.syncCourses(
                CurrentTermFilter.visible(data, clock.getAsLong()).courses()), IGNORE_RESULT);
    }

    /** 목록 스레드에서만 부른다. 성공하면 null. */
    private Reason applyAndSave(UnaryOperator<LibraryTree> change) {
        if (tree == null) return Reason.NOT_READY;
        LibraryTree next;
        try {
            next = change.apply(tree);
            if (next == tree) return null;
            store.save(next);
        } catch (LibraryException e) {
            return e.reason();
        } catch (IOException | RuntimeException e) {
            return Reason.SAVE_FAILED;
        }
        show(next);
        return null;
    }

    private void show(LibraryTree next) {
        Set<String> unused = tree.blobs();
        unused.removeAll(next.blobs());
        tree = next;
        main.execute(() -> state.setValue(state.getValue().withTree(next)));
        store.deleteBlobs(unused);
    }

    // ============================ 넣기 ============================

    /** 하나가 실패해도 나머지는 넣는다. 고른 폴더가 없어졌으면 "기타"에 넣는다. */
    public ImportJob importFiles(List<FileSource> sources, String folderId,
                                 ImportListener listener) {
        ImportJob job = new ImportJob();
        copyThread.execute(() -> {
            ImportResult result = importAll(sources, folderId, job, listener);
            main.execute(() -> listener.onFinished(result));
        });
        return job;
    }

    private ImportResult importAll(List<FileSource> sources, String folderId, ImportJob job,
                                   ImportListener listener) {
        int total = sources.size();
        if (!isLoaded()) return new ImportResult(total, 0, false, Reason.NOT_READY, null, false);

        int added = 0;
        Reason firstFailure = null;
        LibraryNode lastFolder = null;
        store.saveImportProgress(total, 0);
        for (int i = 0; i < total && !job.isCancelled(); i++) {
            int number = i + 1;
            main.execute(() -> listener.onProgress(number, total));
            try {
                lastFolder = importOne(sources.get(i), folderId, job);
                added++;
                store.saveImportProgress(total, added);
            } catch (LibraryException e) {
                if (firstFailure == null && e.reason() != Reason.CANCELLED) {
                    firstFailure = e.reason();
                }
            }
        }
        store.clearImportProgress();

        boolean folderWasGone = lastFolder != null && !lastFolder.id().equals(folderId);
        // 마지막 파일을 넣은 직후에 누른 취소는 그만둔 것이 없다.
        return new ImportResult(total, added, job.isCancelled() && added < total, firstFailure,
                lastFolder == null ? null : lastFolder.name(), folderWasGone);
    }

    /** 넣은 폴더를 돌려준다. */
    private LibraryNode importOne(FileSource source, String folderId, ImportJob job) {
        NewFile file = importer.copy(source, job);
        return onListThread(() -> addToList(file, folderId, job));
    }

    private LibraryNode addToList(NewFile file, String folderId, ImportJob job) {
        LibraryNode chosen = folderId == null ? null : tree.find(folderId);
        LibraryNode folder = chosen != null && chosen.canHold() ? chosen : tree.etc();
        Reason failure = job.isCancelled()
                ? Reason.CANCELLED
                : applyAndSave(current -> current.addFile(folder.id(), file));
        if (failure != null) {
            store.deleteBlobs(Collections.singleton(file.blob()));
            throw new LibraryException(failure);
        }
        return folder;
    }

    private boolean isLoaded() {
        return onListThread(() -> tree != null);
    }

    private <T> T onListThread(Callable<T> work) {
        FutureTask<T> task = new FutureTask<>(work);
        listThread.execute(task);
        try {
            return task.get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof LibraryException) throw (LibraryException) e.getCause();
            if (e.getCause() instanceof Error) throw (Error) e.getCause();
            throw new LibraryException(Reason.SAVE_FAILED);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LibraryException(Reason.SAVE_FAILED);
        }
    }
}
