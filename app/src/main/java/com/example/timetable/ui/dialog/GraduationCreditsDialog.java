package com.example.timetable.ui.dialog;

import android.content.Context;
import android.content.DialogInterface;
import android.view.LayoutInflater;
import android.view.View;

import androidx.appcompat.app.AlertDialog;

import com.example.timetable.R;
import com.example.timetable.utils.GraduationCredits;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/** 졸업 학점을 적는 "취소 / 저장" 창. */
public final class GraduationCreditsDialog {

    public interface OnSaveListener {
        void onSave(int credits);
    }

    private GraduationCreditsDialog() {}

    // 화면이 먼저 사라지면 창이 남지 않도록, 돌려받은 창을 부른 쪽이 닫아야 한다.
    public static AlertDialog show(Context context, int currentCredits, OnSaveListener onSave) {
        View content = LayoutInflater.from(context).inflate(R.layout.dialog_graduation_credits, null);
        TextInputLayout inputLayout = content.findViewById(R.id.til_graduation_credits);
        TextInputEditText input = content.findViewById(R.id.et_graduation_credits);

        String current = String.valueOf(currentCredits);
        input.setText(current);
        input.setSelection(input.length());

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle("졸업 학점")
                .setView(content)
                .setNegativeButton("취소", null)
                .setPositiveButton("저장", null)
                .show();

        // 기본 저장 버튼은 누르는 즉시 창을 닫으므로, 잘못된 값일 때 창을 남기려고 리스너를 바꿔 단다.
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v ->
                trySave(dialog, inputLayout, input, onSave));
        return dialog;
    }

    private static void trySave(AlertDialog dialog, TextInputLayout inputLayout,
                                TextInputEditText input, OnSaveListener onSave) {
        String text = input.getText() == null ? "" : input.getText().toString();
        String error = GraduationCredits.validate(text);
        if (error != null) {
            inputLayout.setError(error);
            return;
        }
        inputLayout.setError(null);
        onSave.onSave(GraduationCredits.parse(text));
        dialog.dismiss();
    }
}
