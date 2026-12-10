package com.example.timetable.utils;

import com.example.timetable.dto.Grade;
import com.example.timetable.entity.Course;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class GpaCalculatorTest {

    private static final String SEMESTER = "2026-1";
    private static final String OTHER_SEMESTER = "2025-2";
    private static final double DELTA = 0.0001;

    private static Course course(String semester, Integer credit, boolean isMajor, Grade grade) {
        return new Course(1L, semester, "과목", "교수", "강의실", credit, isMajor, false, grade, null);
    }

    // A+ 3학점과 미입력 3학점이 있으면 미입력은 평점과 취득 학점에서 모두 제외된다.
    @Test
    public void calculate_excludesUnenteredGradeFromGpaAndEarnedCredits() {
        List<Course> courses = Arrays.asList(
                course(SEMESTER, 3, true, Grade.A_PLUS),
                course(SEMESTER, 3, true, null)
        );

        GpaCalculator.Result result = GpaCalculator.calculate(courses, SEMESTER);

        assertEquals(4.50, result.getSemesterGpa(), DELTA);
        assertEquals(3.0, result.getSemesterEarnedCredits(), DELTA);
        assertEquals(4.50, result.getTotalGpa(), DELTA);
        assertEquals(3.0, result.getTotalEarnedCredits(), DELTA);
    }

    // F 3학점과 A0 3학점이 있으면 F는 평점 분모에 0점으로 들어가고 취득 학점에서는 빠진다.
    @Test
    public void calculate_includesFInGpaDenominatorButExcludesFromEarnedCredits() {
        List<Course> courses = Arrays.asList(
                course(SEMESTER, 3, true, Grade.F),
                course(SEMESTER, 3, true, Grade.A_ZERO)
        );

        GpaCalculator.Result result = GpaCalculator.calculate(courses, SEMESTER);

        assertEquals(2.00, result.getSemesterGpa(), DELTA);
        assertEquals(3.0, result.getSemesterEarnedCredits(), DELTA);
        assertEquals(2.00, result.getTotalGpa(), DELTA);
        assertEquals(3.0, result.getTotalEarnedCredits(), DELTA);
    }

    // P 2학점과 A+ 3학점이 있으면 P는 평점에서 제외되고 취득 학점에는 포함된다.
    @Test
    public void calculate_excludesPFromGpaButIncludesInEarnedCredits() {
        List<Course> courses = Arrays.asList(
                course(SEMESTER, 2, false, Grade.PASS),
                course(SEMESTER, 3, true, Grade.A_PLUS)
        );

        GpaCalculator.Result result = GpaCalculator.calculate(courses, SEMESTER);

        assertEquals(4.50, result.getSemesterGpa(), DELTA);
        assertEquals(5.0, result.getSemesterEarnedCredits(), DELTA);
        assertEquals(4.50, result.getTotalGpa(), DELTA);
        assertEquals(5.0, result.getTotalEarnedCredits(), DELTA);
    }

    // NP 1학점과 B+ 3학점이 있으면 NP는 평점과 취득 학점에서 모두 제외된다.
    @Test
    public void calculate_excludesNpFromBothGpaAndEarnedCredits() {
        List<Course> courses = Arrays.asList(
                course(SEMESTER, 1, false, Grade.NON_PASS),
                course(SEMESTER, 3, true, Grade.B_PLUS)
        );

        GpaCalculator.Result result = GpaCalculator.calculate(courses, SEMESTER);

        assertEquals(3.50, result.getSemesterGpa(), DELTA);
        assertEquals(3.0, result.getSemesterEarnedCredits(), DELTA);
        assertEquals(3.50, result.getTotalGpa(), DELTA);
        assertEquals(3.0, result.getTotalEarnedCredits(), DELTA);
    }

    // 미입력 과목만 있으면 학기와 전체 평점·취득 학점 모두 0이다.
    @Test
    public void calculate_returnsZeroWhenOnlyUnenteredCourseExists() {
        List<Course> courses = Collections.singletonList(
                course(SEMESTER, 3, true, null)
        );

        GpaCalculator.Result result = GpaCalculator.calculate(courses, SEMESTER);

        assertEquals(0.00, result.getSemesterGpa(), DELTA);
        assertEquals(0.00, result.getSemesterMajorGpa(), DELTA);
        assertEquals(0.0, result.getSemesterEarnedCredits(), DELTA);
        assertEquals(0.00, result.getTotalGpa(), DELTA);
        assertEquals(0.00, result.getMajorGpa(), DELTA);
        assertEquals(0.0, result.getTotalEarnedCredits(), DELTA);
    }

    // 빈 목록이나 null 목록이면 학기와 전체 평점·취득 학점 모두 0이다.
    @Test
    public void calculate_returnsZeroForEmptyOrNullCourseList() {
        GpaCalculator.Result emptyResult = GpaCalculator.calculate(Collections.<Course>emptyList(), SEMESTER);
        GpaCalculator.Result nullResult = GpaCalculator.calculate(null, SEMESTER);

        assertEquals(0.00, emptyResult.getSemesterGpa(), DELTA);
        assertEquals(0.00, emptyResult.getSemesterMajorGpa(), DELTA);
        assertEquals(0.0, emptyResult.getSemesterEarnedCredits(), DELTA);
        assertEquals(0.00, emptyResult.getTotalGpa(), DELTA);
        assertEquals(0.00, emptyResult.getMajorGpa(), DELTA);
        assertEquals(0.0, emptyResult.getTotalEarnedCredits(), DELTA);

        assertEquals(0.00, nullResult.getSemesterGpa(), DELTA);
        assertEquals(0.00, nullResult.getSemesterMajorGpa(), DELTA);
        assertEquals(0.0, nullResult.getSemesterEarnedCredits(), DELTA);
        assertEquals(0.00, nullResult.getTotalGpa(), DELTA);
        assertEquals(0.00, nullResult.getMajorGpa(), DELTA);
        assertEquals(0.0, nullResult.getTotalEarnedCredits(), DELTA);
    }

    // 다른 학기 과목은 학기 값에서 제외되고 전체 값에만 포함된다.
    @Test
    public void calculate_excludesOtherSemesterFromSemesterValuesAndIncludesInTotalValues() {
        List<Course> courses = Arrays.asList(
                course(SEMESTER, 3, true, Grade.A_PLUS),
                course(OTHER_SEMESTER, 3, true, Grade.B_PLUS),
                course(OTHER_SEMESTER, 2, false, Grade.A_ZERO)
        );

        GpaCalculator.Result result = GpaCalculator.calculate(courses, SEMESTER);

        assertEquals(4.50, result.getSemesterGpa(), DELTA);
        assertEquals(4.50, result.getSemesterMajorGpa(), DELTA);
        assertEquals(3.0, result.getSemesterEarnedCredits(), DELTA);
        assertEquals(4.00, result.getTotalGpa(), DELTA);
        assertEquals(4.00, result.getMajorGpa(), DELTA);
        assertEquals(8.0, result.getTotalEarnedCredits(), DELTA);
    }

    // 전공 평점은 전공 F를 포함하고 전공 P·NP·미입력과 교양 과목을 제외한다.
    @Test
    public void calculate_majorGpaIncludesMajorFAndExcludesMajorPAndNonMajor() {
        List<Course> courses = Arrays.asList(
                course(SEMESTER, 3, true, Grade.A_ZERO),
                course(SEMESTER, 3, true, Grade.F),
                course(SEMESTER, 2, true, Grade.PASS),
                course(SEMESTER, 1, true, Grade.NON_PASS),
                course(SEMESTER, 3, true, null),
                course(SEMESTER, 3, false, Grade.A_PLUS)
        );

        GpaCalculator.Result result = GpaCalculator.calculate(courses, SEMESTER);

        assertEquals(2.00, result.getSemesterMajorGpa(), DELTA);
        assertEquals(2.00, result.getMajorGpa(), DELTA);
        assertEquals(2.83, result.getSemesterGpa(), DELTA);
        assertEquals(2.83, result.getTotalGpa(), DELTA);
        assertEquals(8.0, result.getSemesterEarnedCredits(), DELTA);
        assertEquals(8.0, result.getTotalEarnedCredits(), DELTA);
    }

    // 전공 과목이 P뿐이면 전공 평점 분모가 0이므로 전공 평점은 0.00이다.
    @Test
    public void calculate_majorGpaReturnsZeroWhenOnlyMajorPassCourseExists() {
        List<Course> courses = Arrays.asList(
                course(SEMESTER, 2, true, Grade.PASS),
                course(SEMESTER, 3, false, Grade.A_PLUS)
        );

        GpaCalculator.Result result = GpaCalculator.calculate(courses, SEMESTER);

        assertEquals(0.00, result.getSemesterMajorGpa(), DELTA);
        assertEquals(0.00, result.getMajorGpa(), DELTA);
        assertEquals(4.50, result.getSemesterGpa(), DELTA);
        assertEquals(5.0, result.getSemesterEarnedCredits(), DELTA);
    }

    // credit이 null인 과목은 0학점으로 계산한다.
    @Test
    public void calculate_treatsNullCreditAsZero() {
        List<Course> onlyNullCredit = Collections.singletonList(
                course(SEMESTER, null, true, Grade.A_PLUS)
        );
        GpaCalculator.Result onlyNullResult = GpaCalculator.calculate(onlyNullCredit, SEMESTER);

        assertEquals(0.00, onlyNullResult.getSemesterGpa(), DELTA);
        assertEquals(0.0, onlyNullResult.getSemesterEarnedCredits(), DELTA);
        assertEquals(0.00, onlyNullResult.getTotalGpa(), DELTA);
        assertEquals(0.0, onlyNullResult.getTotalEarnedCredits(), DELTA);

        List<Course> mixed = Arrays.asList(
                course(SEMESTER, null, true, Grade.F),
                course(SEMESTER, 3, true, Grade.A_ZERO)
        );
        GpaCalculator.Result mixedResult = GpaCalculator.calculate(mixed, SEMESTER);

        assertEquals(4.00, mixedResult.getSemesterGpa(), DELTA);
        assertEquals(4.00, mixedResult.getSemesterMajorGpa(), DELTA);
        assertEquals(3.0, mixedResult.getSemesterEarnedCredits(), DELTA);
        assertEquals(4.00, mixedResult.getTotalGpa(), DELTA);
        assertEquals(3.0, mixedResult.getTotalEarnedCredits(), DELTA);
    }

    // 계산 결과가 3.875처럼 소수 셋째 자리가 5인 경계값은 3.88로 반올림된다.
    @Test
    public void calculate_roundsUpAtExactHalfThousandthBoundary() {
        List<Course> courses = Arrays.asList(
                course(SEMESTER, 4, true, Grade.A_PLUS),
                course(SEMESTER, 2, true, Grade.B_PLUS),
                course(SEMESTER, 2, true, Grade.B_ZERO)
        );

        GpaCalculator.Result result = GpaCalculator.calculate(courses, SEMESTER);

        assertEquals(3.88, result.getSemesterGpa(), DELTA);
        assertEquals(3.88, result.getSemesterMajorGpa(), DELTA);
        assertEquals(3.88, result.getTotalGpa(), DELTA);
        assertEquals(3.88, result.getMajorGpa(), DELTA);
        assertEquals(8.0, result.getSemesterEarnedCredits(), DELTA);
    }

    // 미입력 과목에 성적을 넣으면 평점과 취득 학점에 반영되고, 다시 null로 되돌리면 제외된다.
    @Test
    public void calculate_reflectsGradeEntryAndExcludesAgainWhenClearedToNull() {
        Course gradedCourse = course(SEMESTER, 3, true, Grade.A_PLUS);
        Course editableCourse = course(SEMESTER, 3, true, null);
        List<Course> courses = Arrays.asList(gradedCourse, editableCourse);

        GpaCalculator.Result initial = GpaCalculator.calculate(courses, SEMESTER);
        assertEquals(4.50, initial.getSemesterGpa(), DELTA);
        assertEquals(3.0, initial.getSemesterEarnedCredits(), DELTA);
        assertEquals(4.50, initial.getTotalGpa(), DELTA);
        assertEquals(3.0, initial.getTotalEarnedCredits(), DELTA);

        editableCourse.setGrade(Grade.B_PLUS);
        GpaCalculator.Result afterEntry = GpaCalculator.calculate(courses, SEMESTER);
        assertEquals(4.00, afterEntry.getSemesterGpa(), DELTA);
        assertEquals(6.0, afterEntry.getSemesterEarnedCredits(), DELTA);
        assertEquals(4.00, afterEntry.getTotalGpa(), DELTA);
        assertEquals(6.0, afterEntry.getTotalEarnedCredits(), DELTA);

        editableCourse.setGrade(null);
        GpaCalculator.Result afterClear = GpaCalculator.calculate(courses, SEMESTER);
        assertEquals(4.50, afterClear.getSemesterGpa(), DELTA);
        assertEquals(3.0, afterClear.getSemesterEarnedCredits(), DELTA);
        assertEquals(4.50, afterClear.getTotalGpa(), DELTA);
        assertEquals(3.0, afterClear.getTotalEarnedCredits(), DELTA);
    }
}
