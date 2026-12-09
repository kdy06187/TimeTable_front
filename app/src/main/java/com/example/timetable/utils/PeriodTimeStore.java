package com.example.timetable.utils;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 교시 시각 설정을 휴대폰 안(SharedPreferences)에 저장하고 읽는다. 서버에는 보내지 않는다.
 * 시작 시각은 "HH:mm" 글자로, 수업·쉬는 시간은 분 숫자로 저장한다.
 */
public class PeriodTimeStore {

    private static final String PREFS_NAME = "period_time_settings";
    private static final String KEY_FIRST_START = "first_start";
    private static final String KEY_CLASS_MINUTES = "class_minutes";
    private static final String KEY_BREAK_MINUTES = "break_minutes";

    private final SharedPreferences prefs;

    public PeriodTimeStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** 저장된 값이 없거나 망가져 있으면 기본값(09:30·50·10)을 돌려준다. */
    public PeriodTimeSettings load() {
        PeriodTimeSettings fallback = PeriodTimeSettings.DEFAULT;
        Integer firstStart = parseTime(prefs.getString(KEY_FIRST_START, null));
        int classMinutes = prefs.getInt(KEY_CLASS_MINUTES, fallback.getClassMinutes());
        int breakMinutes = prefs.getInt(KEY_BREAK_MINUTES, fallback.getBreakMinutes());

        if (firstStart == null) return fallback;
        boolean valid = PeriodTimeCalculator.validate(firstStart, classMinutes, breakMinutes).isEmpty();
        return valid ? new PeriodTimeSettings(firstStart, classMinutes, breakMinutes) : fallback;
    }

    public void save(PeriodTimeSettings settings) {
        prefs.edit()
                .putString(KEY_FIRST_START, PeriodTimeCalculator.formatTime(settings.getFirstStartMinute()))
                .putInt(KEY_CLASS_MINUTES, settings.getClassMinutes())
                .putInt(KEY_BREAK_MINUTES, settings.getBreakMinutes())
                .apply();
    }

    /** "HH:mm" → 자정부터의 분. 형식이 틀리면 null. */
    private static Integer parseTime(String text) {
        if (text == null) return null;
        String[] parts = text.split(":");
        if (parts.length != 2) return null;
        try {
            int hour = Integer.parseInt(parts[0]);
            int minute = Integer.parseInt(parts[1]);
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return null;
            return hour * 60 + minute;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
