package com.example.timetable.network;

public class ApiError {
    public static final String CODE_NETWORK = "NETWORK";
    public static final String CODE_UNKNOWN = "UNKNOWN";

    private final String code;
    private final String message;

    public ApiError(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public String getCode() {
        return code;
    }

    // 화면에 그대로 보여 줄 한국어 문장
    public String getMessage() {
        return message;
    }

    // COURSE_NOT_FOUND·SCHEDULE_NOT_FOUND처럼 대상이 이미 없어진 경우.
    // 주소 자체가 틀린 NOT_FOUND는 목록을 다시 불러와도 소용없으므로 제외한다.
    public boolean isNotFound() {
        return code != null && code.endsWith("_NOT_FOUND");
    }
}
