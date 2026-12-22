package com.example.timetable.ui;

import android.content.Context;
import android.content.res.Resources;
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
        return show(context, "어디에 넣을까요?", tree, null, onPicked);
    }

    /** 자기 안으로는 옮길 수 없어 옮기는 폴더와 그 안은 보이지 않는다. */
    public static AlertDialog showForMove(Context context, LibraryTree tree, LibraryNode moving,
                                          Consumer<String> onPicked) {
        return show(context, "어디로 옮길까요?", tree, moving, onPicked);
    }

    private static AlertDialog show(Context context, String title, LibraryTree tree,
                                    @Nullable LibraryNode moving, Consumer<String> onPicked) {
        List<LibraryNode> folders = tree.foldersExcept(moving == null
                ? Collections.emptyList() : Collections.singleton(moving.id()));
        String currentFolderId = moving == null ? null : moving.parentId();
        PlaceAdapter adapter = new PlaceAdapter(context, tree, folders, currentFolderId);
        return new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setAdapter(adapter, (dialog, which) -> onPicked.accept(folders.get(which).id()))
                .setNegativeButton("취소", null)
                .show();
    }

    private static final class PlaceAdapter extends ArrayAdapter<LibraryNode> {
        private final LibraryTree tree;
        private final String currentFolderId;

        PlaceAdapter(Context context, LibraryTree tree, List<LibraryNode> folders,
                     @Nullable String currentFolderId) {
            super(context, R.layout.item_library_place, folders);
            this.tree = tree;
            this.currentFolderId = currentFolderId;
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
