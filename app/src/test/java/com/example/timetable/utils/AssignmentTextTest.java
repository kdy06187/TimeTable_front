package com.example.timetable.utils;

import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsTime;

import org.junit.Test;

import java.text.ParseException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class AssignmentTextTest {

    private static final List<String> UPLOAD = Collections.singletonList("online_upload");

    @Test
    public void dueAndDateTimeAndReceived_midnightUtcBoundary_convertsToKoreanTime() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        long beforeMidnightKst = LmsTime.parse("2026-12-24T14:59:00Z");
        long nextDayMidnightKst = LmsTime.parse("2026-12-24T15:00:00Z");

        assertEquals("12월 24일(목) 23:59 마감", AssignmentText.due(beforeMidnightKst, now));
        assertEquals("12월 24일(목) 23:59", AssignmentText.dateTime(beforeMidnightKst, now));
        assertEquals("12월 24일 23:59에 LMS에서 받음",
                AssignmentText.received(beforeMidnightKst, now));

        assertEquals("12월 25일(금) 00:00 마감", AssignmentText.due(nextDayMidnightKst, now));
        assertEquals("12월 25일(금) 00:00", AssignmentText.dateTime(nextDayMidnightKst, now));
        assertEquals("12월 25일 00:00에 LMS에서 받음",
                AssignmentText.received(nextDayMidnightKst, now));

        assertEquals("12월 22일 09:30에 LMS에서 받음", AssignmentText.received(now, now));
    }

    @Test
    public void dueAndDateTimeAndReceived_differentYear_includesYearPrefix() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        long nextYear = LmsTime.parse("2027-03-17T14:59:00Z");
        long previousYear = LmsTime.parse("2025-12-31T14:59:00Z");
        long sameYearLastMinuteKst = LmsTime.parse("2026-12-31T14:59:00Z");
        long nextYearFirstMinuteKst = LmsTime.parse("2026-12-31T15:00:00Z");

        assertEquals("2027년 3월 17일(수) 23:59 마감", AssignmentText.due(nextYear, now));
        assertEquals("2027년 3월 17일(수) 23:59", AssignmentText.dateTime(nextYear, now));
        assertEquals("2027년 3월 17일 23:59에 LMS에서 받음", AssignmentText.received(nextYear, now));

        assertEquals("2025년 12월 31일(수) 23:59 마감", AssignmentText.due(previousYear, now));
        assertEquals("12월 31일(목) 23:59 마감", AssignmentText.due(sameYearLastMinuteKst, now));
        assertEquals("2027년 1월 1일(금) 00:00 마감",
                AssignmentText.due(nextYearFirstMinuteKst, now));
    }

    @Test
    public void due_whenNull_returnsNoDueDateText() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        assertEquals("마감일 없음", AssignmentText.due(null, now));
    }

    @Test
    public void formatting_usesKoreanTimeRegardlessOfDeviceTimeZone() throws Exception {
        long nowIn2026Kst = LmsTime.parse("2026-12-22T00:30:00Z");
        long beforeMidnightKst = LmsTime.parse("2026-12-24T14:59:00Z");
        long nextDayMidnightKst = LmsTime.parse("2026-12-24T15:00:00Z");
        // 미국 서부에서는 아직 2026년 12월 31일이지만 한국에서는 이미 2027년 1월 1일이다.
        long nowIn2027Kst = LmsTime.parse("2026-12-31T15:00:00Z");
        long kst2027Morning = LmsTime.parse("2027-01-01T00:00:00Z");
        long kst2026LastMinute = LmsTime.parse("2026-12-31T14:59:00Z");

        TimeZone original = TimeZone.getDefault();
        try {
            for (String zoneId : Arrays.asList("America/Los_Angeles", "UTC")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zoneId));

                assertEquals("12월 24일(목) 23:59 마감",
                        AssignmentText.due(beforeMidnightKst, nowIn2026Kst));
                assertEquals("12월 25일(금) 00:00 마감",
                        AssignmentText.due(nextDayMidnightKst, nowIn2026Kst));
                assertEquals("12월 24일 23:59에 LMS에서 받음",
                        AssignmentText.received(beforeMidnightKst, nowIn2026Kst));
                assertEquals("1월 1일(금) 09:00 마감",
                        AssignmentText.due(kst2027Morning, nowIn2027Kst));
                assertEquals("2026년 12월 31일(목) 23:59 마감",
                        AssignmentText.due(kst2026LastMinute, nowIn2027Kst));
            }
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void status_returnsKoreanLabelsForAllStatusesAndDueBoundary() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");

        assertEquals("채점됨(면제)", AssignmentText.status(
                assignment(1L, now + 1000, UPLOAD, new Submission(null, null, false, true)), now));
        assertEquals("채점됨", AssignmentText.status(
                assignment(2L, now + 1000, UPLOAD, new Submission("graded", now - 1, false, false)),
                now));
        assertEquals("지각", AssignmentText.status(
                assignment(3L, now + 1000, UPLOAD, new Submission("submitted", now - 1, true, false)),
                now));
        assertEquals("제출", AssignmentText.status(
                assignment(4L, now + 1000, UPLOAD, new Submission("submitted", now - 1, false, false)),
                now));
        assertEquals("제출 없는 과제", AssignmentText.status(
                assignment(5L, now + 1000, Collections.singletonList("none"), Submission.NONE),
                now));
        assertEquals("미제출", AssignmentText.status(
                assignment(6L, now + 1, UPLOAD, Submission.NONE), now));
        assertEquals("미제출(마감 지남)", AssignmentText.status(
                assignment(7L, now, UPLOAD, Submission.NONE), now));
        assertEquals("미제출(마감 지남)", AssignmentText.status(
                assignment(8L, now - 1, UPLOAD, Submission.NONE), now));
        assertEquals("미제출", AssignmentText.status(
                assignment(9L, null, UPLOAD, Submission.NONE), now));
    }

    @Test
    public void spoken_formatsAccessibleRowDescription() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        long sameYearDue = LmsTime.parse("2026-12-24T14:59:00Z");
        long midnightDue = LmsTime.parse("2026-12-24T15:00:00Z");
        long nextYearDue = LmsTime.parse("2027-03-17T14:59:00Z");

        CourseAssignment sameYear = new CourseAssignment(1L, "자료구조",
                new Assignment(1L, "실습 보고서", sameYearDue, null, UPLOAD, Submission.NONE));
        CourseAssignment midnight = new CourseAssignment(1L, "자료구조",
                new Assignment(2L, "자정 과제", midnightDue, null, UPLOAD, Submission.NONE));
        CourseAssignment nextYear = new CourseAssignment(1L, "자료구조",
                new Assignment(3L, "최종 보고서", nextYearDue, null, UPLOAD, Submission.NONE));
        CourseAssignment noDue = new CourseAssignment(1L, "자료구조",
                new Assignment(4L, "상시 과제", null, null, UPLOAD, Submission.NONE));

        assertEquals("실습 보고서, 자료구조, 미제출, 12월 24일 목요일 23시 59분 마감",
                AssignmentText.spoken(sameYear, now));
        assertEquals("자정 과제, 자료구조, 미제출, 12월 25일 금요일 0시 0분 마감",
                AssignmentText.spoken(midnight, now));
        assertEquals("최종 보고서, 자료구조, 미제출, 2027년 3월 17일 수요일 23시 59분 마감",
                AssignmentText.spoken(nextYear, now));
        assertEquals("상시 과제, 자료구조, 미제출, 마감일 없음",
                AssignmentText.spoken(noDue, now));
    }

    @Test
    public void failedCourses_formatsSingleAndMultipleCourseNames() {
        assertEquals("1개 과목을 불러오지 못했습니다: 자료구조",
                AssignmentText.failedCourses(Collections.singletonList("자료구조")));
        assertEquals("2개 과목을 불러오지 못했습니다: 자료구조, 창의설계",
                AssignmentText.failedCourses(Arrays.asList("자료구조", "창의설계")));
    }

    @Test
    public void lmsTimeParse_supportsTimezoneOffsetAndRejectsInvalidStrings() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        long offsetTime = LmsTime.parse("2026-12-24T08:59:00-06:00");
        assertEquals("12월 24일(목) 23:59 마감", AssignmentText.due(offsetTime, now));

        for (String invalid : Arrays.asList(
                null,
                "",
                "2026-12-24 23:59:00",
                "2026-13-01T00:00:00Z",
                "2026-02-30T00:00:00Z",
                "2026-12-24T14:59:00Zextra")) {
            try {
                LmsTime.parse(invalid);
                fail("잘못된 시각 문자열이 통과했습니다: " + invalid);
            } catch (ParseException expected) {
                // 기대한 예외
            }
        }
    }

    private static Assignment assignment(long id, Long dueAt, List<String> submissionTypes,
                                         Submission submission) {
        return new Assignment(id, "과제 " + id, dueAt, null, submissionTypes, submission);
    }
}
