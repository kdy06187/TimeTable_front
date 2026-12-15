package com.example.timetable.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.timetable.entity.Course;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 과목·일정의 색 번호(1~8)를 휴대폰 안(SharedPreferences)에 id별로 저장한다. 서버에는 보내지 않는다.
 * 저장된 번호가 없거나 범위를 벗어나면 0(색 없음)을 돌려준다.
 */
public class ColorStore {

    private static final String PREFS_NAME = "item_colors";
    private static final String COURSE_PREFIX = "course_";
    private static final String SCHEDULE_PREFIX = "schedule_";
    private static final String KEY_LAST_SCHEDULE = "schedule_last";

    private final SharedPreferences prefs;

    // 서버 응답 콜백이 화면이 닫힌 뒤 와도 쓸 수 있게 앱 Context를 잡는다.
    public ColorStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public int getCourseColor(long courseId) {
        return read(COURSE_PREFIX + courseId);
    }

    public void setCourseColor(long courseId, int number) {
        if (!ColorPalette.isValid(number)) return;
        prefs.edit().putInt(COURSE_PREFIX + courseId, number).apply();
    }

    public void removeCourseColor(long courseId) {
        prefs.edit().remove(COURSE_PREFIX + courseId).apply();
    }

    /**
     * 학기 과목들의 저장된 색을 읽고, 색이 없는 과목은 이 학기에서 덜 쓴 색으로 배정·저장한다.
     * 같은 학기 과목 전체를 넘겨야 "덜 쓴 색"이 맞게 골라진다.
     */
    public Map<Long, Integer> ensureCourseColors(List<Course> courses) {
        List<Long> ids = new ArrayList<>();
        Map<Long, Integer> colors = new HashMap<>();
        for (Course c : courses) {
            if (c.getId() == null) continue;
            ids.add(c.getId());
            colors.put(c.getId(), getCourseColor(c.getId()));
        }
        Map<Long, Integer> assigned = ColorPalette.assignMissingCourseColors(ids, colors);
        for (Map.Entry<Long, Integer> entry : assigned.entrySet()) {
            setCourseColor(entry.getKey(), entry.getValue());
            colors.put(entry.getKey(), entry.getValue());
        }
        return colors;
    }

    public int getScheduleColor(long scheduleId) {
        return read(SCHEDULE_PREFIX + scheduleId);
    }

    /** 일정 색을 저장하고, 다음 일정 기본 색을 정할 "마지막으로 쓴 번호"도 함께 바꾼다. */
    public void setScheduleColor(long scheduleId, int number) {
        if (!ColorPalette.isValid(number)) return;
        prefs.edit()
                .putInt(SCHEDULE_PREFIX + scheduleId, number)
                .putInt(KEY_LAST_SCHEDULE, number)
                .apply();
    }

    public void removeScheduleColor(long scheduleId) {
        prefs.edit().remove(SCHEDULE_PREFIX + scheduleId).apply();
    }

    public int nextScheduleColor() {
        return ColorPalette.nextForSchedule(read(KEY_LAST_SCHEDULE));
    }

    /** 색이 없는 일정이면 기본 색을 배정·저장하고, 그 일정의 번호를 돌려준다. */
    public int ensureScheduleColor(long scheduleId) {
        int number = getScheduleColor(scheduleId);
        if (number != ColorPalette.NONE) return number;
        number = nextScheduleColor();
        setScheduleColor(scheduleId, number);
        return number;
    }

    private int read(String key) {
        int number = prefs.getInt(key, ColorPalette.NONE);
        return ColorPalette.isValid(number) ? number : ColorPalette.NONE;
    }
}
