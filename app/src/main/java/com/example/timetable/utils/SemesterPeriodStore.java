package com.example.timetable.utils;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.Map;

/**
 * 학기별 개강일·종강일을 휴대폰 안(SharedPreferences)에 저장하고 읽는다. 서버에는 보내지 않는다.
 * 학기마다 키를 하나씩 두어, 한 학기 값이 깨져도 그 학기만 미설정으로 보이고 나머지는 그대로다.
 */
public class SemesterPeriodStore {

    static final String PREFS_NAME = "semester_periods";
    static final String KEY_PREFIX = "period:";

    private final SharedPreferences prefs;

    public SemesterPeriodStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** 학기 이름 → 기간. 미설정이거나 값이 깨진 학기는 들어 있지 않다. */
    public Map<String, SemesterPeriod> loadAll() {
        return fromPrefs(prefs.getAll());
    }

    // 이름 없는 학기나 빈 기간은 저장할 대상이 아니라 조용히 무시한다.
    public void save(String semester, SemesterPeriod period) {
        if (isBlank(semester) || period == null) return;
        prefs.edit().putString(keyOf(semester), period.format()).apply();
    }

    /** 그 학기만 미설정으로 되돌린다. */
    public void remove(String semester) {
        if (isBlank(semester)) return;
        prefs.edit().remove(keyOf(semester)).apply();
    }

    // 학기 이름을 그대로 붙인다(한글·공백 포함). 이름을 바꾸면 다른 학기로 취급된다.
    static String keyOf(String semester) {
        return KEY_PREFIX + semester;
    }

    // 깨진 값은 지우지 않고 읽을 때만 건너뛴다. 그 학기를 다시 저장하면 덮어써진다.
    static Map<String, SemesterPeriod> fromPrefs(Map<String, ?> all) {
        Map<String, SemesterPeriod> periods = new HashMap<>();
        if (all == null) return periods;

        for (Map.Entry<String, ?> entry : all.entrySet()) {
            String key = entry.getKey();
            if (key == null || !key.startsWith(KEY_PREFIX)) continue;
            if (!(entry.getValue() instanceof String)) continue;

            String semester = key.substring(KEY_PREFIX.length());
            if (isBlank(semester)) continue;

            SemesterPeriod period = SemesterPeriod.parse((String) entry.getValue());
            if (period == null) continue;
            periods.put(semester, period);
        }
        return periods;
    }

    private static boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }
}
