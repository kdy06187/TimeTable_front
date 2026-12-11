package com.example.timetable.utils;

import android.content.Context;
import android.content.SharedPreferences;

/** 졸업 학점을 휴대폰 안(SharedPreferences)에 저장하고 읽는다. 서버에는 보내지 않는다. */
public class GraduationCreditsStore {

    private static final String PREFS_NAME = "gpa_settings";
    private static final String KEY_GRADUATION_CREDITS = "graduation_credits";

    private final SharedPreferences prefs;

    public GraduationCreditsStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** 저장된 값이 없거나 범위 밖이면 기본값(130). */
    public int load() {
        int stored = prefs.getInt(KEY_GRADUATION_CREDITS, GraduationCredits.DEFAULT);
        return GraduationCredits.orDefault(stored);
    }

    public void save(int credits) {
        prefs.edit().putInt(KEY_GRADUATION_CREDITS, credits).apply();
    }
}
