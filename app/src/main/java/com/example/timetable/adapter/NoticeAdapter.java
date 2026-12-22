package com.example.timetable.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.adapter.LmsRowHolders.MessageHolder;
import com.example.timetable.adapter.LmsRowHolders.SectionHolder;
import com.example.timetable.adapter.LmsRowHolders.TextHolder;
import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.NoticeSection;
import com.example.timetable.utils.NoticeText;
import com.example.timetable.viewmodel.AssignmentScreen;
import com.example.timetable.viewmodel.NoticeLine;
import com.example.timetable.viewmodel.NoticeScreen;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/** 안내 줄, 과목 제목, 공지들, 빈 문구, 받은 시각을 한 목록으로 이어 함께 스크롤되게 한다. */
public class NoticeAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Listener {
        void onNoticeClick(CourseNotice item);

        void onSectionClick(long courseId);

        /** 맨 위 안내 줄의 버튼. */
        void onMessageAction(AssignmentScreen.Action action);
    }

    private final Listener listener;
    private List<NoticeLine> lines = Collections.emptyList();
    private NoticeScreen screen;
    private long now;

    public NoticeAdapter(Listener listener) {
        this.listener = listener;
    }

    public void show(NoticeScreen newScreen, Set<Long> collapsedCourseIds, long newNow) {
        screen = newScreen;
        now = newNow;
        lines = NoticeLine.of(screen, collapsedCourseIds);
        notifyDataSetChanged();
    }

    /** 접힌 과목만 바꾼다. 달라진 줄만 알려야 스크롤 위치와 화면 읽기 초점이 그대로 남는다. */
    public void showCollapsed(Set<Long> collapsedCourseIds) {
        if (screen == null) return;
        List<NoticeLine> oldLines = lines;
        lines = NoticeLine.of(screen, collapsedCourseIds);
        LmsRowHolders.notifyCollapseChanged(this, oldLines, lines,
                NoticeLine::isSameLine, NoticeLine::collapsed);
    }

    @Override
    public int getItemCount() {
        return lines.size();
    }

    @Override
    public int getItemViewType(int position) {
        switch (lines.get(position).type()) {
            case MESSAGE:
                return R.layout.item_assignment_notice;
            case SECTION:
                return R.layout.item_assignment_section;
            case NOTICE:
                return R.layout.item_notice;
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
        if (viewType == R.layout.item_notice) return new NoticeHolder(view);
        if (viewType == R.layout.item_assignment_section) return new SectionHolder(view);
        if (viewType == R.layout.item_assignment_notice) return new MessageHolder(view);
        return new TextHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        NoticeLine line = lines.get(position);
        if (holder instanceof NoticeHolder) {
            bindNotice((NoticeHolder) holder, line.notice());
            // 과목 제목 줄은 배경색으로 구분되므로 그 바로 위에는 선을 긋지 않는다.
            ((NoticeHolder) holder).divider.setVisibility(
                    isSectionTitle(position + 1) ? View.GONE : View.VISIBLE);
        } else if (holder instanceof SectionHolder) {
            bindSection((SectionHolder) holder, line);
        } else if (holder instanceof MessageHolder) {
            ((MessageHolder) holder).bind(line.text(), screen.frame().noticeAction(),
                    listener::onMessageAction);
        } else {
            ((TextHolder) holder).text.setText(line.text());
        }
    }

    private boolean isSectionTitle(int position) {
        return position < lines.size()
                && lines.get(position).type() == NoticeLine.Type.SECTION;
    }

    private void bindSection(SectionHolder holder, NoticeLine line) {
        NoticeSection section = line.section();
        holder.bind(section.courseName(), NoticeText.sectionCount(section),
                NoticeText.spokenSection(section), line.collapsed(),
                () -> listener.onSectionClick(section.courseId()));
    }

    private void bindNotice(NoticeHolder holder, CourseNotice item) {
        holder.title.setText(item.notice().title());
        holder.posted.setText(NoticeText.posted(item.notice().postedAt(), now));
        holder.itemView.setContentDescription(NoticeText.spoken(item, now));
        holder.itemView.setOnClickListener(v -> listener.onNoticeClick(item));
    }

    private static final class NoticeHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView posted;
        final View divider;

        NoticeHolder(View view) {
            super(view);
            title = view.findViewById(R.id.tv_notice_title);
            posted = view.findViewById(R.id.tv_notice_posted);
            divider = view.findViewById(R.id.divider_notice);
        }
    }
}
