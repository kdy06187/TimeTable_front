package com.example.timetable.entity;

public class CourseTime {
    private int dayOfWeek;
    private int startTime;
    private int endTime;
    public CourseTime(int dayOfWeek, int startTime, int endTime) {
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public int getDayOfWeek() {
        return dayOfWeek;
    }

    public int getStartTime() {
        return startTime;
    }

    public int getEndTime() {
        return endTime;
    }
}
