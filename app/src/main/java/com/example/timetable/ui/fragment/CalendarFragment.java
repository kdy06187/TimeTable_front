package com.example.timetable.ui.fragment;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.entity.Course;
import com.example.timetable.entity.Schedule;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.ui.ErrorMessageHost;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.widget.TimelineBlockView;
import com.example.timetable.ui.widget.TimelineLayout;
import com.example.timetable.utils.AssignmentText;
import com.example.timetable.utils.CalendarDate;
import com.example.timetable.utils.CalendarMonth;
import com.example.timetable.utils.ColorStore;
import com.example.timetable.utils.ColorPalette;
import com.example.timetable.utils.CustomCalendarView;
import com.example.timetable.utils.DaySheetRules;
import com.example.timetable.utils.DayTimeline;
import com.example.timetable.utils.PaletteColors;
import com.example.timetable.utils.PeriodTimeStore;
import com.example.timetable.utils.SemesterPeriodStore;

import com.example.timetable.viewmodel.CourseViewModel;
import com.example.timetable.viewmodel.LmsViewModel;
import com.example.timetable.viewmodel.ScheduleViewModel;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import com.example.timetable.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CalendarFragment extends Fragment {
    private CustomCalendarView customCalendarView;
    private TextView tvCurrentMonth;
    private ScheduleViewModel scheduleViewModel;
    private CourseViewModel courseViewModel;
    private LmsViewModel lmsViewModel;
    private List<Course> currentCourses = new ArrayList<>();


    private List<Schedule> currentSchedules = new ArrayList<>();
    private Map<Long, Integer> scheduleColors = new HashMap<>();
    private Map<CalendarDate, List<CourseAssignment>> currentDeadlines = Collections.emptyMap();
    private ColorStore colorStore;
    private FloatingActionButton fabAddSchedule;
    private BottomSheetDialog dateSheetDialog;

    private static final int MAX_VISIBLE_ROWS = 3;
    // 마감 칸·종일 칸 각각의 최대 높이(화면 높이 대비). 큰 글꼴에서 타임라인과 아래 버튼이 밀려나지 않게 한다.
    private static final float ROWS_HEIGHT_RATIO = 0.25f;
    // 화면 높이가 이보다 낮으면(가로 모드, 화면 분할) 두 칸이 위의 높이를 반씩 나눠 쓴다.
    private static final int LOW_SCREEN_HEIGHT_DP = 480;
    // 하루 창 타임라인 영역의 최대 높이(화면 높이 대비). 가로 모드에서도 아래 버튼이 보이게 한다.
    private static final float TIMELINE_HEIGHT_RATIO = 0.6f;

    // 앱을 켜 둔 채 자정이 지나거나 사용자가 날짜·시간대를 바꾸면 오늘 표시를 다시 그린다.
    private final BroadcastReceiver dateChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (customCalendarView != null) showDeadlines();
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_calendar, container, false);
        colorStore = new ColorStore(requireContext());

        //============================ViewModel 설정 ===================
        scheduleViewModel = new ViewModelProvider(requireActivity()).get(ScheduleViewModel.class);
        courseViewModel = new ViewModelProvider(requireActivity()).get(CourseViewModel.class);

        lmsViewModel = new ViewModelProvider(requireActivity(),
                new LmsViewModel.Factory(requireContext())).get(LmsViewModel.class);

        //===================================뷰 초기화==========================================

        customCalendarView = view.findViewById(R.id.custom_calendar);
        tvCurrentMonth = view.findViewById(R.id.tv_current_month);
        ImageButton btnPrevMonth = view.findViewById(R.id.btn_prev_month);
        ImageButton btnNextMonth = view.findViewById(R.id.btn_next_month);

        // 탭을 다시 열면 마지막에 보던 달을 보여 준다(처음이면 이번 달).
        showMonth(scheduleViewModel.getDisplayedMonth());

        //===================================리스너 설정==========================================
        //터치 리스너
        customCalendarView.setOnDateClickListener((year,month,day) ->{
            showBottomSheetDialog(year,month,day);
        });

        // 🌟 3. 이전 달 / 다음 달 버튼 클릭 이벤트
        btnPrevMonth.setOnClickListener(v -> moveMonth(scheduleViewModel.getDisplayedMonth().previous()));
        btnNextMonth.setOnClickListener(v -> moveMonth(scheduleViewModel.getDisplayedMonth().next()));
        view.findViewById(R.id.btn_semester_period).setOnClickListener(v -> openFullScreen(new SemesterPeriodFragment()));

        ScrollView scrollCalendar = view.findViewById(R.id.scroll_calendar);
        scrollCalendar.addOnLayoutChangeListener((v, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> keepLastWeekAboveAddButton(scrollCalendar));

        //======================================================================================
        fabAddSchedule = view.findViewById(R.id.fab_add_schedule);
        fabAddSchedule.setOnClickListener(v -> {
            showScheduleEditer("");
        });

        //============================데이터 관찰 ===================
        // 뷰를 모두 찾은 뒤에 관찰을 시작해야 첫 알림에서 빈 뷰를 건드리지 않는다.
        // 목록이 0개가 되어도 달력에 넘겨야 마지막으로 지운 일정 막대가 남지 않는다.
        scheduleViewModel.getAllSchedules().observe(getViewLifecycleOwner(), schedules -> {
            currentSchedules = schedules != null ? schedules : new ArrayList<>();
            scheduleColors = ensureScheduleColors(currentSchedules);
            customCalendarView.setScheduleColors(scheduleColors);
            customCalendarView.setSchedules(currentSchedules);
        });

        scheduleViewModel.getErrorEvent().observe(getViewLifecycleOwner(), event -> {
            String message = event.getContentIfNotHandled();
            if (message != null) showErrorMessage(message);
        });

        // 과목 조회 실패 알림은 시간표 탭이 띄우므로 여기서는 목록만 본다(알림 중복 방지).
        courseViewModel.getAllCourses().observe(getViewLifecycleOwner(), courses ->
                currentCourses = courses != null ? courses : new ArrayList<>());

        // LMS 오류와 연결 안내는 과제 탭이 맡으므로 여기서는 받아 둔 마감만 본다.
        lmsViewModel.getAssignments().observe(getViewLifecycleOwner(), state -> showDeadlines());

        // ViewModel이 처음 만들어질 때 이미 조회하므로, 첫 조회가 실패했을 때만 다시 불러온다.
        scheduleViewModel.refetchIfNotLoaded();
        courseViewModel.refetchIfNotLoaded();
        return view;
    }
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState){
        super.onViewCreated(view,savedInstanceState);


    }
    // 달력이 스크롤될 때만 아래를 비운다. 늘 비우면 다 보이는 세로 화면에서 달력이 작아진다.
    private void keepLastWeekAboveAddButton(ScrollView scrollCalendar) {
        boolean scrolls = customCalendarView.getHeight() > scrollCalendar.getHeight();
        int space = scrolls
                ? getResources().getDimensionPixelSize(R.dimen.cal_scroll_bottom_space) : 0;
        if (scrollCalendar.getPaddingBottom() == space) return;
        // 배치하는 도중에 여백을 바꾸면 무시될 수 있어 다음 차례로 미룬다.
        scrollCalendar.post(() -> scrollCalendar.setPadding(0, 0, 0, space));
    }

    // 일정 입력 화면이 열려 있으면 그 화면이 달력을 덮으므로 그 위에 띄우고, 아니면 FAB 바로 위에 띄운다.
    private void showErrorMessage(String message) {
        Fragment fullScreen = requireActivity().getSupportFragmentManager()
                .findFragmentById(R.id.full_screen_container);
        if (fullScreen instanceof ErrorMessageHost && fullScreen.getView() != null && !fullScreen.isRemoving()) {
            ((ErrorMessageHost) fullScreen).showErrorMessage(message);
        } else {
            ErrorSnackbar.show(requireView(), message, fabAddSchedule);
        }
    }

    // 일정 추가 화면 열기. str은 미리 채울 날짜("yyyy-MM-dd", 없으면 "")
    public void showScheduleEditer(String str){
        openFullScreen(ScheduleAddFragment.newInstanceForCreate(str));
    }

    // 달력 위에 덮어 연다. 뒤로 가면 달력으로 돌아온다.
    private void openFullScreen(Fragment screen) {
        FragmentManager fragmentManager = requireActivity().getSupportFragmentManager();
        // 연타하면 같은 화면이 두 겹 쌓여 뒤로 가기를 두 번 눌러야 하므로 이미 열린 화면이 있으면 무시한다.
        // 상태 저장 뒤에 화면을 바꾸면 예외가 난다.
        if (fragmentManager.isStateSaved()) return;
        if (fragmentManager.findFragmentById(R.id.full_screen_container) != null) return;
        fragmentManager.beginTransaction()
                .replace(R.id.full_screen_container, screen)
                .addToBackStack(null)
                .commit();
        // commit은 다음 차례에 실행되므로, 바로 실행해 두어야 같은 순간의 두 번째 누름이 위 검사에 걸린다.
        fragmentManager.executePendingTransactions();
    }

    // ============================ 하루 창 ============================
    // 누른 순간의 목록으로 만든 스냅숏이다. 창이 열린 동안 목록이 바뀌어도 다시 그리지 않는다.
    private void showBottomSheetDialog(int year, int month, int day) {
        // 날짜를 연달아 누르면 창이 겹치고, 먼저 연 창은 참조를 잃어 나중에 닫을 수 없게 된다.
        closeDateSheet();
        CalendarDate date = new CalendarDate(year, month, day);
        // 설정 화면에서 방금 바꾼 값도 반영되도록 누를 때마다 새로 읽는다.
        DayTimeline timeline = DayTimeline.build(date, currentCourses,
                new SemesterPeriodStore(requireContext()).loadAll(),
                new PeriodTimeStore(requireContext()).load(),
                currentSchedules);
        // 달력을 보는 사이 마감이 지났을 수 있어, 칩과 창이 서로 다르지 않게 함께 다시 구한다.
        showDeadlines();
        List<CourseAssignment> deadlines = currentDeadlines.get(date);
        if (deadlines == null) deadlines = Collections.emptyList();
        // 시간표 탭에서 아직 열어 보지 않은 학기여도 같은 색 규칙으로 배정되게 학기 전체 과목을 넘긴다.
        Map<Long, Integer> courseColors = colorStore.ensureCourseColors(
                DaySheetRules.coursesOf(timeline.semester, currentCourses));

        BottomSheetDialog bottomSheetDialog = new BottomSheetDialog(requireContext());
        dateSheetDialog = bottomSheetDialog;
        // 바깥 터치·뒤로 가기로 닫혀도 닫힌 창과 그 화면을 계속 붙잡고 있지 않게 한다.
        bottomSheetDialog.setOnDismissListener(dialog -> {
            if (dateSheetDialog == dialog) dateSheetDialog = null;
        });
        View sheetView = getLayoutInflater().inflate(R.layout.dialog_bottom_schedule, null);
        bottomSheetDialog.setContentView(sheetView);

        Boolean coursesLoaded = courseViewModel.getHasLoaded().getValue();
        Boolean schedulesLoaded = scheduleViewModel.getHasLoaded().getValue();
        boolean showTimeline = DaySheetRules.showsTimeline(
                timeline.isEmpty(), coursesLoaded, schedulesLoaded);
        boolean showEmpty = DaySheetRules.showsEmptyState(
                timeline.isEmpty(), coursesLoaded, schedulesLoaded, deadlines.size());
        TimelineLayout timelineLayout = sheetView.findViewById(R.id.timeline_day);

        bindDayHeader(sheetView, date, timeline, deadlines.size());
        bindNoPeriodNotice(sheetView, timeline);
        int rowsHeightLimit = rowsHeightLimit(!deadlines.isEmpty() && !timeline.allDay.isEmpty());
        bindDeadlines(sheetView, deadlines, timelineLayout.getLabelWidth(), rowsHeightLimit);
        bindAllDay(sheetView, timeline, timelineLayout.getLabelWidth(), rowsHeightLimit);
        showTimelineOrEmpty(sheetView, showTimeline, showEmpty);
        if (showTimeline) bindTimeline(sheetView, timeline, courseColors);
        sheetView.findViewById(R.id.btn_add_day_schedule).setOnClickListener(v -> {
            closeDateSheet();
            showScheduleEditer(date.format());
        });

        // 처음부터 다 펼쳐서 아래 고정 버튼이 바로 보이게 한다.
        bottomSheetDialog.getBehavior().setSkipCollapsed(true);
        bottomSheetDialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        bottomSheetDialog.show();
        if (!showTimeline) return;

        NestedScrollView scrollTimeline = sheetView.findViewById(R.id.scroll_timeline);
        // 배치가 끝나기 전에 스크롤하면 무시되므로 다음 차례로 미룬다.
        scrollTimeline.post(() ->
                scrollTimeline.scrollTo(0, timelineLayout.yOfMinute(timeline.firstScrollMinute())));
    }

    private void bindDayHeader(View sheetView, CalendarDate date, DayTimeline timeline,
                               int deadlineCount) {
        TextView tvTitle = sheetView.findViewById(R.id.tv_day_title);
        tvTitle.setText(DaySheetRules.title(date));
        ViewCompat.setAccessibilityHeading(tvTitle, true);

        boolean coursesLoaded = Boolean.TRUE.equals(courseViewModel.getHasLoaded().getValue());
        TextView tvSubtitle = sheetView.findViewById(R.id.tv_day_subtitle);
        tvSubtitle.setText(DaySheetRules.subtitle(
                timeline.semester, timeline.classCount, timeline.scheduleCount, coursesLoaded,
                deadlineCount));

        sheetView.findViewById(R.id.btn_close_day_sheet).setOnClickListener(v -> closeDateSheet());
    }

    private void bindNoPeriodNotice(View sheetView, DayTimeline timeline) {
        boolean show = DaySheetRules.showsNoPeriodNotice(timeline.semester, currentCourses);
        sheetView.findViewById(R.id.layout_no_period).setVisibility(show ? View.VISIBLE : View.GONE);
        sheetView.findViewById(R.id.btn_open_semester_period).setOnClickListener(v -> {
            closeDateSheet();
            openFullScreen(new SemesterPeriodFragment());
        });
    }

    private void bindDeadlines(View sheetView, List<CourseAssignment> deadlines, int labelWidth,
                               int heightLimit) {
        if (deadlines.isEmpty()) return;
        sheetView.findViewById(R.id.layout_deadline).setVisibility(View.VISIBLE);
        sheetView.findViewById(R.id.tv_deadline_label).getLayoutParams().width = labelWidth;

        long now = lmsViewModel.now();
        LinearLayout rows = sheetView.findViewById(R.id.layout_deadline_rows);
        for (CourseAssignment item : deadlines) {
            TextView row = (TextView) getLayoutInflater()
                    .inflate(R.layout.item_day_deadline, rows, false);
            row.setText(DaySheetRules.deadlineLine(item, now));
            row.setContentDescription(AssignmentText.spoken(item, now));
            row.setOnClickListener(v -> openAssignmentDetail(item));
            rows.addView(row);
        }
        limitRowsHeight(sheetView.findViewById(R.id.scroll_deadline), rows, heightLimit);
    }

    private void openAssignmentDetail(CourseAssignment item) {
        closeDateSheet();
        openFullScreen(AssignmentDetailFragment.newInstance(
                item.courseId(), item.assignment().id()));
    }

    /** labelWidth: 타임라인 시각 열 폭. "종일" 글자 칸을 같은 폭으로 두어 칩과 블록의 왼쪽 끝을 맞춘다. */
    private void bindAllDay(View sheetView, DayTimeline timeline, int labelWidth, int heightLimit) {
        if (timeline.allDay.isEmpty()) return;
        sheetView.findViewById(R.id.layout_all_day).setVisibility(View.VISIBLE);
        View label = sheetView.findViewById(R.id.tv_all_day_label);
        label.getLayoutParams().width = labelWidth;

        LinearLayout chips = sheetView.findViewById(R.id.layout_all_day_chips);
        for (DayTimeline.Entry entry : timeline.allDay) {
            chips.addView(createAllDayChip(chips, entry));
        }
        ScrollView scrollAllDay = sheetView.findViewById(R.id.scroll_all_day);
        limitRowsHeight(scrollAllDay, chips, heightLimit);
    }

    private View createAllDayChip(LinearLayout chips, DayTimeline.Entry entry) {
        TimelineBlockView chip = (TimelineBlockView) getLayoutInflater()
                .inflate(R.layout.item_timeline_block, chips, false);
        bindBlock(chip, entry, null);
        chip.setMinimumHeight(getResources().getDimensionPixelSize(R.dimen.touch_min));
        chip.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) chip.getLayoutParams();
        params.bottomMargin = getResources().getDimensionPixelSize(R.dimen.timeline_block_gap);
        return chip;
    }

    /** 마감 칸·종일 칸 하나가 쓸 수 있는 최대 높이(px). */
    private int rowsHeightLimit(boolean bothShown) {
        float limit = getResources().getDisplayMetrics().heightPixels * ROWS_HEIGHT_RATIO;
        boolean lowScreen = getResources().getConfiguration().screenHeightDp < LOW_SCREEN_HEIGHT_DP;
        if (bothShown && lowScreen) limit /= 2;
        // 낮은 화면에서도 한 줄은 잘리지 않게 한다.
        int oneRow = getResources().getDimensionPixelSize(R.dimen.touch_min);
        return Math.max(oneRow, (int) limit);
    }

    /** 세 줄 높이와 heightLimit 중 작은 쪽까지만 보이고, 넘치면 그 안에서 스크롤한다. */
    private void limitRowsHeight(ScrollView scroll, LinearLayout rows, int heightLimit) {
        // 줄 높이는 글꼴 크기에 따라 달라서, 그려진 뒤의 실제 높이로 정한다.
        rows.post(() -> {
            int countLimit = rows.getHeight();
            if (rows.getChildCount() > MAX_VISIBLE_ROWS) {
                countLimit = rows.getChildAt(MAX_VISIBLE_ROWS - 1).getBottom();
            }
            // 아직 배치되지 않았으면(높이 0) 줄이지 않는다. 0을 넣으면 칸이 사라진다.
            if (countLimit <= 0) return;
            int height = Math.min(countLimit, heightLimit);
            if (height >= rows.getHeight()) return;

            ViewGroup.LayoutParams params = scroll.getLayoutParams();
            params.height = height;
            scroll.setLayoutParams(params);
            keepSheetStillWhileTouching(scroll, rows);
        });
    }

    private void keepSheetStillWhileTouching(ScrollView scroll, LinearLayout rows) {
        // 아래 창은 끌기 동작을 먼저 가로채 창을 움직이므로, 이 칸을 만지는 동안은 창이 가로채지 못하게 막아
        // 칸 안에서 스크롤되게 한다. 손가락을 다시 대면(DOWN) 안드로이드가 이 막음을 풀어 준다.
        View.OnTouchListener keepSheetStill = (v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                scroll.getParent().requestDisallowInterceptTouchEvent(true);
            }
            return false;
        };
        scroll.setOnTouchListener(keepSheetStill);
        for (int i = 0; i < rows.getChildCount(); i++) {
            rows.getChildAt(i).setOnTouchListener(keepSheetStill);
        }
    }

    // 정말 빈 날은 타임라인·범례 대신 안내를 보인다. 마감만 있는 날은 셋 다 숨긴다.
    private void showTimelineOrEmpty(View sheetView, boolean showTimeline, boolean showEmpty) {
        sheetView.findViewById(R.id.layout_day_empty).setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        sheetView.findViewById(R.id.scroll_timeline).setVisibility(showTimeline ? View.VISIBLE : View.GONE);
        sheetView.findViewById(R.id.tv_timeline_legend).setVisibility(showTimeline ? View.VISIBLE : View.GONE);
    }

    private void bindTimeline(View sheetView, DayTimeline timeline, Map<Long, Integer> courseColors) {
        NestedScrollView scrollTimeline = sheetView.findViewById(R.id.scroll_timeline);
        ViewGroup.LayoutParams params = scrollTimeline.getLayoutParams();
        params.height = (int) (getResources().getDisplayMetrics().heightPixels * TIMELINE_HEIGHT_RATIO);
        scrollTimeline.setLayoutParams(params);

        TimelineLayout timelineLayout = sheetView.findViewById(R.id.timeline_day);
        timelineLayout.setBlocks(timeline.placed, (parent, placed) -> {
            TimelineBlockView block = (TimelineBlockView) getLayoutInflater()
                    .inflate(R.layout.item_timeline_block, parent, false);
            bindBlock(block, placed.entry, courseColors);
            return block;
        });
    }

    /** 블록·칩 하나에 색·글자·설명·누름 동작을 넣는다. */
    private void bindBlock(TimelineBlockView block, DayTimeline.Entry entry, @Nullable Map<Long, Integer> courseColors) {
        boolean isClass = entry.kind == DayTimeline.Entry.Kind.CLASS;
        int colorNumber = colorNumberOf(entry.id, isClass ? courseColors : scheduleColors);
        block.bind(entry.title, entry.detail,
                PaletteColors.background(requireContext(), colorNumber),
                PaletteColors.text(requireContext(), colorNumber),
                !isClass);
        block.setContentDescription(DaySheetRules.blockDescription(entry));
        if (isClass) {
            // 수업은 보기 전용이라 누름 동작이 없다. 길게 누르면 줄여 보인 문구 전체를 띄운다.
            TooltipCompat.setTooltipText(block, DaySheetRules.blockFullText(entry));
        } else {
            block.setOnClickListener(v -> openScheduleEdit(entry.schedule));
        }
    }

    private static int colorNumberOf(Long id, @Nullable Map<Long, Integer> colors) {
        if (id == null || colors == null) return ColorPalette.NONE;
        Integer number = colors.get(id);
        return number != null ? number : ColorPalette.NONE;
    }

    private void openScheduleEdit(@Nullable Schedule schedule) {
        if (schedule == null || schedule.getId() == null) return;
        closeDateSheet();
        openFullScreen(ScheduleAddFragment.newInstanceForEdit(schedule.getId()));
    }

    /** 일정마다 저장된 색을 읽고, 색이 없는 일정은 기본 색(마지막 색의 다음)으로 배정·저장한다. */
    private Map<Long, Integer> ensureScheduleColors(List<Schedule> schedules) {
        Map<Long, Integer> colors = new HashMap<>();
        for (Schedule schedule : schedules) {
            if (schedule.getId() == null) continue;
            colors.put(schedule.getId(), colorStore.ensureScheduleColor(schedule.getId()));
        }
        return colors;
    }

    private void moveMonth(CalendarMonth month) {
        scheduleViewModel.setDisplayedMonth(month);
        showMonth(month);
    }

    private void showMonth(CalendarMonth month) {
        customCalendarView.setYearMonth(month.getYear(), month.getMonth());
        tvCurrentMonth.setText(month.getYear() + "년 " + month.getMonth() + "월");
    }

    // 지난 학기 과제는 마감이 지나면 숨기므로, 자료가 그대로여도 시간이 지나면 결과가 달라진다.
    // 달력 전체를 다시 그리므로 오늘 표시도 함께 새로워진다.
    private void showDeadlines() {
        currentDeadlines = lmsViewModel.deadlinesByDate();
        customCalendarView.setDeadlines(currentDeadlines);
    }

    // 화면이 보이는 동안만 받는다. 시스템이 보내는 방송이라 NOT_EXPORTED로 등록해도 전달된다.
    @Override
    public void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        ContextCompat.registerReceiver(requireContext(), dateChangeReceiver, filter,
                ContextCompat.RECEIVER_NOT_EXPORTED);
        lmsViewModel.refreshIfStale();
    }

    // 다른 앱에 갔다 오는 사이 날짜가 바뀌었을 수 있다.
    @Override
    public void onResume() {
        super.onResume();
        showDeadlines();
    }

    @Override
    public void onStop() {
        requireContext().unregisterReceiver(dateChangeReceiver);
        super.onStop();
    }

    // 이 창은 화면 회전·다크 모드 전환 뒤 되살아나지 않는다. 화면보다 오래 남으면 창 누수가 나므로 함께 닫는다.
    @Override
    public void onDestroyView() {
        closeDateSheet();
        super.onDestroyView();
    }

    private void closeDateSheet() {
        if (dateSheetDialog != null && dateSheetDialog.isShowing()) dateSheetDialog.dismiss();
        dateSheetDialog = null;
    }
}



