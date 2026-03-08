package com.example.timetable.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.timetable.R;
import com.example.timetable.dto.CourseCreateRequest;
import com.example.timetable.dto.CourseResponse;
import com.example.timetable.dto.SemesterGradeSummaryResponse;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.ui.fragment.CalendarFragment;
import com.example.timetable.ui.fragment.TimetableFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.main);
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);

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
            else if (id == R.id.nav_calendar) {
                selectedFragment = new CalendarFragment(); // 빈 캘린더 프래그먼트
            }

            if (selectedFragment != null) {
                getSupportFragmentManager().beginTransaction()
                        .replace(R.id.fragment_container, selectedFragment)
                        .commit();
            }
            return true;
        });

    }

}