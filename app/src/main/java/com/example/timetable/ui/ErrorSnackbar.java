package com.example.timetable.ui;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.snackbar.Snackbar;

public final class ErrorSnackbar {
    private ErrorSnackbar() {
    }

    // anchor가 있으면 그 뷰(하단 탭·FAB·완료 버튼) 바로 위에 뜬다.
    // 새 스낵바는 떠 있던 것을 바꿔 치우므로 연달아 실패해도 쌓이지 않는다.
    public static void show(@NonNull View host, @NonNull String message, @Nullable View anchor) {
        Snackbar snackbar = Snackbar.make(host, message, Snackbar.LENGTH_LONG);
        if (anchor != null) snackbar.setAnchorView(anchor);
        snackbar.setAction("확인", v -> { });
        snackbar.show();
    }
}
