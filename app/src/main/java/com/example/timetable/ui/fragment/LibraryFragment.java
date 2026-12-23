package com.example.timetable.ui.fragment;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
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
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.adapter.LibraryAdapter;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryNames;
import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryTree;
import com.example.timetable.library.LibraryTree.Sort;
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
import com.example.timetable.utils.LibraryViewOptions;
import com.example.timetable.viewmodel.Event;
import com.example.timetable.viewmodel.LibraryPicking;
import com.example.timetable.viewmodel.LibraryScreen;
import com.example.timetable.viewmodel.LibraryViewModel;
import com.example.timetable.viewmodel.LmsViewModel;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Collection;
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
    private GridLayoutManager layoutManager;
    private LibraryPickBar pickBar;
    private OnBackPressedCallback backCallback;
    private Dialog dialog;
    private List<LibraryNode> shownPath;
    private boolean closing;

    private ImageButton btnBack;
    private TextView tvTitle;
    private ImageButton btnLayout;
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
    private View addArea;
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
        layoutManager = newLayoutManager(adapter);
        list.setLayoutManager(layoutManager);
        list.setAdapter(adapter);
        list.setItemAnimator(null);

        btnBack.setOnClickListener(v -> goBack());
        btnLayout.setOnClickListener(v -> viewModel.switchLayout());
        btnMore.setOnClickListener(v -> showMoreMenu());
        btnRetry.setOnClickListener(v -> viewModel.retry());
        btnNewFolder.setOnClickListener(v -> askNewFolder());
        btnAddFile.setOnClickListener(v -> addFile());
        btnImportCancel.setOnClickListener(v -> viewModel.cancelImport());
        pickBar = new LibraryPickBar(view, () -> askMove(viewModel.pickedNodes()),
                this::sharePicked, () -> askDelete(viewModel.pickedNodes(), ""));
        LmsDetailFragment.keepAboveNavigationBar(foot);

        backCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                stepBack();
            }
        };
        requireActivity().getOnBackPressedDispatcher()
                .addCallback(getViewLifecycleOwner(), backCallback);
        observeViewModel();
    }

    /** 목록 보기는 열이 하나인 격자로 다룬다. 보기를 바꿔도 보던 자리가 유지된다. */
    private GridLayoutManager newLayoutManager(LibraryAdapter lines) {
        GridLayoutManager manager = new GridLayoutManager(requireContext(), 1);
        manager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return lines.isFullWidth(position) ? manager.getSpanCount() : 1;
            }
        });
        return manager;
    }

    private void findViews(View view) {
        btnBack = view.findViewById(R.id.btn_library_back);
        btnLayout = view.findViewById(R.id.btn_library_layout);
        addArea = view.findViewById(R.id.layout_library_add);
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
        viewModel.getViewOptions().observe(getViewLifecycleOwner(), options -> render());
        viewModel.getPickedIds().observe(getViewLifecycleOwner(), pickedIds -> render());
        viewModel.getSavingPicked().observe(getViewLifecycleOwner(), saving -> render());
        // 과제 이름과 "LMS 학습 목록" 줄은 LMS 쪽 자료에 따라 달라진다.
        lmsViewModel.getStatus().observe(getViewLifecycleOwner(), status -> render());
        lmsViewModel.getAssignments().observe(getViewLifecycleOwner(), state -> render());
        lmsViewModel.getDisconnectIncomplete()
                .observe(getViewLifecycleOwner(), incomplete -> render());
        viewModel.getImportProgress().observe(getViewLifecycleOwner(), this::showImport);
        viewModel.getMessage().observe(getViewLifecycleOwner(), this::showMessage);
        viewModel.getDeleteAgain().observe(getViewLifecycleOwner(), event -> {
            Collection<String> nodeIds = event.getContentIfNotHandled();
            if (nodeIds != null) askDeleteAgain(findAll(nodeIds));
        });
    }

    private List<LibraryNode> findAll(Collection<String> nodeIds) {
        List<LibraryNode> nodes = new ArrayList<>();
        for (String nodeId : nodeIds) {
            LibraryNode node = viewModel.find(nodeId);
            if (node != null) nodes.add(node);
        }
        return nodes;
    }

    // ============================ 그리기 ============================

    private void render() {
        LibraryScreen screen = viewModel.screen(lmsViewModel.libraryLinks());
        boolean picking = screen.picking() != null;
        backCallback.setEnabled(picking || !screen.path().isEmpty());
        showTitle(screen.title(), screen.picking());
        LmsTabFragment.setVisible(btnLayout, screen.listVisible() && !picking);
        LmsTabFragment.setVisible(btnMore, screen.listVisible() && !picking);
        LmsTabFragment.setVisible(pathScroll, screen.listVisible());

        LmsTabFragment.setVisible(list, screen.listVisible());
        LmsTabFragment.setVisible(centerArea, !screen.listVisible());
        LmsTabFragment.setVisible(centerProgress, screen.progressVisible());
        tvCenter.setText(screen.centerMessage());
        LmsTabFragment.setVisible(tvCenter, screen.centerMessage() != null);
        LmsTabFragment.setVisible(btnRetry, screen.retryVisible());

        LmsTabFragment.setVisible(foot, screen.listVisible());
        LmsTabFragment.setVisible(addArea, !picking);
        LmsTabFragment.setVisible(btnNewFolder, screen.canAddFolder());
        pickBar.show(screen.picking());
        if (screen.listVisible()) showFolder(screen);
    }

    /** @param picking 고르는 중이 아니면 null */
    private void showTitle(String folderTitle, @Nullable LibraryPicking picking) {
        btnBack.setImageResource(picking == null ? R.drawable.ic_chevron_left : R.drawable.ic_close);
        btnBack.setContentDescription(picking == null ? "뒤로" : "고르기 끝내기");
        // 폴더 이름은 아래의 화면 이름으로 이미 읽으므로 고른 개수만 바뀔 때마다 읽는다.
        tvTitle.setAccessibilityLiveRegion(picking == null
                ? View.ACCESSIBILITY_LIVE_REGION_NONE : View.ACCESSIBILITY_LIVE_REGION_POLITE);
        setTextIfChanged(tvTitle, picking == null ? folderTitle : picking.title());
        // 화면 읽기가 폴더가 바뀐 것을 알린다.
        if (!TextUtils.equals(folderTitle, ViewCompat.getAccessibilityPaneTitle(requireView()))) {
            ViewCompat.setAccessibilityPaneTitle(requireView(), folderTitle);
        }
    }

    /** 같은 글자를 다시 넣어도 화면 읽기가 또 읽는 일을 막는다. */
    static void setTextIfChanged(TextView view, @Nullable String text) {
        if (!TextUtils.equals(text == null ? "" : text, view.getText())) view.setText(text);
    }

    private void showFolder(LibraryScreen screen) {
        showLines(screen);
        if (screen.path().equals(shownPath)) return;
        boolean movedToOtherFolder = shownPath != null
                && !Objects.equals(lastId(shownPath), lastId(screen.path()));
        if (movedToOtherFolder) list.scrollToPosition(0);
        shownPath = screen.path();
        showPath();
    }

    private void showLines(LibraryScreen screen) {
        boolean grid = screen.isGrid();
        // 회전 직후에는 되살릴 스크롤 위치를 덮지 않도록, 이미 그려진 목록일 때만 본다.
        boolean wasAtTop = list.getChildCount() > 0 && !list.canScrollVertically(-1);
        adapter.show(screen.lines(), grid);
        layoutManager.setSpanCount(grid ? gridColumns() : 1);
        // 맨 위에 새로 생긴 줄이 화면 밖에 숨지 않게 한다.
        if (wasAtTop) list.scrollToPosition(0);

        btnLayout.setImageResource(grid ? R.drawable.ic_view_list : R.drawable.ic_view_grid);
        btnLayout.setContentDescription(grid ? "목록으로 보기" : "아이콘으로 보기");
    }

    private int gridColumns() {
        Configuration configuration = getResources().getConfiguration();
        return LibraryViewOptions.gridColumns(
                configuration.screenWidthDp, configuration.fontScale);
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

    /** 고르기를 끝내거나 위 폴더로 간다. 둘 다 할 수 없으면 false. */
    private boolean stepBack() {
        // 기억한 폴더가 없어졌거나 읽기 오류이면 폴더가 아닌 화면이 보이므로, 보이는 것을 기준으로 한다.
        LibraryScreen screen = viewModel.screen();
        if (screen.picking() != null) {
            viewModel.endPicking();
            return true;
        }
        if (screen.path().isEmpty()) return false;
        viewModel.goUp();
        return true;
    }

    private void goBack() {
        if (stepBack()) return;
        FragmentManager fragmentManager = getParentFragmentManager();
        // 연타하면 아래에 있는 화면까지 닫을 수 있다.
        if (closing || fragmentManager.isStateSaved()) return;
        closing = true;
        fragmentManager.popBackStack();
    }

    @Override
    public void onOpen(LibraryNode node) {
        if (viewModel.isPicking() && node.isEditable()) {
            viewModel.togglePicked(node.id());
        } else if (node.isFile()) {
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

    // ============================ 정렬과 고르기 ============================

    @Override
    public void onChooseSort() {
        if (isDialogShowing()) return;
        Sort[] sorts = Sort.values();
        String[] names = new String[sorts.length];
        for (int i = 0; i < sorts.length; i++) names[i] = LibraryText.sortName(sorts[i]);
        int current = viewModel.getViewOptions().getValue().sort().ordinal();
        dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("정렬")
                .setSingleChoiceItems(names, current, (d, which) -> {
                    viewModel.sortBy(sorts[which]);
                    d.dismiss();
                })
                .setNegativeButton("취소", null)
                .show();
    }

    @Override
    public void onStartPicking(LibraryNode node) {
        if (!isDialogShowing()) viewModel.startPicking(node.id());
    }

    private void sharePicked() {
        if (isDialogShowing()) return;
        if (fileOpener.share(viewModel.pickedNodes())) viewModel.endPicking();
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
                () -> fileOpener.share(Collections.singletonList(node)));
        List<CourseAssignment> tasks = tasksFor(node);
        setAction(sheet, R.id.btn_library_item_link,
                usable && (!tasks.isEmpty() || node.taskId() != null), () -> askTask(node, tasks));
        setAction(sheet, R.id.btn_library_item_rename, usable, () -> askRename(node));
        setAction(sheet, R.id.btn_library_item_move, usable,
                () -> askMove(Collections.singletonList(node)));
        setAction(sheet, R.id.btn_library_item_delete, true,
                () -> askDelete(Collections.singletonList(node), ""));
        showSheet(sheet);
    }

    private void showSheet(BottomSheetDialog sheet) {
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

    /** @param nodes 같은 폴더에 든 항목들 */
    private void askMove(List<LibraryNode> nodes) {
        LibraryTree tree = viewModel.tree();
        if (tree == null || nodes.isEmpty() || isDialogShowing()) return;
        List<String> nodeIds = idsOf(nodes);
        dialog = FolderPicker.showForMove(requireContext(), tree, nodeIds,
                nodes.get(0).parentId(), targetId -> viewModel.move(nodeIds, targetId));
    }

    /** @param notice 질문 앞에 붙일 안내. 없으면 빈 글자 */
    private void askDelete(List<LibraryNode> nodes, String notice) {
        LibraryTree tree = viewModel.tree();
        if (tree == null || nodes.isEmpty() || isDialogShowing()) return;
        List<String> nodeIds = idsOf(nodes);
        int count = tree.countInside(nodeIds);
        dialog = DeleteConfirmDialog.show(requireContext(), "삭제할까요?",
                notice + LibraryText.deleteQuestion(nodes, count),
                () -> viewModel.delete(nodeIds, count));
    }

    /** 다시 묻지 않으면 지워진 줄 알 수 있어, 그 사이에 연 창이 있으면 닫고 묻는다. */
    private void askDeleteAgain(List<LibraryNode> nodes) {
        if (nodes.isEmpty()) {
            showMessage(Reason.NOT_FOUND.message());
            return;
        }
        if (dialog != null) dialog.dismiss();
        fileOpener.dismissDialog();
        askDelete(nodes, Reason.COUNT_CHANGED.message() + "\n\n");
    }

    private static List<String> idsOf(List<LibraryNode> nodes) {
        List<String> ids = new ArrayList<>();
        for (LibraryNode node : nodes) ids.add(node.id());
        return ids;
    }

    private void showMoreMenu() {
        LibraryTree tree = viewModel.tree();
        if (tree == null || isDialogShowing()) return;
        View content = getLayoutInflater().inflate(R.layout.bottom_sheet_library_more, null);
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        sheet.setContentView(content);
        setAction(sheet, R.id.btn_library_pick, viewModel.screen().canPick(),
                () -> viewModel.startPicking(null));
        ((TextView) content.findViewById(R.id.tv_library_storage)).setText(
                "쓰는 용량 " + LibraryText.size(tree.totalSize())
                        + "\n\n" + LibraryText.ONLY_ON_THIS_PHONE);
        showSheet(sheet);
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
        layoutManager = null;
        pickBar = null;
        backCallback = null;
        shownPath = null;
        btnBack = null;
        tvTitle = null;
        btnLayout = null;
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
        addArea = null;
        btnNewFolder = null;
        btnAddFile = null;
        super.onDestroyView();
    }
}
