package com.example.timetable.entity;

import androidx.annotation.Nullable;

import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.CourseTimeDto;
import com.example.timetable.dto.Grade;

import java.util.List;

public class Course {
    private Long id;
    private String semester;
    private String title;
    private String professor;
    private String room;
    @Nullable
    private int credit;
    private boolean isMajor;
    private boolean isOnline;
    @Nullable
    private Grade grade;

    private List<CourseTime> times;

    public Course(Long id, String semester, String title, String professor, String room,int credit,
                  boolean isMajor, boolean isOnline, Grade grade, List<CourseTime> times) {
        this.id = id;
        this.semester = semester;
        this.title = title;
        this.professor = professor;
        this.room = room;
        this.credit = credit;
        this.isMajor = isMajor;
        this.isOnline = isOnline;
        this.grade = grade;
        this.times = times;
    }
    public void setCourseData(Long id, String semester, String title, String professor, String room,int credit,
                              boolean isMajor, boolean isOnline, Grade grade, List<CourseTime> times){
        this.id = id;
        this.semester = semester;
        this.title = title;
        this.professor = professor;
        this.room = room;
        this.credit = credit;
        this.isMajor = isMajor;
        this.isOnline = isOnline;
        this.grade = grade;
        this.times = times;
    }

    public Long getId() {
        return id;
    }

    public String getSemester() {
        return semester;
    }

    public String getTitle() {
        return title;
    }

    public String getProfessor() {
        return professor;
    }

    public String getRoom() {
        return room;
    }

    public int getCredit() {
        return credit;
    }

    public boolean isMajor() {
        return isMajor;
    }

    public boolean isOnline() {
        return isOnline;
    }

    public Grade getGrade() {
        return grade;
    }

    public List<CourseTime> getTimes() {
        return times;
    }
}
