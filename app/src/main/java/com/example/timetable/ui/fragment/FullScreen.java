package com.example.timetable.ui.fragment;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.example.timetable.R;

/** 전체 화면 위에 전체 화면을 한 겹 더 연다. */
final class FullScreen {

    private FullScreen() {
    }

    /** 뒤로 가면 current로 돌아온다. */
    static void openOver(Fragment current, Fragment next) {
        FragmentManager fragmentManager = current.getParentFragmentManager();
        if (fragmentManager.isStateSaved()) return;
        // 연타하면 두 번째 누름은 이미 바뀐 화면을 보고 그만둔다.
        if (fragmentManager.findFragmentById(R.id.full_screen_container) != current) return;
        fragmentManager.beginTransaction()
                .replace(R.id.full_screen_container, next)
                .addToBackStack(null)
                .commit();
        fragmentManager.executePendingTransactions();
    }
}
