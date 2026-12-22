package com.example.timetable.ui.fragment;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.ui.dialog.DeleteConfirmDialog;
import com.example.timetable.viewmodel.LmsViewModel;
import com.example.timetable.viewmodel.LmsViewModel.Work;

/** LMS 토큰을 넣어 연결하거나 연결을 해제하는 전체 화면. */
public class LmsConnectFragment extends Fragment {

    static final String TOKEN_MAY_REMAIN_NOTICE =
            "복사한 토큰이 남아 있을 수 있으니 다른 글자를 복사해 주세요.";
    private static final String KEYBOARD_HISTORY_NOTICE =
            "키보드의 복사 기록에 토큰이 남아 있으면 지워 주세요.";

    private enum ClipboardResult {
        NO_TOKEN,
        CLEARED,
        /** 확인할 수 없거나, 다른 글자와 섞여 있어 지우지 않음 */
        MAY_REMAIN
    }

    private LmsViewModel viewModel;

    private View progress;
    private TextView tvStatus;
    private View tokenField;
    private View formGuide;
    private EditText etToken;
    private TextView tvError;
    private TextView tvNotice;
    private Button btnConnect;
    private Button btnRetry;
    private Button btnDisconnect;
    private AlertDialog confirmDialog;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        // 토큰이 보이는 화면이라 캡처와 최근 앱 미리보기를 막는다. 창 전체에 걸리므로 나갈 때 끈다.
        requireActivity().getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        return inflater.inflate(R.layout.fragment_lms_connect, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity(),
                new LmsViewModel.Factory(requireContext())).get(LmsViewModel.class);
        // 화면 회전이 아니라 새로 연 것이면 지난번 문구를 지운다.
        if (savedInstanceState == null) viewModel.clearMessages();

