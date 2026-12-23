package com.example.timetable.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.timetable.R;
import com.example.timetable.lms.LmsModels.Module;
import com.example.timetable.viewmodel.ModulesScreen;

import java.util.List;

/** 한 과목의 LMS 학습 목록을 보는 전체 화면. 내용은 브라우저에서 연다. */
public class LmsModulesFragment extends LmsDetailFragment {

    private static final String ARG_COURSE_ID = "courseId";

    private List<Module> shownModules;

    public static LmsModulesFragment newInstance(long courseId) {
        Bundle arguments = new Bundle();
        arguments.putLong(ARG_COURSE_ID, courseId);
        LmsModulesFragment fragment = new LmsModulesFragment();
        fragment.setArguments(arguments);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_lms_modules, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        view.findViewById(R.id.btn_back_modules).setOnClickListener(v -> close());
        view.findViewById(R.id.btn_modules_retry)
                .setOnClickListener(v -> viewModel.refreshModules());
        view.findViewById(R.id.btn_modules_notice_retry)
                .setOnClickListener(v -> viewModel.refreshModules());
        keepAboveNavigationBar(view.findViewById(R.id.scroll_modules));

        // 구독하기 전에 열어야 지난번에 본 다른 과목의 목록이 잠깐 보이지 않는다.
        viewModel.openModules(requireArguments().getLong(ARG_COURSE_ID));
        viewModel.getModules().observe(getViewLifecycleOwner(), state -> render(view));
        viewModel.getStatus().observe(getViewLifecycleOwner(), status -> render(view));
    }

    private void render(View view) {
        ModulesScreen screen = ModulesScreen.of(viewModel.getStatus().getValue(),
                viewModel.getModules().getValue(), viewModel.now());

        show(view, R.id.layout_modules_center, !screen.listVisible());
        show(view, R.id.progress_modules, screen.progressVisible());
        showText(view, R.id.tv_modules_message, screen.centerMessage());
        show(view, R.id.btn_modules_retry, screen.retryVisible());

        show(view, R.id.scroll_modules, screen.listVisible());
        show(view, R.id.layout_modules_notice, screen.noticeMessage() != null);
        setText(view, R.id.tv_modules_notice, screen.noticeMessage());
        show(view, R.id.btn_modules_notice_retry, screen.retryVisible());
        show(view, R.id.tv_modules_empty, screen.emptyVisible());
        showText(view, R.id.tv_modules_received, screen.receivedText());
        showModules(view, screen.modules());
    }

    private void showModules(View view, List<Module> modules) {
        // 받는 중 표시만 바뀐 것이면 줄을 다시 만들지 않아 읽던 초점이 유지된다.
        if (modules == shownModules) return;
        shownModules = modules;
        ViewGroup rows = view.findViewById(R.id.layout_modules_rows);
        rows.removeAllViews();
        for (Module module : modules) {
            View row = getLayoutInflater().inflate(R.layout.item_lms_module, rows, false);
            ((TextView) row.findViewById(R.id.tv_module_name)).setText(module.name());
            row.setContentDescription(module.name() + ", LMS에서 열기");
            row.setOnClickListener(v -> openInBrowser(viewModel.modulesPageUrl(
                    requireArguments().getLong(ARG_COURSE_ID))));
            rows.addView(row);
        }
    }

    private static void show(View view, int id, boolean visible) {
        LmsTabFragment.setVisible(view.findViewById(id), visible);
    }

    private static void showText(View view, int id, @Nullable String text) {
        setText(view, id, text);
        show(view, id, text != null);
    }

    @Override
    public void onDestroyView() {
        shownModules = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        // 화면 회전으로 없어지는 것이면 받은 목록과 오류 안내를 그대로 이어 쓴다.
        if (isRemoving() && viewModel != null) viewModel.closeModules();
        super.onDestroy();
    }
}
