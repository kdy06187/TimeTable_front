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
import com.example.timetable.lms.LmsModels.Attachment;
import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.Notice;
import com.example.timetable.lms.NoticeRules;
import com.example.timetable.utils.LibraryText;
import com.example.timetable.utils.NoticeText;
import com.example.timetable.viewmodel.AttachmentState;
import com.example.timetable.viewmodel.AttachmentViewModel;
import com.example.timetable.viewmodel.NoticesState;

import java.util.List;

/** 공지 하나를 읽는 전체 화면. 새로 받지 않고 이미 받은 자료를 보여 준다. */
public class NoticeDetailFragment extends LmsDetailFragment {

    private static final String ARG_COURSE_ID = "courseId";
    private static final String ARG_NOTICE_ID = "noticeId";

    private Notice shownNotice;
    private AttachmentViewModel attachmentViewModel;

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

        enableLinks(view.findViewById(R.id.tv_notice_body));

        // 화면을 돌리거나 나가도 받기가 이어지도록 Activity 범위로 둔다.
        attachmentViewModel = new ViewModelProvider(requireActivity(),
                new AttachmentViewModel.Factory(requireContext())).get(AttachmentViewModel.class);
        view.findViewById(R.id.btn_attachment_cancel)
                .setOnClickListener(v -> attachmentViewModel.cancel());
        viewModel.getNoticesState().observe(getViewLifecycleOwner(), this::render);
        attachmentViewModel.getState().observe(getViewLifecycleOwner(),
                state -> showReceiving(view, state));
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
        showAttachments(view, item);
        showReceiving(view, attachmentViewModel.getState().getValue());
        view.findViewById(R.id.layout_notice_detail_content).setVisibility(View.VISIBLE);
    }

    private void showBody(View view, Notice notice) {
        NoticeRules.CleanedBody body = NoticeRules.clean(
                notice.messageHtml(), NoticeRules.hasUnlistedAttachment(notice));
        view.findViewById(R.id.layout_notice_lms_guide)
                .setVisibility(body.needsLms() ? View.VISIBLE : View.GONE);
        View openButton = view.findViewById(R.id.btn_notice_open_lms);
        openButton.setVisibility(notice.htmlUrl() == null ? View.GONE : View.VISIBLE);
        openButton.setOnClickListener(v -> openInBrowser(notice.htmlUrl()));
        view.findViewById(R.id.btn_attachment_open_lms)
                .setOnClickListener(v -> openInBrowser(notice.htmlUrl()));

        CharSequence text = bodyText(body);
        TextView bodyView = view.findViewById(R.id.tv_notice_body);
        bodyView.setText(text.length() == 0 ? "내용이 없습니다" : text);
    }

    // ============================ 첨부 ============================

    private void showAttachments(View view, CourseNotice item) {
        List<Attachment> attachments = item.notice().attachments();
        view.findViewById(R.id.layout_notice_attachments)
                .setVisibility(attachments.isEmpty() ? View.GONE : View.VISIBLE);
        ViewGroup rows = view.findViewById(R.id.layout_attachment_rows);
        rows.removeAllViews();
        for (Attachment attachment : attachments) {
            View row = getLayoutInflater().inflate(R.layout.item_attachment, rows, false);
            String name = LibraryText.attachmentName(attachment);
            setText(row, R.id.tv_attachment_name, name);
            Long size = attachment.size();
            setText(row, R.id.tv_attachment_size, size == null ? null : LibraryText.size(size));
            row.findViewById(R.id.tv_attachment_size)
                    .setVisibility(size == null ? View.GONE : View.VISIBLE);

            View button = row.findViewById(R.id.btn_attachment_receive);
            button.setVisibility(attachment.url() == null ? View.GONE : View.VISIBLE);
            button.setContentDescription(name + " 받기");
            button.setOnClickListener(v -> attachmentViewModel.receive(item, attachment));
            rows.addView(row);
        }
    }

    private void showReceiving(View view, AttachmentState state) {
        if (shownNotice == null) return;
        ViewGroup rows = view.findViewById(R.id.layout_attachment_rows);
        for (int i = 0; i < rows.getChildCount(); i++) {
            rows.getChildAt(i).findViewById(R.id.btn_attachment_receive)
                    .setEnabled(!state.isReceiving());
        }

        long noticeId = shownNotice.id();
        view.findViewById(R.id.layout_attachment_progress)
                .setVisibility(state.isReceiving() ? View.VISIBLE : View.GONE);
        setText(view, R.id.tv_attachment_progress, state.progressText(noticeId));
        view.findViewById(R.id.btn_attachment_cancel).setEnabled(!state.isCancelling());

        String result = state.resultText(noticeId);
        setText(view, R.id.tv_attachment_result, result);
        view.findViewById(R.id.layout_attachment_result)
                .setVisibility(result == null ? View.GONE : View.VISIBLE);
        boolean canOpenLms = state.isLmsNeeded(noticeId) && shownNotice.htmlUrl() != null;
        view.findViewById(R.id.btn_attachment_open_lms)
                .setVisibility(canOpenLms ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroyView() {
        shownNotice = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        // 화면 회전으로 없어지는 것이면 다시 보여야 하므로 남긴다.
        if (isRemoving() && attachmentViewModel != null) attachmentViewModel.clearResult();
        super.onDestroy();
    }
}
