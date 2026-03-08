package com.example.timetable.dto;

import com.google.gson.annotations.SerializedName;

public class CourseTimeDto {
    @SerializedName("dayOfWeek")
    private int dayOfWeek;
    @SerializedName("timeStart")
    private int startTime;
    @SerializedName("timeEnd")
    private int endTime;

    public CourseTimeDto(int dayOfWeek, int startTime, int endTime) {
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public int getDayOfWeek() {
        return dayOfWeek;
    }

    public void setDayOfWeek(int dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    public int getStartTime() {
        return startTime;
    }

    public void setStartTime(int startTime) {
        this.startTime = startTime;
    }

    public int getEndTime() {
        return endTime;
    }

    public void setEndTime(int endTime) {
        this.endTime = endTime;
    }
}
