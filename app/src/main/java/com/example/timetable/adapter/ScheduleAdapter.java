package com.example.timetable.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.entity.Schedule;

import java.util.ArrayList;
import java.util.List;

public class ScheduleAdapter extends RecyclerView.Adapter<ScheduleAdapter.ViewHolder> {
    // 일정 리스트
    List<Schedule> schedules;
    private final String targetDate;

    // 클릭 리스너 인터페이스
    public interface OnItemClickListener{
        void onItemClick(Schedule schedule);
    }
    private final OnItemClickListener listener;

    // 생성자
    public ScheduleAdapter(List<Schedule> lists, String targetDate,OnItemClickListener listener){
        this.schedules = lists;
        this.targetDate = targetDate;
        this.listener = listener;
    }
    // setter
    public void setList(List<Schedule> list){
        this.schedules = list;
        notifyDataSetChanged();
    }


    // ViewHolder 메서드
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType){
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_bottom_schedule,parent,false);
        return new ViewHolder(view);
    }
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position){
        Schedule schedule = schedules.get(position);

        String startDate = schedule.getStartDate();
        String endDate = schedule.getEndDate();

        String startTime = schedule.getDisplayStartTime();
        String endTime = schedule.getDisplayEndTime();

        // 일정 제목 설정
        holder.tvTitle.setText(schedule.getTitle());
        // 일정 시간 파싱 및 설정
        if(startDate.equals(endDate)){
            holder.tvTime.setText(startTime + " ~ " + endTime);
        }
        else if(targetDate.equals(startDate)){
            holder.tvTime.setText(startTime + " ~ ");
        }
        else if(targetDate.equals(endDate)){
            holder.tvTime.setText(" ~ " + endTime);
        }
        else{
            holder.tvTime.setText("");
        }

        holder.itemView.setOnClickListener(v->{
            if(listener != null){
                listener.onItemClick(schedule);
            }
        });
    }

    // RecyclerView.Adapter 메서드
    @Override
    public int getItemCount(){
        return schedules.size();
    }

    // ViewHolder 클래스
    static class ViewHolder extends RecyclerView.ViewHolder{
        TextView tvTitle;
        TextView tvTime;
        public ViewHolder(@NonNull View itemView){
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tv_item_schedule_title);
            tvTime = itemView.findViewById(R.id.tv_item_schedule_time);
        }
    }
}
