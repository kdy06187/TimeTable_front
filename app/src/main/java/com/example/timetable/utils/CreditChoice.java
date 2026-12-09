package com.example.timetable.utils;

/**
 * 과목 시트의 학점 목록(맨 앞 "선택" + 1~4)과 학점 값을 서로 바꾼다.
 * 위치 0("선택")은 아직 고르지 않은 상태로, 학점 값은 null이다.
 */
public final class CreditChoice {

    public static final int MIN = 1;
    public static final int MAX = 4;
    public static final int NOT_SELECTED = 0;

    private CreditChoice() {
    }

    public static String[] labels() {
        String[] labels = new String[MAX - MIN + 2];
        labels[NOT_SELECTED] = "선택";
        for (int credit = MIN; credit <= MAX; credit++) {
            labels[positionOf(credit)] = String.valueOf(credit);
        }
        return labels;
    }

    public static boolean isValid(Integer credit) {
        return credit != null && credit >= MIN && credit <= MAX;
    }

    /** 옛 데이터의 null·0·범위 밖 학점은 "선택" 위치로 둔다. */
    public static int positionOf(Integer credit) {
        if (!isValid(credit)) return NOT_SELECTED;
        return credit - MIN + 1;
    }

    /** "선택"이나 목록 밖 위치면 null. */
    public static Integer creditAt(int position) {
        if (position <= NOT_SELECTED || position > MAX - MIN + 1) return null;
        return position + MIN - 1;
    }
}
