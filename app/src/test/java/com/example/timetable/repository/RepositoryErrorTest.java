package com.example.timetable.repository;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.Grade;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.entity.Course;
import com.example.timetable.entity.Schedule;
import com.example.timetable.network.ApiError;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.ScheduleApiService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

// 완료 기준 (1)(3) 검증: 400·404·500 오류 응답, 연결 끊김, 2xx 성공 응답에 대한 Repository 콜백 전달과 요청 경로 확인
public class RepositoryErrorTest {

    private static final long TIMEOUT_SECONDS = 5L;
    private static final String EXPECTED_NETWORK_MESSAGE =
            "서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요.";

    private MockWebServer server;
    private CourseRepository courseRepository;
    private ScheduleRepository scheduleRepository;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();

        OkHttpClient client = new OkHttpClient.Builder()
                .retryOnConnectionFailure(false)
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .writeTimeout(2, TimeUnit.SECONDS)
                .build();

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build();

        courseRepository = new CourseRepository(retrofit.create(CourseApiService.class));
        scheduleRepository = new ScheduleRepository(retrofit.create(ScheduleApiService.class));
    }

    @After
    public void tearDown() throws IOException {
        if (server != null) {
            server.shutdown();
        }
    }

    // 과목 생성 요청이 400 오류 JSON을 받으면 onFailure에 서버 code와 message를 넘긴다.
    @Test
    public void courseCreate_on400ErrorJson_callsOnFailureWithCodeAndMessage() throws InterruptedException {
        server.enqueue(new MockResponse()
                .setResponseCode(400)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"code\":\"VALIDATION_FAILED\",\"message\":\"과목명을 입력해 주세요.\"}"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean succeeded = new AtomicBoolean(false);
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        CourseCreateRequestDto request = new CourseCreateRequestDto(
                "2026-1", "", "김교수", "공학관 101", false, Collections.emptyList()
        );
        courseRepository.createCourse(request, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto data) {
                succeeded.set(true);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertFalse(succeeded.get());
        assertNotNull(capturedError.get());
        assertEquals("VALIDATION_FAILED", capturedError.get().getCode());
        assertEquals("과목명을 입력해 주세요.", capturedError.get().getMessage());
        assertFalse(capturedError.get().isNotFound());
    }

    // 과목 삭제 요청이 404 오류 JSON을 받으면 onFailure가 호출되고 DELETE /api/courses/{id} 경로로 요청된다.
    @Test
    public void courseDelete_on404ErrorJson_callsOnFailureAndSendsExpectedDeletePath() throws InterruptedException {
        server.enqueue(new MockResponse()
                .setResponseCode(404)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"code\":\"COURSE_NOT_FOUND\",\"message\":\"과목을 찾을 수 없습니다.\"}"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean succeeded = new AtomicBoolean(false);
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        courseRepository.deleteCourse(42L, new CourseRepository.ActionCallback() {
            @Override
            public void onSuccess() {
                succeeded.set(true);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertFalse(succeeded.get());
        assertNotNull(capturedError.get());
        assertEquals("COURSE_NOT_FOUND", capturedError.get().getCode());
        assertEquals("과목을 찾을 수 없습니다.", capturedError.get().getMessage());
        assertTrue(capturedError.get().isNotFound());

        RecordedRequest recordedRequest = server.takeRequest(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull(recordedRequest);
        assertEquals("DELETE", recordedRequest.getMethod());
        assertEquals("/api/courses/42", recordedRequest.getPath());
    }

    // 과목 목록 조회가 500 오류 JSON을 받으면 onFailure에 서버 code와 message를 넘긴다.
    @Test
    public void courseFetchAll_on500ErrorJson_callsOnFailureWithCodeAndMessage() throws InterruptedException {
        server.enqueue(new MockResponse()
                .setResponseCode(500)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"code\":\"INTERNAL_ERROR\",\"message\":\"서버 내부 오류가 발생했습니다.\"}"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<List<Course>> capturedData = new AtomicReference<>();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        courseRepository.fetchAllCourses(new CourseRepository.DataCallback<List<Course>>() {
            @Override
            public void onSuccess(List<Course> data) {
                capturedData.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertNull(capturedData.get());
        assertNotNull(capturedError.get());
        assertEquals("INTERNAL_ERROR", capturedError.get().getCode());
        assertEquals("서버 내부 오류가 발생했습니다.", capturedError.get().getMessage());
    }

    // 과목 목록 조회 중 연결이 끊기면 onFailure에 NETWORK 코드와 연결 안내 문장을 넘긴다.
    @Test
    public void courseFetchAll_onDisconnect_callsOnFailureWithNetworkError() throws InterruptedException {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<List<Course>> capturedData = new AtomicReference<>();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        courseRepository.fetchAllCourses(new CourseRepository.DataCallback<List<Course>>() {
            @Override
            public void onSuccess(List<Course> data) {
                capturedData.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertNull(capturedData.get());
        assertNotNull(capturedError.get());
        assertEquals(ApiError.CODE_NETWORK, capturedError.get().getCode());
        assertEquals(EXPECTED_NETWORK_MESSAGE, capturedError.get().getMessage());
    }

    // 과목 목록 조회가 200 응답을 받으면 매핑된 Course 목록으로 onSuccess를 호출한다.
    @Test
    public void courseFetchAll_on200Json_callsOnSuccessWithMappedCourses() throws InterruptedException {
        String body = "[{\"id\":1,\"semester\":\"2026-1\",\"title\":\"알고리즘\","
                + "\"professor\":\"김교수\",\"room\":\"공학관 101\",\"credit\":3,"
                + "\"isMajor\":true,\"isOnline\":false,\"grade\":\"A+\","
                + "\"times\":[{\"dayOfWeek\":1,\"timeStart\":9,\"timeEnd\":2}]}]";
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody(body));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<List<Course>> capturedData = new AtomicReference<>();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        courseRepository.fetchAllCourses(new CourseRepository.DataCallback<List<Course>>() {
            @Override
            public void onSuccess(List<Course> data) {
                capturedData.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertNull(capturedError.get());
        assertNotNull(capturedData.get());
        assertEquals(1, capturedData.get().size());

        Course course = capturedData.get().get(0);
        assertEquals(Long.valueOf(1L), course.getId());
        assertEquals("2026-1", course.getSemester());
        assertEquals("알고리즘", course.getTitle());
        assertEquals(Grade.A_PLUS, course.getGrade());
        assertEquals(1, course.getTimes().size());
        assertEquals(9, course.getTimes().get(0).getStartTime());
        assertEquals(2, course.getTimes().get(0).getEndTime());
    }

    // 과목 삭제 요청이 204 성공 응답을 받으면 onSuccess가 호출되고 DELETE /api/courses/{id} 경로로 요청된다.
    @Test
    public void courseDelete_on204Success_callsOnSuccessAndSendsExpectedDeletePath() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(204));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean succeeded = new AtomicBoolean(false);
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        courseRepository.deleteCourse(7L, new CourseRepository.ActionCallback() {
            @Override
            public void onSuccess() {
                succeeded.set(true);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertTrue(succeeded.get());
        assertNull(capturedError.get());

        RecordedRequest recordedRequest = server.takeRequest(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull(recordedRequest);
        assertEquals("DELETE", recordedRequest.getMethod());
        assertEquals("/api/courses/7", recordedRequest.getPath());
    }

    // 일정 생성 요청이 400 오류 JSON을 받으면 onFailure에 서버 code와 message를 넘긴다.
    @Test
    public void scheduleCreate_on400ErrorJson_callsOnFailureWithCodeAndMessage() throws InterruptedException {
        server.enqueue(new MockResponse()
                .setResponseCode(400)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"code\":\"VALIDATION_FAILED\",\"message\":\"종료 시간은 시작 시간보다 뒤여야 합니다.\"}"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<ScheduleResponseDto> capturedData = new AtomicReference<>();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        ScheduleCreateRequestDto request = new ScheduleCreateRequestDto(
                "팀 회의", "3층", "2026-05-01T12:00:00", "2026-05-01T10:00:00"
        );
        scheduleRepository.createSchedule(request, new ScheduleRepository.DataCallback<ScheduleResponseDto>() {
            @Override
            public void onSuccess(ScheduleResponseDto data) {
                capturedData.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertNull(capturedData.get());
        assertNotNull(capturedError.get());
        assertEquals("VALIDATION_FAILED", capturedError.get().getCode());
        assertEquals("종료 시간은 시작 시간보다 뒤여야 합니다.", capturedError.get().getMessage());
    }

    // 일정 삭제 요청이 404 오류 JSON을 받으면 onFailure에 SCHEDULE_NOT_FOUND를 넘기고 DELETE /api/schedules/{id}로 요청된다.
    @Test
    public void scheduleDelete_on404ErrorJson_callsOnFailureAndSendsExpectedDeletePath() throws InterruptedException {
        server.enqueue(new MockResponse()
                .setResponseCode(404)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"code\":\"SCHEDULE_NOT_FOUND\",\"message\":\"일정을 찾을 수 없습니다.\"}"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean succeeded = new AtomicBoolean(false);
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        scheduleRepository.deleteSchedule(15L, new ScheduleRepository.ActionCallback() {
            @Override
            public void onSuccess() {
                succeeded.set(true);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertFalse(succeeded.get());
        assertNotNull(capturedError.get());
        assertEquals("SCHEDULE_NOT_FOUND", capturedError.get().getCode());
        assertEquals("일정을 찾을 수 없습니다.", capturedError.get().getMessage());
        assertTrue(capturedError.get().isNotFound());

        RecordedRequest recordedRequest = server.takeRequest(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull(recordedRequest);
        assertEquals("DELETE", recordedRequest.getMethod());
        assertEquals("/api/schedules/15", recordedRequest.getPath());
    }

    // 일정 수정 요청이 500 오류 JSON을 받으면 onFailure에 서버 code와 message를 넘긴다.
    @Test
    public void scheduleUpdate_on500ErrorJson_callsOnFailureWithCodeAndMessage() throws InterruptedException {
        server.enqueue(new MockResponse()
                .setResponseCode(500)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"code\":\"INTERNAL_ERROR\",\"message\":\"일시적인 서버 오류가 발생했습니다.\"}"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean succeeded = new AtomicBoolean(false);
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        ScheduleCreateRequestDto request = new ScheduleCreateRequestDto(
                "팀 회의", "3층", "2026-05-01T10:00:00", "2026-05-01T11:00:00"
        );
        scheduleRepository.updateSchedule(3L, request, new ScheduleRepository.DataCallback<ScheduleResponseDto>() {
            @Override
            public void onSuccess(ScheduleResponseDto data) {
                succeeded.set(true);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertFalse(succeeded.get());
        assertNotNull(capturedError.get());
        assertEquals("INTERNAL_ERROR", capturedError.get().getCode());
        assertEquals("일시적인 서버 오류가 발생했습니다.", capturedError.get().getMessage());
    }

    // 일정 목록 조회 중 연결이 끊기면 onFailure에 NETWORK 코드와 연결 안내 문장을 넘긴다.
    @Test
    public void scheduleFetch_onDisconnect_callsOnFailureWithNetworkError() throws InterruptedException {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<List<Schedule>> capturedData = new AtomicReference<>();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        scheduleRepository.fetchSchedule(new ScheduleRepository.DataCallback<List<Schedule>>() {
            @Override
            public void onSuccess(List<Schedule> data) {
                capturedData.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertNull(capturedData.get());
        assertNotNull(capturedError.get());
        assertEquals(ApiError.CODE_NETWORK, capturedError.get().getCode());
        assertEquals(EXPECTED_NETWORK_MESSAGE, capturedError.get().getMessage());
    }

    // 일정 목록 조회가 200 응답을 받으면 매핑된 Schedule 목록으로 onSuccess를 호출한다.
    @Test
    public void scheduleFetch_on200Json_callsOnSuccessWithMappedSchedules() throws InterruptedException {
        String body = "[{\"id\":10,\"title\":\"팀 회의\",\"memo\":\"3층\","
                + "\"startTime\":\"2026-05-01T10:00:00\",\"endTime\":\"2026-05-01T11:00:00\"}]";
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody(body));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<List<Schedule>> capturedData = new AtomicReference<>();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        scheduleRepository.fetchSchedule(new ScheduleRepository.DataCallback<List<Schedule>>() {
            @Override
            public void onSuccess(List<Schedule> data) {
                capturedData.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertNull(capturedError.get());
        assertNotNull(capturedData.get());
        assertEquals(1, capturedData.get().size());

        Schedule schedule = capturedData.get().get(0);
        assertEquals(Long.valueOf(10L), schedule.getId());
        assertEquals("팀 회의", schedule.getTitle());
        assertEquals("3층", schedule.getMemo());
        assertEquals("2026-05-01T10:00:00", schedule.getStartTime());
        assertEquals("2026-05-01T11:00:00", schedule.getEndTime());
    }
}
