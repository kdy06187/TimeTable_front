package com.example.timetable.ui.fragment;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.entity.Course;
import com.example.timetable.ui.ErrorMessageHost;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.dialog.DeleteConfirmDialog;
import com.example.timetable.utils.CalendarDate;
import com.example.timetable.utils.DeleteConfirmText;
import com.example.timetable.utils.SemesterPeriod;
import com.example.timetable.utils.SemesterPeriodStore;
import com.example.timetable.viewmodel.CourseViewModel;
import com.example.timetable.viewmodel.Event;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 과목이 있는 학기들의 개강일·종강일을 한 목록에서 정하는 전체 화면.
 * 행을 누르면 그 행 아래에만 입력 칸이 펼쳐지고, 날짜는 날짜 선택 창으로만 고른다.
 */
public class SemesterPeriodFragment extends Fragment implements ErrorMessageHost {

    private static final String STATE_EXPANDED = "expanded_semester";
    private static final String STATE_DRAFT_START = "draft_start";
    private static final String STATE_DRAFT_END = "draft_end";
    private static final String STATE_ERROR = "error_message";

    private CourseViewModel courseViewModel;
    private SemesterPeriodStore store;

    private TextView tvStatus;
    private LinearLayout rowsContainer;

    // 지금 목록에 보이는 학기(과목이 있는 학기, 학기 순서대로)
    private List<String> semesters = new ArrayList<>();
    // 행 View가 어느 학기 것인지. 목록이 같으면 행을 다시 만들지 않고 내용만 바꾼다.
    private final List<String> shownRows = new ArrayList<>();
    private boolean loadFailed;

    // 펼친 행의 저장 전 입력. 회전해도 onSaveInstanceState로 이어진다.
    private String expandedSemester;
    private CalendarDate draftStart;
    private CalendarDate draftEnd;
    private String errorMessage;

    private DatePickerDialog datePickerDialog;
    private AlertDialog confirmDialog;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_semester_period, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        store = new SemesterPeriodStore(requireContext());
        courseViewModel = new ViewModelProvider(requireActivity()).get(CourseViewModel.class);

        tvStatus = view.findViewById(R.id.tv_semester_period_status);
        rowsContainer = view.findViewById(R.id.layout_semester_rows);
        ImageButton btnBack = view.findViewById(R.id.btn_back_semester_period);
        btnBack.setOnClickListener(v -> {
            FragmentManager fm = getParentFragmentManager();
            if (!fm.isStateSaved()) fm.popBackStack();
        });
        keepAboveNavigationBar(view.findViewById(R.id.scroll_semester_period));

        if (savedInstanceState != null) restoreDraft(savedInstanceState);

        courseViewModel.getAllCourses().observe(getViewLifecycleOwner(), courses -> {
            semesters = semestersWithCourses(courses, CourseViewModel.SEMESTERS);
            render();
        });
        courseViewModel.getHasLoaded().observe(getViewLifecycleOwner(), loaded -> render());
        // 이 화면을 열기 전에 남아 있던 오류는 알림만 띄우고, 지금 불러오기의 실패로 보지 않는다.
        Event<String> staleError = courseViewModel.getErrorEvent().getValue();
        loadFailed = false;
        courseViewModel.getErrorEvent().observe(getViewLifecycleOwner(), event -> {
            String message = event.getContentIfNotHandled();
            if (message == null) return;
            if (event != staleError && !isLoaded()) {
                loadFailed = true;
                render();
            }
            showErrorMessage(message);
        });

