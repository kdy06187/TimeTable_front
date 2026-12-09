package com.example.timetable.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.dto.Grade;
import com.example.timetable.entity.Course;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class GpaCourseAdapter extends RecyclerView.Adapter<GpaCourseAdapter.CourseViewHolder> {
    private List<Course> courseList = new ArrayList<>();

    public interface OnCourseChangeListener{
        void onCourseUpdated(Course course);
    }
    private OnCourseChangeListener listener;
    public void setOnCourseChangeListener(OnCourseChangeListener listener){
        this.listener = listener;
    }
    public void setCourseList(List<Course> list) {
        this.courseList = list;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CourseViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType){
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_gpa_course, parent, false);
        return new CourseViewHolder(view);
    }
    // 값을 먼저 그리고 리스너는 나중에 단다. 순서가 바뀌면 화면을 그리기만 해도 변경으로 여겨 PATCH가 나간다.
    @Override
    public void onBindViewHolder(@NonNull CourseViewHolder holder,int position){
        Course course = courseList.get(position);
        clearListeners(holder);
        showCourse(holder, course);
        attachListeners(holder, course);
    }

    // 재사용된 줄에는 이전 과목의 리스너가 남아 있다.
    private void clearListeners(CourseViewHolder holder) {
        holder.spGrade.setOnItemSelectedListener(null);
        holder.spCredit.setOnItemSelectedListener(null);
        holder.cbMajor.setOnCheckedChangeListener(null);
    }

    // setSelection(위치, false)는 그 자리에서 선택을 끝내므로, 뒤에 단 리스너가 이 선택을 받지 않는다.
    private void showCourse(CourseViewHolder holder, Course course) {
        holder.etCourseName.setText(course.getTitle() != null ? course.getTitle() : "");

        // 학점 목록은 {"0","1","2","3"}이라 그 밖의 값(없음·4학점)은 선택을 바꾸지 않는다.
        Integer credit = course.getCredit();
        if (credit != null && credit >= 0 && credit < holder.spCredit.getAdapter().getCount()) {
            holder.spCredit.setSelection(credit, false);
        }

        int gradePosition = course.getGrade() != null ? course.getGrade().ordinal() : 0;
        holder.spGrade.setSelection(gradePosition, false);

        holder.cbMajor.setChecked(course.isMajor());
    }

    // 목록의 원본 과목은 고치지 않고 복사본을 넘긴다. 서버가 실패하면 원본으로 다시 그려 되돌린다.
    private void attachListeners(CourseViewHolder holder, Course course) {
        holder.spGrade.setOnItemSelectedListener(onSelected(pos -> {
            Grade selected = Grade.values()[pos];
            if (course.getGrade() == selected) return;
            Course changed = course.copy();
            changed.setGrade(selected);
            notifyChanged(changed);
        }));

        holder.spCredit.setOnItemSelectedListener(onSelected(pos -> {
            if (Objects.equals(course.getCredit(), pos)) return;
            Course changed = course.copy();
            changed.setCredit(pos);
            notifyChanged(changed);
        }));

        holder.cbMajor.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (course.isMajor() == isChecked) return;
            Course changed = course.copy();
            changed.setMajor(isChecked);
            notifyChanged(changed);
        });
    }

    private void notifyChanged(Course changed) {
        if (listener != null) listener.onCourseUpdated(changed);
    }

    private interface PositionHandler {
        void onPosition(int position);
    }

    private static AdapterView.OnItemSelectedListener onSelected(PositionHandler handler) {
        return new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                handler.onPosition(pos);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        };
    }

    @Override
    public int getItemCount() {
        return courseList.size();
    }
    static class CourseViewHolder extends RecyclerView.ViewHolder{
        EditText etCourseName;
        Spinner spCredit;
        Spinner spGrade;
        CheckBox cbMajor;

        public CourseViewHolder(@NonNull View itemView){
            super(itemView);
            etCourseName = itemView.findViewById(R.id.et_course_title);
            spCredit = itemView.findViewById(R.id.spinner_credit);
            spGrade = itemView.findViewById(R.id.spinner_grade);
            cbMajor = itemView.findViewById(R.id.cb_is_major);

            String[] credits ={"0","1","2","3"};
            ArrayAdapter<String> creditAdapter = new ArrayAdapter<>(
                    itemView.getContext(),
                    android.R.layout.simple_spinner_item,
                    credits
            );
            creditAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spCredit.setAdapter(creditAdapter);

            String[] grades = {"A+", "A0", "B+", "B0", "C+", "C0", "D+", "D0", "F","P", "NP"};
            ArrayAdapter<String> gradeAdapter = new ArrayAdapter<>(
                    itemView.getContext(),
                    android.R.layout.simple_spinner_item,
                    grades
            );
            gradeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spGrade.setAdapter(gradeAdapter);
        }
    }
}
