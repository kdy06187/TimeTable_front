package com.example.timetable.dto;

import java.util.List;

public class CourseCreateRequest {
    private String semester;
    private String title;
    private String professor;
    private String room;
    private Integer credit;
    private Boolean isMajor;
    private Boolean isOnline;

    private List<CourseTimeDto> times;

    public CourseCreateRequest(String semester, String title, String professor,String room,
                               Integer credit, Boolean isMajor, Boolean isOnline,
                               List<CourseTimeDto> times) {
        this.semester = semester;
        this.title = title;
        this.professor = professor;
        this.room = room;
        this.credit = credit;
        this.isMajor = isMajor;
        this.isOnline = isOnline;
        this.times = times;
    }
}
