package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.example.timetable.R;
import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.Notice;
import com.example.timetable.lms.NoticeRules;
import com.example.timetable.ui.NoticeBodyText;
import com.example.timetable.utils.NoticeText;
import com.example.timetable.viewmodel.NoticesState;

/** 공지 하나를 읽는 전체 화면. 새로 받지 않고 이미 받은 자료를 보여 준다. */
public class NoticeDetailFragment extends LmsDetailFragment {

    private static final String ARG_COURSE_ID = "courseId";
    private static final String ARG_NOTICE_ID = "noticeId";

    private Notice shownNotice;

    public static NoticeDetailFragment newInstance(long courseId, long noticeId) {
        Bundle arguments = new Bundle();
        arguments.putLong(ARG_COURSE_ID, courseId);
        arguments.putLong(ARG_NOTICE_ID, noticeId);
        NoticeDetailFragment fragment = new NoticeDetailFragment();
        fragment.setArguments(arguments);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_notice_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        view.findViewById(R.id.btn_back_notice_detail).setOnClickListener(v -> close());
        keepAboveNavigationBar(view.findViewById(R.id.scroll_notice_detail));

        TextView body = view.findViewById(R.id.tv_notice_body);
        body.setMovementMethod(LinkMovementMethod.getInstance());
        ViewCompat.enableAccessibleClickableSpanSupport(body);
        viewModel.getNoticesState().observe(getViewLifecycleOwner(), this::render);
    }

    private void render(NoticesState state) {
        // 앱이 다시 만들어진 직후에는 저장된 자료를 아직 읽는 중일 수 있다.
        if (!state.loaded()) return;

        Bundle arguments = requireArguments();
        CourseNotice item = state.data() == null ? null : state.data().find(
                arguments.getLong(ARG_COURSE_ID), arguments.getLong(ARG_NOTICE_ID));
        if (item == null) {
            close();
        } else {
            show(requireView(), item);
        }
    }

    private void show(View view, CourseNotice item) {
        Notice notice = item.notice();
        // 받는 중 표시만 바뀐 것이면, 긴 본문을 다시 만들거나 읽던 초점을 옮기지 않는다.
        if (notice == shownNotice) return;
        shownNotice = notice;

        setText(view, R.id.tv_notice_detail_title, notice.title());
        setText(view, R.id.tv_notice_detail_course, item.courseName());
        setText(view, R.id.tv_notice_detail_posted,
                NoticeText.posted(notice.postedAt(), viewModel.now()));
        showBody(view, notice);
        view.findViewById(R.id.layout_notice_detail_content).setVisibility(View.VISIBLE);
    }

    private void showBody(View view, Notice notice) {
        NoticeRules.CleanedBody body =
                NoticeRules.clean(notice.messageHtml(), notice.hasAttachment());
        view.findViewById(R.id.layout_notice_lms_guide)
                .setVisibility(body.needsLms() ? View.VISIBLE : View.GONE);
        View openButton = view.findViewById(R.id.btn_notice_open_lms);
        openButton.setVisibility(notice.htmlUrl() == null ? View.GONE : View.VISIBLE);
        openButton.setOnClickListener(v -> openInBrowser(notice.htmlUrl()));

        int bulletGap = getResources().getDimensionPixelSize(R.dimen.space_s);
        CharSequence text = NoticeBodyText.of(body.html(), bulletGap, this::openInBrowser);
        TextView bodyView = view.findViewById(R.id.tv_notice_body);
        bodyView.setText(text.length() == 0 ? "내용이 없습니다" : text);
    }

    @Override
    public void onDestroyView() {
        shownNotice = null;
        super.onDestroyView();
    }
}
