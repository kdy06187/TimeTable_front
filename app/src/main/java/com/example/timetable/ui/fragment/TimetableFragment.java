package com.example.timetable.ui.fragment;



import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;
import com.example.timetable.mapper.CourseMapper;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.ui.ErrorMessageHost;
import com.example.timetable.ui.ErrorSnackbar;
import com.example.timetable.ui.dialog.CourseBottomSheet;
import com.example.timetable.ui.dialog.CourseEditBottomSheet;
import com.example.timetable.ui.dialog.PeriodTimeBottomSheet;
import com.example.timetable.utils.ColorPalette;
import com.example.timetable.utils.ColorStore;
import com.example.timetable.utils.EmptyState;
import com.example.timetable.utils.PaletteColors;
import com.example.timetable.utils.PeriodTimeCalculator;
import com.example.timetable.utils.PeriodTimeStore;
import com.example.timetable.viewmodel.CourseViewModel;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TimetableFragment extends Fragment {
    private List<Course> courseList = new ArrayList<>();
    private long tempIdCounter = 1L;
    private CourseRepository repository;
    private CourseMapper mapper = new CourseMapper();
    private CourseViewModel sharedViewModel;
    private String CURRENT_SEMESTER = "1학년 1학기"; // 현재 학기 고정
    private Spinner spinnerSemester;
    private ColorStore colorStore;

    private RelativeLayout blockLayer; // 시간표 블록을 담을 레이아웃
    private LinearLayout layoutElearning; // 이러닝 과목을 담을 레이아웃
    private TextView tvElearningHeader;
    private View cardEmpty; // 학기에 과목이 없을 때 격자 위에 띄우는 안내
    private LinearLayout layoutPeriodRows; // 1~10교시 줄을 담을 레이아웃

    // 1. 화면 그리기 (onCreateView)
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        // 기존 activity_timetable.xml 레이아웃 사용!
        return inflater.inflate(R.layout.activity_timetable, container, false);
    }
    // 2. 로직 실행 (onViewCreated)
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        CourseApiService apiService = RetrofitClient.getInstance().create(CourseApiService.class);
        repository = new CourseRepository(apiService);
        colorStore = new ColorStore(requireContext());

        // ViewModel 초기화 (공유된 뷰모델)
        sharedViewModel = new ViewModelProvider(requireActivity()).get(CourseViewModel.class);
        // 시간표 블록을 담을 레이아웃 참조
        blockLayer = view.findViewById(R.id.layer_blocks);
        cardEmpty = view.findViewById(R.id.card_timetable_empty);

        layoutPeriodRows = view.findViewById(R.id.layout_period_rows);
        createPeriodRows();
        updatePeriodLabels();
        // 교시 시각 설정 시트에서 저장하면 왼쪽 열 시각을 바로 바꾼다.
        getChildFragmentManager().setFragmentResultListener(PeriodTimeBottomSheet.RESULT_KEY,
                getViewLifecycleOwner(), (key, result) -> updatePeriodLabels());

        View btnMore = view.findViewById(R.id.btn_timetable_more);
        btnMore.setOnClickListener(this::showMoreMenu);

        ImageButton btnAddCourse = view.findViewById(R.id.btn_add_course);
        btnAddCourse.setOnClickListener(v -> {
            // 1. 바텀 시트 객체 생성
            CourseEditBottomSheet bottomSheet = CourseEditBottomSheet.newInstance(CURRENT_SEMESTER);
            // 2. 수정 완료 콜백 설정 (새 과목이니까 courseId
            bottomSheet.setSetupData(null,(request,courseId,colorNumber,onSaved,onFailed)->{
                sharedViewModel.requestCreateCourse(request, created -> {
                    assignColorToNewCourse(created);
                    onSaved.run();
                }, onFailed);
            });
            bottomSheet.show(getChildFragmentManager(), "CourseEditBottomSheet");
        });

        spinnerSemester = view.findViewById(R.id.spinner_semester);
        // 🌟 1. 스피너에 넣을 학기 목록 만들기
        String[] semesters = {
                "1학년 1학기", "1학년 2학기",
                "2학년 1학기", "2학년 2학기",
                "3학년 1학기", "3학년 2학기",
                "4학년 1학기", "4학년 2학기"
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, semesters);
        spinnerSemester.setAdapter(adapter);

        // 🌟 2. 스피너 선택 이벤트 리스너 달기 (학기를 바꿀 때마다 실행됨!)
        spinnerSemester.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                CURRENT_SEMESTER = semesters[position];
                courseList = sharedViewModel.getCoursesBySemester(CURRENT_SEMESTER); // 선택된 학기에 해당하는 과목 리스트로 업데이트
                // 선택된 학기가 바뀌었으니, 시간표 엔진 가동!
                refreshTimetableUI();
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        // 이러닝 과목 리스트
        layoutElearning = view.findViewById(R.id.layout_elearning_list);
        tvElearningHeader = view.findViewById(R.id.tv_elearning_header);

        // 뷰를 모두 찾은 뒤에 관찰을 시작해야 첫 알림에서 빈 뷰를 건드리지 않는다.
        // 목록이 0개가 되어도 다시 그려야 마지막으로 지운 과목이 화면에 남지 않는다.
        sharedViewModel.getAllCourses().observe(getViewLifecycleOwner(), courses -> {
            courseList = sharedViewModel.getCoursesBySemester(CURRENT_SEMESTER);
            refreshTimetableUI();
        });
        sharedViewModel.getErrorEvent().observe(getViewLifecycleOwner(), event -> {
            String message = event.getContentIfNotHandled();
            if (message != null) showErrorMessage(message);
        });
    }

    // =========================================================================
    // 일정 추가
    // =========================================================================
    private void addSchedule(Course course,RelativeLayout blockLayer,int colorNumber){
        // 격자 줄(item_period_row)과 같은 dimen 값을 써야 블록이 칸에 맞는다.
        int timeColumnWidth = getResources().getDimensionPixelSize(R.dimen.timetable_label_width);
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int dayWidth = (screenWidth - timeColumnWidth) / 5; // 5일 기준
        int timeHeight = getResources().getDimensionPixelSize(R.dimen.timetable_row_height); // 한 교시 줄 높이

        for(CourseTime time : course.getTimes()) {
            View block = getLayoutInflater().inflate(R.layout.item_course_block, blockLayer, false);

            TextView tvTitle = block.findViewById(R.id.tv_block_title);
            TextView tvprofessor = block.findViewById(R.id.tv_block_professor);
            tvTitle.setText(course.getTitle());
            tvprofessor.setText(course.getProfessor());
            applyBlockColor(block, tvTitle, tvprofessor, colorNumber);

            int marginLeft = timeColumnWidth + (time.getDayOfWeek() * dayWidth);
            int marginTop = (time.getStartTime() - 1) * timeHeight;
            int blockHeight = time.getEndTime() * timeHeight;

            RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(dayWidth, blockHeight);
            params.leftMargin = marginLeft;
            params.topMargin = marginTop;
            params.rightMargin = dpToPx(1);  // 우측 여백 살짝
            params.bottomMargin = dpToPx(1); // 하단 여백 살짝

            block.setLayoutParams(params);
            block.setOnClickListener(v -> {
                showCourseBottomSheet(course);
            });
            blockLayer.addView(block);
        }
    }
    // =========================================================================
    // 교시 줄 (왼쪽 열: 교시 번호 + 시작 시각)
    // =========================================================================
    private void createPeriodRows() {
        LayoutInflater inflater = getLayoutInflater();
        for (int period = 1; period <= PeriodTimeCalculator.PERIOD_COUNT; period++) {
            View row = inflater.inflate(R.layout.item_period_row, layoutPeriodRows, false);
            TextView tvNumber = row.findViewById(R.id.tv_period_number);
            tvNumber.setText(String.valueOf(period));
            layoutPeriodRows.addView(row);
        }
    }

    /** 저장된 교시 시각 설정으로 각 줄의 시작 시각을 다시 쓴다. */
    private void updatePeriodLabels() {
        List<Integer> startMinutes =
                PeriodTimeCalculator.startMinutes(new PeriodTimeStore(requireContext()).load());
        for (int i = 0; i < layoutPeriodRows.getChildCount(); i++) {
            TextView tvStart = layoutPeriodRows.getChildAt(i).findViewById(R.id.tv_period_start);
            tvStart.setText(PeriodTimeCalculator.formatTime(startMinutes.get(i)));
        }
    }

    private void showMoreMenu(View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.inflate(R.menu.timetable_menu);
        // 학기 변경·과목 추가는 상단 바의 학기 선택과 "+" 버튼이 이미 맡고 있다.
        popup.getMenu().findItem(R.id.action_change_semester).setVisible(false);
        popup.getMenu().findItem(R.id.action_add_course).setVisible(false);
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_period_time) {
                new PeriodTimeBottomSheet().show(getChildFragmentManager(), "PeriodTimeBottomSheet");
                return true;
            }
            return false;
        });
        popup.show();
    }

    // =========================================================================
    // UI 새로고침 함수 (과목 추가/수정/삭제 후 호출)
    // =========================================================================
    private void refreshTimetableUI() {

        List<Course> gridCourses = new ArrayList<>();      // 표에 그릴 과목들
        List<Course> elearningCourses = new ArrayList<>(); // 하단에 뺄 과목들
        for (Course c : courseList) {
            if (c.isOnline()) elearningCourses.add(c);
            else gridCourses.add(c);
        }
        Map<Long, Integer> colors = ensureCourseColors(courseList);
        // 🎨 1. 기존에 그려진 블록들 제거 (깨끗이 청소)
        blockLayer.removeAllViews();
        // 🎨 2. 업데이트된 리스트(localCourseList)를 보고 처음부터 다시 예쁘게 그리기
        for (Course c : gridCourses) {
            Integer colorNumber = colors.get(c.getId());
            addSchedule(c, blockLayer, colorNumber != null ? colorNumber : ColorPalette.NONE);
        }
        showElearningList(elearningCourses, colors);
        // 온라인 과목만 있어도 "과목 없음"이 아니므로 학기 전체 목록으로 판단한다.
        boolean showEmpty = EmptyState.shouldShow(sharedViewModel.getHasLoaded().getValue(), courseList);
        cardEmpty.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
    }

    private void showElearningList(List<Course> elearningCourses, Map<Long, Integer> colors) {
        layoutElearning.removeAllViews();
        int visibility = elearningCourses.isEmpty() ? View.GONE : View.VISIBLE;
        tvElearningHeader.setVisibility(visibility);
        layoutElearning.setVisibility(visibility);
        for (Course c : elearningCourses) {
            Integer colorNumber = colors.get(c.getId());
            layoutElearning.addView(createElearningItem(c, colorNumber != null ? colorNumber : ColorPalette.NONE));
        }
    }

    private View createElearningItem(Course course, int colorNumber) {
        View item = getLayoutInflater().inflate(R.layout.item_elearning_vertical, layoutElearning, false);
        View colorBar = item.findViewById(R.id.view_elearning_color);
        TextView tvTitle = item.findViewById(R.id.tv_elearning_item_title);
        TextView tvProfessor = item.findViewById(R.id.tv_elearning_item_professor);

        colorBar.setBackgroundColor(PaletteColors.background(requireContext(), colorNumber));
        tvTitle.setText(course.getTitle());
        String professor = course.getProfessor();
        if (professor != null && !professor.trim().isEmpty()) {
            tvProfessor.setText(professor);
            tvProfessor.setVisibility(View.VISIBLE);
        }
        item.setOnClickListener(v -> showCourseBottomSheet(course));
        return item;
    }

    // =========================================================================
    // 📋 과목 클릭 시 -> 상세 정보 + 수정/삭제 선택지 바텀 시트로 띄우기
    // =========================================================================
    private void showCourseBottomSheet(Course course) {
        // 1. 바텀 시트 객체 생성
        CourseBottomSheet bottomSheet = new CourseBottomSheet();
        // 2. 과목 데이터와 클릭 리스너 설정
        bottomSheet.setCourseData(course, new CourseBottomSheet.CourseActionListener() {
            @Override
            public void onEditClick(Course course) {
                CourseEditBottomSheet editBottomSheet = CourseEditBottomSheet.newInstance(CURRENT_SEMESTER);
                editBottomSheet.setCurrentColor(colorStore.getCourseColor(course.getId()));
                editBottomSheet.setSetupData(course,(request,courseId,colorNumber,onSaved,onFailed)->{
                    sharedViewModel.requestUpdateCourse(courseId, request, id -> {
                        colorStore.setCourseColor(id, colorNumber);
                        onSaved.run();
                    }, onFailed);
                });
                editBottomSheet.show(getChildFragmentManager(), "CourseEditBottomSheet");
            }
            @Override
            public void onDeleteClick(Course course, Runnable onDeleted, Runnable onFailed) {
                sharedViewModel.requestDeleteCourse(course.getId(), id -> {
                    colorStore.removeCourseColor(id);
                    onDeleted.run();
                }, onFailed);
            }
        });

        // 프래그먼트 매니저를 통해 화면에 띄웁니다!
        bottomSheet.show(getChildFragmentManager(), "CourseBottomSheet");
    }

    // =========================================================================
    // 실패 알림
    // =========================================================================
    // 시트가 열려 있으면 시트가 화면을 덮으므로 시트 위에 띄우고, 아니면 하단 탭 바로 위에 띄운다.
    private void showErrorMessage(String message) {
        ErrorMessageHost openSheet = findOpenSheet();
        if (openSheet != null) {
            openSheet.showErrorMessage(message);
        } else {
            ErrorSnackbar.show(requireView(), message, requireActivity().findViewById(R.id.bottom_navigation));
        }
    }

    // 나중에 연 시트가 위에 있으므로 뒤에서부터 찾는다.
    @Nullable
    private ErrorMessageHost findOpenSheet() {
        List<Fragment> children = getChildFragmentManager().getFragments();
        for (int i = children.size() - 1; i >= 0; i--) {
            Fragment child = children.get(i);
            if (child instanceof ErrorMessageHost && child.getView() != null && !child.isRemoving()) {
                return (ErrorMessageHost) child;
            }
        }
        return null;
    }

    // =========================================================================
    // 과목 색
    // =========================================================================
    /** 학기 과목들의 저장된 색을 읽고, 색이 없는 과목은 이 학기에서 덜 쓴 색으로 배정·저장한다. */
    private Map<Long, Integer> ensureCourseColors(List<Course> courses) {
        List<Long> ids = new ArrayList<>();
        Map<Long, Integer> colors = new HashMap<>();
        for (Course c : courses) {
            if (c.getId() == null) continue;
            ids.add(c.getId());
            colors.put(c.getId(), colorStore.getCourseColor(c.getId()));
        }
        Map<Long, Integer> assigned = ColorPalette.assignMissingCourseColors(ids, colors);
        for (Map.Entry<Long, Integer> entry : assigned.entrySet()) {
            colorStore.setCourseColor(entry.getKey(), entry.getValue());
            colors.put(entry.getKey(), entry.getValue());
        }
        return colors;
    }

    // 새 과목은 아직 목록에 들어가기 전이라, 같은 학기 기존 과목들의 색만 보고 고른다.
    private void assignColorToNewCourse(Course created) {
        if (created.getId() == null) return;
        List<Integer> used = new ArrayList<>();
        for (Course c : sharedViewModel.getCoursesBySemester(created.getSemester())) {
            if (c.getId() != null) used.add(colorStore.getCourseColor(c.getId()));
        }
        colorStore.setCourseColor(created.getId(), ColorPalette.pickForCourse(used));
    }

    private void applyBlockColor(View block, TextView tvTitle, TextView tvProfessor, int colorNumber) {
        ((MaterialCardView) block).setCardBackgroundColor(PaletteColors.background(requireContext(), colorNumber));
        int textColor = PaletteColors.text(requireContext(), colorNumber);
        tvTitle.setTextColor(textColor);
        tvProfessor.setTextColor(textColor);
    }

    // 🪄 DP 단위를 실제 픽셀(PX)로 변환해 주는 마법의 함수
    private int dpToPx(int dp) {
        // 현재 스마트폰 화면의 밀도(Density) 값을 가져옵니다.
        float density = getResources().getDisplayMetrics().density;
        // dp 값에 밀도를 곱해서 실제 픽셀 값을 반환합니다. 반올림(Math.round) 처리.
        return Math.round(dp * density);
    }
}
