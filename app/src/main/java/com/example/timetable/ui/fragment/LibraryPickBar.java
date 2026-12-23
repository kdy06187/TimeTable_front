package com.example.timetable.ui.fragment;

import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.example.timetable.R;
import com.example.timetable.viewmodel.LibraryPicking;

/** 고르는 중에 자료함 아래에 보이는 안내와 [옮기기][공유][삭제]. */
final class LibraryPickBar {

    private final View bar;
    private final TextView tvNotice;
    private final View btnMove;
    private final View btnShare;
    private final View btnDelete;

    /** @param root 자료함 화면 전체 */
    LibraryPickBar(View root, Runnable onMove, Runnable onShare, Runnable onDelete) {
        bar = root.findViewById(R.id.layout_library_pick);
        tvNotice = root.findViewById(R.id.tv_library_pick_notice);
        btnMove = root.findViewById(R.id.btn_library_pick_move);
        btnShare = root.findViewById(R.id.btn_library_pick_share);
        btnDelete = root.findViewById(R.id.btn_library_pick_delete);
        btnMove.setOnClickListener(v -> onMove.run());
        btnShare.setOnClickListener(v -> onShare.run());
        btnDelete.setOnClickListener(v -> onDelete.run());
    }

    /** @param picking 고르는 중이 아니면 null */
    void show(@Nullable LibraryPicking picking) {
        LmsTabFragment.setVisible(bar, picking != null);
        if (picking == null) return;
        btnMove.setEnabled(picking.canMove());
        btnShare.setEnabled(picking.canShare());
        btnDelete.setEnabled(picking.canDelete());
        LibraryFragment.setTextIfChanged(tvNotice, picking.notice());
        LmsTabFragment.setVisible(tvNotice, picking.notice() != null);
    }
}
