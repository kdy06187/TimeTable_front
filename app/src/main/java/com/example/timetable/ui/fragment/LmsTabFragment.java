package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.viewmodel.AssignmentScreen;
import com.example.timetable.viewmodel.Event;
import com.example.timetable.viewmodel.LmsTabFrame;
import com.example.timetable.viewmodel.LmsViewModel;

/** 과제 탭과 공지 탭이 함께 쓰는 부분: 위쪽 버튼, 가운데 문구, 연결 화면 열기와 연결 뒤 안내. */
abstract class LmsTabFragment extends Fragment {

    LmsViewModel viewModel;

    // 자식의 findViews가 자기 레이아웃에서 찾아 채운다.
    View refreshArea;
    View btnRefresh;
    View refreshProgress;
    View btnConnection;
    View centerArea;
    View centerProgress;
    TextView tvCenter;
    Button btnCenter;
    RecyclerView list;

    abstract void findViews(View view);

    /** 새로고침 버튼과 [다시 시도]. */
    abstract void refresh();

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity(),
                new LmsViewModel.Factory(requireContext())).get(LmsViewModel.class);
        findViews(view);
        btnRefresh.setOnClickListener(v -> refresh());
        btnConnection.setOnClickListener(v -> openFullScreen(new LmsConnectFragment()));
        viewModel.getConnectedEvent().observe(getViewLifecycleOwner(), this::onConnected);
    }

    void showFrame(LmsTabFrame frame) {
        setVisible(refreshArea, frame.refreshButtonVisible() || frame.refreshProgressVisible());
        setVisible(btnRefresh, frame.refreshButtonVisible());
        setVisible(refreshProgress, frame.refreshProgressVisible());
        setVisible(btnConnection, frame.connectButtonVisible());
        showCenter(frame);
        setVisible(list, frame.listVisible());
    }

    private void showCenter(LmsTabFrame frame) {
        AssignmentScreen.Action action = frame.centerAction();
        setVisible(centerArea, !frame.listVisible());
        setVisible(centerProgress, frame.centerProgressVisible());
        tvCenter.setText(frame.centerMessage());
        setVisible(tvCenter, frame.centerMessage() != null);
        btnCenter.setText(action.label());
        btnCenter.setOnClickListener(v -> run(action));
        setVisible(btnCenter, action != AssignmentScreen.Action.NONE);
    }

    static void setVisible(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    void run(AssignmentScreen.Action action) {
        switch (action) {
            case CONNECT:
            case RECONNECT:
                openFullScreen(new LmsConnectFragment());
                break;
            case REFRESH:
                refresh();
                break;
            case RELOAD_STATUS:
                viewModel.refreshStatus();
                break;
            default:
                break;
        }
    }

    void openFullScreen(Fragment screen) {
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
        refreshArea = null;
        btnRefresh = null;
        refreshProgress = null;
        btnConnection = null;
        centerArea = null;
        centerProgress = null;
        tvCenter = null;
        btnCenter = null;
        list = null;
        super.onDestroyView();
    }
}
