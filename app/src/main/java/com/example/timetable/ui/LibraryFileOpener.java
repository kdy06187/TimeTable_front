package com.example.timetable.ui;

import android.app.Dialog;
import android.content.Context;

import com.example.timetable.library.LibraryNames;
import com.example.timetable.library.LibraryNode;
import com.example.timetable.utils.LibraryFiles;
import com.example.timetable.viewmodel.LibraryViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** 자료함 파일을 다른 앱으로 열거나 공유하고, 그때 필요한 확인 창을 띄운다. */
public final class LibraryFileOpener {

    private final Context context;
    private final LibraryViewModel viewModel;
    private final Consumer<String> showMessage;
    private Dialog dialog;

    /** @param context 창을 띄울 화면의 것이어야 한다 */
    public LibraryFileOpener(Context context, LibraryViewModel viewModel,
                             Consumer<String> showMessage) {
        this.context = context;
        this.viewModel = viewModel;
        this.showMessage = showMessage;
    }

    public void open(LibraryNode node) {
        File file = viewModel.fileToOpen(node);
        if (file == null) return;
        if (!LibraryNames.isRisky(node.name())) {
            openInOtherApp(node, file);
            return;
        }
        if (isDialogShowing()) return;
        dialog = new MaterialAlertDialogBuilder(context)
                .setTitle("이 파일을 열까요?")
                .setMessage(node.name() + "\n\n받은 곳을 믿을 수 있을 때만 여세요.")
                .setNegativeButton("취소", null)
                .setPositiveButton("열기", (d, which) -> openInOtherApp(node, file))
                .show();
    }

    private void openInOtherApp(LibraryNode node, File file) {
        if (!LibraryFiles.open(context, file, node.name())) offerShare(node);
    }

    private void offerShare(LibraryNode node) {
        // 열기 전 확인 창의 버튼에서 왔으면 그 창이 아직 떠 있다.
        dismissDialog();
        dialog = new MaterialAlertDialogBuilder(context)
                .setTitle("이 파일을 열 수 있는 앱이 없습니다")
                .setMessage("다른 앱으로 공유할 수 있습니다.")
                .setNegativeButton("닫기", null)
                .setPositiveButton("공유", (d, which) -> share(Collections.singletonList(node)))
                .show();
    }

    /** 보낼 앱을 고르는 창을 띄웠으면 true. 하나라도 보낼 수 없으면 모두 보내지 않는다. */
    public boolean share(List<LibraryNode> nodes) {
        List<File> files = viewModel.filesToShare(nodes);
        if (files == null) return false;
        List<String> names = new ArrayList<>();
        for (LibraryNode node : nodes) names.add(node.name());
        boolean opened = LibraryFiles.share(context, files, names);
        if (!opened) showMessage.accept("공유할 앱을 고르는 창을 열지 못했습니다.");
        return opened;
    }

    public boolean isDialogShowing() {
        return dialog != null && dialog.isShowing();
    }

    /** 화면이 없어질 때도 부른다. */
    public void dismissDialog() {
        if (isDialogShowing()) dialog.dismiss();
        dialog = null;
    }
}
