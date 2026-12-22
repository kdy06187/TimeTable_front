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

import com.example.timetable.R;
import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.viewmodel.Event;
import com.example.timetable.viewmodel.LmsViewModel;

/** 과제 탭. 지금은 LMS 연결 상태를 알려 주고 연결 화면을 연다. */
public class AssignmentListFragment extends Fragment {

    private View progress;
    private TextView tvMessage;
    private Button btnConnection;
    private Button btnRetry;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_assignment_list, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        LmsViewModel viewModel = new ViewModelProvider(requireActivity(),
                new LmsViewModel.Factory(requireContext())).get(LmsViewModel.class);

        progress = view.findViewById(R.id.progress_assignment);
        tvMessage = view.findViewById(R.id.tv_assignment_message);
        btnConnection = view.findViewById(R.id.btn_assignment_connection);
        btnRetry = view.findViewById(R.id.btn_assignment_retry);

        btnConnection.setOnClickListener(v -> openConnectScreen());
        btnRetry.setOnClickListener(v -> viewModel.refreshStatus());
        viewModel.getStatus().observe(getViewLifecycleOwner(), this::render);
        viewModel.getConnectedEvent().observe(getViewLifecycleOwner(), this::onConnected);
    }

    // 연결 화면을 나간 뒤에 연결되면 클립보드를 정리할 화면이 없으므로 여기서 안내한다.
    private void onConnected(Event<Boolean> event) {
        // 연결 화면이 떠 있으면 그 화면이 처리하도록 이벤트를 꺼내지 않는다.
        if (isConnectScreenOpen()) return;
        if (event.getContentIfNotHandled() == null) return;
        ErrorSnackbar.show(requireView(), LmsConnectFragment.TOKEN_MAY_REMAIN_NOTICE,
                requireActivity().findViewById(R.id.bottom_navigation));
    }

    private boolean isConnectScreenOpen() {
        return requireActivity().getSupportFragmentManager()
                .findFragmentById(R.id.full_screen_container) instanceof LmsConnectFragment;
    }

    private void render(LmsRepository.Status status) {
        boolean checking = status == LmsRepository.Status.CHECKING;
        progress.setVisibility(checking ? View.VISIBLE : View.GONE);
        tvMessage.setVisibility(checking ? View.GONE : View.VISIBLE);
        btnConnection.setVisibility(checking ? View.GONE : View.VISIBLE);
        btnRetry.setVisibility(
                status == LmsRepository.Status.STORAGE_ERROR ? View.VISIBLE : View.GONE);

        switch (status) {
            case NOT_CONNECTED:
                showMessage("LMS를 연결하면 과제가 보입니다.", "LMS 연결");
                break;
            case NEEDS_RECONNECT:
                showMessage(LmsError.Kind.TOKEN_EXPIRED.message(), "다시 연결");
                break;
            case CONNECTED:
                showMessage("LMS에 연결되었습니다. 과제 목록은 준비 중입니다.", "연결 관리");
                break;
            case STORAGE_ERROR:
                showMessage(LmsError.Kind.STORAGE.message(), "연결 관리");
                break;
            default:
                break;
        }
    }

    private void showMessage(String message, String connectionLabel) {
        tvMessage.setText(message);
        btnConnection.setText(connectionLabel);
    }

    private void openConnectScreen() {
        FragmentManager fragmentManager = requireActivity().getSupportFragmentManager();
        // 상태 저장 뒤에 화면을 바꾸면 예외가 나고, 연타하면 같은 화면이 두 겹 쌓인다.
        if (fragmentManager.isStateSaved()) return;
        if (isConnectScreenOpen()) return;
        fragmentManager.beginTransaction()
                .replace(R.id.full_screen_container, new LmsConnectFragment())
                .addToBackStack(null)
                .commit();
        // 바로 실행해 두어야 같은 순간의 두 번째 누름이 위 검사에 걸린다.
        fragmentManager.executePendingTransactions();
    }

    @Override
    public void onDestroyView() {
        progress = null;
        tvMessage = null;
        btnConnection = null;
        btnRetry = null;
        super.onDestroyView();
    }
}
