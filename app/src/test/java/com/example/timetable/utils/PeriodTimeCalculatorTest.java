package com.example.timetable.utils;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * 교시 시각 계산 및 입력값 검증 단위 테스트.
 */
public class PeriodTimeCalculatorTest {

    /** 기본값(09:30·50분·10분)에서 1·2·10교시 시작·끝 시각과 전체 목록 계산이 맞는다. */
    @Test
    public void defaultSettings_calculatesFirstSecondAndTenthPeriods() {
        PeriodTimeSettings settings = PeriodTimeSettings.DEFAULT;
        int firstStart = settings.getFirstStartMinute();
        int classMinutes = settings.getClassMinutes();
        int breakMinutes = settings.getBreakMinutes();

        assertEquals("09:30", PeriodTimeCalculator.formatTime(firstStart));
        assertEquals(50, classMinutes);
        assertEquals(10, breakMinutes);

        assertEquals("09:30", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.startMinuteOf(1, firstStart, classMinutes, breakMinutes)));
        assertEquals("10:20", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.endMinuteOf(1, firstStart, classMinutes, breakMinutes)));

        assertEquals("10:30", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.startMinuteOf(2, firstStart, classMinutes, breakMinutes)));
        assertEquals("11:20", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.endMinuteOf(2, firstStart, classMinutes, breakMinutes)));

        assertEquals("18:30", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.startMinuteOf(10, firstStart, classMinutes, breakMinutes)));
        assertEquals("19:20", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.endMinuteOf(10, firstStart, classMinutes, breakMinutes)));

        List<Integer> starts = PeriodTimeCalculator.startMinutes(settings);
        assertEquals(PeriodTimeCalculator.PERIOD_COUNT, starts.size());
        assertEquals(9 * 60 + 30, starts.get(0).intValue());
        assertEquals(10 * 60 + 30, starts.get(1).intValue());
        assertEquals(18 * 60 + 30, starts.get(9).intValue());
        assertTrue(PeriodTimeCalculator.validate(firstStart, classMinutes, breakMinutes).isEmpty());
    }

    /** 다른 설정(09:00·75분·15분)에서 1·2·5·10교시 시각과 전체 목록 계산이 맞는다. */
    @Test
    public void customSettings_calculatesPeriodsCorrectly() {
        int firstStart = 9 * 60;
        int classMinutes = 75;
        int breakMinutes = 15;
        PeriodTimeSettings settings = new PeriodTimeSettings(firstStart, classMinutes, breakMinutes);

        assertEquals("09:00", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.startMinuteOf(1, firstStart, classMinutes, breakMinutes)));
        assertEquals("10:15", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.endMinuteOf(1, firstStart, classMinutes, breakMinutes)));

        assertEquals("10:30", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.startMinuteOf(2, firstStart, classMinutes, breakMinutes)));
        assertEquals("11:45", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.endMinuteOf(2, firstStart, classMinutes, breakMinutes)));

        assertEquals("15:00", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.startMinuteOf(5, firstStart, classMinutes, breakMinutes)));
        assertEquals("16:15", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.endMinuteOf(5, firstStart, classMinutes, breakMinutes)));

        assertEquals("22:30", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.startMinuteOf(10, firstStart, classMinutes, breakMinutes)));
        assertEquals("23:45", PeriodTimeCalculator.formatTime(
                PeriodTimeCalculator.endMinuteOf(10, firstStart, classMinutes, breakMinutes)));

        List<Integer> starts = PeriodTimeCalculator.startMinutes(settings);
        assertEquals(PeriodTimeCalculator.PERIOD_COUNT, starts.size());
        assertEquals(9 * 60, starts.get(0).intValue());
        assertEquals(10 * 60 + 30, starts.get(1).intValue());
        assertEquals(15 * 60, starts.get(4).intValue());
        assertEquals(22 * 60 + 30, starts.get(9).intValue());
        assertTrue(PeriodTimeCalculator.validate(firstStart, classMinutes, breakMinutes).isEmpty());
    }

    /** 수업 시간 하한 10분은 허용된다. */
    @Test
    public void validate_allowsMinimumClassMinutes() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(9 * 60 + 30, 10, 10);
        assertTrue(problems.isEmpty());
    }

    /** 수업 시간 상한 180분은 수업 시간 범위 오류는 없지만 10교시 기준 자정 초과 오류가 난다. */
    @Test
    public void validate_acceptsMaximumClassMinutesInRangeButPassesMidnightForTenPeriods() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(0, 180, 0);
        assertFalse(problems.contains(PeriodTimeCalculator.Problem.CLASS_MINUTES_OUT_OF_RANGE));
        assertEquals(Collections.singletonList(PeriodTimeCalculator.Problem.PASSES_MIDNIGHT), problems);
    }

    /** 수업 시간 9분은 수업 시간 범위 오류로 거부된다. */
    @Test
    public void validate_rejectsClassMinutesBelowMinimum() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(9 * 60 + 30, 9, 10);
        assertEquals(Collections.singletonList(PeriodTimeCalculator.Problem.CLASS_MINUTES_OUT_OF_RANGE), problems);
    }

    /** 수업 시간 181분은 수업 시간 범위 오류로 거부된다. */
    @Test
    public void validate_rejectsClassMinutesAboveMaximum() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(0, 181, 0);
        assertEquals(Collections.singletonList(PeriodTimeCalculator.Problem.CLASS_MINUTES_OUT_OF_RANGE), problems);
    }

    /** 쉬는 시간 하한 0분은 허용된다. */
    @Test
    public void validate_allowsMinimumBreakMinutes() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(9 * 60 + 30, 50, 0);
        assertTrue(problems.isEmpty());
    }

    /** 쉬는 시간 상한 60분은 허용된다. */
    @Test
    public void validate_allowsMaximumBreakMinutes() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(6 * 60, 50, 60);
        assertTrue(problems.isEmpty());
    }

    /** 쉬는 시간 -1분은 쉬는 시간 범위 오류로 거부된다. */
    @Test
    public void validate_rejectsNegativeBreakMinutes() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(9 * 60 + 30, 50, -1);
        assertEquals(Collections.singletonList(PeriodTimeCalculator.Problem.BREAK_MINUTES_OUT_OF_RANGE), problems);
    }

    /** 쉬는 시간 61분은 쉬는 시간 범위 오류로 거부된다. */
    @Test
    public void validate_rejectsBreakMinutesAboveMaximum() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(6 * 60, 50, 61);
        assertEquals(Collections.singletonList(PeriodTimeCalculator.Problem.BREAK_MINUTES_OUT_OF_RANGE), problems);
    }

    /** 10교시가 정확히 24:00에 끝나면 허용된다. */
    @Test
    public void validate_allowsTenthPeriodEndingExactlyAtMidnight() {
        int firstStart = 14 * 60 + 10;
        int lastEnd = PeriodTimeCalculator.endMinuteOf(10, firstStart, 50, 10);

        assertEquals(24 * 60, lastEnd);
        assertEquals("24:00", PeriodTimeCalculator.formatTime(lastEnd));
        assertTrue(PeriodTimeCalculator.validate(firstStart, 50, 10).isEmpty());
    }

    /** 10교시가 24:00을 1분 넘겨 끝나면 자정 초과 오류로 거부된다. */
    @Test
    public void validate_rejectsTenthPeriodEndingOneMinuteAfterMidnight() {
        int firstStart = 14 * 60 + 11;
        int lastEnd = PeriodTimeCalculator.endMinuteOf(10, firstStart, 50, 10);

        assertEquals(24 * 60 + 1, lastEnd);
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(firstStart, 50, 10);
        assertEquals(Collections.singletonList(PeriodTimeCalculator.Problem.PASSES_MIDNIGHT), problems);
    }

    /** 수업 시간이 비어 있으면(null) 수업 시간 범위 오류를 돌려준다. */
    @Test
    public void validate_rejectsNullClassMinutes() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(9 * 60 + 30, null, 10);
        assertEquals(Collections.singletonList(PeriodTimeCalculator.Problem.CLASS_MINUTES_OUT_OF_RANGE), problems);
    }

    /** 쉬는 시간이 비어 있으면(null) 쉬는 시간 범위 오류를 돌려준다. */
    @Test
    public void validate_rejectsNullBreakMinutes() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(9 * 60 + 30, 50, null);
        assertEquals(Collections.singletonList(PeriodTimeCalculator.Problem.BREAK_MINUTES_OUT_OF_RANGE), problems);
    }

    /** 수업 시간과 쉬는 시간이 모두 비어 있으면(null) 두 범위 오류를 함께 돌려준다. */
    @Test
    public void validate_rejectsBothNullInputsWithBothRangeProblems() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(9 * 60 + 30, null, null);
        assertEquals(Arrays.asList(
                PeriodTimeCalculator.Problem.CLASS_MINUTES_OUT_OF_RANGE,
                PeriodTimeCalculator.Problem.BREAK_MINUTES_OUT_OF_RANGE), problems);
    }

    /** 수업·쉬는 시간이 모두 범위 밖이면 두 오류만 돌려주고 자정 검사는 생략한다. */
    @Test
    public void validate_returnsBothRangeProblemsWithoutMidnightCheckWhenBothOutOfRange() {
        List<PeriodTimeCalculator.Problem> problems = PeriodTimeCalculator.validate(23 * 60, 9, 61);
        assertEquals(Arrays.asList(
                PeriodTimeCalculator.Problem.CLASS_MINUTES_OUT_OF_RANGE,
                PeriodTimeCalculator.Problem.BREAK_MINUTES_OUT_OF_RANGE), problems);
    }
}