        findViews(view);
        view.findViewById(R.id.btn_back_lms_connect).setOnClickListener(v -> goBack());
        btnConnect.setOnClickListener(v -> connect());
        btnRetry.setOnClickListener(v -> viewModel.refreshStatus());
        btnDisconnect.setOnClickListener(v -> confirmDisconnect());
        keepAboveKeyboard(view.findViewById(R.id.scroll_lms_connect));
        observeViewModel();
    }

    private void findViews(View view) {
        progress = view.findViewById(R.id.progress_lms_connect);
        tvStatus = view.findViewById(R.id.tv_lms_status);
        tokenField = view.findViewById(R.id.til_lms_token);
        formGuide = view.findViewById(R.id.layout_lms_form_guide);
        etToken = view.findViewById(R.id.et_lms_token);
        tvError = view.findViewById(R.id.tv_lms_error);
        tvNotice = view.findViewById(R.id.tv_lms_notice);
        btnConnect = view.findViewById(R.id.btn_lms_connect);
        btnRetry = view.findViewById(R.id.btn_lms_retry);
        btnDisconnect = view.findViewById(R.id.btn_lms_disconnect);
    }

    private void observeViewModel() {
        viewModel.getStatus().observe(getViewLifecycleOwner(), status -> render());
        viewModel.getWork().observe(getViewLifecycleOwner(), work -> render());
        viewModel.getDisconnectIncomplete().observe(getViewLifecycleOwner(), incomplete -> render());
        viewModel.getErrorMessage().observe(getViewLifecycleOwner(),
                message -> showTextOrHide(tvError, message));
        viewModel.getNotice().observe(getViewLifecycleOwner(),
                message -> showTextOrHide(tvNotice, message));
        viewModel.getConnectedEvent().observe(getViewLifecycleOwner(), event -> {
            if (event.getContentIfNotHandled() != null) onConnected();
        });
    }

    // ============================ 그리기 ============================

    private void render() {
        Status status = viewModel.getStatus().getValue();
        boolean working = viewModel.getWork().getValue() != Work.NONE;
        boolean checking = status == Status.CHECKING;
        boolean canEnterToken = status == Status.NOT_CONNECTED || status == Status.NEEDS_RECONNECT;
        boolean incomplete = Boolean.TRUE.equals(viewModel.getDisconnectIncomplete().getValue());
        boolean canDisconnect = !checking && (status != Status.NOT_CONNECTED || incomplete);

        // 자리를 비워 두어 진행 표시가 나타날 때 아래 버튼이 밀리지 않게 한다.
        progress.setVisibility(checking || working ? View.VISIBLE : View.INVISIBLE);
        showTextOrHide(tvStatus, statusText(status));
        setVisible(tokenField, canEnterToken);
        setVisible(formGuide, canEnterToken);
        setVisible(btnRetry, status == Status.STORAGE_ERROR);
        setVisible(btnDisconnect, canDisconnect);

        etToken.setEnabled(!working);
        btnConnect.setEnabled(!working);
        btnRetry.setEnabled(!working);
        btnDisconnect.setEnabled(!working);
    }

    @Nullable
    private static String statusText(Status status) {
        switch (status) {
            case CONNECTED:
                return "연결됨";
            case NEEDS_RECONNECT:
                return LmsError.Kind.TOKEN_EXPIRED.message();
            case STORAGE_ERROR:
                return LmsError.Kind.STORAGE.message();
            default:
                return null;
        }
    }

    private static void showTextOrHide(TextView textView, @Nullable String text) {
        textView.setText(text);
        setVisible(textView, text != null);
    }

    private static void setVisible(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    // ============================ 사용자 동작 ============================

    private void goBack() {
        FragmentManager fragmentManager = getParentFragmentManager();
        if (!fragmentManager.isStateSaved()) fragmentManager.popBackStack();
    }

    private void connect() {
        // 키보드가 토큰 칸 아래의 오류 문구를 가리지 않게 내린다.
        WindowCompat.getInsetsController(requireActivity().getWindow(), etToken)
                .hide(WindowInsetsCompat.Type.ime());
        viewModel.connect(etToken.getText().toString());
    }

    private void confirmDisconnect() {
        if (confirmDialog != null && confirmDialog.isShowing()) return;
        confirmDialog = DeleteConfirmDialog.show(requireContext(),
                "LMS 연결을 해제할까요?",
                "이 휴대폰에 저장한 토큰과 LMS 자료를 지웁니다. 자료함의 파일은 남습니다.",
                "연결 해제",
                this::disconnect);
    }

    private void disconnect() {
        // 창의 버튼을 누른 직후 화면이 사라지면 칸이 이미 없을 수 있다.
        if (etToken != null) etToken.setText(null);
        viewModel.disconnect();
    }

    // 확인하는 동안 입력 칸이 잠겨 있어, 남아 있는 글자가 방금 연결한 토큰이다.
    private void onConnected() {
        String token = etToken.getText().toString().trim();
        etToken.setText(null);
        switch (removeTokenFromClipboard(token)) {
            case CLEARED:
                viewModel.showNotice(KEYBOARD_HISTORY_NOTICE);
                break;
            case MAY_REMAIN:
                viewModel.showNotice(TOKEN_MAY_REMAIN_NOTICE);
                break;
            default:
                break;
        }
    }

    // ============================ 클립보드 ============================

    private ClipboardResult removeTokenFromClipboard(String token) {
        // 화면이 회전하면 입력이 사라져 비교할 수 없다. 클립보드 비우기는 API 28부터 된다.
        if (token.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return ClipboardResult.MAY_REMAIN;
        }

        ClipboardManager clipboard =
                (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        try {
            // 앱이 앞에 있지 않으면 내용이 있어도 null이 온다.
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null) return ClipboardResult.MAY_REMAIN;
            if (!containsToken(clip, token)) return ClipboardResult.NO_TOKEN;
            // 함께 복사한 다른 글자까지 지우지 않도록 토큰만 있을 때만 비운다.
            if (!isOnlyToken(clip, token)) return ClipboardResult.MAY_REMAIN;
            clipboard.clearPrimaryClip();
            return ClipboardResult.CLEARED;
        } catch (RuntimeException e) {
            return ClipboardResult.MAY_REMAIN;
        }
    }

    private static boolean containsToken(ClipData clip, String token) {
        for (int i = 0; i < clip.getItemCount(); i++) {
            CharSequence text = clip.getItemAt(i).getText();
            if (text != null && text.toString().contains(token)) return true;
        }
        return false;
    }

    private static boolean isOnlyToken(ClipData clip, String token) {
        if (clip.getItemCount() != 1) return false;
        CharSequence text = clip.getItemAt(0).getText();
        return text != null && text.toString().trim().equals(token);
    }

    // ============================ 화면 정리 ============================

    @Override
    public void onDestroyView() {
        requireActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (confirmDialog != null && confirmDialog.isShowing()) confirmDialog.dismiss();
        confirmDialog = null;
        progress = null;
        tvStatus = null;
        tokenField = null;
        formGuide = null;
        etToken = null;
        tvError = null;
        tvNotice = null;
        btnConnect = null;
        btnRetry = null;
        btnDisconnect = null;
        super.onDestroyView();
    }

    // 위·좌우는 Activity가 띄운다. 아래만 내비게이션 바와 키보드만큼 띄워 끝까지 스크롤되게 한다.
    private void keepAboveKeyboard(View scroll) {
        int basePaddingBottom = scroll.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (v, windowInsets) -> {
            int types = WindowInsetsCompat.Type.navigationBars() | WindowInsetsCompat.Type.ime();
            Insets insets = windowInsets.getInsets(types);
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(),
                    basePaddingBottom + insets.bottom);
            return windowInsets;
        });
    }
}
