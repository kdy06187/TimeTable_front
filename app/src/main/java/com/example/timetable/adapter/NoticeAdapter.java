package com.example.timetable.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.adapter.LmsRowHolders.MessageHolder;
import com.example.timetable.adapter.LmsRowHolders.TextHolder;
import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.utils.NoticeText;
import com.example.timetable.viewmodel.AssignmentScreen;
import com.example.timetable.viewmodel.NoticeLine;
import com.example.timetable.viewmodel.NoticeScreen;

import java.util.Collections;
import java.util.List;

/** 안내 줄, 공지들, 빈 문구, 받은 시각을 한 목록으로 이어 함께 스크롤되게 한다. */
public class NoticeAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Listener {
        void onNoticeClick(CourseNotice item);

        /** 맨 위 안내 줄의 버튼. */
        void onMessageAction(AssignmentScreen.Action action);
    }

    private final Listener listener;
    private List<NoticeLine> lines = Collections.emptyList();
    private AssignmentScreen.Action messageAction = AssignmentScreen.Action.NONE;
    private long now;

    public NoticeAdapter(Listener listener) {
        this.listener = listener;
    }

    public void show(NoticeScreen screen, long newNow) {
        lines = NoticeLine.of(screen);
        messageAction = screen.frame().noticeAction();
        now = newNow;
        notifyDataSetChanged();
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
        if (viewType == R.layout.item_assignment_notice) return new MessageHolder(view);
        return new TextHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        NoticeLine line = lines.get(position);
        if (holder instanceof NoticeHolder) {
            bindNotice((NoticeHolder) holder, line.notice());
        } else if (holder instanceof MessageHolder) {
            ((MessageHolder) holder).bind(line.text(), messageAction, listener::onMessageAction);
        } else {
            ((TextHolder) holder).text.setText(line.text());
        }
    }

    private void bindNotice(NoticeHolder holder, CourseNotice item) {
        holder.title.setText(item.notice().title());
        holder.course.setText(item.courseName());
        holder.posted.setText(NoticeText.posted(item.notice().postedAt(), now));
        holder.itemView.setContentDescription(NoticeText.spoken(item, now));
        holder.itemView.setOnClickListener(v -> listener.onNoticeClick(item));
    }

    private static final class NoticeHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView course;
        final TextView posted;

        NoticeHolder(View view) {
            super(view);
            title = view.findViewById(R.id.tv_notice_title);
            course = view.findViewById(R.id.tv_notice_course);
            posted = view.findViewById(R.id.tv_notice_posted);
        }
    }
}
