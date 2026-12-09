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

    private Integer credit;
    private boolean isMajor;
    private boolean isOnline;

    private Grade grade;

    private List<CourseTime> times;
    public Course(){

    }

    public Course(Long id, String semester, String title, String professor, String room,Integer credit,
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

    // 화면에서 값을 바꿔 서버에 보낼 때 원본(목록에 든 과목)을 건드리지 않으려고 쓴다.
    // 시간 목록은 바꾸지 않으므로 같은 리스트를 함께 쓴다.
    public Course copy() {
        return new Course(id, semester, title, professor, room, credit, isMajor, isOnline, grade, times);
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

    public void setSemester(String semester) {
        this.semester = semester;
    }

    public void setGrade(Grade grade) {
        this.grade = grade;
    }

    public void setMajor(boolean major) {
        isMajor = major;
    }

    public void setCredit(Integer credit) {
        this.credit = credit;
    }

    public Integer getCredit() {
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

    public void setTitle(String title) {
        this.title = title;
    }
}
