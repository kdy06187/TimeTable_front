package com.example.timetable.dto;

import com.google.gson.annotations.SerializedName;

import java.time.LocalTime;
import java.util.List;
import java.util.stream.Collectors;

public class CourseResponse {
    @SerializedName("id")
    private Long id;
    @SerializedName("semester")
    private String semester;
    @SerializedName("title")
    private String title;
    @SerializedName("professor")
    private String professor;
    @SerializedName("credit")
    private Integer credit;
    @SerializedName("isMajor")
    private Boolean isMajor;
    @SerializedName("isOnline")
    private Boolean isOnline;
    @SerializedName("grade")
    private Grade grade;

    public Grade getGrade() {
        return grade;
    }

    public String getTitle() {
        return title;
    }

    public Long getId() {
        return id;
    }

    public String getSemester() {
        return semester;
    }

    public String getProfessor() {
        return professor;
    }

    public Integer getCredit() {
        return credit;
    }

    public Boolean getMajor() {
        return isMajor;
    }

    public Boolean getOnline() {
        return isOnline;
    }
}
