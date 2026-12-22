package com.example.timetable.lms;

/** LMS 응답 모양. 앱이 쓰는 값만 적어 나머지 개인정보는 읽지 않는다. */
final class LmsDtos {

    private LmsDtos() {
    }

    static final class User {
        Long id;
    }
}
