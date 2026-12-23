package com.example.timetable.adapter;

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

        /** 고를 수 있는 항목을 길게 눌렀다. 고르는 중에는 부르지 않는다. */
        void onStartPicking(LibraryNode node);

        void onChooseSort();

        void onOpenModules();

        /** 맨 위 안내의 [확인]. */
        void onReportConfirmed();
    }

    private final Listener listener;
    private List<LibraryLine> lines = Collections.emptyList();
    private boolean grid;

    public LibraryAdapter(Listener listener) {
        this.listener = listener;
    }

    /** @param newGrid 아이콘 보기인지 */
    public void show(List<LibraryLine> newLines, boolean newGrid) {
        List<LibraryLine> oldLines = lines;
        lines = newLines;
        if (grid != newGrid) {
            grid = newGrid;
            notifyDataSetChanged();
            return;
        }
        // 전체를 다시 그리면 하나 고를 때마다 스크롤이 튀고 화면 읽기가 읽던 자리를 잃는다.
        DiffUtil.calculateDiff(new LineDiff(oldLines, newLines), false).dispatchUpdatesTo(this);
    }

    /** 아이콘 보기에서 한 줄을 다 쓰는 자리인지. */
    public boolean isFullWidth(int position) {
        return lines.get(position).isFullWidth();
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
                return grid ? R.layout.item_library_grid : R.layout.item_library;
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
        if (viewType == R.layout.item_library || viewType == R.layout.item_library_grid) {
            return new NodeHolder(view);
        }
        if (viewType == R.layout.item_library_count) return new CountHolder(view);
        if (viewType == R.layout.item_assignment_notice) return new ReportHolder(view);
        return new TextHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        LibraryLine line = lines.get(position);
        if (line.type() == LibraryLine.Type.MODULES) {
            bindModules((NodeHolder) holder, line);
        } else if (holder instanceof NodeHolder) {
            bindNode((NodeHolder) holder, line);
        } else if (holder instanceof ReportHolder) {
            bindReport((ReportHolder) holder, line.text());
        } else if (holder instanceof CountHolder) {
            bindCount((CountHolder) holder, line);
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
        showPick(holder, line.pick());

        boolean picking = line.pick() != LibraryLine.Pick.NONE;
        boolean canStartPicking = node.isEditable() && !picking;
        setLongClick(holder.open, canStartPicking ? () -> listener.onStartPicking(node) : null);
        if (holder.more == null) return;
        holder.more.setVisibility(canStartPicking ? View.VISIBLE : View.GONE);
        holder.more.setContentDescription(node.name() + " 더보기");
        holder.more.setOnClickListener(v -> listener.onMore(node));
    }

    private static void showPick(NodeHolder holder, LibraryLine.Pick pick) {
        boolean picked = pick == LibraryLine.Pick.ON;
        // 줄과 체크 표시의 배경이 함께 바뀐다. selected로 하면 화면 읽기가 상태를 두 번 읽는다.
        holder.open.setActivated(picked);
        holder.check.setVisibility(pick == LibraryLine.Pick.NONE ? View.GONE : View.VISIBLE);
        holder.check.setImageResource(picked ? R.drawable.ic_check : 0);
        String spoken = picked ? "고름" : "고르지 않음";
        ViewCompat.setStateDescription(holder.open,
                pick == LibraryLine.Pick.NONE ? null : spoken);
    }

    /** @param action 길게 눌러도 할 일이 없으면 null */
    private static void setLongClick(View view, Runnable action) {
        view.setOnLongClickListener(action == null ? null : v -> {
            action.run();
            return true;
        });
        // 리스너를 지워도 길게 누를 수 있다는 표시는 남는다.
        view.setLongClickable(action != null);
        ViewCompat.replaceAccessibilityAction(view, AccessibilityActionCompat.ACTION_LONG_CLICK,
                action == null ? null : "여러 개 고르기", null);
    }

    private void bindCount(CountHolder holder, LibraryLine line) {
        holder.count.setText(line.text());
        holder.sort.setVisibility(line.sort() == null ? View.GONE : View.VISIBLE);
        if (line.sort() == null) return;
        String sortName = LibraryText.sortName(line.sort());
        holder.sort.setText(sortName);
        holder.sort.setContentDescription("정렬, " + sortName);
        holder.sort.setOnClickListener(v -> listener.onChooseSort());
    }

    private void bindModules(NodeHolder holder, LibraryLine line) {
        String name = "LMS 학습 목록";
        String info = line.text();
        holder.kind.setImageResource(R.drawable.ic_open);
        holder.name.setText(name);
        holder.info.setText(info);
        showTaskName(holder, null);
        holder.open.setContentDescription(name + ", " + info.replace(" · ", ", "));
        holder.open.setOnClickListener(v -> listener.onOpenModules());
        showPick(holder, line.pick());
        setLongClick(holder.open, null);
        if (holder.more != null) holder.more.setVisibility(View.GONE);
    }

    private static void showTaskName(NodeHolder holder, String taskName) {
        if (holder.task == null) return;
        holder.task.setText(taskName == null ? null : "↳ " + taskName);
        holder.task.setVisibility(taskName == null ? View.GONE : View.VISIBLE);
    }

    private void bindReport(ReportHolder holder, String text) {
        holder.message.setText(text);
        holder.confirm.setText("확인");
        holder.confirm.setOnClickListener(v -> listener.onReportConfirmed());
    }

    private static final class LineDiff extends DiffUtil.Callback {
        private final List<LibraryLine> before;
        private final List<LibraryLine> after;

        LineDiff(List<LibraryLine> before, List<LibraryLine> after) {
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
            return before.get(oldPosition).hasSameContent(after.get(newPosition));
        }
    }

    private static final class CountHolder extends RecyclerView.ViewHolder {
        final TextView count;
        final Button sort;

        CountHolder(View view) {
            super(view);
            count = view.findViewById(R.id.tv_library_count);
            sort = view.findViewById(R.id.btn_library_sort);
        }
    }

    /** 목록 보기의 줄과 아이콘 보기의 칸. 칸에는 task와 more가 없어 null이다. */
    private static final class NodeHolder extends RecyclerView.ViewHolder {
        final View open;
        final ImageView check;
        final ImageView kind;
        final TextView name;
        final TextView info;
        final TextView task;
        final View more;

        NodeHolder(View view) {
            super(view);
            open = view.findViewById(R.id.layout_library_open);
            check = view.findViewById(R.id.img_library_check);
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
