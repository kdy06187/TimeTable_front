package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.adapter.AssignmentAdapter;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.viewmodel.AssignmentScreen;
import com.example.timetable.viewmodel.Event;
import com.example.timetable.viewmodel.LmsViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;

/** 과제 탭. 무엇을 보일지는 AssignmentScreen이 정하고 여기서는 그리기만 한다. */
public class AssignmentListFragment extends Fragment implements AssignmentAdapter.Listener {

    private LmsViewModel viewModel;
    private AssignmentAdapter adapter;

    private View refreshArea;
    private View btnRefresh;
    private View refreshProgress;
    private View btnConnection;
    private MaterialButtonToggleGroup filterGroup;
    private MaterialButton btnOnlyMissing;
    private MaterialButton btnAll;
    private View centerArea;
    private View centerProgress;
    private TextView tvCenter;
    private Button btnCenter;
    private RecyclerView list;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_assignment_list, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity(),
                new LmsViewModel.Factory(requireContext())).get(LmsViewModel.class);

        findViews(view);
        adapter = new AssignmentAdapter(this);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        // 바뀐 줄을 새 뷰로 갈아 끼우는 애니메이션을 끄면 누른 제목 줄의 화면 읽기 초점이 남는다.
        list.setItemAnimator(null);
        btnRefresh.setOnClickListener(v -> viewModel.refreshAssignments());
        btnConnection.setOnClickListener(v -> openFullScreen(new LmsConnectFragment()));
        filterGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) onFilterChosen(checkedId == R.id.btn_filter_missing);
        });
        observeViewModel();
    }

    private void findViews(View view) {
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
        viewModel.getConnectedEvent().observe(getViewLifecycleOwner(), this::onConnected);
    }

    @Override
    public void onStart() {
        super.onStart();
        viewModel.refreshIfStale();
        // 자료가 그대로여도 뒤에 있던 동안 마감이 지났을 수 있어 다시 그린다.
        render();
    }

    // ============================ 그리기 ============================

    private void render() {
        long now = viewModel.now();
        boolean onlyMissing = viewModel.getOnlyMissing().getValue();
        AssignmentScreen screen = AssignmentScreen.of(
                viewModel.getStatus().getValue(), viewModel.getAssignments().getValue(),
                onlyMissing, viewModel.getDisconnectIncomplete().getValue(), now);

        setVisible(refreshArea,
                screen.refreshButtonVisible() || screen.refreshProgressVisible());
        setVisible(btnRefresh, screen.refreshButtonVisible());
        setVisible(refreshProgress, screen.refreshProgressVisible());
        setVisible(btnConnection, screen.connectButtonVisible());
        setVisible(filterGroup, screen.filterVisible());
        showFilter(onlyMissing);
        showCenter(screen);
        setVisible(list, screen.listVisible());
        adapter.show(screen, viewModel.getCollapsedCourseIds().getValue(), now);
    }

    private void showFilter(boolean onlyMissing) {
        filterGroup.check(onlyMissing ? R.id.btn_filter_missing : R.id.btn_filter_all);
        btnOnlyMissing.setIconResource(onlyMissing ? R.drawable.ic_check : 0);
        btnAll.setIconResource(onlyMissing ? 0 : R.drawable.ic_check);
    }

    private void showCenter(AssignmentScreen screen) {
        AssignmentScreen.Action action = screen.centerAction();
        setVisible(centerArea, !screen.listVisible());
        setVisible(centerProgress, screen.centerProgressVisible());
        tvCenter.setText(screen.centerMessage());
        setVisible(tvCenter, screen.centerMessage() != null);
        btnCenter.setText(action.label());
        btnCenter.setOnClickListener(v -> run(action));
        setVisible(btnCenter, action != AssignmentScreen.Action.NONE);
    }

    private static void setVisible(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    // ============================ 사용자 동작 ============================

    private void onFilterChosen(boolean onlyMissing) {
        // 화면을 그리면서 버튼을 맞출 때도 불리므로 실제로 바뀐 때만 맨 위로 올린다.
        if (viewModel.getOnlyMissing().getValue() == onlyMissing) return;
        viewModel.setOnlyMissing(onlyMissing);
        list.scrollToPosition(0);
    }

    private void run(AssignmentScreen.Action action) {
        switch (action) {
            case CONNECT:
            case RECONNECT:
                openFullScreen(new LmsConnectFragment());
                break;
            case REFRESH:
                viewModel.refreshAssignments();
                break;
            case RELOAD_STATUS:
                viewModel.refreshStatus();
                break;
            default:
                break;
        }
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

    private void openFullScreen(Fragment screen) {
        FragmentManager fragmentManager = requireActivity().getSupportFragmentManager();
        // 상태 저장 뒤에 화면을 바꾸면 예외가 나고, 연타하면 같은 화면이 두 겹 쌓인다.
        if (fragmentManager.isStateSaved()) return;
        if (fullScreenFragment() != null) return;
        fragmentManager.beginTransaction()
                .replace(R.id.full_screen_container, screen)
                .addToBackStack(null)
                .commit();
        // 바로 실행해 두어야 같은 순간의 두 번째 누름이 위 검사에 걸린다.
        fragmentManager.executePendingTransactions();
    }

    @Nullable
    private Fragment fullScreenFragment() {
        return requireActivity().getSupportFragmentManager()
                .findFragmentById(R.id.full_screen_container);
    }

    // 연결 화면을 나간 뒤에 연결되면 클립보드를 정리할 화면이 없으므로 여기서 안내한다.
    private void onConnected(Event<Boolean> event) {
        // 연결 화면이 떠 있으면 그 화면이 처리하도록 이벤트를 꺼내지 않는다.
        if (fullScreenFragment() instanceof LmsConnectFragment) return;
        if (event.getContentIfNotHandled() == null) return;
        ErrorSnackbar.show(requireView(), LmsConnectFragment.TOKEN_MAY_REMAIN_NOTICE,
                requireActivity().findViewById(R.id.bottom_navigation));
    }

    @Override
    public void onDestroyView() {
        list.setAdapter(null);
        adapter = null;
        refreshArea = null;
        btnRefresh = null;
        refreshProgress = null;
        btnConnection = null;
        filterGroup = null;
        btnOnlyMissing = null;
        btnAll = null;
        centerArea = null;
        centerProgress = null;
        tvCenter = null;
        btnCenter = null;
        list = null;
        super.onDestroyView();
    }
}
