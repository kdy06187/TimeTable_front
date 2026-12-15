package com.example.timetable.utils;

/** 삭제 확인 창에 띄울 제목·본문 문장을 만든다. */
public final class DeleteConfirmText {
    private DeleteConfirmText() {}

    public static String courseTitle() {
        return "과목을 삭제할까요?";
    }

    public static String courseMessage(String courseName) {
        return subject(courseName, "과목") + " 시간표와 학점 계산에서 사라지며 되돌릴 수 없습니다.";
    }

    public static String scheduleTitle() {
        return "일정을 삭제할까요?";
    }

    public static String scheduleMessage(String scheduleTitle) {
        return subject(scheduleTitle, "일정") + " 캘린더에서 사라지며 되돌릴 수 없습니다.";
    }

    public static String semesterPeriodTitle() {
        return "기간을 삭제할까요?";
    }

    public static String semesterPeriodMessage(String semester) {
        return semesterName(semester) + " 기간이 삭제되며, 이 학기 수업이 캘린더에 표시되지 않습니다.";
    }

    // 학기 이름은 따옴표·"학기이"를 붙이면 어색해 subject() 대신 이름만 쓰고, 비어 있으면 "이 학기"로 바꾼다.
    private static String semesterName(String semester) {
        if (semester == null || semester.trim().isEmpty()) return "이 학기";
        return semester.trim();
    }

    // 이름이 비어 있으면 "'' 과목이"처럼 어색해지므로 "이 과목이"로 바꾼다.
    private static String subject(String name, String kind) {
        if (name == null || name.trim().isEmpty()) {
            return "이 " + kind + "이";
        }
        return "'" + name.trim() + "' " + kind + "이";
    }
}
