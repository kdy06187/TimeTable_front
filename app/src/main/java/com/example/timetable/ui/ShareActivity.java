package com.example.timetable.ui;

import android.app.Dialog;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.utils.LibraryFiles;
import com.example.timetable.utils.LibraryText;
import com.example.timetable.utils.SharedFiles;
import com.example.timetable.viewmodel.LibraryViewModel.ImportProgress;
import com.example.timetable.viewmodel.ShareViewModel;
import com.example.timetable.viewmodel.ShareViewModel.Outcome;
import com.example.timetable.viewmodel.ShareViewModel.Step;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 다른 앱의 [공유]를 받아 자료함에 넣고 원래 앱으로 돌아간다.
 * 받은 파일을 읽을 권한은 이 화면이 끝나면 사라지므로 복사가 끝날 때까지 닫지 않는다.
 */
public class ShareActivity extends AppCompatActivity {

    private static final String KEY_STARTED = "share_started";

    private final Observer<Outcome> outcomeObserver = outcome -> render();

    private ShareViewModel viewModel;
    private Step shownStep;
    private Dialog dialog;
    private Dialog stopQuestion;
    // 아래 셋은 해당하는 창이 떠 있을 때만 쓴다.
    private FolderPicker.ShareWindow folderWindow;
    private TextView tvProgress;
    private View btnCancel;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedFiles<Uri> files = LibraryFiles.sharedIn(getIntent());
        if (files.chosen().isEmpty()) {
            Toast.makeText(this, LibraryText.ONLY_FILES, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        setContentView(R.layout.activity_share);

        boolean wasCut = savedInstanceState != null && savedInstanceState.getBoolean(KEY_STARTED);
        // 화면만 돌렸으면 있던 ViewModel을 그대로 받으므로 다시 시작되지 않는다.
        viewModel = new ViewModelProvider(this, new ShareViewModel.Factory(this, files, wasCut))
                .get(ShareViewModel.class);
        viewModel.getState().observe(this, state -> render());
        viewModel.getFilesText().observe(this, text -> render());
        viewModel.getProgress().observe(this, progress -> render());
        // 사용자가 홈으로 나가 있어도 복사가 끝나면 닫을 수 있게, 보이지 않을 때도 받는다.
        viewModel.getOutcome().observeForever(outcomeObserver);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (viewModel != null) outState.putBoolean(KEY_STARTED, viewModel.isStarted());
    }

    @Override
    protected void onDestroy() {
        if (viewModel != null) viewModel.getOutcome().removeObserver(outcomeObserver);
        closeWindows();
        super.onDestroy();
    }

    // ============================ 그리기 ============================

    private void render() {
        if (isFinishing()) return;
        Step step = viewModel.step();
        if (step != shownStep) {
            closeWindows();
            shownStep = step;
            openWindow(step);
        }
        if (step == Step.CHOOSING) updateFolders();
        if (step == Step.COPYING) updateProgress(viewModel.getProgress().getValue());
    }

    private void openWindow(Step step) {
        findViewById(R.id.card_share_loading)
                .setVisibility(step == Step.LOADING ? View.VISIBLE : View.GONE);
        switch (step) {
            case READ_ERROR:
                showProblem(true);
                break;
            case NEWER_VERSION:
                showProblem(false);
                break;
            case CHOOSING:
                folderWindow = FolderPicker.showForShare(this, viewModel::start, this::finish);
                dialog = folderWindow.dialog();
                break;
            case COPYING:
                showCopying();
                break;
            case DONE:
                showOutcome(viewModel.getOutcome().getValue());
                break;
            default:
                break;
        }
    }

    private void closeWindows() {
        if (stopQuestion != null) stopQuestion.dismiss();
        if (dialog != null) dialog.dismiss();
        stopQuestion = null;
        dialog = null;
        folderWindow = null;
        tvProgress = null;
        btnCancel = null;
    }

    private void showProblem(boolean canRetry) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.share_to_library)
                .setMessage(viewModel.problemText())
                .setNegativeButton("닫기", (d, which) -> finish())
                .setOnCancelListener(d -> finish());
        if (canRetry) builder.setPositiveButton("다시 시도", (d, which) -> viewModel.retry());
        dialog = builder.show();
        dialog.setCanceledOnTouchOutside(false);
    }

    // 과목 폴더는 창이 뜬 뒤에 더 채워질 수 있고, 파일 이름도 늦게 온다.
    private void updateFolders() {
        folderWindow.showFolders(viewModel.tree());
        folderWindow.showFiles(viewModel.getFilesText().getValue());
    }

    private void showCopying() {
        View content = getLayoutInflater().inflate(R.layout.dialog_share_progress, null);
        AlertDialog window = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.share_to_library)
                .setView(content)
                .setNegativeButton("취소", null)
                .setCancelable(false)
                .show();
        tvProgress = content.findViewById(R.id.tv_share_progress);
        // 버튼을 눌러도 정리가 끝날 때까지 창이 남아 있도록 기본 동작(창 닫기)을 바꾼다.
        btnCancel = window.getButton(AlertDialog.BUTTON_NEGATIVE);
        btnCancel.setOnClickListener(v -> viewModel.cancel());
        window.getOnBackPressedDispatcher().addCallback(new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                askToStop();
            }
        });
        dialog = window;
    }

    private void updateProgress(ImportProgress progress) {
        // 같은 글자를 다시 넣으면 화면 읽기가 또 읽는다.
        if (!progress.text().contentEquals(tvProgress.getText())) {
            tvProgress.setText(progress.text());
        }
        btnCancel.setEnabled(!progress.cancelling());
    }

    private void askToStop() {
        boolean cancelling = viewModel.getProgress().getValue().cancelling();
        if (cancelling || (stopQuestion != null && stopQuestion.isShowing())) return;
        stopQuestion = new MaterialAlertDialogBuilder(this)
                .setTitle("넣기를 그만둘까요?")
                .setMessage("이미 넣은 파일은 자료함에 남습니다.")
                .setNegativeButton("계속 넣기", null)
                .setPositiveButton("그만두기", (d, which) -> viewModel.cancel())
                .show();
    }

    private void showOutcome(Outcome outcome) {
        if (!outcome.needsConfirm()) {
            Toast.makeText(this, outcome.text(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.share_to_library)
                .setMessage(outcome.text())
                .setPositiveButton("확인", (d, which) -> finish())
                .setCancelable(false)
                .show();
    }
}