        // 첫 조회가 실패했으면 학기 목록을 알 수 없으니 한 번 다시 불러온다.
        courseViewModel.refetchIfNotLoaded();
    }

    /**
     * 과목이 하나라도 있는 학기 이름. 정해진 학기 순서를 따르고, 순서 목록 밖 이름은 처음 나온 순서로 뒤에 붙인다.
     * 이름이 비었거나 공백뿐인 학기는 행으로 보일 수 없어 뺀다.
     */
    static List<String> semestersWithCourses(List<Course> courses, List<String> order) {
        List<String> present = new ArrayList<>();
        if (courses == null) return present;
        for (Course course : courses) {
            String semester = course == null ? null : course.getSemester();
            boolean blank = semester == null || semester.trim().isEmpty();
            if (!blank && !present.contains(semester)) present.add(semester);
        }
        if (order == null) return present;

        List<String> result = new ArrayList<>();
        for (String semester : order) {
            if (present.contains(semester)) result.add(semester);
        }
        for (String semester : present) {
            if (!order.contains(semester)) result.add(semester);
        }
        return result;
    }

    // 날짜 선택 창의 처음 날짜: 입력 중 값 → 저장된 값 → 오늘.
    static CalendarDate initialPickerDate(CalendarDate draft, CalendarDate saved, CalendarDate today) {
        if (draft != null) return draft;
        if (saved != null) return saved;
        return today;
    }

    @Override
    public void showErrorMessage(String message) {
        View view = getView();
        if (view == null) return;
        ErrorSnackbar.show(view, message, null);
    }

    // ============================ 목록 그리기 ============================

    private void render() {
        if (rowsContainer == null) return;
        renderStatus();

        if (!shownRows.equals(semesters)) rebuildRows();
        Map<String, SemesterPeriod> saved = store.loadAll();
        for (int i = 0; i < shownRows.size(); i++) {
            String semester = shownRows.get(i);
            bindRow(rowsContainer.getChildAt(i), semester, saved.get(semester));
        }
    }

    private void renderStatus() {
        if (!semesters.isEmpty()) {
            tvStatus.setVisibility(View.GONE);
            return;
        }
        if (isLoaded()) {
            tvStatus.setText("시간표에 과목이 있는 학기가 없습니다.");
        } else if (loadFailed) {
            tvStatus.setText("과목을 불러오지 못했습니다. 이 화면을 다시 열면 다시 불러옵니다.");
        } else {
            tvStatus.setText("과목을 불러오는 중입니다.");
        }
        tvStatus.setVisibility(View.VISIBLE);
    }

    private void rebuildRows() {
        rowsContainer.removeAllViews();
        shownRows.clear();
        LayoutInflater inflater = getLayoutInflater();
        for (String semester : semesters) {
            rowsContainer.addView(inflater.inflate(R.layout.item_semester_period_row, rowsContainer, false));
            shownRows.add(semester);
        }
    }

    private void bindRow(View row, String semester, @Nullable SemesterPeriod saved) {
        boolean expanded = semester.equals(expandedSemester);

        ((TextView) row.findViewById(R.id.tv_semester_name)).setText(semester);
        ((TextView) row.findViewById(R.id.tv_semester_period))
                .setText(saved != null ? saved.displayText() : "기간 미설정");

        TextView tag = row.findViewById(R.id.tv_semester_tag);
        if (expanded) {
            tag.setText("수정 중");
            tag.setVisibility(View.VISIBLE);
        } else if (saved == null) {
            tag.setText("설정하기");
            tag.setVisibility(View.VISIBLE);
        } else {
            tag.setVisibility(View.GONE);
        }
        row.findViewById(R.id.iv_semester_chevron)
                .setVisibility(!expanded && saved != null ? View.VISIBLE : View.GONE);
        row.findViewById(R.id.row_semester_header).setOnClickListener(v -> onRowClicked(semester, saved));

        View form = row.findViewById(R.id.layout_period_form);
        form.setVisibility(expanded ? View.VISIBLE : View.GONE);
        if (expanded) bindForm(form, semester, saved);
    }

    private void bindForm(View form, String semester, @Nullable SemesterPeriod saved) {
        ((TextView) form.findViewById(R.id.tv_period_form_title)).setText(semester + " 기간");

        Button btnStart = form.findViewById(R.id.btn_period_start);
        Button btnEnd = form.findViewById(R.id.btn_period_end);
        bindDateButton(btnStart, "개강일", draftStart);
        bindDateButton(btnEnd, "종강일", draftEnd);
        btnStart.setOnClickListener(v -> showDatePicker(true, saved));
        btnEnd.setOnClickListener(v -> showDatePicker(false, saved));

        TextView tvError = form.findViewById(R.id.tv_period_error);
        tvError.setText(errorMessage);
        tvError.setVisibility(errorMessage != null ? View.VISIBLE : View.GONE);

        Button btnDelete = form.findViewById(R.id.btn_period_delete);
        btnDelete.setVisibility(saved != null ? View.VISIBLE : View.GONE);
        btnDelete.setOnClickListener(v -> confirmDelete(semester));
        form.findViewById(R.id.btn_period_cancel).setOnClickListener(v -> collapse());
        form.findViewById(R.id.btn_period_save).setOnClickListener(v -> save(semester));
    }

    private void bindDateButton(Button button, String label, @Nullable CalendarDate date) {
        String text = date != null ? date.format() : "날짜 선택";
        button.setText(text);
        button.setContentDescription(label + ", " + text);
    }

    // ============================ 사용자 동작 ============================

    // 한 번에 한 행만 펼친다. 다른 행을 누르면 지금 행의 저장 전 입력은 버린다.
    private void onRowClicked(String semester, @Nullable SemesterPeriod saved) {
        if (semester.equals(expandedSemester)) {
            collapse();
            return;
        }
        expandedSemester = semester;
        draftStart = saved != null ? saved.getStart() : null;
        draftEnd = saved != null ? saved.getEnd() : null;
        errorMessage = null;
        render();
    }

    private void collapse() {
        expandedSemester = null;
        draftStart = null;
        draftEnd = null;
        errorMessage = null;
        render();
    }

    private void showDatePicker(boolean isStart, @Nullable SemesterPeriod saved) {
        // 연타해도 창이 겹쳐 뜨지 않게 한다.
        if (datePickerDialog != null && datePickerDialog.isShowing()) return;

        CalendarDate savedDate = saved == null ? null : (isStart ? saved.getStart() : saved.getEnd());
        CalendarDate initial = initialPickerDate(isStart ? draftStart : draftEnd, savedDate, CalendarDate.today());

        // DatePickerDialog의 월은 0(1월)부터라 CalendarDate(1부터)와 1씩 차이 난다.
        datePickerDialog = new DatePickerDialog(requireContext(),
                (picker, year, monthZeroBased, day) -> onDatePicked(isStart, new CalendarDate(year, monthZeroBased + 1, day)),
                initial.getYear(), initial.getMonth() - 1, initial.getDay());
        datePickerDialog.setTitle(isStart ? "개강일 선택" : "종강일 선택");
        datePickerDialog.show();
    }

    // 날짜를 고치면 이전 오류는 더 이상 맞지 않을 수 있어 지운다. 검사는 저장할 때 다시 한다.
    private void onDatePicked(boolean isStart, CalendarDate date) {
        if (isStart) {
            draftStart = date;
        } else {
            draftEnd = date;
        }
        errorMessage = null;
        render();
    }

    private void save(String semester) {
        SemesterPeriod.Validation result = SemesterPeriod.validate(
                semester, draftStart, draftEnd, store.loadAll(), CourseViewModel.SEMESTERS);
        if (!result.isOk()) {
            errorMessage = result.message;
            render();
            return;
        }
        store.save(semester, new SemesterPeriod(draftStart, draftEnd));
        collapse();
    }

    private void confirmDelete(String semester) {
        if (confirmDialog != null && confirmDialog.isShowing()) return;
        confirmDialog = DeleteConfirmDialog.show(requireContext(),
                DeleteConfirmText.semesterPeriodTitle(),
                DeleteConfirmText.semesterPeriodMessage(semester),
                () -> {
                    store.remove(semester);
                    collapse();
                });
    }

    // ============================ 상태 보존 ============================

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_EXPANDED, expandedSemester);
        outState.putString(STATE_DRAFT_START, draftStart != null ? draftStart.format() : null);
        outState.putString(STATE_DRAFT_END, draftEnd != null ? draftEnd.format() : null);
        outState.putString(STATE_ERROR, errorMessage);
    }

    private void restoreDraft(Bundle state) {
        expandedSemester = state.getString(STATE_EXPANDED);
        draftStart = CalendarDate.parse(state.getString(STATE_DRAFT_START));
        draftEnd = CalendarDate.parse(state.getString(STATE_DRAFT_END));
        errorMessage = state.getString(STATE_ERROR);
    }

    // 날짜 창·확인 창은 회전 뒤 되살리지 않는다. 화면보다 오래 남으면 창 누수가 나므로 함께 닫는다.
    @Override
    public void onDestroyView() {
        if (datePickerDialog != null && datePickerDialog.isShowing()) datePickerDialog.dismiss();
        datePickerDialog = null;
        if (confirmDialog != null && confirmDialog.isShowing()) confirmDialog.dismiss();
        confirmDialog = null;
        rowsContainer = null;
        tvStatus = null;
        shownRows.clear();
        super.onDestroyView();
    }

    private boolean isLoaded() {
        return Boolean.TRUE.equals(courseViewModel.getHasLoaded().getValue());
    }

    // 위·좌우는 Activity가 띄운다. 마지막 행이 내비게이션 바에 가리지 않게 아래 여백만 더한다.
    private void keepAboveNavigationBar(View scroll) {
        int basePaddingBottom = scroll.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars());
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(),
                    basePaddingBottom + insets.bottom);
            return windowInsets;
        });
    }
}
