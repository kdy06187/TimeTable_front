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

    // 이름이 비어 있으면 "'' 과목이"처럼 어색해지므로 "이 과목이"로 바꾼다.
    private static String subject(String name, String kind) {
        if (name == null || name.trim().isEmpty()) {
            return "이 " + kind + "이";
        }
        return "'" + name.trim() + "' " + kind + "이";
    }
}
