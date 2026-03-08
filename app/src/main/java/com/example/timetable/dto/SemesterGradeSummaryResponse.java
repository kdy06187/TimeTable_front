package com.example.timetable.dto;

import com.google.gson.annotations.SerializedName;

public class SemesterGradeSummaryResponse {
    @SerializedName("semester")
    private String semester; // 예: "2026-1"

    @SerializedName("totalGpa")
    private Double totalGpa; // 예: 4.5
    @SerializedName("totalEarnedCredits")
    private Integer totalEarnedCredits; // 예: 18

    public Integer getTotalEarnedCredits() {
        return totalEarnedCredits;
    }

    public Double getTotalGpa() {
        return totalGpa;
    }

    public String getSemester() {
        return semester;
    }


}
