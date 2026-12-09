package com.example.timetable;

import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.RetrofitClient;
import com.example.timetable.network.ScheduleApiService;
import com.example.timetable.repository.CourseRepository;
import com.example.timetable.repository.ScheduleRepository;

// Repository를 한곳에서 만들어 나눠 준다. 테스트는 set...ForTest로 가짜를 넣고 끝나면 reset()한다.
public final class ServiceLocator {
    private static CourseRepository courseRepository;
    private static ScheduleRepository scheduleRepository;

    private ServiceLocator() {
    }

    // ViewModel 생성(메인 스레드)과 테스트 교체가 다른 스레드에서 겹쳐도 안전하도록 동기화한다.
    public static synchronized CourseRepository courseRepository() {
        if (courseRepository == null) {
            CourseApiService api = RetrofitClient.getInstance().create(CourseApiService.class);
            courseRepository = new CourseRepository(api);
        }
        return courseRepository;
    }

    public static synchronized ScheduleRepository scheduleRepository() {
        if (scheduleRepository == null) {
            ScheduleApiService api = RetrofitClient.getInstance().create(ScheduleApiService.class);
            scheduleRepository = new ScheduleRepository(api);
        }
        return scheduleRepository;
    }

    public static synchronized void setCourseRepositoryForTest(CourseRepository repository) {
        courseRepository = repository;
    }

    public static synchronized void setScheduleRepositoryForTest(ScheduleRepository repository) {
        scheduleRepository = repository;
    }

    public static synchronized void reset() {
        courseRepository = null;
        scheduleRepository = null;
    }
}
