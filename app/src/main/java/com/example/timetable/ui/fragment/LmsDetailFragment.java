package com.example.timetable.ui.fragment;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.lms.NoticeRules;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.NoticeBodyText;
import com.example.timetable.viewmodel.LmsViewModel;

/** 과제 상세, 공지 내용, 학습 목록이 함께 쓰는 부분: 닫기, 브라우저로 열기, 본문 글자, 아래 여백. */
abstract class LmsDetailFragment extends Fragment {

    LmsViewModel viewModel;
    private boolean closing;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity(),
                new LmsViewModel.Factory(requireContext())).get(LmsViewModel.class);
    }

    static void setText(View view, int id, @Nullable String text) {
        ((TextView) view.findViewById(id)).setText(text);
    }

    /** 본문의 링크를 손가락과 화면 읽기로 모두 누를 수 있게 한다. */
    static void enableLinks(TextView body) {
        body.setMovementMethod(LinkMovementMethod.getInstance());
        ViewCompat.enableAccessibleClickableSpanSupport(body);
    }

    CharSequence bodyText(NoticeRules.CleanedBody body) {
        int bulletGap = getResources().getDimensionPixelSize(R.dimen.space_s);
        return NoticeBodyText.of(body.html(), bulletGap, this::openInBrowser);
    }

    // 토큰은 붙이지 않는다. 로그인은 브라우저에서 따로 한다.
    void openInBrowser(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            ErrorSnackbar.show(requireView(), "페이지를 열 수 있는 앱이 없습니다.", null);
        }
    }

    void close() {
        FragmentManager fragmentManager = getParentFragmentManager();
        // 닫히기 전에 자료가 또 바뀌면 두 번 불려, 아래에 있는 화면까지 닫을 수 있다.
        if (closing || fragmentManager.isStateSaved()) return;
        closing = true;
        fragmentManager.popBackStack();
    }

    // 위·좌우는 Activity가 띄운다. 아래만 내비게이션 바만큼 띄워 끝까지 스크롤되게 한다.
    static void keepAboveNavigationBar(View scroll) {
        int basePaddingBottom = scroll.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars());
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(),
                    basePaddingBottom + insets.bottom);
            return windowInsets;
        });
    }
}
