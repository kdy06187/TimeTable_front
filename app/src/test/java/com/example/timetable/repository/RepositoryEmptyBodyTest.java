package com.example.timetable.repository;

import com.example.timetable.dto.CourseCreateRequestDto;
import com.example.timetable.dto.CourseGradeUpdateRequestDto;
import com.example.timetable.dto.CourseResponseDto;
import com.example.timetable.dto.ScheduleCreateRequestDto;
import com.example.timetable.dto.ScheduleResponseDto;
import com.example.timetable.network.ApiError;
import com.example.timetable.network.CourseApiService;
import com.example.timetable.network.ScheduleApiService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

// 성공 상태 코드(200·201)인데 응답 본문이 비어 있을 때 저장소가 실패 콜백(UNKNOWN)만 호출하는지 검증한다.
public class RepositoryEmptyBodyTest {

    private static final long TIMEOUT_SECONDS = 5L;
    private static final String EXPECTED_UNKNOWN_MESSAGE =
            "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.";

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

    private static CourseCreateRequestDto sampleCourseRequest() {
        return new CourseCreateRequestDto(
                "2026-1", "알고리즘", "김교수", "공학관 101", false, 3, Collections.emptyList()
        );
    }

    // 과목 생성 응답이 201인데 본문이 비어 있으면 UNKNOWN 오류로 실패 콜백만 호출된다.
    @Test
    public void courseCreate_on201EmptyBody_callsOnFailureWithUnknownAndDoesNotCallOnSuccess()
            throws InterruptedException {
        // GsonConverterFactory에서 HTTP 201 + response.body() == null 경로를 타도록 JSON null 본문을 반환한다.
        server.enqueue(new MockResponse()
                .setResponseCode(201)
                .addHeader("Content-Type", "application/json")
                .setBody("null"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        courseRepository.createCourse(sampleCourseRequest(), new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto data) {
                successCount.incrementAndGet();
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                failureCount.incrementAndGet();
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        assertNotNull(capturedError.get());
        assertEquals(ApiError.CODE_UNKNOWN, capturedError.get().getCode());
        assertEquals(EXPECTED_UNKNOWN_MESSAGE, capturedError.get().getMessage());
        assertFalse(capturedError.get().isNotFound());

        RecordedRequest recordedRequest = server.takeRequest(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull(recordedRequest);
        assertEquals("POST", recordedRequest.getMethod());
        assertEquals("/api/courses", recordedRequest.getPath());
    }

    // 과목 수정 응답이 200인데 본문이 비어 있으면 UNKNOWN 오류로 실패 콜백만 호출된다.
    @Test
    public void courseUpdate_on200EmptyBody_callsOnFailureWithUnknownAndDoesNotCallOnSuccess()
            throws InterruptedException {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("null"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        courseRepository.updateCourse(1L, sampleCourseRequest(), new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto data) {
                successCount.incrementAndGet();
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                failureCount.incrementAndGet();
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        assertNotNull(capturedError.get());
        assertEquals(ApiError.CODE_UNKNOWN, capturedError.get().getCode());
        assertEquals(EXPECTED_UNKNOWN_MESSAGE, capturedError.get().getMessage());
        assertFalse(capturedError.get().isNotFound());

        RecordedRequest recordedRequest = server.takeRequest(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull(recordedRequest);
        assertEquals("PATCH", recordedRequest.getMethod());
        assertEquals("/api/courses/1", recordedRequest.getPath());
    }

    // 과목 성적 수정 응답이 200인데 본문이 비어 있으면 UNKNOWN 오류로 실패 콜백만 호출된다.
    @Test
    public void courseGradePatch_on200EmptyBody_callsOnFailureWithUnknownAndDoesNotCallOnSuccess()
            throws InterruptedException {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("null"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        CourseGradeUpdateRequestDto request = new CourseGradeUpdateRequestDto("A+", 3, true);
        courseRepository.updateCourseGrade(1L, request, new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto data) {
                successCount.incrementAndGet();
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                failureCount.incrementAndGet();
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        assertNotNull(capturedError.get());
        assertEquals(ApiError.CODE_UNKNOWN, capturedError.get().getCode());
        assertEquals(EXPECTED_UNKNOWN_MESSAGE, capturedError.get().getMessage());
        assertFalse(capturedError.get().isNotFound());

        RecordedRequest recordedRequest = server.takeRequest(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull(recordedRequest);
        assertEquals("PATCH", recordedRequest.getMethod());
        assertEquals("/api/courses/1/grade", recordedRequest.getPath());
    }

    // 일정 생성 응답이 201인데 본문이 비어 있으면 UNKNOWN 오류로 실패 콜백만 호출된다.
    @Test
    public void scheduleCreate_on201EmptyBody_callsOnFailureWithUnknownAndDoesNotCallOnSuccess()
            throws InterruptedException {
        server.enqueue(new MockResponse()
                .setResponseCode(201)
                .addHeader("Content-Type", "application/json")
                .setBody("null"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        ScheduleCreateRequestDto request = new ScheduleCreateRequestDto(
                "팀 회의", "3층", "2026-05-01T10:00:00", "2026-05-01T11:00:00"
        );
        scheduleRepository.createSchedule(request, new ScheduleRepository.DataCallback<ScheduleResponseDto>() {
            @Override
            public void onSuccess(ScheduleResponseDto data) {
                successCount.incrementAndGet();
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                failureCount.incrementAndGet();
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        assertNotNull(capturedError.get());
        assertEquals(ApiError.CODE_UNKNOWN, capturedError.get().getCode());
        assertEquals(EXPECTED_UNKNOWN_MESSAGE, capturedError.get().getMessage());
        assertFalse(capturedError.get().isNotFound());

        RecordedRequest recordedRequest = server.takeRequest(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull(recordedRequest);
        assertEquals("POST", recordedRequest.getMethod());
        assertEquals("/api/schedules", recordedRequest.getPath());
    }

    // 과목 수정 응답이 본문 없는 204일 때도 UNKNOWN 오류로 실패 콜백만 호출된다.
    @Test
    public void courseUpdate_on204NoContent_callsOnFailureWithUnknownAndDoesNotCallOnSuccess()
            throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(204));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicReference<ApiError> capturedError = new AtomicReference<>();

        courseRepository.updateCourse(2L, sampleCourseRequest(), new CourseRepository.DataCallback<CourseResponseDto>() {
            @Override
            public void onSuccess(CourseResponseDto data) {
                successCount.incrementAndGet();
                latch.countDown();
            }

            @Override
            public void onFailure(ApiError error) {
                failureCount.incrementAndGet();
                capturedError.set(error);
                latch.countDown();
            }
        });

        assertTrue("콜백이 5초 내에 호출되어야 합니다.", latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertEquals(0, successCount.get());
        assertEquals(1, failureCount.get());
        assertNotNull(capturedError.get());
        assertEquals(ApiError.CODE_UNKNOWN, capturedError.get().getCode());
        assertEquals(EXPECTED_UNKNOWN_MESSAGE, capturedError.get().getMessage());
        assertFalse(capturedError.get().isNotFound());
    }
}
