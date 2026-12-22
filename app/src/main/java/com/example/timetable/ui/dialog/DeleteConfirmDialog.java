package com.example.timetable.ui.dialog;

import android.content.Context;
import android.content.DialogInterface;
import android.widget.Button;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 되돌릴 수 없는 삭제 전에 "취소 / 삭제"를 묻는 창. */
public final class DeleteConfirmDialog {
    private DeleteConfirmDialog() {}

    // 확인 버튼("삭제" 등)을 눌렀을 때만 onConfirm이 불린다. 창 밖 터치·뒤로 가기는 "취소"처럼 아무 일도 하지 않는다.
    // 화면이 먼저 사라지면 창이 남지 않도록, 돌려받은 창을 부른 쪽이 닫아야 한다.
    public static AlertDialog show(Context context, String title, String message, Runnable onConfirm) {
        return show(context, title, message, "삭제", onConfirm);
    }

    public static AlertDialog show(Context context, String title, String message,
                                   String confirmLabel, Runnable onConfirm) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("취소", null)
                .setPositiveButton(confirmLabel, (d, which) -> onConfirm.run())
                .show();
        emphasizeButtons(dialog);
        return dialog;
    }

    // 버튼은 show() 뒤에야 만들어지므로 그때 색과 포커스를 정한다.
    private static void emphasizeButtons(AlertDialog dialog) {
        Button deleteButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        int errorColor = MaterialColors.getColor(deleteButton,
                androidx.appcompat.R.attr.colorError);
        deleteButton.setTextColor(errorColor);

        Button cancelButton = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
        cancelButton.requestFocus();
    }
}
