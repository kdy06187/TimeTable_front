package com.example.timetable.dto;

import java.util.List;

public class CourseCreateRequestDto {
    private String semester;
    private String title;
    private String professor;
    private String room;

    private Boolean isOnline;

    // null이면 JSON에서 빠진다. 수정 요청에서는 "학점은 그대로 두라"는 뜻이 된다.
    private Integer credit;

    private List<CourseTimeDto> times;

    public CourseCreateRequestDto(String semester, String title, String professor, String room,
                                  Boolean isOnline,
                                  List<CourseTimeDto> times) {
        this(semester, title, professor, room, isOnline, null, times);
    }

    public CourseCreateRequestDto(String semester, String title, String professor, String room,
                                  Boolean isOnline, Integer credit,
                                  List<CourseTimeDto> times) {
        this.semester = semester;
        this.title = title;
        this.professor = professor;
        this.room = room;
        this.isOnline = isOnline;
        this.credit = credit;
        this.times = times;
    }

    public Integer getCredit() {
        return credit;
    }

    public List<CourseTimeDto> getTimes() {
        return times;
    }
}
