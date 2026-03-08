package com.example.timetable.dto;

import com.google.gson.annotations.SerializedName;

public class CourseGradeUpdateRequest {
    @SerializedName("letterGrade")
    private String letterGrade;

    public CourseGradeUpdateRequest(String letterGrade) {
        this.letterGrade = letterGrade;
    }

    public String getLetterGrade() {
        return letterGrade;
    }
}
