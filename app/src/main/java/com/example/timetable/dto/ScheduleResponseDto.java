package com.example.timetable.dto;

import com.google.gson.annotations.SerializedName;

public class ScheduleResponseDto {

    @SerializedName("id")
    private Long id;

    @SerializedName("title")
    private String title;

    @SerializedName("memo")
    private String memo;

    // 🌟 99% 확률로 범인인 부분!
    // 스프링 부트가 보내는 JSON 키 값("startTime")과 정확히 일치해야 합니다!
    @SerializedName("startTime")
    private String startTime;

    @SerializedName("endTime")
    private String endTime;

    public ScheduleResponseDto(Long id,String title, String memo, String startTime, String endTime) {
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
}
