package com.example.timetable.ui.fragment;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.adapter.LibraryAdapter;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryNames;
import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryTree;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.FolderPicker;
import com.example.timetable.ui.LibraryFileOpener;
import com.example.timetable.ui.dialog.DeleteConfirmDialog;
import com.example.timetable.ui.dialog.NameInputDialog;
import com.example.timetable.utils.AssignmentText;
import com.example.timetable.utils.LibraryFiles;
import com.example.timetable.utils.LibraryText;
import com.example.timetable.viewmodel.Event;
import com.example.timetable.viewmodel.LibraryScreen;
import com.example.timetable.viewmodel.LibraryViewModel;
import com.example.timetable.viewmodel.LmsViewModel;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** 자료함 전체 화면. 무엇을 보일지는 LibraryScreen이 정하고 여기서는 그리기와 창 띄우기만 한다. */
public class LibraryFragment extends Fragment implements LibraryAdapter.Listener {

    private static final String[] ALL_TYPES = {"*/*"};
    private static final String ARG_FOLDER_ID = "folderId";

    // 앱이 종료됐다가 돌아와도 결과를 받으려면 화면이 시작되기 전에 등록해야 한다.
    private final ActivityResultLauncher<String[]> filePicker =
            registerForActivityResult(new OpenFiles(), this::onFilesPicked);

    private LibraryViewModel viewModel;
    private LmsViewModel lmsViewModel;
    private LibraryFileOpener fileOpener;
    private LibraryAdapter adapter;
    private OnBackPressedCallback upCallback;
    private Dialog dialog;
    private List<LibraryNode> shownPath;
    private boolean closing;

    private TextView tvTitle;
    private View btnMore;
    private HorizontalScrollView pathScroll;
    private ViewGroup pathArea;
    private RecyclerView list;
    private View centerArea;
    private View centerProgress;
    private TextView tvCenter;
    private View btnRetry;
    private View foot;
    private View importArea;
    private TextView tvImport;
    private View btnImportCancel;
    private Button btnNewFolder;
    private Button btnAddFile;

    /** 첫 화면이 아니라 그 폴더부터 보인다. */
    public static LibraryFragment newInstance(String folderId) {
        Bundle arguments = new Bundle();
        arguments.putString(ARG_FOLDER_ID, folderId);
        LibraryFragment fragment = new LibraryFragment();
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 자료함을 나가도 넣기가 이어지도록 Activity 범위로 둔다.
        viewModel = new ViewModelProvider(requireActivity(),
                new LibraryViewModel.Factory(requireContext())).get(LibraryViewModel.class);
        lmsViewModel = new ViewModelProvider(requireActivity(),
                new LmsViewModel.Factory(requireContext())).get(LmsViewModel.class);
        // 화면 회전이 아니라 새로 연 것이면 지난번 폴더가 아니라 정해진 곳부터 보인다.
        if (savedInstanceState == null) {
            Bundle arguments = getArguments();
            viewModel.openFolder(arguments == null ? null : arguments.getString(ARG_FOLDER_ID));
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_library, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        findViews(view);
        fileOpener = new LibraryFileOpener(requireContext(), viewModel, this::showMessage);
        adapter = new LibraryAdapter(this);
        // 회전 뒤 목록을 다 읽기 전에 스크롤 위치를 되살리면 맨 위로 가 버린다.
        adapter.setStateRestorationPolicy(
                RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        list.setItemAnimator(null);

        view.findViewById(R.id.btn_library_back).setOnClickListener(v -> goBack());
        btnMore.setOnClickListener(v -> showStorageInfo());
        btnRetry.setOnClickListener(v -> viewModel.retry());
        btnNewFolder.setOnClickListener(v -> askNewFolder());
        btnAddFile.setOnClickListener(v -> addFile());
        btnImportCancel.setOnClickListener(v -> viewModel.cancelImport());
        LmsDetailFragment.keepAboveNavigationBar(foot);

        upCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                viewModel.goUp();
            }
        };
        requireActivity().getOnBackPressedDispatcher()
                .addCallback(getViewLifecycleOwner(), upCallback);
        observeViewModel();
    }

