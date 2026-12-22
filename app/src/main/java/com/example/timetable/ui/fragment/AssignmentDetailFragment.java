package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.timetable.R;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.utils.AssignmentText;
import com.example.timetable.viewmodel.AssignmentsState;

/** 과제 하나를 읽기만 하는 전체 화면. 새로 받지 않고 이미 받은 자료를 보여 준다. */
public class AssignmentDetailFragment extends LmsDetailFragment {

    private static final String ARG_COURSE_ID = "courseId";
    private static final String ARG_ASSIGNMENT_ID = "assignmentId";

    public static AssignmentDetailFragment newInstance(long courseId, long assignmentId) {
        Bundle arguments = new Bundle();
        arguments.putLong(ARG_COURSE_ID, courseId);
        arguments.putLong(ARG_ASSIGNMENT_ID, assignmentId);
        AssignmentDetailFragment fragment = new AssignmentDetailFragment();
        fragment.setArguments(arguments);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_assignment_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        view.findViewById(R.id.btn_back_assignment_detail).setOnClickListener(v -> close());
        keepAboveNavigationBar(view.findViewById(R.id.scroll_assignment_detail));
        viewModel.getAssignments().observe(getViewLifecycleOwner(), this::render);
    }

    @Override
    public void onStart() {
        super.onStart();
        // 자료가 그대로여도 뒤에 있던 동안 마감이 지났을 수 있어 다시 그린다.
        render(viewModel.getAssignments().getValue());
    }

    private void render(AssignmentsState state) {
        // 앱이 다시 만들어진 직후에는 저장된 자료를 아직 읽는 중일 수 있다.
        if (!state.loaded()) return;

        Bundle arguments = requireArguments();
        CourseAssignment item = state.data() == null ? null : state.data().find(
                arguments.getLong(ARG_COURSE_ID), arguments.getLong(ARG_ASSIGNMENT_ID));
        if (item == null) {
            close();
        } else {
            show(requireView(), item);
        }
    }

    private void show(View view, CourseAssignment item) {
        long now = viewModel.now();
        Assignment assignment = item.assignment();
        Long submittedAt = assignment.submission().submittedAt();
        Long dueAt = assignment.dueAt();

        setText(view, R.id.tv_detail_name, assignment.name());
        setText(view, R.id.tv_detail_course, item.courseName());
        setText(view, R.id.tv_detail_due, dueAt == null
                ? AssignmentText.due(null, now) : AssignmentText.dateTime(dueAt, now));
        setText(view, R.id.tv_detail_status, AssignmentText.status(assignment, now));
        setText(view, R.id.tv_detail_submitted_at,
                submittedAt == null ? null : AssignmentText.dateTime(submittedAt, now));
        view.findViewById(R.id.layout_detail_submitted_at)
                .setVisibility(submittedAt == null ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.layout_detail_content).setVisibility(View.VISIBLE);

        View openButton = view.findViewById(R.id.btn_detail_open_lms);
        openButton.setVisibility(assignment.htmlUrl() == null ? View.GONE : View.VISIBLE);
        openButton.setOnClickListener(v -> openInBrowser(assignment.htmlUrl()));
    }
}
