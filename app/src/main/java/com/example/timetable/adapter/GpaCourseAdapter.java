package com.example.timetable.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.dto.Grade;
import com.example.timetable.entity.Course;
import com.example.timetable.utils.CreditChoice;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class GpaCourseAdapter extends RecyclerView.Adapter<GpaCourseAdapter.CourseViewHolder> {
    static final String NO_GRADE_LABEL = "미입력";
    static final String NO_CREDIT_LABEL = "-";
    static final String CREDIT_REQUIRED_MESSAGE = "학점을 선택해 주세요.";

    private List<Course> courseList = new ArrayList<>();

    public interface OnCourseChangeListener{
        void onCourseUpdated(Course course);
        /** 요청을 보낼 수 없어 막았을 때 사용자에게 보여 줄 안내. */
        void onBlocked(String message);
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
        redraw(holder, courseList.get(position));
    }

    // 값을 먼저 그리고 리스너는 나중에 단다. 순서가 바뀌면 화면을 그리기만 해도 변경으로 여겨 PATCH가 나간다.
    // 막힌 변경을 원래 값으로 되돌릴 때도 같은 순서를 쓴다.
    private void redraw(CourseViewHolder holder, Course course) {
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

        showCredit(holder, course.getCredit());

        int gradePosition = gradePositionOf(course.getGrade());
        holder.spGrade.setSelection(gradePosition, false);
        holder.spGrade.setBackgroundResource(course.getGrade() == null
                ? R.drawable.bg_spinner_field_empty
                : R.drawable.bg_spinner_field);

        holder.cbMajor.setChecked(course.isMajor());
    }

    // 학점이 없거나 범위 밖인 옛 과목만 맨 앞에 "-"가 있는 목록을 쓴다.
    // 목록을 바꾸면 선택이 0번으로 돌아가므로, 바꾼 뒤에 원하는 위치를 다시 고른다.
    private void showCredit(CourseViewHolder holder, Integer credit) {
        boolean hasCredit = CreditChoice.isValid(credit);
        ArrayAdapter<String> wanted = hasCredit ? holder.creditAdapter : holder.legacyCreditAdapter;
        if (holder.spCredit.getAdapter() != wanted) {
            holder.spCredit.setAdapter(wanted);
        }
        int position = hasCredit ? wanted.getPosition(String.valueOf(credit)) : 0;
        holder.spCredit.setSelection(position, false);
    }

    // 목록의 원본 과목은 고치지 않고 복사본을 넘긴다. 서버가 실패하면 원본으로 다시 그려 되돌린다.
    private void attachListeners(CourseViewHolder holder, Course course) {
        holder.spGrade.setOnItemSelectedListener(onSelected(pos -> {
            Grade selected = gradeAt(pos);
            if (course.getGrade() == selected) return;
            if (blockedWithoutCredit(holder, course)) return;
            Course changed = course.copy();
            changed.setGrade(selected);
            notifyChanged(changed);
        }));

        holder.spCredit.setOnItemSelectedListener(onSelected(pos -> {
            Integer selected = creditAt(holder.spCredit, pos);
            if (selected == null || Objects.equals(course.getCredit(), selected)) return;
            Course changed = course.copy();
            changed.setCredit(selected);
            notifyChanged(changed);
        }));

        holder.cbMajor.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (course.isMajor() == isChecked) return;
            if (blockedWithoutCredit(holder, course)) return;
            Course changed = course.copy();
            changed.setMajor(isChecked);
            notifyChanged(changed);
        });
    }

    // 서버는 학점이 1~4가 아니면 거절하므로, 학점을 고르기 전에는 요청을 보내지 않고 화면을 원래 값으로 돌린다.
    private boolean blockedWithoutCredit(CourseViewHolder holder, Course course) {
        if (CreditChoice.isValid(course.getCredit())) return false;
        redraw(holder, course);
        if (listener != null) listener.onBlocked(CREDIT_REQUIRED_MESSAGE);
        return true;
    }

    private void notifyChanged(Course changed) {
        if (listener != null) listener.onCourseUpdated(changed);
    }

    // 성적 목록은 맨 앞 "미입력" 뒤에 Grade 순서대로 놓인다.
    static int gradePositionOf(Grade grade) {
        return grade == null ? 0 : grade.ordinal() + 1;
    }

    static Grade gradeAt(int position) {
        Grade[] grades = Grade.values();
        if (position <= 0 || position > grades.length) return null;
        return grades[position - 1];
    }

    static String[] gradeLabels() {
        Grade[] grades = Grade.values();
        String[] labels = new String[grades.length + 1];
        labels[0] = NO_GRADE_LABEL;
        for (int i = 0; i < grades.length; i++) {
            labels[i + 1] = grades[i].getLetter();
        }
        return labels;
    }

    static String[] creditLabels(boolean withNoCredit) {
        List<String> labels = new ArrayList<>();
        if (withNoCredit) labels.add(NO_CREDIT_LABEL);
        for (int credit = CreditChoice.MIN; credit <= CreditChoice.MAX; credit++) {
            labels.add(String.valueOf(credit));
        }
        return labels.toArray(new String[0]);
    }

    private static Integer creditAt(Spinner spinner, int position) {
        String label = (String) spinner.getAdapter().getItem(position);
        return NO_CREDIT_LABEL.equals(label) ? null : Integer.valueOf(label);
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

    private static ArrayAdapter<String> spinnerAdapter(Context context, String[] labels) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, R.layout.item_gpa_spinner, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    /** 맨 앞 "미입력"(칸에 보이는 글자)만 보조 글자색으로 그린다. */
    private static final class GradeSpinnerAdapter extends ArrayAdapter<String> {
        private final int normalColor;
        private final int emptyColor;

        GradeSpinnerAdapter(Context context, View themed) {
            super(context, R.layout.item_gpa_spinner, gradeLabels());
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            normalColor = MaterialColors.getColor(themed, com.google.android.material.R.attr.colorOnSurface);
            emptyColor = MaterialColors.getColor(themed, com.google.android.material.R.attr.colorOnSurfaceVariant);
        }

        // 보이는 칸은 재사용되므로 위치마다 색을 다시 정한다.
        @NonNull
        @Override
        public View getView(int position, View convertView, @NonNull ViewGroup parent) {
            TextView view = (TextView) super.getView(position, convertView, parent);
            view.setTextColor(position == 0 ? emptyColor : normalColor);
            return view;
        }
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
        final ArrayAdapter<String> creditAdapter;
        final ArrayAdapter<String> legacyCreditAdapter;

        public CourseViewHolder(@NonNull View itemView){
            super(itemView);
            etCourseName = itemView.findViewById(R.id.et_course_title);
            spCredit = itemView.findViewById(R.id.spinner_credit);
            spGrade = itemView.findViewById(R.id.spinner_grade);
            cbMajor = itemView.findViewById(R.id.cb_is_major);

            Context context = itemView.getContext();
            creditAdapter = spinnerAdapter(context, creditLabels(false));
            legacyCreditAdapter = spinnerAdapter(context, creditLabels(true));
            spCredit.setAdapter(creditAdapter);
            spGrade.setAdapter(new GradeSpinnerAdapter(context, itemView));
        }
    }
}
