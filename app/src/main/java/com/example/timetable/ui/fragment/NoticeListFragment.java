package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.timetable.R;
import com.example.timetable.adapter.NoticeAdapter;
import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.viewmodel.AssignmentScreen;
import com.example.timetable.viewmodel.NoticeScreen;

/** 공지 탭. 무엇을 보일지는 NoticeScreen이 정하고 여기서는 그리기만 한다. */
public class NoticeListFragment extends LmsTabFragment implements NoticeAdapter.Listener {

    private NoticeAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_notice_list, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        adapter = new NoticeAdapter(this);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        // 바뀐 줄을 새 뷰로 갈아 끼우는 애니메이션을 끄면 누른 제목 줄의 화면 읽기 초점이 남는다.
        list.setItemAnimator(null);

        // 여기서는 그리기만 한다. 받기까지 시키면 오류가 날 때마다 끝없이 다시 요청한다.
        viewModel.getStatus().observe(getViewLifecycleOwner(), status -> render());
        viewModel.getNoticesState().observe(getViewLifecycleOwner(), state -> render());
        viewModel.getDisconnectIncomplete().observe(getViewLifecycleOwner(), value -> render());
        viewModel.getCollapsedNoticeCourseIds()
                .observe(getViewLifecycleOwner(), adapter::showCollapsed);
    }

    @Override
    void findViews(View view) {
        refreshArea = view.findViewById(R.id.layout_notice_refresh);
        btnRefresh = view.findViewById(R.id.btn_notice_refresh);
        refreshProgress = view.findViewById(R.id.progress_notice_refresh);
        btnConnection = view.findViewById(R.id.btn_notice_connection);
        centerArea = view.findViewById(R.id.layout_notice_center);
        centerProgress = view.findViewById(R.id.progress_notice);
        tvCenter = view.findViewById(R.id.tv_notice_center);
        btnCenter = view.findViewById(R.id.btn_notice_center);
        list = view.findViewById(R.id.list_notice);
    }

    @Override
    public void onStart() {
        super.onStart();
        viewModel.refreshNoticesIfStale();
        // 자료가 그대로여도 뒤에 있던 동안 해가 바뀌면 날짜 표시가 달라진다.
        render();
    }

    private void render() {
        long now = viewModel.now();
        NoticeScreen screen = NoticeScreen.of(
                viewModel.getStatus().getValue(), viewModel.getNoticesState().getValue(),
                viewModel.getDisconnectIncomplete().getValue(), now);
        showFrame(screen.frame());
        adapter.show(screen, viewModel.getCollapsedNoticeCourseIds().getValue(), now);
    }

    @Override
    void refresh() {
        viewModel.refreshNotices();
    }

    @Override
    public void onMessageAction(AssignmentScreen.Action action) {
        run(action);
    }

    @Override
    public void onNoticeClick(CourseNotice item) {
        openFullScreen(NoticeDetailFragment.newInstance(item.courseId(), item.notice().id()));
    }

    @Override
    public void onSectionClick(long courseId) {
        viewModel.toggleNoticeCourseCollapsed(courseId);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        adapter = null;
    }
}
