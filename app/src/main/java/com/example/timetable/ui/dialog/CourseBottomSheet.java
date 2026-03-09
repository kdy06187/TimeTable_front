package com.example.timetable.ui.dialog;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.example.timetable.R;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

public class CourseBottomSheet extends BottomSheetDialogFragment {
    private Course course;
    private CourseActionListener listener;

    public interface CourseActionListener{
        void onEditClick(Course course);
        void onDeleteClick(Course course);
    }
    public void setCourseData(Course course, CourseActionListener listener){
        this.course = course;
        this.listener = listener;
    }
    @Override
    public View onCreateView(android.view.LayoutInflater inflater, android.view.ViewGroup container, android.os.Bundle savedInstanceState) {
        return inflater.inflate(com.example.timetable.R.layout.bottom_sheet_course, container, false);
    }
    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        TextView tvTitle = view.findViewById(R.id.tv_bs_title);
        TextView tvTimeRoom = view.findViewById(R.id.tv_bs_time_room);

        if(course != null){
            tvTitle.setText(course.getTitle());

            String scheduleText = formatScheduleString(course) + " | " + course.getRoom();
            tvTimeRoom.setText(scheduleText);
        }
        view.findViewById(R.id.btn_bs_edit).setOnClickListener(v->{
            if(listener != null && course != null){
                listener.onEditClick(course);
            }
            dismiss();
        });
        view.findViewById(R.id.btn_bs_delete).setOnClickListener(v->{
            if(listener != null && course != null){
                listener.onDeleteClick(course);
            }
            dismiss();
        });
    }
    private String formatScheduleString(Course course) {
        if (course.getTimes() == null || course.getTimes().isEmpty()) return "일정 없음";

        String[] days = {"월", "화", "수", "목", "금"};
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < course.getTimes().size(); i++) {
            CourseTime time = course.getTimes().get(i);
            int endPeriod = time.getStartTime() + time.getEndTime() - 1;

            // 예: "월 1~2교시"
            sb.append(days[time.getDayOfWeek()]).append(" ")
                    .append(time.getStartTime()).append("~").append(endPeriod).append("교시");

            if (i < course.getTimes().size() - 1) sb.append(", ");
        }
        return sb.toString();
    }
}
