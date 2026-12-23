package com.example.timetable.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.adapter.LmsRowHolders.TextHolder;
import com.example.timetable.library.LibraryNode;
import com.example.timetable.utils.LibraryText;
import com.example.timetable.viewmodel.LibraryLine;

import java.util.Collections;
import java.util.List;

/** 안내, 개수, 폴더와 파일, 맨 아래 문구를 한 목록으로 이어 함께 스크롤되게 한다. */
public class LibraryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Listener {
        void onOpen(LibraryNode node);

        void onMore(LibraryNode node);

        void onOpenModules();

        /** 맨 위 안내의 [확인]. */
        void onReportConfirmed();
    }

    private final Listener listener;
    private List<LibraryLine> lines = Collections.emptyList();

    public LibraryAdapter(Listener listener) {
        this.listener = listener;
    }

    public void show(List<LibraryLine> newLines) {
        lines = newLines;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return lines.size();
    }

    @Override
    public int getItemViewType(int position) {
        switch (lines.get(position).type()) {
            case REPORT:
                return R.layout.item_assignment_notice;
            case COUNT:
                return R.layout.item_library_count;
            case MODULES:
            case NODE:
                return R.layout.item_library;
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
        if (viewType == R.layout.item_library) return new NodeHolder(view);
        if (viewType == R.layout.item_assignment_notice) return new ReportHolder(view);
        return new TextHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        LibraryLine line = lines.get(position);
        if (line.type() == LibraryLine.Type.MODULES) {
            bindModules((NodeHolder) holder, line.text());
        } else if (holder instanceof NodeHolder) {
            bindNode((NodeHolder) holder, line);
        } else if (holder instanceof ReportHolder) {
            bindReport((ReportHolder) holder, line.text());
        } else {
            ((TextHolder) holder).text.setText(line.text());
        }
    }

    private void bindNode(NodeHolder holder, LibraryLine line) {
        LibraryNode node = line.node();
        holder.kind.setImageResource(node.isFile() ? R.drawable.ic_file : R.drawable.ic_folder);
        holder.name.setText(node.name());
        holder.info.setText(line.text());
        showTaskName(holder, line.taskName());
        holder.open.setContentDescription(
                LibraryText.spoken(node, line.text(), line.taskName()));
        holder.open.setOnClickListener(v -> listener.onOpen(node));
        holder.more.setVisibility(node.isEditable() ? View.VISIBLE : View.GONE);
        holder.more.setContentDescription(node.name() + " 더보기");
        holder.more.setOnClickListener(v -> listener.onMore(node));
    }

    private void bindModules(NodeHolder holder, String info) {
        String name = "LMS 학습 목록";
        holder.kind.setImageResource(R.drawable.ic_open);
        holder.name.setText(name);
        holder.info.setText(info);
        showTaskName(holder, null);
        holder.open.setContentDescription(name + ", " + info.replace(" · ", ", "));
        holder.open.setOnClickListener(v -> listener.onOpenModules());
        holder.more.setVisibility(View.GONE);
    }

    private static void showTaskName(NodeHolder holder, String taskName) {
        holder.task.setText(taskName == null ? null : "↳ " + taskName);
        holder.task.setVisibility(taskName == null ? View.GONE : View.VISIBLE);
    }

    private void bindReport(ReportHolder holder, String text) {
        holder.message.setText(text);
        holder.confirm.setText("확인");
        holder.confirm.setOnClickListener(v -> listener.onReportConfirmed());
    }

    private static final class NodeHolder extends RecyclerView.ViewHolder {
        final View open;
        final ImageView kind;
        final TextView name;
        final TextView info;
        final TextView task;
        final View more;

        NodeHolder(View view) {
            super(view);
            open = view.findViewById(R.id.layout_library_open);
            kind = view.findViewById(R.id.img_library_kind);
            name = view.findViewById(R.id.tv_library_name);
            info = view.findViewById(R.id.tv_library_info);
            task = view.findViewById(R.id.tv_library_task);
            more = view.findViewById(R.id.btn_library_item_more);
        }
    }

    private static final class ReportHolder extends RecyclerView.ViewHolder {
        final TextView message;
        final Button confirm;

        ReportHolder(View view) {
            super(view);
            message = view.findViewById(R.id.tv_notice_message);
            confirm = view.findViewById(R.id.btn_notice_action);
        }
    }
}
