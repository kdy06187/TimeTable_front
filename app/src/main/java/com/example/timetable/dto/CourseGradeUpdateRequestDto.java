package com.example.timetable.dto;

import com.google.gson.annotations.SerializedName;

public class CourseGradeUpdateRequestDto {
    @SerializedName("letterGrade")
    private String letterGrade;
    private Integer credit;
    private Boolean isMajor;

    public CourseGradeUpdateRequestDto(String letterGrade, Integer credit, Boolean isMajor) {
        this.letterGrade = letterGrade;
        this.credit = credit;
        this.isMajor = isMajor;
    }

    public String getLetterGrade() {
        return letterGrade;
    }
}
