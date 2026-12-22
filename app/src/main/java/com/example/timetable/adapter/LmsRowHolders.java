package com.example.timetable.adapter;

import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.viewmodel.AssignmentScreen;

import java.util.function.Consumer;

/** 과제 목록과 공지 목록이 함께 쓰는 줄. */
final class LmsRowHolders {

    private LmsRowHolders() {
    }

    /** 목록 맨 위의 오류·안내 줄 (item_assignment_notice). */
    static final class MessageHolder extends RecyclerView.ViewHolder {
        private final TextView message;
        private final Button button;

        MessageHolder(View view) {
            super(view);
            message = view.findViewById(R.id.tv_notice_message);
            button = view.findViewById(R.id.btn_notice_action);
        }

        void bind(String text, AssignmentScreen.Action action,
                  Consumer<AssignmentScreen.Action> onClick) {
            message.setText(text);
            button.setText(action.label());
            button.setVisibility(
                    action == AssignmentScreen.Action.NONE ? View.GONE : View.VISIBLE);
            button.setOnClickListener(v -> onClick.accept(action));
        }
    }

    /** 글자만 있는 줄: 빈 문구, 받은 시각. */
    static final class TextHolder extends RecyclerView.ViewHolder {
        final TextView text;

        TextHolder(View view) {
            super(view);
            text = (TextView) view;
        }
    }
}