    private void findViews(View view) {
        tvTitle = view.findViewById(R.id.tv_library_title);
        btnMore = view.findViewById(R.id.btn_library_more);
        pathScroll = view.findViewById(R.id.scroll_library_path);
        pathArea = view.findViewById(R.id.layout_library_path);
        list = view.findViewById(R.id.list_library);
        centerArea = view.findViewById(R.id.layout_library_center);
        centerProgress = view.findViewById(R.id.progress_library);
        tvCenter = view.findViewById(R.id.tv_library_message);
        btnRetry = view.findViewById(R.id.btn_library_retry);
        foot = view.findViewById(R.id.layout_library_foot);
        importArea = view.findViewById(R.id.layout_library_import);
        tvImport = view.findViewById(R.id.tv_library_import);
        btnImportCancel = view.findViewById(R.id.btn_library_import_cancel);
        btnNewFolder = view.findViewById(R.id.btn_library_new_folder);
        btnAddFile = view.findViewById(R.id.btn_library_add_file);
    }

    private void observeViewModel() {
        viewModel.getState().observe(getViewLifecycleOwner(), state -> render());
        viewModel.getFolderId().observe(getViewLifecycleOwner(), folderId -> render());
        // 과제 이름과 "LMS 학습 목록" 줄은 LMS 쪽 자료에 따라 달라진다.
        lmsViewModel.getStatus().observe(getViewLifecycleOwner(), status -> render());
        lmsViewModel.getAssignments().observe(getViewLifecycleOwner(), state -> render());
        lmsViewModel.getDisconnectIncomplete()
                .observe(getViewLifecycleOwner(), incomplete -> render());
        viewModel.getImportProgress().observe(getViewLifecycleOwner(), this::showImport);
        viewModel.getMessage().observe(getViewLifecycleOwner(), this::showMessage);
        viewModel.getDeleteAgain().observe(getViewLifecycleOwner(), event -> {
            String nodeId = event.getContentIfNotHandled();
            LibraryNode node = nodeId == null ? null : viewModel.find(nodeId);
            if (node != null) askDelete(node, Reason.COUNT_CHANGED.message() + "\n\n");
        });
    }

    // ============================ 그리기 ============================

    private void render() {
        LibraryScreen screen = viewModel.screen(lmsViewModel.libraryLinks());
        upCallback.setEnabled(!screen.path().isEmpty());
        showTitle(screen.title());
        LmsTabFragment.setVisible(btnMore, screen.listVisible());
        LmsTabFragment.setVisible(pathScroll, screen.listVisible());

        LmsTabFragment.setVisible(list, screen.listVisible());
        LmsTabFragment.setVisible(centerArea, !screen.listVisible());
        LmsTabFragment.setVisible(centerProgress, screen.progressVisible());
        tvCenter.setText(screen.centerMessage());
        LmsTabFragment.setVisible(tvCenter, screen.centerMessage() != null);
        LmsTabFragment.setVisible(btnRetry, screen.retryVisible());

        LmsTabFragment.setVisible(foot, screen.listVisible());
        LmsTabFragment.setVisible(btnNewFolder, screen.canAddFolder());
        if (screen.listVisible()) showFolder(screen);
    }

    private void showTitle(String title) {
        if (title.contentEquals(tvTitle.getText())) return;
        tvTitle.setText(title);
        // 화면 읽기가 폴더가 바뀐 것을 알린다.
        ViewCompat.setAccessibilityPaneTitle(requireView(), title);
    }

    private void showFolder(LibraryScreen screen) {
        adapter.show(screen.lines());
        if (screen.path().equals(shownPath)) return;
        boolean movedToOtherFolder = shownPath != null
                && !Objects.equals(lastId(shownPath), lastId(screen.path()));
        if (movedToOtherFolder) list.scrollToPosition(0);
        shownPath = screen.path();
        showPath();
    }

    @Nullable
    private static String lastId(List<LibraryNode> path) {
        return path.isEmpty() ? null : path.get(path.size() - 1).id();
    }

    private void showPath() {
        pathArea.removeAllViews();
        addPathButton(LibraryScreen.TITLE, null, shownPath.isEmpty());
        for (int i = 0; i < shownPath.size(); i++) {
            LibraryNode folder = shownPath.get(i);
            addPathButton(folder.name(), folder.id(), i == shownPath.size() - 1);
        }
        // 새 버튼들의 폭이 정해진 뒤에야 끝으로 밀 수 있다.
        HorizontalScrollView scroll = pathScroll;
        ViewGroup area = pathArea;
        scroll.post(() -> scroll.scrollTo(area.getWidth(), 0));
    }

