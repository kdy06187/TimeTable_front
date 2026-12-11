package com.example.timetable.utils;

/**
 * 졸업 학점 입력을 검사하고 화면 문구를 만든다. 안드로이드에 기대지 않아 JVM 테스트에서 바로 부를 수 있다.
 */
public final class GraduationCredits {

    public static final int DEFAULT = 130;
    public static final int MIN = 1;
    public static final int MAX = 300;

    public static final String MESSAGE_EMPTY = "졸업 학점을 입력해 주세요.";
    public static final String MESSAGE_INVALID = "졸업 학점은 1~300 사이의 정수로 입력해 주세요.";

    private GraduationCredits() {}

    public static boolean isInRange(int credits) {
        return credits >= MIN && credits <= MAX;
    }

    /** 입력이 올바르면 null, 아니면 칸 아래에 보일 안내 문구. */
    public static String validate(String input) {
        String text = input == null ? "" : input.trim();
        if (text.isEmpty()) return MESSAGE_EMPTY;

        Integer credits = parseDigits(text);
        if (credits == null || !isInRange(credits)) return MESSAGE_INVALID;
        return null;
    }

    /** validate()가 null을 돌려준 입력만 넘긴다. */
    public static int parse(String input) {
        return parseDigits(input.trim());
    }

    /** 저장된 값이 범위 밖이면(직접 고친 파일 등) 기본값으로 되돌린다. */
    public static int orDefault(int stored) {
        return isInRange(stored) ? stored : DEFAULT;
    }

    /** 취득 학점 옆에 붙는 글자. 앞 공백까지 포함한다: " / 130". */
    public static String formatTarget(int credits) {
        return " / " + credits;
    }

    // 0~9 숫자만 받는다. 부호·소수점·전각 숫자는 null, int를 넘는 긴 숫자도 null.
    private static Integer parseDigits(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') return null;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
