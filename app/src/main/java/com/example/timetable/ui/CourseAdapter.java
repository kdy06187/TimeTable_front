package com.example.timetable.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.timetable.R;
import com.example.timetable.dto.CourseResponse;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.entity.Course;

import java.util.List;

public class CourseAdapter extends RecyclerView.Adapter<CourseAdapter.ViewHolder>{
    private List<Course> list;
    private final OnItemClick listener;

    public interface OnItemClick {
        void onClick(Course course);
    }

    public CourseAdapter(List<Course> list, OnItemClick listener) {
        this.list = list;
        this.listener = listener;
    }

    public void setList(List<Course> list) {
        this.list = list;
        notifyDataSetChanged(); // 화면 갱신 신호!
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_course, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Course course = list.get(position);
        holder.tvTitle.setText(course.getTitle());

        // 성적 표시 (Enum 대신 String으로 받았다면)
        if (course.getGrade() != null) {
            holder.tvGrade.setText(course.getGrade().getLetter());
        } else {
            holder.tvGrade.setText("-");
        }

        // 클릭 이벤트 연결
        holder.itemView.setOnClickListener(v -> listener.onClick(course));
    }

    @Override
    public int getItemCount() {
        return list.size();
    }
    public Course getItem(int position) {
        return list.get(position); // list는 어댑터가 가지고 있는 멤버 변수
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle, tvGrade;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tv_course_title);
            tvGrade = itemView.findViewById(R.id.tv_grade);
        }
    }
}
