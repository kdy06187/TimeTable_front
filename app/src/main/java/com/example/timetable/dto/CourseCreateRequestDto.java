package com.example.timetable.dto;

import java.util.List;

public class CourseCreateRequestDto {
    private String semester;
    private String title;
    private String professor;
    private String room;

    private Boolean isOnline;

    private List<CourseTimeDto> times;

    public CourseCreateRequestDto(String semester, String title, String professor, String room,
                                  Boolean isOnline,
                                  List<CourseTimeDto> times) {
        this.semester = semester;
        this.title = title;
        this.professor = professor;
        this.room = room;
        this.isOnline = isOnline;
        this.times = times;
    }
}
