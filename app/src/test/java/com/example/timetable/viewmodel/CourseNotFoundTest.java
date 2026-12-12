package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.Observer;

import com.example.timetable.dto.Grade;
import com.example.timetable.entity.Course;
import com.example.timetable.network.ApiError;
import com.example.timetable.repository.FakeCourseRepository;

import org.junit.Rule;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class CourseNotFoundTest {

    private static final String DEFAULT_NOT_FOUND_MESSAGE = "과목을 찾을 수 없습니다.";

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private static Course sampleCourse(Long id, String title) {
        return new Course(
                id,
                "2026-1",
                title,
                "김교수",
                "공학관 101",
                3,
                true,
                false,
                Grade.A_PLUS,
                Collections.emptyList()
        );
    }

    @Test
    public void notFoundMessage_withServerMessage_returnsServerMessage() {
        assertEquals("이미 삭제된 과목입니다.", CourseViewModel.notFoundMessage("이미 삭제된 과목입니다."));
    }

    @Test
    public void notFoundMessage_withSingleCharOrPaddedMessage_returnsOriginalMessage() {
        assertEquals("a", CourseViewModel.notFoundMessage("a"));
        assertEquals("  서버 문구  ", CourseViewModel.notFoundMessage("  서버 문구  "));
    }

    @Test
    public void notFoundMessage_withNullEmptyOrWhitespace_returnsDefaultMessage() {
        assertEquals(DEFAULT_NOT_FOUND_MESSAGE, CourseViewModel.notFoundMessage(null));
        assertEquals(DEFAULT_NOT_FOUND_MESSAGE, CourseViewModel.notFoundMessage(""));
        assertEquals(DEFAULT_NOT_FOUND_MESSAGE, CourseViewModel.notFoundMessage("   "));
        assertEquals(DEFAULT_NOT_FOUND_MESSAGE, CourseViewModel.notFoundMessage("\t\n "));
    }

    @Test
    public void notifyCourseNotFound_withServerMessageAndBlankInputs_publishesExpectedMessage() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>());
        CourseViewModel viewModel = new CourseViewModel(repository);

        viewModel.notifyCourseNotFound("삭제된 과목입니다.");
        Event<String> serverEvent = viewModel.getErrorEvent().getValue();
        assertNotNull(serverEvent);
        assertEquals("삭제된 과목입니다.", serverEvent.getContentIfNotHandled());

        viewModel.notifyCourseNotFound(null);
        Event<String> nullEvent = viewModel.getErrorEvent().getValue();
        assertNotNull(nullEvent);
        assertEquals(DEFAULT_NOT_FOUND_MESSAGE, nullEvent.getContentIfNotHandled());

        viewModel.notifyCourseNotFound("   ");
        Event<String> blankEvent = viewModel.getErrorEvent().getValue();
        assertNotNull(blankEvent);
        assertEquals(DEFAULT_NOT_FOUND_MESSAGE, blankEvent.getContentIfNotHandled());
    }

    @Test
    public void requestDeleteCourse_on404WithOnNotFound_skipsErrorEventPassesServerMessageAndRefetches() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Arrays.asList(
                sampleCourse(1L, "알고리즘"),
                sampleCourse(2L, "운영체제")
        )));
        repository.enqueueDeleteFailure(new ApiError("COURSE_NOT_FOUND", "이미 삭제된 과목입니다."));
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(2L, "운영체제"))));

        CourseViewModel viewModel = new CourseViewModel(repository);
        AtomicInteger errorEventCount = new AtomicInteger();
        Observer<Event<String>> errorObserver = event -> errorEventCount.incrementAndGet();
        viewModel.getErrorEvent().observeForever(errorObserver);

        AtomicInteger deletedCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        AtomicInteger notFoundCount = new AtomicInteger();
        AtomicReference<String> receivedMessage = new AtomicReference<>();

        try {
            viewModel.requestDeleteCourse(
                    1L,
                    id -> deletedCount.incrementAndGet(),
                    failureCount::incrementAndGet,
                    message -> {
                        notFoundCount.incrementAndGet();
                        receivedMessage.set(message);
                    }
            );

            assertEquals(0, errorEventCount.get());
            assertNull(viewModel.getErrorEvent().getValue());
            assertEquals(0, deletedCount.get());
            assertEquals(0, failureCount.get());
            assertEquals(1, notFoundCount.get());
            assertEquals("이미 삭제된 과목입니다.", receivedMessage.get());
            assertEquals(2, repository.getFetchCount());
            assertEquals(1, viewModel.getAllCourses().getValue().size());
            assertEquals(Long.valueOf(2L), viewModel.getAllCourses().getValue().get(0).getId());
        } finally {
            viewModel.getErrorEvent().removeObserver(errorObserver);
        }
    }

    @Test
    public void requestDeleteCourse_on404WithNullOnNotFound_publishesErrorEventAndCallsOnFailure() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueDeleteFailure(new ApiError("COURSE_NOT_FOUND", "이미 삭제된 과목입니다."));
        repository.enqueueFetchSuccess(new ArrayList<>());

        CourseViewModel viewModel = new CourseViewModel(repository);
        AtomicInteger failureCount = new AtomicInteger();

        viewModel.requestDeleteCourse(1L, null, failureCount::incrementAndGet, null);

        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("이미 삭제된 과목입니다.", event.getContentIfNotHandled());
        assertEquals(2, repository.getFetchCount());
    }

    @Test
    public void requestDeleteCourse_onSuccessWithOnNotFound_callsOnDeletedAndSkipsOnNotFound() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueDeleteSuccess();

        CourseViewModel viewModel = new CourseViewModel(repository);
        AtomicInteger deletedCount = new AtomicInteger();
        AtomicInteger notFoundCount = new AtomicInteger();

        viewModel.requestDeleteCourse(
                1L,
                id -> deletedCount.incrementAndGet(),
                null,
                msg -> notFoundCount.incrementAndGet()
        );

        assertEquals(1, deletedCount.get());
        assertEquals(0, notFoundCount.get());
        assertNull(viewModel.getErrorEvent().getValue());
        assertEquals(1, repository.getFetchCount());
    }

    @Test
    public void requestDeleteCourse_onNon404FailureWithOnNotFound_publishesErrorEventCallsOnFailureAndSkipsOnNotFound() {
        FakeCourseRepository repository = new FakeCourseRepository();
        repository.enqueueFetchSuccess(new ArrayList<>(Collections.singletonList(sampleCourse(1L, "알고리즘"))));
        repository.enqueueDeleteFailure(new ApiError("INTERNAL_ERROR", "서버 오류"));

        CourseViewModel viewModel = new CourseViewModel(repository);
        AtomicInteger failureCount = new AtomicInteger();
        AtomicInteger notFoundCount = new AtomicInteger();

        viewModel.requestDeleteCourse(
                1L,
                null,
                failureCount::incrementAndGet,
                msg -> notFoundCount.incrementAndGet()
        );

        assertEquals(0, notFoundCount.get());
        assertEquals(1, failureCount.get());
        Event<String> event = viewModel.getErrorEvent().getValue();
        assertNotNull(event);
        assertEquals("서버 오류", event.getContentIfNotHandled());
        assertEquals(1, repository.getFetchCount());
    }
}
