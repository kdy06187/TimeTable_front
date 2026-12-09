package com.example.timetable.ui;

// 시트나 전체 화면이 탭 화면 위를 덮고 있을 때, 오류 알림을 자기 위에 띄우도록 맡는 화면.
public interface ErrorMessageHost {
    void showErrorMessage(String message);
}
