package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.timetable.R;
import com.example.timetable.adapter.AssignmentAdapter;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.viewmodel.AssignmentScreen;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;

/** 과제 탭. 무엇을 보일지는 AssignmentScreen이 정하고 여기서는 그리기만 한다. */
public class AssignmentListFragment extends LmsTabFragment implements AssignmentAdapter.Listener {

    private AssignmentAdapter adapter;
    private MaterialButtonToggleGroup filterGroup;
    private MaterialButton btnOnlyMissing;
    private MaterialButton btnAll;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_assignment_list, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        adapter = new AssignmentAdapter(this);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        // 바뀐 줄을 새 뷰로 갈아 끼우는 애니메이션을 끄면 누른 제목 줄의 화면 읽기 초점이 남는다.
        list.setItemAnimator(null);
        filterGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) onFilterChosen(checkedId == R.id.btn_filter_missing);
        });
        view.findViewById(R.id.btn_assignment_library)
                .setOnClickListener(v -> openFullScreen(new LibraryFragment()));
        observeViewModel();
    }

    @Override
    void findViews(View view) {
        refreshArea = view.findViewById(R.id.layout_assignment_refresh);
        btnRefresh = view.findViewById(R.id.btn_assignment_refresh);
        refreshProgress = view.findViewById(R.id.progress_assignment_refresh);
        btnConnection = view.findViewById(R.id.btn_assignment_connection);
        filterGroup = view.findViewById(R.id.group_assignment_filter);
        btnOnlyMissing = view.findViewById(R.id.btn_filter_missing);
        btnAll = view.findViewById(R.id.btn_filter_all);
        centerArea = view.findViewById(R.id.layout_assignment_center);
        centerProgress = view.findViewById(R.id.progress_assignment);
        tvCenter = view.findViewById(R.id.tv_assignment_message);
        btnCenter = view.findViewById(R.id.btn_assignment_center);
        list = view.findViewById(R.id.list_assignment);
    }

    private void observeViewModel() {
        viewModel.getStatus().observe(getViewLifecycleOwner(), status -> render());
        viewModel.getAssignments().observe(getViewLifecycleOwner(), state -> render());
        viewModel.getOnlyMissing().observe(getViewLifecycleOwner(), value -> render());
        viewModel.getDisconnectIncomplete().observe(getViewLifecycleOwner(), value -> render());
        viewModel.getCollapsedCourseIds().observe(getViewLifecycleOwner(), adapter::showCollapsed);
    }

    @Override
    public void onStart() {
        super.onStart();
        viewModel.refreshIfStale();
        // 자료가 그대로여도 뒤에 있던 동안 마감이 지났을 수 있어 다시 그린다.
        render();
    }

    private void render() {
        long now = viewModel.now();
        boolean onlyMissing = viewModel.getOnlyMissing().getValue();
        AssignmentScreen screen = AssignmentScreen.of(
                viewModel.getStatus().getValue(), viewModel.getAssignments().getValue(),
                onlyMissing, viewModel.getDisconnectIncomplete().getValue(), now);

        showFrame(screen.frame());
        setVisible(filterGroup, screen.filterVisible());
        showFilter(onlyMissing);
        adapter.show(screen, viewModel.getCollapsedCourseIds().getValue(), now);
    }

    private void showFilter(boolean onlyMissing) {
        filterGroup.check(onlyMissing ? R.id.btn_filter_missing : R.id.btn_filter_all);
        btnOnlyMissing.setIconResource(onlyMissing ? R.drawable.ic_check : 0);
        btnAll.setIconResource(onlyMissing ? 0 : R.drawable.ic_check);
    }

    private void onFilterChosen(boolean onlyMissing) {
        // 화면을 그리면서 버튼을 맞출 때도 불리므로 실제로 바뀐 때만 맨 위로 올린다.
        if (viewModel.getOnlyMissing().getValue() == onlyMissing) return;
        viewModel.setOnlyMissing(onlyMissing);
        list.scrollToPosition(0);
    }

    @Override
    void refresh() {
        viewModel.refreshAssignments();
    }

    @Override
    public void onNoticeAction(AssignmentScreen.Action action) {
        run(action);
    }

    @Override
    public void onAssignmentClick(CourseAssignment item) {
        openFullScreen(AssignmentDetailFragment.newInstance(
                item.courseId(), item.assignment().id()));
    }

    @Override
    public void onSectionClick(long courseId) {
        viewModel.toggleCourseCollapsed(courseId);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        adapter = null;
        filterGroup = null;
        btnOnlyMissing = null;
        btnAll = null;
    }
}
