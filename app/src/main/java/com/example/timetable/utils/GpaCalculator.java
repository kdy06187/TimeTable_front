package com.example.timetable.utils;

import com.example.timetable.dto.Grade;
import com.example.timetable.entity.Course;

import java.util.List;

/**
 * 과목 목록으로 학기·전체 평점과 취득 학점을 계산한다. 서버 요약 계산과 같은 규칙이다.
 *
 *   성적      | 평점 계산           | 취득 학점
 *   미입력    | 제외                | 제외
 *   A+ ~ D0   | 점수 x 학점         | 포함
 *   F         | 0 x 학점(분모 포함) | 제외
 *   P         | 제외                | 포함
 *   NP        | 제외                | 제외
 */
public final class GpaCalculator {

    private GpaCalculator() {
    }

    public static Result calculate(List<Course> courses, String semester) {
        Sum semesterAll = new Sum();
        Sum semesterMajor = new Sum();
        Sum totalAll = new Sum();
        Sum totalMajor = new Sum();

        if (courses != null) {
            for (Course course : courses) {
                if (course == null || course.getGrade() == null) continue;
                boolean inSemester = semester != null && semester.equals(course.getSemester());

                totalAll.add(course);
                if (course.isMajor()) totalMajor.add(course);
                if (inSemester) {
                    semesterAll.add(course);
                    if (course.isMajor()) semesterMajor.add(course);
                }
            }
        }

        return new Result(
                semesterAll.gpa(), semesterMajor.gpa(), semesterAll.earnedCredits,
                totalAll.gpa(), totalMajor.gpa(), totalAll.earnedCredits);
    }

    // F는 평점에는 들어가지만 딴 학점이 아니고, NP도 따지 못한 학점이다.
    static boolean isEarned(Grade grade) {
        return grade != null && grade != Grade.F && grade != Grade.NON_PASS;
    }

    // 예전 데이터에는 학점이 비어 있는 과목이 있을 수 있어 0학점으로 본다.
    static double creditOf(Course course) {
        return course.getCredit() == null ? 0.0 : course.getCredit();
    }

    static double roundToTwoDecimals(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /** 한 묶음(학기 전체, 학기 전공 등)의 누적값. 성적이 있는 과목만 넣는다. */
    private static final class Sum {
        double scoreSum;
        double gpaCredits;
        double earnedCredits;

        void add(Course course) {
            Grade grade = course.getGrade();
            double credit = creditOf(course);
            if (grade.isCountedInGpa()) {
                scoreSum += grade.getScore() * credit;
                gpaCredits += credit;
            }
            if (isEarned(grade)) {
                earnedCredits += credit;
            }
        }

        double gpa() {
            return gpaCredits == 0.0 ? 0.0 : roundToTwoDecimals(scoreSum / gpaCredits);
        }
    }

    public static final class Result {
        private final double semesterGpa;
        private final double semesterMajorGpa;
        private final double semesterEarnedCredits;
        private final double totalGpa;
        private final double majorGpa;
        private final double totalEarnedCredits;

        public Result(double semesterGpa, double semesterMajorGpa, double semesterEarnedCredits,
                      double totalGpa, double majorGpa, double totalEarnedCredits) {
            this.semesterGpa = semesterGpa;
            this.semesterMajorGpa = semesterMajorGpa;
            this.semesterEarnedCredits = semesterEarnedCredits;
            this.totalGpa = totalGpa;
            this.majorGpa = majorGpa;
            this.totalEarnedCredits = totalEarnedCredits;
        }

        public double getSemesterGpa() {
            return semesterGpa;
        }

        public double getSemesterMajorGpa() {
            return semesterMajorGpa;
        }

        public double getSemesterEarnedCredits() {
            return semesterEarnedCredits;
        }

        public double getTotalGpa() {
            return totalGpa;
        }

        public double getMajorGpa() {
            return majorGpa;
        }

        public double getTotalEarnedCredits() {
            return totalEarnedCredits;
        }
    }
}
