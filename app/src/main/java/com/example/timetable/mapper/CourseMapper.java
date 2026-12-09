package com.example.timetable.mapper;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseGradeUpdateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.CourseTimeDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.CourseTime;

import java.util.ArrayList;
import java.util.List;

public class CourseMapper {
    public static Course toEntity(CourseResponseDto dto){
        List<CourseTime> times = toCourseTimeList(dto.getTimes());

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
    public static CourseCreateRequestDto EntityToCreateRequestDto(Course course){
        List<CourseTimeDto> times = toCourseTimeDtoList(course.getTimes());

        return new CourseCreateRequestDto(
                course.getSemester(),
                course.getTitle(),
                course.getProfessor(),
                course.getRoom(),
                course.isOnline(),
                course.getCredit(),
                times
        );
    }

    public static CourseGradeUpdateRequestDto EntityToGradeUpdateRequestDto(Course course){
        return new CourseGradeUpdateRequestDto(
                course.getGrade() == null ? null : course.getGrade().getLetter(),
                course.getCredit(),
                course.isMajor()
        );
    }
    private static List<CourseTimeDto> toCourseTimeDtoList(List<CourseTime> times){
        List<CourseTimeDto> timeDtos = new ArrayList<>();
        if(times != null){
            for(CourseTime time : times){
                timeDtos.add(new CourseTimeDto(
                        time.getDayOfWeek(),
                        time.getStartTime(),
                        time.getEndTime()
                ));
            }
        }
        return timeDtos;
    }

    private static List<CourseTime> toCourseTimeList(List<CourseTimeDto> timeDtos){
        List<CourseTime> times = new ArrayList<>();
        if(timeDtos != null){
            for(CourseTimeDto timeDto : timeDtos){
                times.add(new CourseTime(
                        timeDto.getDayOfWeek(),
                        timeDto.getStartTime(),
                        timeDto.getEndTime()
                ));
            }
        }
        return times;
    }
    // Course -> CourseGradeUpdateRequestDto 변환
}
