package com.example.timetable.ui.dialog;

import android.content.Context;
import android.content.DialogInterface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.timetable.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/** 폴더나 파일의 이름을 적는 "취소 / 확인" 창. */
public final class NameInputDialog {

    public interface Submit {
        /** 받아들였으면 null, 아니면 칸 아래에 보일 문구. */
        @Nullable
        String accept(String name);
    }

    private NameInputDialog() {
    }

    /**
     * 화면이 먼저 사라지면 창이 남지 않도록, 돌려받은 창을 부른 쪽이 닫아야 한다.
     *
     * @param suffix 바꿀 수 없는 확장자. 없으면 빈 글자
     */
    public static AlertDialog show(Context context, String title, String currentName,
                                   String suffix, Submit submit) {
        View content = LayoutInflater.from(context).inflate(R.layout.dialog_library_name, null);
        TextInputLayout inputLayout = content.findViewById(R.id.til_library_name);
        TextInputEditText input = content.findViewById(R.id.et_library_name);
        if (!suffix.isEmpty()) inputLayout.setSuffixText(suffix);
        input.setText(currentName);
        input.setSelection(input.length());

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setView(content)
                .setNegativeButton("취소", null)
                .setPositiveButton("확인", null)
                .create();
        dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
        input.requestFocus();

        // 기본 확인 버튼은 누르는 즉시 창을 닫으므로, 잘못된 이름일 때 창을 남기려고 리스너를 바꿔 단다.
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            String error = submit.accept(String.valueOf(input.getText()));
            inputLayout.setError(error);
            if (error == null) dialog.dismiss();
        });
        return dialog;
    }
}
