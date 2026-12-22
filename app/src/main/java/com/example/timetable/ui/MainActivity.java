package com.example.timetable.ui;

import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.ui.fragment.AssignmentListFragment;
import com.example.timetable.ui.fragment.CalendarFragment;
import com.example.timetable.ui.fragment.GpaFragment;
import com.example.timetable.ui.fragment.NoticeListFragment;
import com.example.timetable.ui.fragment.TimetableFragment;
import com.example.timetable.viewmodel.CourseViewModel;
import com.example.timetable.viewmodel.LmsViewModel;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {

    private LmsViewModel lmsViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.main);
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        keepBelowStatusBar(findViewById(R.id.fragment_container));
        keepBelowStatusBar(findViewById(R.id.full_screen_container));

        // Activity 범위로 만들어 두면 탭(프래그먼트)들이 같은 과목 목록을 함께 쓴다.
        new ViewModelProvider(this).get(CourseViewModel.class);
        // 과제 탭을 열지 않아도 탭 숫자가 보이도록 여기서 만든다.
        lmsViewModel = new ViewModelProvider(this, new LmsViewModel.Factory(this))
                .get(LmsViewModel.class);
        lmsViewModel.getUpcomingMissingCount().observe(this,
                count -> showAssignmentBadge(bottomNav, count));
        // 1. 앱 켜지면 처음에 시간표 보여주기
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragment_container, new TimetableFragment())
                    .commit();
        }
        // 2. 하단 탭 클릭 리스너
        bottomNav.setOnItemSelectedListener(item -> {
            Fragment selectedFragment = null;
            int id = item.getItemId();

            if (id == R.id.nav_timetable) {
                selectedFragment = new TimetableFragment();
            }
            else if(id == R.id.nav_gpa) {
                // 성적 계산 프래그먼트 (구현 예정)
                selectedFragment = new GpaFragment(); // 임시로 캘린더 프래그먼트 사용
            }
            else if (id == R.id.nav_calendar) {
                selectedFragment = new CalendarFragment(); // 빈 캘린더 프래그먼트
            }
            else if (id == R.id.nav_assignment) {
                selectedFragment = new AssignmentListFragment();
            }
            else if (id == R.id.nav_notice) {
                selectedFragment = new NoticeListFragment();
            }

            if (selectedFragment != null) {
                getSupportFragmentManager().beginTransaction()
                        .replace(R.id.fragment_container, selectedFragment)
                        .commit();
            }
            return true;
        });

    }

    @Override
    protected void onStart() {
        super.onStart();
        lmsViewModel.refreshIfStale();
    }

    private static void showAssignmentBadge(BottomNavigationView bottomNav, int count) {
        if (count == 0) {
            bottomNav.removeBadge(R.id.nav_assignment);
            return;
        }
        BadgeDrawable badge = bottomNav.getOrCreateBadge(R.id.nav_assignment);
        badge.setNumber(count);
        badge.setContentDescriptionQuantityStringsResource(R.plurals.missing_assignment_count);
    }

    // 위·좌우만 띄운다. 아래는 하단 탭과 일정 입력 화면의 버튼 줄이 스스로 띄우므로 여기서 더하면 두 번 띄워진다.
    private void keepBelowStatusBar(View container) {
        int baseLeft = container.getPaddingLeft();
        int baseTop = container.getPaddingTop();
        int baseRight = container.getPaddingRight();
        ViewCompat.setOnApplyWindowInsetsListener(container, (v, windowInsets) -> {
            int types = WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout();
            Insets insets = windowInsets.getInsets(types);
            v.setPadding(baseLeft + insets.left, baseTop + insets.top,
                    baseRight + insets.right, v.getPaddingBottom());
            // 적용한 위·좌우만 소비한다. 아래는 남겨 두어야 안쪽 화면이 아래 여백을 계산할 수 있다.
            return windowInsets.inset(insets.left, insets.top, insets.right, 0);
        });
    }

}