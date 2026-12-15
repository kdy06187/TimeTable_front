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
import com.example.timetable.ui.ErrorMessageHost;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.widget.TimelineBlockView;
import com.example.timetable.ui.widget.TimelineLayout;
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
import com.example.timetable.viewmodel.ScheduleViewModel;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.prolificinteractive.materialcalendarview.MaterialCalendarView;

import com.example.timetable.R;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CalendarFragment extends Fragment {
    private MaterialCalendarView calendarView;
    private CustomCalendarView customCalendarView;
    private TextView tvCurrentMonth;
    private ScheduleViewModel scheduleViewModel;
    private CourseViewModel courseViewModel;
    private List<Course> currentCourses = new ArrayList<>();


    private List<Schedule> currentSchedules = new ArrayList<>();
    private Map<Long, Integer> scheduleColors = new HashMap<>();
    private ColorStore colorStore;
    private FloatingActionButton fabAddSchedule;
    private BottomSheetDialog dateSheetDialog;

    private static final int MAX_VISIBLE_ALL_DAY = 3;
    // 종일 칸의 최대 높이(화면 높이 대비). 가로 모드·큰 글꼴에서 타임라인과 아래 버튼이 밀려나지 않게 한다.
    private static final float ALL_DAY_HEIGHT_RATIO = 0.25f;
    // 하루 창 타임라인 영역의 최대 높이(화면 높이 대비). 가로 모드에서도 아래 버튼이 보이게 한다.
    private static final float TIMELINE_HEIGHT_RATIO = 0.6f;

    // 앱을 켜 둔 채 자정이 지나거나 사용자가 날짜·시간대를 바꾸면 오늘 표시를 다시 그린다.
    private final BroadcastReceiver dateChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (customCalendarView != null) customCalendarView.invalidate();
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
        view.findViewById(R.id.btn_semester_period).setOnClickListener(v -> openSemesterPeriod());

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

        // ViewModel이 처음 만들어질 때 이미 조회하므로, 첫 조회가 실패했을 때만 다시 불러온다.
        scheduleViewModel.refetchIfNotLoaded();
        courseViewModel.refetchIfNotLoaded();
        return view;
    }
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState){
        super.onViewCreated(view,savedInstanceState);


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
        openScheduleScreen(ScheduleAddFragment.newInstanceForCreate(str));
    }

    // 일정 추가·수정 화면을 달력 위에 덮어 연다. 연타·상태 저장 처리는 학기 기간 화면과 같다.
    private void openScheduleScreen(ScheduleAddFragment screen) {
        FragmentManager fragmentManager = requireActivity().getSupportFragmentManager();
        if (fragmentManager.isStateSaved()) return;
        if (fragmentManager.findFragmentById(R.id.full_screen_container) instanceof ScheduleAddFragment) return;
        fragmentManager.beginTransaction()
                .replace(R.id.full_screen_container, screen)
                .addToBackStack(null)
                .commit();
        fragmentManager.executePendingTransactions();
    }
    // 학기 기간 화면을 달력 위에 덮어 연다. 뒤로 가면 달력으로 돌아온다.
    private void openSemesterPeriod() {
        FragmentManager fragmentManager = requireActivity().getSupportFragmentManager();
        // 연타하면 같은 화면이 두 겹 쌓여 뒤로 가기를 두 번 눌러야 하므로 이미 열려 있으면 무시한다.
        // 상태 저장 뒤에 화면을 바꾸면 예외가 난다.
        if (fragmentManager.isStateSaved()) return;
        if (fragmentManager.findFragmentById(R.id.full_screen_container) instanceof SemesterPeriodFragment) return;
        fragmentManager.beginTransaction()
                .replace(R.id.full_screen_container, new SemesterPeriodFragment())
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

        boolean showEmpty = DaySheetRules.showsEmptyState(timeline.isEmpty(),
                courseViewModel.getHasLoaded().getValue(),
                scheduleViewModel.getHasLoaded().getValue());
        TimelineLayout timelineLayout = sheetView.findViewById(R.id.timeline_day);

        bindDayHeader(sheetView, date, timeline);
        bindNoPeriodNotice(sheetView, timeline);
        bindAllDay(sheetView, timeline, timelineLayout.getLabelWidth());
        showEmptyState(sheetView, showEmpty);
        if (!showEmpty) bindTimeline(sheetView, timeline, courseColors);
        sheetView.findViewById(R.id.btn_add_day_schedule).setOnClickListener(v -> {
            closeDateSheet();
            showScheduleEditer(date.format());
        });

        // 처음부터 다 펼쳐서 아래 고정 버튼이 바로 보이게 한다.
        bottomSheetDialog.getBehavior().setSkipCollapsed(true);
        bottomSheetDialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        bottomSheetDialog.show();
        if (showEmpty) return;

        NestedScrollView scrollTimeline = sheetView.findViewById(R.id.scroll_timeline);
        // 배치가 끝나기 전에 스크롤하면 무시되므로 다음 차례로 미룬다.
        scrollTimeline.post(() ->
                scrollTimeline.scrollTo(0, timelineLayout.yOfMinute(timeline.firstScrollMinute())));
    }

    private void bindDayHeader(View sheetView, CalendarDate date, DayTimeline timeline) {
        TextView tvTitle = sheetView.findViewById(R.id.tv_day_title);
        tvTitle.setText(DaySheetRules.title(date));
        ViewCompat.setAccessibilityHeading(tvTitle, true);

        boolean coursesLoaded = Boolean.TRUE.equals(courseViewModel.getHasLoaded().getValue());
        TextView tvSubtitle = sheetView.findViewById(R.id.tv_day_subtitle);
        tvSubtitle.setText(DaySheetRules.subtitle(
                timeline.semester, timeline.classCount, timeline.scheduleCount, coursesLoaded));

        sheetView.findViewById(R.id.btn_close_day_sheet).setOnClickListener(v -> closeDateSheet());
    }

    private void bindNoPeriodNotice(View sheetView, DayTimeline timeline) {
        boolean show = DaySheetRules.showsNoPeriodNotice(timeline.semester, currentCourses);
        sheetView.findViewById(R.id.layout_no_period).setVisibility(show ? View.VISIBLE : View.GONE);
        sheetView.findViewById(R.id.btn_open_semester_period).setOnClickListener(v -> {
            closeDateSheet();
            openSemesterPeriod();
        });
    }

    /** labelWidth: 타임라인 시각 열 폭. "종일" 글자 칸을 같은 폭으로 두어 칩과 블록의 왼쪽 끝을 맞춘다. */
    private void bindAllDay(View sheetView, DayTimeline timeline, int labelWidth) {
        if (timeline.allDay.isEmpty()) return;
        sheetView.findViewById(R.id.layout_all_day).setVisibility(View.VISIBLE);
        View label = sheetView.findViewById(R.id.tv_all_day_label);
        label.getLayoutParams().width = labelWidth;

        LinearLayout chips = sheetView.findViewById(R.id.layout_all_day_chips);
        for (DayTimeline.Entry entry : timeline.allDay) {
            chips.addView(createAllDayChip(chips, entry));
        }
        ScrollView scrollAllDay = sheetView.findViewById(R.id.scroll_all_day);
        limitAllDayHeight(scrollAllDay, chips);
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

    /** 종일 칩은 3개 높이까지, 그리고 화면 높이의 일정 비율까지만 보이고 넘치면 그 안에서 스크롤한다. */
    private void limitAllDayHeight(ScrollView scrollAllDay, LinearLayout chips) {
        int screenLimit = (int) (getResources().getDisplayMetrics().heightPixels * ALL_DAY_HEIGHT_RATIO);
        // 칩 높이는 글꼴 크기에 따라 달라서, 그려진 뒤의 실제 높이로 정한다.
        chips.post(() -> {
            int countLimit = chips.getHeight();
            if (chips.getChildCount() > MAX_VISIBLE_ALL_DAY) {
                countLimit = chips.getChildAt(MAX_VISIBLE_ALL_DAY - 1).getBottom();
            }
            // 아직 배치되지 않았으면(높이 0) 줄이지 않는다. 0을 넣으면 종일 칸이 사라진다.
            if (countLimit <= 0) return;
            int height = Math.min(countLimit, screenLimit);
            if (height >= chips.getHeight()) return;

            ViewGroup.LayoutParams params = scrollAllDay.getLayoutParams();
            params.height = height;
            scrollAllDay.setLayoutParams(params);
            keepSheetStillWhileTouching(scrollAllDay, chips);
        });
    }

    private void keepSheetStillWhileTouching(ScrollView scrollAllDay, LinearLayout chips) {
        // 아래 창은 끌기 동작을 먼저 가로채 창을 움직이므로, 종일 칸을 만지는 동안은 창이 가로채지 못하게 막아
        // 칸 안에서 스크롤되게 한다. 손가락을 다시 대면(DOWN) 안드로이드가 이 막음을 풀어 준다.
        View.OnTouchListener keepSheetStill = (v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                scrollAllDay.getParent().requestDisallowInterceptTouchEvent(true);
            }
            return false;
        };
        scrollAllDay.setOnTouchListener(keepSheetStill);
        for (int i = 0; i < chips.getChildCount(); i++) {
            chips.getChildAt(i).setOnTouchListener(keepSheetStill);
        }
    }

    // 정말 빈 날은 타임라인·범례 대신 안내를 보인다.
    private void showEmptyState(View sheetView, boolean showEmpty) {
        sheetView.findViewById(R.id.layout_day_empty).setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        sheetView.findViewById(R.id.scroll_timeline).setVisibility(showEmpty ? View.GONE : View.VISIBLE);
        sheetView.findViewById(R.id.tv_timeline_legend).setVisibility(showEmpty ? View.GONE : View.VISIBLE);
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
        openScheduleScreen(ScheduleAddFragment.newInstanceForEdit(schedule.getId()));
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
    }

    // 다른 앱에 갔다 오는 사이 날짜가 바뀌었을 수 있다.
    @Override
    public void onResume() {
        super.onResume();
        customCalendarView.invalidate();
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



