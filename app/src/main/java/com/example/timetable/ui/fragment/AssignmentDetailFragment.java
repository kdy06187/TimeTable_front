package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.library.LibraryState;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.NoticeRules;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.LibraryFileOpener;
import com.example.timetable.utils.AssignmentText;
import com.example.timetable.viewmodel.AssignmentsState;
import com.example.timetable.viewmodel.LibraryViewModel;
import com.example.timetable.viewmodel.LinkedFilesScreen;

/** 과제 하나를 읽기만 하는 전체 화면. 새로 받지 않고 이미 받은 자료를 보여 준다. */
public class AssignmentDetailFragment extends LmsDetailFragment {

    private static final String ARG_COURSE_ID = "courseId";
    private static final String ARG_ASSIGNMENT_ID = "assignmentId";

    private LibraryViewModel libraryViewModel;
    private LibraryFileOpener fileOpener;
    private Assignment describedAssignment;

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
        enableLinks(view.findViewById(R.id.tv_detail_description));

        libraryViewModel = new ViewModelProvider(requireActivity(),
                new LibraryViewModel.Factory(requireContext())).get(LibraryViewModel.class);
        fileOpener = new LibraryFileOpener(requireContext(), libraryViewModel, this::showMessage);
        viewModel.getAssignments().observe(getViewLifecycleOwner(), this::render);
        libraryViewModel.getState().observe(getViewLifecycleOwner(),
                state -> showLinkedFiles(view, state));
        libraryViewModel.getMessage().observe(getViewLifecycleOwner(), event -> {
            String text = event.getContentIfNotHandled();
            if (text != null) showMessage(text);
        });
    }

    private void showMessage(String text) {
        ErrorSnackbar.show(requireView(), text, null);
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
        showDescription(view, assignment);
        view.findViewById(R.id.layout_detail_content).setVisibility(View.VISIBLE);

        View openButton = view.findViewById(R.id.btn_detail_open_lms);
        openButton.setVisibility(assignment.htmlUrl() == null ? View.GONE : View.VISIBLE);
        openButton.setOnClickListener(v -> openInBrowser(assignment.htmlUrl()));
    }

    private void showDescription(View view, Assignment assignment) {
        // 마감만 다시 확인하는 것이면, 긴 설명을 다시 만들거나 읽던 초점을 옮기지 않는다.
        if (assignment == describedAssignment) return;
        describedAssignment = assignment;

        String html = assignment.descriptionHtml();
        NoticeRules.CleanedBody body = NoticeRules.clean(html == null ? "" : html, false);
        String guide = AssignmentText.descriptionGuide(assignment, body.needsLms());
        setText(view, R.id.tv_detail_description_guide, guide);
        view.findViewById(R.id.tv_detail_description_guide)
                .setVisibility(guide == null ? View.GONE : View.VISIBLE);

        CharSequence text = bodyText(body);
        boolean empty = text.length() == 0;
        TextView bodyView = view.findViewById(R.id.tv_detail_description);
        bodyView.setText(empty ? "설명이 없습니다" : text);
        // 안내가 있으면 앱에서 못 보일 뿐이라 "없습니다"라고 하지 않는다.
        bodyView.setVisibility(empty && guide != null ? View.GONE : View.VISIBLE);
    }

    // ============================ 연결한 파일 ============================

    private void showLinkedFiles(View view, LibraryState state) {
        Bundle arguments = requireArguments();
        LinkedFilesScreen screen = LinkedFilesScreen.of(state,
                arguments.getLong(ARG_COURSE_ID), arguments.getLong(ARG_ASSIGNMENT_ID));
        setText(view, R.id.tv_detail_files_message, screen.message());
        view.findViewById(R.id.tv_detail_files_message)
                .setVisibility(screen.message() == null ? View.GONE : View.VISIBLE);

        ViewGroup rows = view.findViewById(R.id.layout_detail_files);
        rows.removeAllViews();
        for (LinkedFilesScreen.Row file : screen.rows()) {
            View row = getLayoutInflater().inflate(R.layout.item_linked_file, rows, false);
            setText(row, R.id.tv_linked_file_name, file.file().name());
            setText(row, R.id.tv_linked_file_info, file.info());
            row.setOnClickListener(v -> fileOpener.open(file.file()));
            rows.addView(row);
        }

        View openLibrary = view.findViewById(R.id.btn_detail_open_library);
        openLibrary.setVisibility(screen.courseFolderId() == null ? View.GONE : View.VISIBLE);
        openLibrary.setOnClickListener(v -> FullScreen.openOver(this,
                LibraryFragment.newInstance(screen.courseFolderId())));
    }

    @Override
    public void onDestroyView() {
        fileOpener.dismissDialog();
        fileOpener = null;
        describedAssignment = null;
        super.onDestroyView();
    }
}
