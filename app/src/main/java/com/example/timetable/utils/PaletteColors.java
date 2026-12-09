package com.example.timetable.utils;

import android.content.Context;

import androidx.annotation.ColorInt;
import androidx.core.content.ContextCompat;

import com.example.timetable.R;

/**
 * 색 번호(1~8, 0=없음)를 실제 색 자원으로 바꾼다.
 * 같은 이름의 색이 values / values-night 에 있어 라이트·다크가 자동으로 골라진다.
 */
public final class PaletteColors {

    private static final int[] BACKGROUNDS = {
            R.color.course_none,
            R.color.course_1, R.color.course_2, R.color.course_3, R.color.course_4,
            R.color.course_5, R.color.course_6, R.color.course_7, R.color.course_8
    };

    private static final int[] TEXTS = {
            R.color.course_none_on,
            R.color.course_1_on, R.color.course_2_on, R.color.course_3_on, R.color.course_4_on,
            R.color.course_5_on, R.color.course_6_on, R.color.course_7_on, R.color.course_8_on
    };

    private static final String[] NAMES = {
            "색 없음", "코랄", "노랑", "파랑", "분홍", "초록", "보라", "호박", "청록"
    };

    private PaletteColors() {
    }

    @ColorInt
    public static int background(Context context, int number) {
        return ContextCompat.getColor(context, BACKGROUNDS[safe(number)]);
    }

    @ColorInt
    public static int text(Context context, int number) {
        return ContextCompat.getColor(context, TEXTS[safe(number)]);
    }

    /** 스크린 리더용 이름. 예: "색 1 코랄" */
    public static String label(int number) {
        int index = safe(number);
        if (index == ColorPalette.NONE) return NAMES[0];
        return "색 " + index + " " + NAMES[index];
    }

    private static int safe(int number) {
        return ColorPalette.isValid(number) ? number : ColorPalette.NONE;
    }
}
