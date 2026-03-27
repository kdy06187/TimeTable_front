package com.example.timetable.dto;

public class ScheduleCreateRequestDto {
    private String title;
    private String memo;
    private String startTime; // ISO 8601 형식의 문자열 (예: "2024-07-01T10:00:00")
    private String endTime;   // ISO 8601 형식의 문자열 (예: "2024-07-01T11:00:00")

    public ScheduleCreateRequestDto(String title, String memo, String startTime, String endTime) {
        this.title = title;
        this.memo = memo;
        this.startTime = startTime;
        this.endTime = endTime;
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
}
