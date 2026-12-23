package com.example.timetable.ui;

import android.content.Context;
import android.content.res.Resources;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.timetable.R;
import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryTree;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** 자료함의 폴더 하나를 고르는 창. */
public final class FolderPicker {

    // 깊은 폴더에서도 이름이 보일 자리가 남도록 들여쓰기를 여기까지만 한다.
    private static final int MAX_INDENT_STEPS = 6;

    private FolderPicker() {
    }

    // 화면이 먼저 사라지면 창이 남지 않도록, 돌려받은 창을 부른 쪽이 닫아야 한다.
    public static AlertDialog showForImport(Context context, LibraryTree tree,
                                            Consumer<String> onPicked) {
        return show(context, "어디에 넣을까요?", tree, Collections.emptyList(), null,
                onPicked);
    }

    /**
     * 자기 안으로는 옮길 수 없어 옮기는 폴더와 그 안은 보이지 않는다.
     *
     * @param currentFolderId 옮길 것이 지금 든 폴더. 보이지만 고를 수 없다
     */
    public static AlertDialog showForMove(Context context, LibraryTree tree,
                                          Collection<String> movingIds, String currentFolderId,
                                          Consumer<String> onPicked) {
        return show(context, "어디로 옮길까요?", tree, movingIds, currentFolderId, onPicked);
    }

    /** 취소나 뒤로 가기로 닫으면 onCancelled를 부른다. 폴더는 돌려받은 창에 따로 채운다. */
    public static ShareWindow showForShare(Context context, Consumer<String> onPicked,
                                           Runnable onCancelled) {
        PlaceAdapter adapter = new PlaceAdapter(context, null, new ArrayList<>(), null);
        View title = LayoutInflater.from(context).inflate(R.layout.dialog_share_title, null);
        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setCustomTitle(title)
                .setAdapter(adapter, (d, which) -> onPicked.accept(adapter.getItem(which).id()))
                .setNegativeButton("취소", (d, which) -> onCancelled.run())
                .setOnCancelListener(d -> onCancelled.run())
                .show();
        // 창 밖을 잘못 건드려 공유가 취소되지 않게 한다.
        dialog.setCanceledOnTouchOutside(false);
        // 다른 앱이 이 창을 가린 채 사용자가 모르게 폴더를 누르게 하는 일을 막는다.
        dialog.getWindow().getDecorView().setFilterTouchesWhenObscured(true);
        return new ShareWindow(dialog, adapter, title.findViewById(R.id.tv_share_files));
    }

    /** 떠 있는 동안 내용을 바꿀 수 있는 창. */
    public static final class ShareWindow {
        private final AlertDialog dialog;
        private final PlaceAdapter adapter;
        private final TextView tvFiles;

        private ShareWindow(AlertDialog dialog, PlaceAdapter adapter, TextView tvFiles) {
            this.dialog = dialog;
            this.adapter = adapter;
            this.tvFiles = tvFiles;
        }

        public AlertDialog dialog() {
            return dialog;
        }

        public void showFolders(LibraryTree tree) {
            adapter.show(tree);
        }

        public void showFiles(String text) {
            tvFiles.setText(text);
        }
    }

    private static AlertDialog show(Context context, String title, LibraryTree tree,
                                    Collection<String> excludedIds,
                                    @Nullable String currentFolderId, Consumer<String> onPicked) {
        List<LibraryNode> folders = tree.foldersExcept(excludedIds);
        PlaceAdapter adapter = new PlaceAdapter(context, tree, folders, currentFolderId);
        return new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setAdapter(adapter, (dialog, which) -> onPicked.accept(folders.get(which).id()))
                .setNegativeButton("취소", null)
                .show();
    }

    private static final class PlaceAdapter extends ArrayAdapter<LibraryNode> {
        private LibraryTree tree;
        private final String currentFolderId;

        PlaceAdapter(Context context, LibraryTree tree, List<LibraryNode> folders,
                     @Nullable String currentFolderId) {
            super(context, R.layout.item_library_place, folders);
            this.tree = tree;
            this.currentFolderId = currentFolderId;
        }

        void show(LibraryTree newTree) {
            if (newTree == tree) return;
            tree = newTree;
            // 비운 순간과 채운 순간을 따로 그리면 스크롤 위치를 잃는다.
            setNotifyOnChange(false);
            clear();
            addAll(newTree.foldersExcept(Collections.emptyList()));
            notifyDataSetChanged();
        }

        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int position) {
            LibraryNode folder = getItem(position);
            return folder.canHold() && !folder.id().equals(currentFolderId);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            TextView view = (TextView) super.getView(position, convertView, parent);
            LibraryNode folder = getItem(position);
            view.setText(folder.name());
            view.setEnabled(isEnabled(position));
            view.setAlpha(isEnabled(position) ? 1f : 0.5f);

            Resources resources = getContext().getResources();
            int steps = Math.min(tree.pathOf(folder.id()).size() - 1, MAX_INDENT_STEPS);
            int start = resources.getDimensionPixelSize(R.dimen.space_xl)
                    + steps * resources.getDimensionPixelSize(R.dimen.space_l);
            view.setPaddingRelative(start, view.getPaddingTop(),
                    view.getPaddingEnd(), view.getPaddingBottom());
            return view;
        }
    }
}
