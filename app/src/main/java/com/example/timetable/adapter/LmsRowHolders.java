package com.example.timetable.adapter;

import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.viewmodel.AssignmentScreen;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** 과제 목록과 공지 목록이 함께 쓰는 줄과, 과목을 접고 펼 때의 갱신. */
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

    /** 누르면 접고 펴는 과목 제목 줄 (item_assignment_section). */
    static final class SectionHolder extends RecyclerView.ViewHolder {
        private final TextView course;
        private final TextView count;
        private final ImageView arrow;

        SectionHolder(View view) {
            super(view);
            course = view.findViewById(R.id.tv_section_course);
            count = view.findViewById(R.id.tv_section_count);
            arrow = view.findViewById(R.id.iv_section_arrow);
        }

        void bind(String courseName, String countText, String spokenText, boolean collapsed,
                  Runnable onClick) {
            course.setText(courseName);
            count.setText(countText);
            // 아래쪽 화살표를 돌려 접혔을 때 오른쪽을 가리키게 한다.
            arrow.setRotation(collapsed ? -90 : 0);

            itemView.setOnClickListener(v -> onClick.run());
            itemView.setContentDescription(spokenText);
            ViewCompat.setStateDescription(itemView, collapsed ? "접힘" : "펼쳐짐");
            // 동작을 null로 두면 읽는 말만 바뀌고, 누르면 위의 클릭이 그대로 실행된다.
            ViewCompat.replaceAccessibilityAction(itemView, AccessibilityActionCompat.ACTION_CLICK,
                    collapsed ? "펼치기" : "접기", null);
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

    /** 같은 자료에서 접힌 과목만 달라진 두 목록을 비교해, 달라진 줄만 adapter에 알린다. */
    static <L> void notifyCollapseChanged(RecyclerView.Adapter<?> adapter,
                                          List<L> before, List<L> after,
                                          BiPredicate<L, L> isSameLine,
                                          Predicate<L> isCollapsed) {
        DiffUtil.Callback diff = new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return before.size();
            }

            @Override
            public int getNewListSize() {
                return after.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return isSameLine.test(before.get(oldPosition), after.get(newPosition));
            }

            @Override
            public boolean areContentsTheSame(int oldPosition, int newPosition) {
                return isCollapsed.test(before.get(oldPosition))
                        == isCollapsed.test(after.get(newPosition));
            }
        };
        DiffUtil.calculateDiff(diff, false).dispatchUpdatesTo(adapter);
    }
}
