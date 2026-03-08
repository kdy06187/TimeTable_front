package com.example.timetable.mapper;

import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.CourseTimeDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;

import java.util.ArrayList;
import java.util.List;

public class CourseMapper {
    public static Course toEntity(CourseResponseDto dto){
        List<CourseTime> times = new ArrayList<>();

        if(dto.getTimes() != null){
            for(CourseTimeDto timeDto : dto.getTimes()){
                times.add(new CourseTime(
                        timeDto.getDayOfWeek(),
                        timeDto.getStartTime(),
                        timeDto.getEndTime()
                ));
            }
        }
        return new Course(
                dto.getId(),
                dto.getSemester(),
                dto.getTitle(),
                dto.getProfessor(),
                dto.getRoom(),
                dto.getCredit(),
                dto.isMajor(),
                dto.isOnline(),
                dto.getGrade(),
                times
        );
    }

    public static List<Course> toEntityList(List<CourseResponseDto> dtos){
        List<Course> course = new ArrayList<>();
        if(dtos != null){
            for(CourseResponseDto dto : dtos){
                course.add(toEntity(dto));
            }
        }
        return course;
    }
}
