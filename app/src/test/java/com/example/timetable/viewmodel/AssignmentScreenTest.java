package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.lms.LmsTime;
import com.example.timetable.viewmodel.AssignmentScreen.Action;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AssignmentScreenTest {

    private static final List<String> UPLOAD = Collections.singletonList("online_upload");
    private static final String MSG_RECONNECT = "LMS 연결이 끊겼습니다. 다시 연결해 주세요.";
    private static final String MSG_STORAGE =
            "휴대폰의 보안 저장소를 읽지 못했습니다. 잠시 후 다시 시도해 주세요.";

    @Test
    public void checking_showsOnlyCenterProgress() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CHECKING, AssignmentsState.NOT_LOADED, true, false, now);

        assertFalse(screen.refreshButtonVisible());
        assertFalse(screen.refreshProgressVisible());
        assertFalse(screen.connectButtonVisible());
        assertFalse(screen.filterVisible());
        assertTrue(screen.centerProgressVisible());
        assertNull(screen.centerMessage());
        assertEquals(Action.NONE, screen.centerAction());
        assertFalse(screen.listVisible());
        assertNull(screen.noticeMessage());
        assertNull(screen.receivedText());
    }

    @Test
    public void notConnected_showsCenterGuideAndHidesTopConnectButton() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        AssignmentScreen screen = AssignmentScreen.of(
                Status.NOT_CONNECTED, AssignmentsState.EMPTY, true, false, now);

        assertFalse(screen.refreshButtonVisible());
        assertFalse(screen.refreshProgressVisible());
        assertFalse(screen.connectButtonVisible());
        assertFalse(screen.filterVisible());
        assertFalse(screen.centerProgressVisible());
        assertEquals("LMS를 연결하면 과제가 보입니다", screen.centerMessage());
        assertEquals(Action.CONNECT, screen.centerAction());
        assertEquals("LMS 연결", screen.centerAction().label());
        assertFalse(screen.listVisible());
        assertNull(screen.noticeMessage());
        assertNull(screen.receivedText());
    }

    @Test
    public void needsReconnect_withSavedList_showsReconnectNoticeAndListWithoutRefresh()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData data = sampleDataWithOneMissing(now);
        AssignmentsState state = new AssignmentsState(true, data, false, null,
                Collections.emptyList());

        AssignmentScreen screen = AssignmentScreen.of(
                Status.NEEDS_RECONNECT, state, true, false, now);

        assertFalse(screen.refreshButtonVisible());
        assertFalse(screen.refreshProgressVisible());
        assertTrue(screen.connectButtonVisible());
        assertTrue(screen.filterVisible());
        assertFalse(screen.centerProgressVisible());
        assertNull(screen.centerMessage());
        assertTrue(screen.listVisible());
        assertEquals(MSG_RECONNECT, screen.noticeMessage());
        assertEquals(Action.RECONNECT, screen.noticeAction());
        assertEquals("다시 연결", screen.noticeAction().label());
        assertEquals(1, screen.rows().size());
        assertEquals("12월 22일 09:30에 LMS에서 받음", screen.receivedText());
    }

    @Test
    public void needsReconnect_withoutSavedList_showsCenterReconnectMessage() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        AssignmentScreen screen = AssignmentScreen.of(
                Status.NEEDS_RECONNECT, AssignmentsState.EMPTY, true, false, now);

        assertFalse(screen.refreshButtonVisible());
        assertFalse(screen.refreshProgressVisible());
        assertTrue(screen.connectButtonVisible());
        assertFalse(screen.filterVisible());
        assertFalse(screen.centerProgressVisible());
        assertEquals(MSG_RECONNECT, screen.centerMessage());
        assertEquals(Action.RECONNECT, screen.centerAction());
        assertEquals("다시 연결", screen.centerAction().label());
        assertFalse(screen.listVisible());
        assertNull(screen.noticeMessage());
        assertNull(screen.receivedText());
    }

    @Test
    public void connected_firstLoadingWithoutList_showsTopAndCenterProgress() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentsState state = new AssignmentsState(true, null, true, "이전 오류",
                Collections.singletonList("자료구조"));

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);

        assertFalse(screen.refreshButtonVisible());
        assertTrue(screen.refreshProgressVisible());
        assertTrue(screen.connectButtonVisible());
        assertFalse(screen.filterVisible());
        assertTrue(screen.centerProgressVisible());
        assertNull(screen.centerMessage());
        assertEquals(Action.NONE, screen.centerAction());
        assertFalse(screen.listVisible());
        assertNull(screen.noticeMessage());
    }

    @Test
    public void connected_refreshingWithList_hidesOldNoticeAndPreservesListAndEmptyMessage()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData withRow = sampleDataWithOneMissing(now);
        AssignmentsState refreshingWithRow = new AssignmentsState(true, withRow, true, "이전 오류",
                Collections.singletonList("창의설계"));

        AssignmentScreen rowScreen = AssignmentScreen.of(
                Status.CONNECTED, refreshingWithRow, true, false, now);

        assertFalse(rowScreen.refreshButtonVisible());
        assertTrue(rowScreen.refreshProgressVisible());
        assertTrue(rowScreen.connectButtonVisible());
        assertTrue(rowScreen.filterVisible());
        assertFalse(rowScreen.centerProgressVisible());
        assertTrue(rowScreen.listVisible());
        assertNull(rowScreen.noticeMessage());
        assertEquals(Action.NONE, rowScreen.noticeAction());
        assertEquals(1, rowScreen.rows().size());
        assertEquals("12월 22일 09:30에 LMS에서 받음", rowScreen.receivedText());

        Assignment submitted = new Assignment(2L, "제출한 과제", now + 3_600_000L, null, UPLOAD,
                new Submission("submitted", now - 1000L, false, false));
        AssignmentData noMissing = new AssignmentData(now, Collections.singletonList(
                new Course(1L, "자료구조", now, Collections.singletonList(submitted))));
        AssignmentsState refreshingEmpty = new AssignmentsState(true, noMissing, true, null,
                Collections.emptyList());

        AssignmentScreen emptyScreen = AssignmentScreen.of(
                Status.CONNECTED, refreshingEmpty, true, false, now);

        assertTrue(emptyScreen.refreshProgressVisible());
        assertTrue(emptyScreen.listVisible());
        assertTrue(emptyScreen.rows().isEmpty());
        assertEquals("안 낸 과제가 없습니다", emptyScreen.emptyMessage());
        assertNull(emptyScreen.noticeMessage());
    }

    @Test
    public void connected_emptyMissingOnly_showsNoMissingMessageWithFilter() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Assignment submitted = new Assignment(1L, "제출한 과제", now + 3_600_000L, null, UPLOAD,
                new Submission("submitted", now - 1000L, false, false));
        AssignmentData data = new AssignmentData(now, Collections.singletonList(
                new Course(1L, "자료구조", now, Collections.singletonList(submitted))));
        AssignmentsState state = new AssignmentsState(true, data, false, null,
                Collections.emptyList());

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);

        assertTrue(screen.refreshButtonVisible());
        assertFalse(screen.refreshProgressVisible());
        assertTrue(screen.connectButtonVisible());
        assertTrue(screen.filterVisible());
        assertTrue(screen.listVisible());
        assertTrue(screen.rows().isEmpty());
        assertEquals("안 낸 과제가 없습니다", screen.emptyMessage());
        assertEquals("12월 22일 09:30에 LMS에서 받음", screen.receivedText());
        assertNull(screen.noticeMessage());
    }

    @Test
    public void connected_zeroActiveCourses_hidesFilterAndShowsNoActiveCoursesMessage()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData data = new AssignmentData(now, Collections.emptyList());
        AssignmentsState state = new AssignmentsState(true, data, false, null,
                Collections.emptyList());

        AssignmentScreen missingFilter = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);
        AssignmentScreen allFilter = AssignmentScreen.of(
                Status.CONNECTED, state, false, false, now);

        for (AssignmentScreen screen : Arrays.asList(missingFilter, allFilter)) {
            assertTrue(screen.refreshButtonVisible());
            assertTrue(screen.connectButtonVisible());
            assertFalse(screen.filterVisible());
            assertFalse(screen.centerProgressVisible());
            assertTrue(screen.listVisible());
            assertTrue(screen.rows().isEmpty());
            assertEquals("활성 과목이 없습니다", screen.emptyMessage());
            assertEquals("12월 22일 09:30에 LMS에서 받음", screen.receivedText());
            assertNull(screen.noticeMessage());
        }
    }

    @Test
    public void connected_emptyAllFilter_showsNoAssignmentsMessage() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData data = new AssignmentData(now, Collections.singletonList(
                new Course(1L, "자료구조", now, Collections.emptyList())));
        AssignmentsState state = new AssignmentsState(true, data, false, null,
                Collections.emptyList());

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, state, false, false, now);

        assertTrue(screen.refreshButtonVisible());
        assertTrue(screen.connectButtonVisible());
        assertTrue(screen.filterVisible());
        assertTrue(screen.listVisible());
        assertTrue(screen.rows().isEmpty());
        assertEquals("과제가 없습니다", screen.emptyMessage());
        assertEquals("12월 22일 09:30에 LMS에서 받음", screen.receivedText());
    }

    @Test
    public void connected_errorWithoutList_showsCenterErrorWithRetry() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentsState state = new AssignmentsState(true, null, false,
                "인터넷 연결을 확인해 주세요.", Collections.emptyList());

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);

        assertTrue(screen.refreshButtonVisible());
        assertFalse(screen.refreshProgressVisible());
        assertTrue(screen.connectButtonVisible());
        assertFalse(screen.filterVisible());
        assertFalse(screen.centerProgressVisible());
        assertEquals("인터넷 연결을 확인해 주세요.", screen.centerMessage());
        assertEquals(Action.REFRESH, screen.centerAction());
        assertEquals("다시 시도", screen.centerAction().label());
        assertFalse(screen.listVisible());
    }

    @Test
    public void connected_errorWithList_showsNoticeWithoutButtonAndKeepsList() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData data = sampleDataWithOneMissing(now);
        AssignmentsState state = new AssignmentsState(true, data, false,
                "인터넷 연결을 확인해 주세요.", Collections.emptyList());

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);

        assertTrue(screen.refreshButtonVisible());
        assertTrue(screen.connectButtonVisible());
        assertTrue(screen.filterVisible());
        assertTrue(screen.listVisible());
        assertEquals("인터넷 연결을 확인해 주세요.", screen.noticeMessage());
        assertEquals(Action.NONE, screen.noticeAction());
        assertNull(screen.noticeAction().label());
        assertEquals(1, screen.rows().size());
        assertEquals("12월 22일 09:30에 LMS에서 받음", screen.receivedText());
    }

    @Test
    public void connected_partialCourseFailure_showsFailedCourseNamesWithRetry() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData data = sampleDataWithOneMissing(now);
        AssignmentsState state = new AssignmentsState(true, data, false, null,
                Arrays.asList("자료구조", "창의설계"));

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);

        assertTrue(screen.refreshButtonVisible());
        assertTrue(screen.connectButtonVisible());
        assertTrue(screen.filterVisible());
        assertTrue(screen.listVisible());
        assertEquals("2개 과목을 불러오지 못했습니다: 자료구조, 창의설계", screen.noticeMessage());
        assertEquals(Action.REFRESH, screen.noticeAction());
        assertEquals("다시 시도", screen.noticeAction().label());
    }

    @Test
    public void connected_normalWithList_showsSortedRowsAndOldestReceivedCourseTime()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        long olderFetch = parse("2026-12-21T01:15:00Z");
        long newerFetch = parse("2026-12-22T00:30:00Z");

        Assignment later = new Assignment(2L, "나중 과제", now + 7_200_000L, null, UPLOAD,
                Submission.NONE);
        Assignment sooner = new Assignment(1L, "먼저 과제", now + 3_600_000L, null, UPLOAD,
                Submission.NONE);
        AssignmentData data = new AssignmentData(newerFetch, Arrays.asList(
                new Course(1L, "자료구조", newerFetch, Collections.singletonList(later)),
                new Course(2L, "창의설계", olderFetch, Collections.singletonList(sooner)),
                Course.neverReceived(3L, "운영체제")));
        AssignmentsState state = new AssignmentsState(true, data, false, null,
                Collections.emptyList());

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);

        assertTrue(screen.refreshButtonVisible());
        assertTrue(screen.connectButtonVisible());
        assertTrue(screen.filterVisible());
        assertTrue(screen.listVisible());
        assertEquals("1개 과목을 불러오지 못했습니다: 운영체제", screen.noticeMessage());
        assertNull(screen.emptyMessage());
        assertEquals(2, screen.rows().size());
        assertEquals(1L, screen.rows().get(0).assignment().id());
        assertEquals(2L, screen.rows().get(1).assignment().id());
        // 한 번도 받지 못한 과목의 0은 제외하고, 받은 과목 중 가장 오래된 시각을 쓴다.
        assertEquals("12월 21일 10:15에 LMS에서 받음", screen.receivedText());
    }

    @Test
    public void storageError_withoutList_showsCenterMessageWithReloadAction() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        AssignmentScreen screen = AssignmentScreen.of(
                Status.STORAGE_ERROR, AssignmentsState.EMPTY, true, false, now);

        assertFalse(screen.refreshButtonVisible());
        assertFalse(screen.refreshProgressVisible());
        assertTrue(screen.connectButtonVisible());
        assertFalse(screen.filterVisible());
        assertFalse(screen.centerProgressVisible());
        assertEquals(MSG_STORAGE, screen.centerMessage());
        assertEquals(Action.RELOAD_STATUS, screen.centerAction());
        assertEquals("다시 시도", screen.centerAction().label());
        assertFalse(screen.listVisible());
    }

    @Test
    public void storageError_withList_showsNoticeMessageWithReloadAction() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData data = sampleDataWithOneMissing(now);
        AssignmentsState state = new AssignmentsState(true, data, false, null,
                Collections.emptyList());

        AssignmentScreen screen = AssignmentScreen.of(
                Status.STORAGE_ERROR, state, true, false, now);

        assertFalse(screen.refreshButtonVisible());
        assertFalse(screen.refreshProgressVisible());
        assertTrue(screen.connectButtonVisible());
        assertTrue(screen.filterVisible());
        assertTrue(screen.listVisible());
        assertEquals(MSG_STORAGE, screen.noticeMessage());
        assertEquals(Action.RELOAD_STATUS, screen.noticeAction());
        assertEquals("다시 시도", screen.noticeAction().label());
        assertEquals("12월 22일 09:30에 LMS에서 받음", screen.receivedText());
    }

    @Test
    public void overlapPriority_reconnectBeatsStorageBeatsGlobalErrorBeatsPartialFailure()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData data = sampleDataWithOneMissing(now);
        AssignmentsState bothErrors = new AssignmentsState(true, data, false,
                "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.",
                Collections.singletonList("자료구조"));

        AssignmentScreen reconnect = AssignmentScreen.of(
                Status.NEEDS_RECONNECT, bothErrors, true, false, now);
        assertEquals(MSG_RECONNECT, reconnect.noticeMessage());
        assertEquals(Action.RECONNECT, reconnect.noticeAction());

        AssignmentScreen storage = AssignmentScreen.of(
                Status.STORAGE_ERROR, bothErrors, true, false, now);
        assertEquals(MSG_STORAGE, storage.noticeMessage());
        assertEquals(Action.RELOAD_STATUS, storage.noticeAction());

        // 멈춘 오류와 일부 실패가 겹치면 과목 이름 없이 전체 오류 문구만 보인다.
        AssignmentScreen globalError = AssignmentScreen.of(
                Status.CONNECTED, bothErrors, true, false, now);
        assertEquals("요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.", globalError.noticeMessage());
        assertEquals(Action.NONE, globalError.noticeAction());
    }

    @Test
    public void overlap_partialFailureWithZeroVisibleRows_omitsEmptyMessage() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData data = new AssignmentData(now, Arrays.asList(
                new Course(1L, "자료구조", now, Collections.emptyList()),
                Course.neverReceived(2L, "창의설계")));
        AssignmentsState state = new AssignmentsState(true, data, false, null,
                Collections.singletonList("창의설계"));

        AssignmentScreen missingOnly = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);
        AssignmentScreen all = AssignmentScreen.of(
                Status.CONNECTED, state, false, false, now);

        assertTrue(missingOnly.listVisible());
        assertTrue(missingOnly.rows().isEmpty());
        assertNull(missingOnly.emptyMessage());
        assertEquals("1개 과목을 불러오지 못했습니다: 창의설계", missingOnly.noticeMessage());
        assertEquals(Action.REFRESH, missingOnly.noticeAction());

        assertTrue(all.listVisible());
        assertTrue(all.rows().isEmpty());
        assertNull(all.emptyMessage());
    }

    @Test
    public void connected_disconnectIncomplete_showsCenterMessageWithoutProgress()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, AssignmentsState.EMPTY, true, true, now);

        assertTrue(screen.connectButtonVisible());
        assertFalse(screen.refreshButtonVisible());
        assertFalse(screen.centerProgressVisible());
        assertEquals(LmsViewModel.DISCONNECT_INCOMPLETE, screen.centerMessage());
        assertEquals(Action.NONE, screen.centerAction());
        assertFalse(screen.listVisible());
    }

    @Test
    public void connected_beforeFirstRefreshStartsWithNoData_showsCenterProgress()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, AssignmentsState.NOT_LOADED, true, false, now);

        assertTrue(screen.refreshButtonVisible());
        assertFalse(screen.refreshProgressVisible());
        assertTrue(screen.connectButtonVisible());
        assertTrue(screen.centerProgressVisible());
        assertNull(screen.centerMessage());
        assertFalse(screen.listVisible());
    }

    @Test
    public void connected_onlyNeverReceivedCoursesWithFailedNames_showsCenterFailureNotProgress()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData onlyUnreceived = new AssignmentData(now, Collections.singletonList(
                Course.neverReceived(1L, "자료구조")));
        AssignmentsState state = new AssignmentsState(true, onlyUnreceived, false, null,
                Collections.singletonList("자료구조"));

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);

        assertFalse(screen.centerProgressVisible());
        assertEquals("1개 과목을 불러오지 못했습니다: 자료구조", screen.centerMessage());
        assertEquals(Action.REFRESH, screen.centerAction());
        assertFalse(screen.listVisible());
    }

    @Test
    public void connected_onlyNeverReceivedCoursesWithoutFailedNames_doesNotShowInfiniteProgress()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        AssignmentData onlyUnreceived = new AssignmentData(now, Collections.singletonList(
                Course.neverReceived(1L, "자료구조")));
        AssignmentsState state = new AssignmentsState(true, onlyUnreceived, false, null,
                Collections.emptyList());

        AssignmentScreen screen = AssignmentScreen.of(
                Status.CONNECTED, state, true, false, now);

        assertFalse(screen.centerProgressVisible());
        assertEquals("1개 과목을 불러오지 못했습니다: 자료구조", screen.centerMessage());
        assertEquals(Action.REFRESH, screen.centerAction());
        assertFalse(screen.listVisible());
    }

    private static AssignmentData sampleDataWithOneMissing(long fetchedAt) {
        Assignment item = new Assignment(1L, "실습 보고서", fetchedAt + 3_600_000L, null, UPLOAD,
                Submission.NONE);
        return new AssignmentData(fetchedAt, Collections.singletonList(
                new Course(1L, "자료구조", fetchedAt, Collections.singletonList(item))));
    }

    private static long parse(String text) throws Exception {
        return LmsTime.parse(text);
    }
}
