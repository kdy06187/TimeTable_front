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
import com.example.timetable.library.LibraryTree.Sort;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.utils.LibraryText;
import com.example.timetable.utils.LibraryViewOptions;
import com.example.timetable.utils.LibraryViewStore;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;

/** 자료함에서 지금 보는 폴더, 보는 방법, 고른 항목, 진행 중인 넣기를 기억한다. */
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
    private static final String KEY_PICKED = "library_picked";

    private static final LibraryViewOptions.Store NOT_REMEMBERED = new LibraryViewOptions.Store() {
        @Override
        public LibraryViewOptions load() {
            return LibraryViewOptions.DEFAULT;
        }

        @Override
        public void save(LibraryViewOptions options) {
        }
    };

    private final LibraryRepository repository;
    private final SavedStateHandle saved;
    private final LongSupplier clock;
    private final LibraryViewOptions.Store viewStore;
    private final MutableLiveData<String> folderId;
    private final MutableLiveData<LibraryViewOptions> viewOptions;
    /** 고르는 중이 아니면 null. 하나도 고르지 않았으면 비어 있다. */
    private final MutableLiveData<Set<String>> pickedIds;
    /** 넣는 중이 아니면 null. */
    private final MutableLiveData<ImportProgress> importProgress = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<Collection<String>>> deleteAgain = new MutableLiveData<>();
    /** 고르는 중에 시작한 옮기기나 삭제를 저장하는 중인지. */
    private final MutableLiveData<Boolean> savingPicked = new MutableLiveData<>(false);
    /** 고르기를 시작할 때마다 바뀐다. 앞선 저장이 새 고르기를 끝내지 않게 구별한다. */
    private int pickingNumber;
    private ImportJob importJob;

    /** 보기와 정렬을 처음 값으로 시작하고 저장하지 않는다. */
    public LibraryViewModel(LibraryRepository repository, SavedStateHandle saved,
                            LongSupplier clock) {
        this(repository, saved, clock, NOT_REMEMBERED);
    }

    public LibraryViewModel(LibraryRepository repository, SavedStateHandle saved,
                            LongSupplier clock, LibraryViewOptions.Store viewStore) {
        this.repository = repository;
        this.saved = saved;
        this.clock = clock;
        this.viewStore = viewStore;
        this.folderId = new MutableLiveData<>(savedText(KEY_FOLDER));
        this.viewOptions = new MutableLiveData<>(viewStore.load());
        this.pickedIds = new MutableLiveData<>(savedPicks());
        repository.load();
    }

    // 저장된 값에는 앱을 띄운 인텐트의 값이 섞여 들어올 수 있어, 형식이 다르면 없는 것으로 본다.
    private String savedText(String key) {
        Object value = saved.get(key);
        return value instanceof String ? (String) value : null;
    }

    private Set<String> savedPicks() {
        Object value = saved.get(KEY_PICKED);
        if (!(value instanceof List)) return null;
        Set<String> ids = new LinkedHashSet<>();
        for (Object id : (List<?>) value) {
            if (!(id instanceof String)) return null;
            ids.add((String) id);
        }
        return ids;
    }

    public LiveData<LibraryState> getState() {
        return repository.state();
    }

    /** 지금 보는 폴더. 첫 화면이면 null. */
    public LiveData<String> getFolderId() {
        return folderId;
    }

    public LiveData<LibraryViewOptions> getViewOptions() {
        return viewOptions;
    }

    /** 고르는 중이 아니면 null. 이미 없어진 항목이 섞일 수 있어, 쓸 때는 pickedNodes를 부른다. */
    public LiveData<Set<String>> getPickedIds() {
        return pickedIds;
    }

    /** 고르는 중에 시작한 옮기기나 삭제를 저장하는 중인지. 그동안 옮기기, 삭제, 공유를 받지 않는다. */
    public LiveData<Boolean> getSavingPicked() {
        return savingPicked;
    }

    /** 넣는 중이 아니면 null. */
    public LiveData<ImportProgress> getImportProgress() {
        return importProgress;
    }

    public LiveData<Event<String>> getMessage() {
        return message;
    }

    /** 확인하는 사이에 안에 든 것이 바뀌어 다시 물어야 하는 항목들. */
    public LiveData<Event<Collection<String>>> getDeleteAgain() {
        return deleteAgain;
    }

    public LibraryScreen screen() {
        return screen(LmsLinks.NONE);
    }

    public LibraryScreen screen(LmsLinks links) {
        return LibraryScreen.of(repository.state().getValue(), folderId.getValue(),
                clock.getAsLong(), links, viewOptions.getValue(), pickedIds.getValue(),
                savingPicked.getValue());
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
        // 고르기는 한 폴더 안에서만 된다.
        endPicking();
        saved.set(KEY_FOLDER, newFolderId);
        folderId.setValue(newFolderId);
    }

    public void goUp() {
        LibraryNode folder = find(folderId.getValue());
        openFolder(folder == null ? null : folder.parentId());
    }

    // ============================ 보기와 정렬 ============================

    /** 목록과 아이콘 보기를 서로 바꾼다. */
    public void switchLayout() {
        setViewOptions(viewOptions.getValue().withOtherLayout());
    }

    public void sortBy(Sort sort) {
        setViewOptions(viewOptions.getValue().withSort(sort));
    }

    private void setViewOptions(LibraryViewOptions options) {
        viewStore.save(options);
        viewOptions.setValue(options);
    }

    // ============================ 고르기 ============================

    public boolean isPicking() {
        return pickedIds.getValue() != null;
    }

    /** @param firstId 처음부터 골라 둘 항목. 없으면 null */
    public void startPicking(String firstId) {
        pickingNumber++;
        setPicked(firstId == null ? new LinkedHashSet<>()
                : new LinkedHashSet<>(Collections.singleton(firstId)));
    }

    /** 고르는 중이 아니면 아무 일도 하지 않는다. */
    public void togglePicked(String nodeId) {
        if (!isPicking()) return;
        Set<String> next = new LinkedHashSet<>();
        for (LibraryNode node : pickedNodes()) next.add(node.id());
        if (!next.remove(nodeId)) next.add(nodeId);
        setPicked(next);
    }

    public void endPicking() {
        if (isPicking()) setPicked(null);
    }

    /** 고른 것 가운데 지금 폴더에 있는 것을 보이는 순서로. 고르는 중이 아니면 비어 있다. */
    public List<LibraryNode> pickedNodes() {
        LibraryTree tree = tree();
        if (tree == null || !isPicking()) return Collections.emptyList();
        return LibraryScreen.pickedAmong(
                tree.children(folderId.getValue(), viewOptions.getValue().sort()),
                pickedIds.getValue());
    }

    private void setPicked(Set<String> ids) {
        saved.set(KEY_PICKED, ids == null ? null : new ArrayList<>(ids));
        pickedIds.setValue(ids);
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

    /** 하나라도 옮길 수 없으면 아무것도 옮기지 않는다. */
    public void move(Collection<String> nodeIds, String targetId) {
        if (savingPicked.getValue()) return;
        LibraryNode target = find(targetId);
        if (target == null) {
            showMessage(Reason.NOT_FOUND.message());
            return;
        }
        changePicked(tree -> tree.move(nodeIds, targetId),
                new PickedResult(nodeIds, target.name() + " 폴더로 옮겼습니다"));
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
        delete(Collections.singleton(nodeId), confirmedCount);
    }

    /** @param confirmedCount 확인 창에 보인 개수. 안에 든 것까지 센다 */
    public void delete(Collection<String> nodeIds, int confirmedCount) {
        if (savingPicked.getValue()) return;
        changePicked(tree -> tree.delete(nodeIds, confirmedCount),
                new PickedResult(nodeIds, "삭제했습니다"));
    }

    // 하단 버튼이 다시 눌려 같은 것을 두 번 옮기거나, 곧 지워질 파일을 공유하지 않게 막는다.
    private void changePicked(UnaryOperator<LibraryTree> change, PickedResult result) {
        if (result.startedWhilePicking) savingPicked.setValue(true);
        repository.change(change, result);
    }

    // ============================ 넣기 ============================

    /** 파일 선택 창을 열기 직전에 부른다. 그 사이에 앱이 종료돼도 넣을 폴더를 잊지 않는다. */
    public void chooseImportFolder(String targetId) {
        saved.set(KEY_IMPORT_FOLDER, targetId);
    }

    public void importFiles(List<FileSource> sources) {
        if (sources.isEmpty() || importProgress.getValue() != null) return;
        importProgress.setValue(new ImportProgress(1, sources.size(), false));
        importJob = repository.importFiles(sources, savedText(KEY_IMPORT_FOLDER),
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

    // ============================ 열기와 공유 ============================

    /** 열 수 없는 파일이면 안내하고 null을 준다. */
    public File fileToOpen(LibraryNode node) {
        File file = repository.fileOf(node);
        if (file != null && !repository.state().getValue().isDamaged(node)) return file;
        showMessage(LibraryText.DAMAGED);
        return null;
    }

    /**
     * 보내기 직전에 디스크까지 다시 확인한다. 하나라도 보낼 수 없으면 안내하고 null을 준다.
     *
     * @return nodes와 같은 순서의 파일
     */
    public List<File> filesToShare(List<LibraryNode> nodes) {
        if (savingPicked.getValue()) return null;
        LibraryState state = repository.state().getValue();
        LibraryPicking picking = LibraryPicking.of(state, nodes);
        boolean allWhole = picking.canShare();
        List<File> files = new ArrayList<>();
        for (LibraryNode node : nodes) {
            // 화면에 보인 뒤에 지워졌거나 내용이 사라졌을 수 있다.
            allWhole = allWhole && find(node.id()) != null && repository.hasWholeContent(node);
            files.add(repository.fileOf(node));
        }
        if (allWhole) return files;
        showMessage(nodes.size() == 1 ? whyNotShared(nodes.get(0), picking)
                : picking.notice() != null ? picking.notice()
                : "없어졌거나 손상된 파일이 있어 공유하지 않았습니다.");
        return null;
    }

    private String whyNotShared(LibraryNode node, LibraryPicking picking) {
        if (find(node.id()) == null) return Reason.NOT_FOUND.message();
        return node.isFile() ? LibraryText.DAMAGED : picking.notice();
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

    /** 옮기기나 삭제의 결과. 고른 것을 바꾼 일이 성공하면 고르기를 끝내고, 실패하면 남긴다. */
    private class PickedResult extends ShowResult {
        private final Collection<String> nodeIds;
        private final int startedNumber = pickingNumber;
        private final boolean startedWhilePicking = isPicking();
        private final boolean startedFromPicks;

        PickedResult(Collection<String> nodeIds, String successMessage) {
            super(successMessage);
            this.nodeIds = nodeIds;
            startedFromPicks = startedWhilePicking
                    && pickedIds.getValue().containsAll(nodeIds);
        }

        // 고르기 전에 시작한 일이 늦게 끝나면서, 다른 일이 막아 둔 것을 풀지 않게 한다.
        private void finishSaving() {
            if (startedWhilePicking) savingPicked.setValue(false);
        }

        @Override
        public void onSuccess() {
            finishSaving();
            if (startedFromPicks && startedNumber == pickingNumber) endPicking();
            super.onSuccess();
        }

        @Override
        public void onFailure(Reason reason) {
            finishSaving();
            if (reason == Reason.COUNT_CHANGED) {
                deleteAgain.setValue(new Event<>(nodeIds));
            } else {
                super.onFailure(reason);
            }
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
                    System::currentTimeMillis,
                    new LibraryViewStore(context)));
        }
    }
}
