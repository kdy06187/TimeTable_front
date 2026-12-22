package com.example.timetable.adapter;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.lms.AssignmentRules;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.CourseSection;
import com.example.timetable.utils.AssignmentText;
import com.example.timetable.viewmodel.AssignmentLine;
import com.example.timetable.viewmodel.AssignmentScreen;
import com.google.android.material.color.MaterialColors;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/** 안내 줄, 과목 제목, 과제들, 빈 문구, 받은 시각을 한 목록으로 이어 함께 스크롤되게 한다. */
public class AssignmentAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Listener {
        void onAssignmentClick(CourseAssignment item);

        void onSectionClick(long courseId);

        void onNoticeAction(AssignmentScreen.Action action);
    }

    private final Listener listener;
    private List<AssignmentLine> lines = Collections.emptyList();
    private AssignmentScreen screen;
    private long now;

    public AssignmentAdapter(Listener listener) {
        this.listener = listener;
    }

    public void show(AssignmentScreen newScreen, Set<Long> collapsedCourseIds, long newNow) {
        screen = newScreen;
        now = newNow;
        lines = AssignmentLine.of(screen, collapsedCourseIds);
        notifyDataSetChanged();
    }

    /** 접힌 과목만 바꾼다. 달라진 줄만 알려야 스크롤 위치와 화면 읽기 초점이 그대로 남는다. */
    public void showCollapsed(Set<Long> collapsedCourseIds) {
        if (screen == null) return;
        List<AssignmentLine> oldLines = lines;
        lines = AssignmentLine.of(screen, collapsedCourseIds);
        DiffUtil.calculateDiff(new CollapseDiff(oldLines, lines), false).dispatchUpdatesTo(this);
    }

    @Override
    public int getItemCount() {
        return lines.size();
    }

    @Override
    public int getItemViewType(int position) {
        return layoutOf(lines.get(position).type());
    }

    private static int layoutOf(AssignmentLine.Type type) {
        switch (type) {
            case NOTICE:
                return R.layout.item_assignment_notice;
            case SECTION:
                return R.layout.item_assignment_section;
            case ASSIGNMENT:
                return R.layout.item_assignment;
            case EMPTY:
                return R.layout.item_assignment_empty;
            default:
                return R.layout.item_assignment_received;
        }
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(viewType, parent, false);
        if (viewType == R.layout.item_assignment) return new AssignmentHolder(view);
        if (viewType == R.layout.item_assignment_section) return new SectionHolder(view);
        if (viewType == R.layout.item_assignment_notice) return new NoticeHolder(view);
        return new TextHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        AssignmentLine line = lines.get(position);
        if (holder instanceof AssignmentHolder) {
            bindAssignment((AssignmentHolder) holder, line.assignment());
            // 과목 제목 줄은 배경색으로 구분되므로 그 바로 위에는 선을 긋지 않는다.
            ((AssignmentHolder) holder).divider.setVisibility(
                    isSectionTitle(position + 1) ? View.GONE : View.VISIBLE);
        } else if (holder instanceof SectionHolder) {
            bindSection((SectionHolder) holder, line);
        } else if (holder instanceof NoticeHolder) {
            bindNotice((NoticeHolder) holder, line.text());
        } else {
            ((TextHolder) holder).text.setText(line.text());
        }
    }

    private boolean isSectionTitle(int position) {
        return position < lines.size()
                && lines.get(position).type() == AssignmentLine.Type.SECTION;
    }

    private void bindSection(SectionHolder holder, AssignmentLine line) {
        CourseSection section = line.section();
        boolean collapsed = line.collapsed();
        View view = holder.itemView;
        holder.course.setText(section.courseName());
        holder.count.setText(AssignmentText.sectionCount(section));
        // 아래쪽 화살표를 돌려 접혔을 때 오른쪽을 가리키게 한다.
        holder.arrow.setRotation(collapsed ? -90 : 0);

        view.setOnClickListener(v -> listener.onSectionClick(section.courseId()));
        view.setContentDescription(AssignmentText.spokenSection(section));
        ViewCompat.setStateDescription(view, collapsed ? "접힘" : "펼쳐짐");
        // 동작을 null로 두면 읽는 말만 바뀌고, 누르면 위의 클릭이 그대로 실행된다.
        ViewCompat.replaceAccessibilityAction(view, AccessibilityActionCompat.ACTION_CLICK,
                collapsed ? "펼치기" : "접기", null);
    }

    private void bindAssignment(AssignmentHolder holder, CourseAssignment item) {
        holder.name.setText(item.assignment().name());
        holder.course.setText(item.courseName());
        // 과목별로 나눴으면 제목 줄에 이미 과목명이 있다.
        holder.course.setVisibility(screen.sections().isEmpty() ? View.VISIBLE : View.GONE);
        holder.state.setText(stateAndDue(holder.itemView, item.assignment()));
        boolean overdue = isOverdueMissing(item.assignment());
        holder.state.setCompoundDrawablesRelativeWithIntrinsicBounds(
                overdue ? R.drawable.ic_error_small : 0, 0, 0, 0);
        holder.itemView.setContentDescription(AssignmentText.spoken(item, now));
        holder.itemView.setOnClickListener(v -> listener.onAssignmentClick(item));
    }

    private void bindNotice(NoticeHolder holder, String message) {
        AssignmentScreen.Action action = screen.noticeAction();
        holder.message.setText(message);
        holder.action.setText(action.label());
        holder.action.setVisibility(
                action == AssignmentScreen.Action.NONE ? View.GONE : View.VISIBLE);
        holder.action.setOnClickListener(v -> listener.onNoticeAction(action));
    }

    private boolean isOverdueMissing(Assignment assignment) {
        return AssignmentRules.statusOf(assignment) == AssignmentRules.Status.MISSING
                && AssignmentRules.isOverdue(assignment, now);
    }

    /** "미제출 · 12월 24일(목) 23:59 마감"에서 상태 글자만 강조한다. */
    private CharSequence stateAndDue(View view, Assignment assignment) {
        String status = AssignmentText.status(assignment, now);
        SpannableStringBuilder text = new SpannableStringBuilder(status);
        AssignmentRules.Status kind = AssignmentRules.statusOf(assignment);
        boolean missing = kind == AssignmentRules.Status.MISSING;
        if (missing || kind == AssignmentRules.Status.LATE) {
            text.setSpan(new StyleSpan(Typeface.BOLD), 0, status.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (missing) {
            int colorAttribute = isOverdueMissing(assignment)
                    ? androidx.appcompat.R.attr.colorError
                    : com.google.android.material.R.attr.colorOnSurface;
            int color = MaterialColors.getColor(view, colorAttribute);
            text.setSpan(new ForegroundColorSpan(color), 0, status.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return text.append(" · ").append(AssignmentText.due(assignment.dueAt(), now));
    }

    /** 같은 자료에서 접힌 과목만 달라진 두 목록을 비교한다. */
    private static final class CollapseDiff extends DiffUtil.Callback {
        private final List<AssignmentLine> before;
        private final List<AssignmentLine> after;

        CollapseDiff(List<AssignmentLine> before, List<AssignmentLine> after) {
            this.before = before;
            this.after = after;
        }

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
            return before.get(oldPosition).isSameLine(after.get(newPosition));
        }

        @Override
        public boolean areContentsTheSame(int oldPosition, int newPosition) {
            return before.get(oldPosition).collapsed() == after.get(newPosition).collapsed();
        }
    }

    private static final class SectionHolder extends RecyclerView.ViewHolder {
        final TextView course;
        final TextView count;
        final ImageView arrow;

        SectionHolder(View view) {
            super(view);
            course = view.findViewById(R.id.tv_section_course);
            count = view.findViewById(R.id.tv_section_count);
            arrow = view.findViewById(R.id.iv_section_arrow);
        }
    }

    private static final class AssignmentHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView course;
        final TextView state;
        final View divider;

        AssignmentHolder(View view) {
            super(view);
            name = view.findViewById(R.id.tv_assignment_name);
            course = view.findViewById(R.id.tv_assignment_course);
            state = view.findViewById(R.id.tv_assignment_state);
            divider = view.findViewById(R.id.divider_assignment);
        }
    }

    private static final class NoticeHolder extends RecyclerView.ViewHolder {
        final TextView message;
        final Button action;

        NoticeHolder(View view) {
            super(view);
            message = view.findViewById(R.id.tv_notice_message);
            action = view.findViewById(R.id.btn_notice_action);
        }
    }

    private static final class TextHolder extends RecyclerView.ViewHolder {
        final TextView text;

        TextHolder(View view) {
            super(view);
            text = (TextView) view;
        }
    }
}
