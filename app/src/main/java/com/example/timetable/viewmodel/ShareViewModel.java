package com.example.timetable.viewmodel;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.ServiceLocator;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.ImportJob;
import com.example.timetable.library.ImportResult;
import com.example.timetable.library.LibraryNames;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryState;
import com.example.timetable.library.LibraryTree;
import com.example.timetable.utils.LibraryFiles;
import com.example.timetable.utils.LibraryText;
import com.example.timetable.utils.SharedFiles;
import com.example.timetable.viewmodel.LibraryViewModel.ImportProgress;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/** 다른 앱이 공유한 파일을 넣는 일 한 번. 화면을 돌려도 이어진다. */
public class ShareViewModel extends ViewModel {

    /** 지금 보여야 할 창. */
    public enum Step { LOADING, READ_ERROR, NEWER_VERSION, CHOOSING, COPYING, DONE }

    /** 끝난 뒤에 알릴 것. */
    public static final class Outcome {
        private final String text;
        private final boolean needsConfirm;

        Outcome(String text, boolean needsConfirm) {
            this.text = text;
            this.needsConfirm = needsConfirm;
        }

        public String text() {
            return text;
        }

        /** false이면 잠깐 알리고 바로 닫는다. */
        public boolean needsConfirm() {
            return needsConfirm;
        }
    }

    private final LibraryRepository repository;
    private final List<FileSource> sources;
    private final int leftOut;
    private final MutableLiveData<String> filesText = new MutableLiveData<>();
    /** 넣기 시작하기 전에는 null. */
    private final MutableLiveData<ImportProgress> progress = new MutableLiveData<>();
    /** 끝나기 전에는 null. */
    private final MutableLiveData<Outcome> outcome = new MutableLiveData<>();
    private FileSource nameSource;
    private ImportJob job;

    /**
     * @param leftOut 개수가 넘어서 sources에 넣지 않은 수
     * @param wasCut  넣는 도중에 앱이 종료됐다가 다시 열렸는지. 또 넣으면 같은 파일이 두 개가 된다
     */
    public ShareViewModel(LibraryRepository repository, List<FileSource> sources, int leftOut,
                          boolean wasCut) {
        this.repository = repository;
        this.sources = sources;
        this.leftOut = leftOut;
        filesText.setValue(LibraryText.sharedFiles(sources.size(), null));
        if (wasCut) {
            // 여기서 읽으면 몇 개를 넣었는지 적힌 기록이 지워져, 자료함을 열 때 알려 줄 수 없다.
            outcome.setValue(new Outcome(LibraryText.SHARE_WAS_CUT, true));
        } else {
            repository.load();
        }
    }

    /**
     * 파일이 하나일 때 창에 보일 이름을 읽는다. 다른 앱이 늦게 답할 수 있어 화면 스레드에서 읽지 않는다.
     *
     * @param source 읽기를 그만둬도 복사에 영향이 없도록 복사할 것과 따로 만든 것
     */
    void readName(FileSource source, Executor background) {
        nameSource = source;
        background.execute(() -> {
            String name;
            try {
                name = source.name();
            } catch (IOException | RuntimeException e) {
                // 다른 앱은 어떤 오류든 낼 수 있다. 이름을 몰라도 넣을 수는 있다.
                return;
            }
            if (name == null) return;
            filesText.postValue(LibraryText.sharedFiles(1, LibraryNames.cleanIncoming(name)));
        });
    }

    public LiveData<LibraryState> getState() {
        return repository.state();
    }

    /** 무엇을 넣는지. "강의노트.pdf"나 "파일 3개" */
    public LiveData<String> getFilesText() {
        return filesText;
    }

    public LiveData<ImportProgress> getProgress() {
        return progress;
    }

    public LiveData<Outcome> getOutcome() {
        return outcome;
    }

    public Step step() {
        if (outcome.getValue() != null) return Step.DONE;
        if (progress.getValue() != null) return Step.COPYING;
        switch (repository.state().getValue().phase()) {
            case READY:
                return Step.CHOOSING;
            case READ_ERROR:
                return Step.READ_ERROR;
            case NEWER_VERSION:
                return Step.NEWER_VERSION;
            default:
                return Step.LOADING;
        }
    }

    /** 자료함을 읽지 못했으면 null. */
    @Nullable
    public LibraryTree tree() {
        return repository.state().getValue().tree();
    }

    /** 자료함을 쓸 수 없는 까닭. 없으면 null. */
    @Nullable
    public String problemText() {
        return LibraryScreen.of(repository.state().getValue(), null, 0).centerMessage();
    }

    public void retry() {
        repository.load();
    }

    /** 끝난 뒤에도 true이다. 다시 열렸을 때 또 넣지 않으려고 쓴다. */
    public boolean isStarted() {
        return progress.getValue() != null || outcome.getValue() != null;
    }

    public void start(String folderId) {
        if (step() != Step.CHOOSING) return;
        progress.setValue(new ImportProgress(1, sources.size(), false));
        job = repository.importFiles(sources, folderId, new LibraryRepository.ImportListener() {
            @Override
            public void onProgress(int number, int total) {
                boolean cancelling = progress.getValue().cancelling();
                progress.setValue(new ImportProgress(number, total, cancelling));
            }

            @Override
            public void onFinished(ImportResult result) {
                outcome.setValue(new Outcome(LibraryText.shared(result, leftOut),
                        SharedFiles.needsConfirm(result, leftOut)));
            }
        });
    }

    /** 정리가 끝나면 결과가 온다. */
    public void cancel() {
        if (step() != Step.COPYING) return;
        progress.setValue(progress.getValue().toCancelling());
        job.cancel();
    }

    // 화면이 아주 닫히면 읽기 권한도 사라지므로 남은 일을 붙들고 있지 않는다.
    @Override
    protected void onCleared() {
        if (nameSource != null) nameSource.cancel();
        cancel();
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context context;
        private final SharedFiles<Uri> files;
        private final boolean wasCut;

        public Factory(Context context, SharedFiles<Uri> files, boolean wasCut) {
            this.context = context.getApplicationContext();
            this.files = files;
            this.wasCut = wasCut;
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            List<FileSource> sources = new ArrayList<>();
            for (Uri uri : files.chosen()) sources.add(LibraryFiles.sourceOf(context, uri));
            ShareViewModel viewModel = new ShareViewModel(
                    ServiceLocator.libraryRepository(context), sources, files.leftOut(), wasCut);
            if (sources.size() == 1 && !wasCut) {
                viewModel.readName(LibraryFiles.sourceOf(context, files.chosen().get(0)),
                        work -> new Thread(work, "shared-file-name").start());
            }
            return modelClass.cast(viewModel);
        }
    }
}
