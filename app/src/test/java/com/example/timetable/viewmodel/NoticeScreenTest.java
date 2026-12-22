package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsModels;
import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.Notice;
import com.example.timetable.lms.LmsModels.NoticeCourse;
import com.example.timetable.lms.LmsModels.NoticeData;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.lms.LmsTime;
import com.example.timetable.utils.NoticeText;
import com.example.timetable.viewmodel.AssignmentScreen.Action;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NoticeScreenTest {

    private static final String MSG_RECONNECT = "LMS 연결이 끊겼습니다. 다시 연결해 주세요.";
    private static final String MSG_STORAGE =
            "휴대폰의 보안 저장소를 읽지 못했습니다. 잠시 후 다시 시도해 주세요.";

    @Test
    public void checking_showsOnlyCenterProgress() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        NoticeScreen screen = NoticeScreen.of(
                Status.CHECKING, NoticesState.NOT_LOADED, false, now);

        assertFalse(screen.frame().refreshButtonVisible());
        assertFalse(screen.frame().refreshProgressVisible());
        assertFalse(screen.frame().connectButtonVisible());
        assertTrue(screen.frame().centerProgressVisible());
        assertNull(screen.frame().centerMessage());
        assertEquals(Action.NONE, screen.frame().centerAction());
        assertFalse(screen.frame().listVisible());
        assertNull(screen.frame().noticeMessage());
        assertNull(screen.receivedText());
        assertTrue(NoticeLine.of(screen, Collections.emptySet()).isEmpty());
    }

    @Test
    public void notConnected_showsCenterGuideAndHidesTopConnectButton() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        NoticeScreen screen = NoticeScreen.of(
                Status.NOT_CONNECTED, NoticesState.EMPTY, false, now);

        assertFalse(screen.frame().refreshButtonVisible());
        assertFalse(screen.frame().refreshProgressVisible());
        assertFalse(screen.frame().connectButtonVisible());
        assertFalse(screen.frame().centerProgressVisible());
        assertEquals("LMS를 연결하면 공지가 보입니다", screen.frame().centerMessage());
        assertEquals(Action.CONNECT, screen.frame().centerAction());
        assertEquals("LMS 연결", screen.frame().centerAction().label());
        assertFalse(screen.frame().listVisible());
        assertNull(screen.frame().noticeMessage());
        assertNull(screen.receivedText());
        assertTrue(NoticeLine.of(screen, Collections.emptySet()).isEmpty());
    }

    @Test
    public void needsReconnect_withAndWithoutSavedList_showsReconnectNoticeOrCenter()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        NoticeData data = sampleDataWithOneNotice(now);
        NoticesState withListState = new NoticesState(
                true, data, false, null, Collections.emptyList());

        NoticeScreen withList = NoticeScreen.of(
                Status.NEEDS_RECONNECT, withListState, false, now);
        assertFalse(withList.frame().refreshButtonVisible());
        assertFalse(withList.frame().refreshProgressVisible());
        assertTrue(withList.frame().connectButtonVisible());
        assertFalse(withList.frame().centerProgressVisible());
        assertNull(withList.frame().centerMessage());
        assertTrue(withList.frame().listVisible());
        assertEquals(MSG_RECONNECT, withList.frame().noticeMessage());
        assertEquals(Action.RECONNECT, withList.frame().noticeAction());
        assertEquals("다시 연결", withList.frame().noticeAction().label());
        assertEquals(1, withList.rows().size());
        assertEquals("12월 22일 09:30에 LMS에서 받음", withList.receivedText());

        NoticeScreen withoutList = NoticeScreen.of(
                Status.NEEDS_RECONNECT, NoticesState.EMPTY, false, now);
        assertFalse(withoutList.frame().refreshButtonVisible());
        assertTrue(withoutList.frame().connectButtonVisible());
        assertEquals(MSG_RECONNECT, withoutList.frame().centerMessage());
        assertEquals(Action.RECONNECT, withoutList.frame().centerAction());
        assertFalse(withoutList.frame().listVisible());
        assertNull(withoutList.receivedText());
    }

    @Test
    public void storageError_withAndWithoutSavedList_showsStorageMessageWithReloadAction()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        NoticeScreen withoutList = NoticeScreen.of(
                Status.STORAGE_ERROR, NoticesState.EMPTY, false, now);
        assertFalse(withoutList.frame().refreshButtonVisible());
        assertTrue(withoutList.frame().connectButtonVisible());
        assertFalse(withoutList.frame().listVisible());
        assertEquals(MSG_STORAGE, withoutList.frame().centerMessage());
        assertEquals(Action.RELOAD_STATUS, withoutList.frame().centerAction());
        assertEquals("다시 시도", withoutList.frame().centerAction().label());

        NoticesState withListState = new NoticesState(
                true, sampleDataWithOneNotice(now), false, null, Collections.emptyList());
        NoticeScreen withList = NoticeScreen.of(
                Status.STORAGE_ERROR, withListState, false, now);
        assertFalse(withList.frame().refreshButtonVisible());
        assertTrue(withList.frame().connectButtonVisible());
        assertTrue(withList.frame().listVisible());
        assertEquals(MSG_STORAGE, withList.frame().noticeMessage());
        assertEquals(Action.RELOAD_STATUS, withList.frame().noticeAction());
        assertEquals("12월 22일 09:30에 LMS에서 받음", withList.receivedText());
    }

    @Test
    public void connected_firstLoadingAndRefreshingWithList_showsProgressAndPreservesList()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        NoticesState firstLoading = new NoticesState(
                true, null, true, "이전 오류", Collections.singletonList("자료구조"));
        NoticeScreen loadingScreen = NoticeScreen.of(
                Status.CONNECTED, firstLoading, false, now);
        assertFalse(loadingScreen.frame().refreshButtonVisible());
        assertTrue(loadingScreen.frame().refreshProgressVisible());
        assertTrue(loadingScreen.frame().connectButtonVisible());
        assertTrue(loadingScreen.frame().centerProgressVisible());
        assertNull(loadingScreen.frame().centerMessage());
        assertFalse(loadingScreen.frame().listVisible());
        assertNull(loadingScreen.frame().noticeMessage());

        NoticeScreen beforeRefresh = NoticeScreen.of(
                Status.CONNECTED, NoticesState.NOT_LOADED, false, now);
        assertTrue(beforeRefresh.frame().refreshButtonVisible());
        assertTrue(beforeRefresh.frame().centerProgressVisible());
        assertFalse(beforeRefresh.frame().listVisible());

        NoticesState refreshingWithList = new NoticesState(
                true, sampleDataWithOneNotice(now), true, "이전 오류",
                Collections.singletonList("창의설계"));
        NoticeScreen refreshingScreen = NoticeScreen.of(
                Status.CONNECTED, refreshingWithList, false, now);
        assertFalse(refreshingScreen.frame().refreshButtonVisible());
        assertTrue(refreshingScreen.frame().refreshProgressVisible());
        assertFalse(refreshingScreen.frame().centerProgressVisible());
        assertTrue(refreshingScreen.frame().listVisible());
        assertNull(refreshingScreen.frame().noticeMessage());
        assertEquals(Action.NONE, refreshingScreen.frame().noticeAction());
        assertEquals(1, refreshingScreen.rows().size());
    }

    @Test
    public void connected_errorWithoutAndWithList_showsCenterRetryOrNoticeWithoutButton()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        NoticesState errorWithoutList = new NoticesState(
                true, null, false, "인터넷 연결을 확인해 주세요.", Collections.emptyList());
        NoticeScreen centerError = NoticeScreen.of(
                Status.CONNECTED, errorWithoutList, false, now);
        assertTrue(centerError.frame().refreshButtonVisible());
        assertTrue(centerError.frame().connectButtonVisible());
        assertFalse(centerError.frame().centerProgressVisible());
        assertEquals("인터넷 연결을 확인해 주세요.", centerError.frame().centerMessage());
        assertEquals(Action.REFRESH, centerError.frame().centerAction());
        assertEquals("다시 시도", centerError.frame().centerAction().label());
        assertFalse(centerError.frame().listVisible());

        NoticesState errorWithList = new NoticesState(
                true, sampleDataWithOneNotice(now), false, "인터넷 연결을 확인해 주세요.",
                Collections.emptyList());
        NoticeScreen noticeError = NoticeScreen.of(
                Status.CONNECTED, errorWithList, false, now);
        assertTrue(noticeError.frame().refreshButtonVisible());
        assertTrue(noticeError.frame().listVisible());
        assertEquals("인터넷 연결을 확인해 주세요.", noticeError.frame().noticeMessage());
        assertEquals(Action.NONE, noticeError.frame().noticeAction());
        assertNull(noticeError.frame().noticeAction().label());
        assertEquals(1, noticeError.rows().size());
    }

    @Test
    public void connected_zeroActiveCoursesAndZeroNotices_showsExpectedEmptyMessages()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");

        NoticesState zeroCoursesState = new NoticesState(
                true, new NoticeData(now, Collections.emptyList()), false, null,
                Collections.emptyList());
        NoticeScreen zeroCourses = NoticeScreen.of(
                Status.CONNECTED, zeroCoursesState, false, now);
        assertTrue(zeroCourses.frame().listVisible());
        assertTrue(zeroCourses.rows().isEmpty());
        assertEquals("활성 과목이 없습니다", zeroCourses.emptyMessage());
        assertEquals("12월 22일 09:30에 LMS에서 받음", zeroCourses.receivedText());
        List<NoticeLine> zeroCourseLines = NoticeLine.of(zeroCourses, Collections.emptySet());
        assertEquals(2, zeroCourseLines.size());
        assertEquals(NoticeLine.Type.EMPTY, zeroCourseLines.get(0).type());
        assertEquals("활성 과목이 없습니다", zeroCourseLines.get(0).text());
        assertEquals(NoticeLine.Type.RECEIVED, zeroCourseLines.get(1).type());

        NoticeData emptyNoticesData = new NoticeData(now, Collections.singletonList(
                new NoticeCourse(1L, "자료구조", Term.UNKNOWN, now, Collections.emptyList())));
        NoticesState zeroNoticesState = new NoticesState(
                true, emptyNoticesData, false, null, Collections.emptyList());
        NoticeScreen zeroNotices = NoticeScreen.of(
                Status.CONNECTED, zeroNoticesState, false, now);
        assertTrue(zeroNotices.frame().listVisible());
        assertTrue(zeroNotices.rows().isEmpty());
        assertEquals("공지가 없습니다", zeroNotices.emptyMessage());
        assertNull(zeroNotices.frame().noticeMessage());
    }

    @Test
    public void connected_zeroNoticesWithUnconfirmedCourse_omitsNoNoticesMessage()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        NoticeData data = new NoticeData(now, Arrays.asList(
                new NoticeCourse(1L, "자료구조", Term.UNKNOWN, now, Collections.emptyList()),
                new NoticeCourse(2L, "창의설계", Term.UNKNOWN, LmsModels.NEVER,
                        Collections.emptyList())));
        NoticesState state = new NoticesState(
                true, data, false, null, Collections.singletonList("창의설계"));

        NoticeScreen screen = NoticeScreen.of(Status.CONNECTED, state, false, now);

        assertTrue(screen.frame().listVisible());
        assertTrue(screen.rows().isEmpty());
        assertNull(screen.emptyMessage());
        assertEquals("1개 과목을 불러오지 못했습니다: 창의설계", screen.frame().noticeMessage());
        assertEquals(Action.REFRESH, screen.frame().noticeAction());

        List<NoticeLine> lines = NoticeLine.of(screen, Collections.emptySet());
        assertEquals(2, lines.size());
        assertEquals(NoticeLine.Type.MESSAGE, lines.get(0).type());
        assertEquals(NoticeLine.Type.RECEIVED, lines.get(1).type());

        // failedCourseNames가 비어 있어도 한 번도 못 받은 과목이 있으면 똑같이 "공지가 없습니다"를 쓰지 않는다.
        NoticesState cachedNeverReceived = new NoticesState(
                true, data, false, null, Collections.emptyList());
        NoticeScreen fromCache = NoticeScreen.of(
                Status.CONNECTED, cachedNeverReceived, false, now);
        assertNull(fromCache.emptyMessage());
        assertEquals("1개 과목을 불러오지 못했습니다: 창의설계", fromCache.frame().noticeMessage());
    }

    @Test
    public void connected_onlyNeverReceivedCourses_showsCenterFailureNotInfiniteProgress()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        NoticeData onlyUnreceived = new NoticeData(now, Collections.singletonList(
                new NoticeCourse(1L, "자료구조", Term.UNKNOWN, LmsModels.NEVER,
                        Collections.emptyList())));
        NoticesState state = new NoticesState(
                true, onlyUnreceived, false, null, Collections.emptyList());

        NoticeScreen screen = NoticeScreen.of(Status.CONNECTED, state, false, now);

        assertFalse(screen.frame().centerProgressVisible());
        assertFalse(screen.frame().listVisible());
        assertEquals("1개 과목을 불러오지 못했습니다: 자료구조", screen.frame().centerMessage());
        assertEquals(Action.REFRESH, screen.frame().centerAction());
    }

    @Test
    public void connected_normalWithList_sortsNewestFirstUsesOldestReceivedTimeAndBuildsLines()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        long olderFetch = parse("2026-12-21T01:15:00Z");
        long newerFetch = parse("2026-12-22T00:30:00Z");

        Term pastTerm = new Term(1L, "2026-1", parse("2026-03-01T00:00:00Z"), null);
        Term currentTerm = new Term(2L, "2026-2", parse("2026-09-01T00:00:00Z"), null);

        Notice older = new Notice(1L, "이전 공지", parse("2026-12-20T00:00:00Z"), "", false, null);
        Notice newer = new Notice(2L, "최신 공지", parse("2026-12-21T13:10:00Z"), "", false, null);
        Notice pastNotice = new Notice(3L, "지난학기 공지", now, "", false, null);

        NoticeData data = new NoticeData(newerFetch, Arrays.asList(
                new NoticeCourse(1L, "자료구조", currentTerm, newerFetch,
                        Collections.singletonList(older)),
                new NoticeCourse(2L, "창의설계", currentTerm, olderFetch,
                        Collections.singletonList(newer)),
                new NoticeCourse(3L, "운영체제", currentTerm, LmsModels.NEVER,
                        Collections.emptyList()),
                new NoticeCourse(4L, "지난과목", pastTerm, newerFetch,
                        Collections.singletonList(pastNotice))));
        NoticesState state = new NoticesState(
                true, data, false, null, Collections.emptyList());

        NoticeScreen screen = NoticeScreen.of(Status.CONNECTED, state, false, now);

        assertTrue(screen.frame().refreshButtonVisible());
        assertTrue(screen.frame().connectButtonVisible());
        assertTrue(screen.frame().listVisible());
        assertNull(screen.emptyMessage());
        assertEquals("1개 과목을 불러오지 못했습니다: 운영체제", screen.frame().noticeMessage());
        assertEquals(2, screen.rows().size());
        assertEquals(2L, screen.rows().get(0).notice().id());
        assertEquals(1L, screen.rows().get(1).notice().id());
        assertEquals("12월 21일 10:15에 LMS에서 받음", screen.receivedText());

        List<NoticeLine> lines = NoticeLine.of(screen, Collections.emptySet());
        assertEquals(6, lines.size());
        assertEquals(NoticeLine.Type.MESSAGE, lines.get(0).type());
        assertEquals(NoticeLine.Type.SECTION, lines.get(1).type());
        assertEquals(2L, lines.get(1).section().courseId());
        assertEquals(NoticeLine.Type.NOTICE, lines.get(2).type());
        assertEquals(2L, lines.get(2).notice().notice().id());
        assertEquals(NoticeLine.Type.SECTION, lines.get(3).type());
        assertEquals(1L, lines.get(3).section().courseId());
        assertEquals(NoticeLine.Type.NOTICE, lines.get(4).type());
        assertEquals(1L, lines.get(4).notice().notice().id());
        assertEquals(NoticeLine.Type.RECEIVED, lines.get(5).type());
    }

    @Test
    public void overlapPriority_followsReconnectStorageDisconnectGlobalErrorPartialFailure()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        NoticesState bothErrors = new NoticesState(
                true, sampleDataWithOneNotice(now), false,
                "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.",
                Collections.singletonList("자료구조"));

        NoticeScreen reconnect = NoticeScreen.of(Status.NEEDS_RECONNECT, bothErrors, true, now);
        assertEquals(MSG_RECONNECT, reconnect.frame().noticeMessage());
        assertEquals(Action.RECONNECT, reconnect.frame().noticeAction());

        NoticeScreen storage = NoticeScreen.of(Status.STORAGE_ERROR, bothErrors, true, now);
        assertEquals(MSG_STORAGE, storage.frame().noticeMessage());
        assertEquals(Action.RELOAD_STATUS, storage.frame().noticeAction());

        NoticeScreen disconnectIncomplete = NoticeScreen.of(
                Status.CONNECTED, bothErrors, true, now);
        assertTrue(disconnectIncomplete.frame().connectButtonVisible());
        assertFalse(disconnectIncomplete.frame().refreshButtonVisible());
        assertFalse(disconnectIncomplete.frame().listVisible());
        assertEquals(LmsViewModel.DISCONNECT_INCOMPLETE,
                disconnectIncomplete.frame().centerMessage());
        assertEquals(Action.NONE, disconnectIncomplete.frame().centerAction());

        NoticeScreen globalError = NoticeScreen.of(Status.CONNECTED, bothErrors, false, now);
        assertEquals("요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.",
                globalError.frame().noticeMessage());
        assertEquals(Action.NONE, globalError.frame().noticeAction());

        NoticesState partialOnly = new NoticesState(
                true, sampleDataWithOneNotice(now), false, null,
                Arrays.asList("자료구조", "창의설계"));
        NoticeScreen partial = NoticeScreen.of(Status.CONNECTED, partialOnly, false, now);
        assertEquals("2개 과목을 불러오지 못했습니다: 자료구조, 창의설계",
                partial.frame().noticeMessage());
        assertEquals(Action.REFRESH, partial.frame().noticeAction());
    }

    @Test
    public void noticeText_formatsPostedAndSpokenForSameYearDifferentYearAndNull()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        long sameYearTime = parse("2026-12-21T13:10:00Z");
        long prevYearTime = parse("2025-12-21T13:10:00Z");

        assertEquals("게시일 없음", NoticeText.posted(null, now));
        assertEquals("12월 21일(월) 22:10", NoticeText.posted(sameYearTime, now));

        String prevYearPosted = NoticeText.posted(prevYearTime, now);
        assertTrue(prevYearPosted.contains("2025"));
        assertTrue(prevYearPosted.contains("12월 21일(일) 22:10"));

        // 한국 시각 자정 경계: UTC 2025-12-31 15:00은 한국 시각 2026-01-01 00:00(올해)이다.
        String kstNewYear = NoticeText.posted(parse("2025-12-31T15:00:00Z"), now);
        assertFalse(kstNewYear.contains("2025"));
        assertFalse(kstNewYear.contains("2026"));
        String kstPrevYearEnd = NoticeText.posted(parse("2025-12-31T14:59:00Z"), now);
        assertTrue(kstPrevYearEnd.contains("2025"));

        CourseNotice withDate = new CourseNotice(
                1L, "자료구조", new Notice(10L, "중간고사 안내", sameYearTime, "", false, null));
        assertEquals("중간고사 안내, 자료구조, 12월 21일 월요일 22시 10분",
                NoticeText.spoken(withDate, now));

        CourseNotice withoutDate = new CourseNotice(
                1L, "자료구조", new Notice(11L, "휴강 안내", null, "", false, null));
        assertEquals("휴강 안내, 자료구조, 게시일 없음", NoticeText.spoken(withoutDate, now));

        CourseNotice prevYearItem = new CourseNotice(
                1L, "자료구조", new Notice(12L, "작년 공지", prevYearTime, "", false, null));
        String prevYearSpoken = NoticeText.spoken(prevYearItem, now);
        assertTrue(prevYearSpoken.startsWith("작년 공지, 자료구조, "));
        assertTrue(prevYearSpoken.contains("2025"));
        assertTrue(prevYearSpoken.contains("12월 21일 일요일 22시 10분"));
    }

    private static NoticeData sampleDataWithOneNotice(long fetchedAt) {
        Notice item = new Notice(1L, "중간고사 안내", fetchedAt, "<p>본문</p>", false, null);
        return new NoticeData(fetchedAt, Collections.singletonList(
                new NoticeCourse(1L, "자료구조", Term.UNKNOWN, fetchedAt,
                        Collections.singletonList(item))));
    }

    private static long parse(String text) throws Exception {
        return LmsTime.parse(text);
    }
}
