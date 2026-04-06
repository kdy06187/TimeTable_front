package com.example.timetable.mapper;

import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.Schedule;

import java.util.ArrayList;
import java.util.List;

public class ScheduleMapper {
    public static Schedule toEntity(ScheduleResponseDto dto){
        Schedule schedule = new Schedule(
                dto.getId(),
                dto.getTitle(),
                dto.getMemo(),
                dto.getStartTime(),
                dto.getEndTime()
        );
        return schedule;
    }
    public static Schedule toEntity(Long id, ScheduleCreateRequestDto dto){
        Schedule schedule = new Schedule(
                id,
                dto.getTitle(),
                dto.getMemo(),
                dto.getStartTime(),
                dto.getEndTime()
        );
        return schedule;
    }

    public static ScheduleResponseDto toResponseDto(Schedule schedule){
        ScheduleResponseDto dto = new ScheduleResponseDto(
                schedule.getId(),
                schedule.getTitle(),
                schedule.getMemo(),
                schedule.getStartTime(),
                schedule.getEndTime()
        );
        return dto;
    }
    public static ScheduleCreateRequestDto toRequestDto(Schedule schedule){
        ScheduleCreateRequestDto dto = new ScheduleCreateRequestDto(
                schedule.getTitle(),
                schedule.getMemo(),
                schedule.getStartTime(),
                schedule.getEndTime()
        );
        return dto;
    }

    public static List<Schedule> toEntityList(List<ScheduleResponseDto> dtos){
        List<Schedule> schedule = new ArrayList<>();
        if(dtos != null){
            for(ScheduleResponseDto dto : dtos){
                schedule.add(toEntity(dto));
            }
        }
        return schedule;
    }
}
