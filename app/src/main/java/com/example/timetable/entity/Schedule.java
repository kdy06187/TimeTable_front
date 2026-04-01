package com.example.timetable.entity;

public class Schedule {
    private Long id;
    private String title;
    private String memo;
    private String startTime; // ISO 8601 형식의 문자열 (예: "2024-07-01T10:00:00")
    private String endTime;   // ISO 8601 형식의 문자열 (예: "2024-07-01T11:00:00")

    public Schedule(Long id,String title, String memo, String startTime, String endTime) {
        this.id = id;
        this.title = title;
        this.memo = memo;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getMemo() {
        return memo;
    }

    public String getStartTime() {
        return startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public String getStartDate() {
        return startTime.substring(0, 10);
    }

    public String getEndDate() {
        return endTime.substring(0, 10);
    }

    public int getStartYear() {
        return Integer.parseInt(startTime.substring(0, 4));
    }

    public int getStartMonth() {
        return Integer.parseInt(startTime.substring(5, 7));
    }

    public int getStartDay() {
        return Integer.parseInt(startTime.substring(8, 10));
    }

    public int getEndYear() {
        return Integer.parseInt(endTime.substring(0, 4));
    }

    public int getEndMonth() {
        return Integer.parseInt(endTime.substring(5, 7));
    }

    public int getEndDay() {
        return Integer.parseInt(endTime.substring(8, 10));
    }

    public String getDisplayStartTime() {
        return startTime.substring(11, 16);
    }

    public String getDisplayEndTime() {
        return endTime.substring(11, 16);
    }
}
