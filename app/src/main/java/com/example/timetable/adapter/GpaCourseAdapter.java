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
    @Override
    public void onBindViewHolder(@NonNull CourseViewHolder holder,int position){
//        Course course = courseList.get(position);
//        holder.etCourseName.setText(course.getTitle());
//        holder.spCredit.setSelection(course.getCredit()+1); // credit이 0~3 사이의 정수라고 가정
//        holder.spGrade.setSelection(course.getGrade().ordinal());
//        holder.cbMajor.setChecked(course.isMajor());

        Course course = courseList.get(position);

        // 성적 스피너 변경 감지
        holder.spGrade.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override
            public  void onItemSelected(AdapterView<?> parent, View view,int pos,long id){
                // 유저가 누른 위치의 성적
                Grade selectedGrade = Grade.values()[pos];

                //기존 성적과 다를 때 업데이트
                if(course.getGrade() != selectedGrade){
                    course.setGrade(selectedGrade);
                    if(listener != null){
                        listener.onCourseUpdated(course);
                    }
                }
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent){
                // 아무것도 선택 안 됐을 때 (보통은 발생 안 함)
            }
        });

        // 2. 학점(Credit) 스피너 변경 감지
        holder.spCredit.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                // 배열이 {"0","1","2","3"} 이라면 pos 자체가 학점 값이 됩니다.
                int selectedCredit = pos;

                if (course.getCredit() != selectedCredit) {
                    course.setCredit(selectedCredit); // 객체 업데이트
                    if (listener != null) {
                        listener.onCourseUpdated(course);
                    }
                }
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // 3. 전공 체크박스(Major) 변경 감지
        holder.cbMajor.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (course.isMajor() != isChecked) {
                course.setMajor(isChecked); // 객체 업데이트
                if (listener != null) {
                    listener.onCourseUpdated(course);
                }
            }
        });

        // 1. 과목명 세팅 (null 이면 빈칸)
        if (course.getTitle() != null) {
            holder.etCourseName.setText(course.getTitle());
        }

        // 2. 학점 세팅 방어 (범위 초과 에러 방지)
        // credit 배열이 {"0", "1", "2", "3"} 이므로 0~3 사이의 값만 들어가야 합니다.
        int creditIndex = course.getCredit() ; // 로직상 +1을 하셨다면 그대로 유지
        if (creditIndex >= 0 && creditIndex < holder.spCredit.getAdapter().getCount()) {
            holder.spCredit.setSelection(creditIndex);
        }

        // 🌟 3. 성적 세팅 방어 (이 앱을 계속 터뜨린 진범!!)
        if (course.getGrade() != null) {
            holder.spGrade.setSelection(course.getGrade().ordinal());
        } else {
            // 아직 성적 데이터가 없으면 무조건 0번째(예: A+ 또는 '선택')를 띄워서 뻗는 걸 막습니다.
            holder.spGrade.setSelection(0);
        }

        // 4. 전공 체크박스
        holder.cbMajor.setChecked(course.isMajor());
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