    private void addPathButton(String name, @Nullable String folderId, boolean current) {
        TextView button = (TextView) getLayoutInflater()
                .inflate(R.layout.item_library_path, pathArea, false);
        button.setText(name);
        if (folderId != null) {
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    R.drawable.ic_chevron_right, 0, 0, 0);
        }
        if (current) {
            button.setTypeface(button.getTypeface(), Typeface.BOLD);
            button.setTextColor(MaterialColors.getColor(button,
                    com.google.android.material.R.attr.colorOnSurface));
            ViewCompat.setStateDescription(button, "지금 폴더");
        } else {
            button.setOnClickListener(v -> viewModel.openFolder(folderId));
        }
        pathArea.addView(button);
    }

    private void showImport(@Nullable LibraryViewModel.ImportProgress progress) {
        LmsTabFragment.setVisible(importArea, progress != null);
        btnAddFile.setEnabled(progress == null);
        if (progress == null) return;
        tvImport.setText(progress.text());
        btnImportCancel.setEnabled(!progress.cancelling());
    }

    private void showMessage(Event<String> event) {
        String text = event.getContentIfNotHandled();
        if (text != null) showMessage(text);
    }

    private void showMessage(String text) {
        ErrorSnackbar.show(requireView(), text, foot.isShown() ? foot : null);
    }

    // ============================ 폴더 이동 ============================

    private void goBack() {
        // 기억한 폴더가 없어졌거나 읽기 오류이면 폴더가 아닌 화면이 보이므로, 보이는 것을 기준으로 한다.
        if (!viewModel.screen().path().isEmpty()) {
            viewModel.goUp();
            return;
        }
        FragmentManager fragmentManager = getParentFragmentManager();
        // 연타하면 아래에 있는 화면까지 닫을 수 있다.
        if (closing || fragmentManager.isStateSaved()) return;
        closing = true;
        fragmentManager.popBackStack();
    }

    @Override
    public void onOpen(LibraryNode node) {
        if (node.isFile()) {
            if (!isDialogShowing()) fileOpener.open(node);
        } else {
            viewModel.openFolder(node.id());
        }
    }

    @Override
    public void onOpenModules() {
        LibraryNode folder = viewModel.find(viewModel.getFolderId().getValue());
        if (folder == null || folder.lmsId() == null) return;
        FullScreen.openOver(this, LmsModulesFragment.newInstance(folder.lmsId()));
    }

    @Override
    public void onReportConfirmed() {
        viewModel.dismissReport();
    }

    // ============================ 파일 넣기 ============================

    private void addFile() {
        LibraryNode folder = viewModel.find(viewModel.getFolderId().getValue());
        if (folder != null && folder.canHold()) {
            chooseFiles(folder.id());
            return;
        }
        LibraryTree tree = viewModel.tree();
        if (tree == null || isDialogShowing()) return;
        dialog = FolderPicker.showForImport(requireContext(), tree, this::chooseFiles);
    }

    private void chooseFiles(String folderId) {
        viewModel.chooseImportFolder(folderId);
        try {
            filePicker.launch(ALL_TYPES);
        } catch (ActivityNotFoundException e) {
            showMessage("파일을 고를 수 있는 앱이 없습니다.");
        }
    }

    private void onFilesPicked(List<Uri> uris) {
        List<FileSource> sources = new ArrayList<>();
        for (Uri uri : uris) sources.add(LibraryFiles.sourceOf(requireContext(), uri));
        viewModel.importFiles(sources);
    }

    /** 내용을 바로 읽을 수 없는 온라인 문서는 고르지 못하게 한다. */
    private static final class OpenFiles extends ActivityResultContracts.OpenMultipleDocuments {
        @NonNull
        @Override
        public Intent createIntent(@NonNull Context context, @NonNull String[] input) {
            return super.createIntent(context, input).addCategory(Intent.CATEGORY_OPENABLE);
        }
    }

    // ============================ 폴더와 파일 바꾸기 ============================

    private void askNewFolder() {
        String parentId = viewModel.getFolderId().getValue();
        if (isDialogShowing()) return;
        dialog = NameInputDialog.show(requireContext(), "새 폴더", "", "",
                name -> viewModel.createFolder(parentId, name));
    }

    @Override
    public void onMore(LibraryNode node) {
        if (isDialogShowing()) return;
        View content = getLayoutInflater().inflate(R.layout.bottom_sheet_library_item, null);
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        sheet.setContentView(content);
        ((TextView) content.findViewById(R.id.tv_library_item_name)).setText(node.name());

        // 손상된 파일은 삭제만 할 수 있다.
        boolean usable = !viewModel.getState().getValue().isDamaged(node);
        setAction(sheet, R.id.btn_library_item_open, usable, () -> onOpen(node));
        setAction(sheet, R.id.btn_library_item_share, usable && node.isFile(),
                () -> fileOpener.share(node));
        List<CourseAssignment> tasks = tasksFor(node);
        setAction(sheet, R.id.btn_library_item_link,
                usable && (!tasks.isEmpty() || node.taskId() != null), () -> askTask(node, tasks));
        setAction(sheet, R.id.btn_library_item_rename, usable, () -> askRename(node));
        setAction(sheet, R.id.btn_library_item_move, usable, () -> askMove(node));
        setAction(sheet, R.id.btn_library_item_delete, true, () -> askDelete(node, ""));

        // 가로 모드에서는 반만 열려 아래 항목이 가려지므로 처음부터 다 펼친다.
        sheet.getBehavior().setSkipCollapsed(true);
        sheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        sheet.show();
        dialog = sheet;
    }

    private static void setAction(BottomSheetDialog sheet, int buttonId, boolean visible,
                                  Runnable action) {
        View button = Objects.requireNonNull(sheet.findViewById(buttonId));
        LmsTabFragment.setVisible(button, visible);
        button.setOnClickListener(v -> {
            sheet.dismiss();
            action.run();
        });
    }

    /** 연결할 수 있는 과제. 파일이 아니거나 과목 폴더 밖에 있으면 비어 있다. */
    private List<CourseAssignment> tasksFor(LibraryNode node) {
        LibraryTree tree = viewModel.tree();
        LibraryNode course = tree == null || !node.isFile() ? null : tree.courseOf(node.id());
        return course == null ? Collections.emptyList()
                : lmsViewModel.libraryLinks().tasksOf(course.lmsId());
    }

    private void askTask(LibraryNode node, List<CourseAssignment> tasks) {
        if (isDialogShowing()) return;
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("과제에 연결")
                .setNegativeButton("취소", null);
        if (node.taskId() != null) {
            builder.setNeutralButton("연결 풀기", (d, which) -> viewModel.unlinkTask(node.id()));
        }
        if (tasks.isEmpty()) {
            builder.setMessage("과제 목록이 없어 연결을 풀 수만 있습니다.");
        } else {
            String[] names = new String[tasks.size()];
            int linked = -1;
            for (int i = 0; i < names.length; i++) {
                Assignment task = tasks.get(i).assignment();
                names[i] = AssignmentText.choice(task, lmsViewModel.now());
                if (node.taskId() != null && node.taskId() == task.id()) linked = i;
            }
            builder.setSingleChoiceItems(names, linked, (d, which) -> {
                viewModel.linkTask(node.id(), tasks.get(which));
                d.dismiss();
            });
        }
        dialog = builder.show();
    }

    private void askRename(LibraryNode node) {
        if (isDialogShowing()) return;
        String extension = node.isFile() ? LibraryNames.extensionOf(node.name()) : "";
        String current = node.isFile() ? LibraryNames.withoutExtension(node.name()) : node.name();
        dialog = NameInputDialog.show(requireContext(), "이름 바꾸기", current, extension,
                name -> viewModel.rename(node.id(), name));
    }

    private void askMove(LibraryNode node) {
        LibraryTree tree = viewModel.tree();
        if (tree == null || isDialogShowing()) return;
        dialog = FolderPicker.showForMove(requireContext(), tree, node,
                targetId -> viewModel.move(node.id(), targetId));
    }

    /** @param notice 질문 앞에 붙일 안내. 없으면 빈 글자 */
    private void askDelete(LibraryNode node, String notice) {
        LibraryTree tree = viewModel.tree();
        if (tree == null || isDialogShowing()) return;
        int count = tree.countInside(Collections.singleton(node.id()));
        dialog = DeleteConfirmDialog.show(requireContext(), "삭제할까요?",
                notice + LibraryText.deleteQuestion(node, count),
                () -> viewModel.delete(node.id(), count));
    }

    private void showStorageInfo() {
        LibraryTree tree = viewModel.tree();
        if (tree == null || isDialogShowing()) return;
        dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(LibraryScreen.TITLE)
                .setMessage("쓰는 용량 " + LibraryText.size(tree.totalSize())
                        + "\n\n" + LibraryText.ONLY_ON_THIS_PHONE)
                .setPositiveButton("확인", null)
                .show();
    }

    private boolean isDialogShowing() {
        return (dialog != null && dialog.isShowing()) || fileOpener.isDialogShowing();
    }

    @Override
    public void onDestroyView() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
        fileOpener.dismissDialog();
        fileOpener = null;
        list.setAdapter(null);
        adapter = null;
        upCallback = null;
        shownPath = null;
        tvTitle = null;
        btnMore = null;
        pathScroll = null;
        pathArea = null;
        list = null;
        centerArea = null;
        centerProgress = null;
        tvCenter = null;
        btnRetry = null;
        foot = null;
        importArea = null;
        tvImport = null;
        btnImportCancel = null;
        btnNewFolder = null;
        btnAddFile = null;
        super.onDestroyView();
    }
}
