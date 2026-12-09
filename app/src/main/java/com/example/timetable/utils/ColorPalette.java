package com.example.timetable.utils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 과목·일정 색 번호(1~8)를 고르는 규칙. 안드로이드에 기대지 않는 순수 자바라 바로 테스트할 수 있다.
 * 0은 "색 없음"이다.
 */
public final class ColorPalette {

    public static final int SIZE = 8;
    public static final int NONE = 0;

    private ColorPalette() {
    }

    public static boolean isValid(int number) {
        return number >= 1 && number <= SIZE;
    }

    /**
     * 같은 학기 과목들이 쓰는 번호를 보고 새 과목 번호를 고른다.
     * 가장 적게 쓴 번호 중 가장 작은 것. 안 쓴 번호가 있으면 그 사용 횟수가 0이라 자연히 먼저 뽑힌다.
     */
    public static int pickForCourse(List<Integer> usedInSameSemester) {
        int[] counts = countUsage(usedInSameSemester);
        int best = 1;
        for (int number = 2; number <= SIZE; number++) {
            if (counts[number] < counts[best]) {
                best = number;
            }
        }
        return best;
    }

    /** 일정 기본 색: 마지막으로 쓴 번호의 다음 번호(8 다음은 1). 쓴 적이 없으면 1. */
    public static int nextForSchedule(int lastUsed) {
        if (!isValid(lastUsed)) return 1;
        return lastUsed % SIZE + 1;
    }

    /**
     * 같은 학기 과목 id 목록(화면 순서)과 이미 저장된 번호를 받아, 번호가 없는 과목에 새로 줄 번호만 돌려준다.
     * 앞에서 배정한 번호도 뒤 과목을 고를 때 "사용 중"으로 센다.
     */
    public static Map<Long, Integer> assignMissingCourseColors(List<Long> courseIds, Map<Long, Integer> saved) {
        List<Integer> used = new ArrayList<>();
        for (Long id : courseIds) {
            Integer number = saved.get(id);
            if (number != null && isValid(number)) used.add(number);
        }

        Map<Long, Integer> assigned = new LinkedHashMap<>();
        for (Long id : courseIds) {
            Integer number = saved.get(id);
            if (number != null && isValid(number)) continue;
            int picked = pickForCourse(used);
            assigned.put(id, picked);
            used.add(picked);
        }
        return assigned;
    }

    // counts[n] = 번호 n을 쓴 횟수. 범위 밖 값(0, null 등)은 세지 않는다.
    private static int[] countUsage(List<Integer> numbers) {
        int[] counts = new int[SIZE + 1];
        if (numbers == null) return counts;
        for (Integer number : numbers) {
            if (number != null && isValid(number)) counts[number]++;
        }
        return counts;
    }
}
