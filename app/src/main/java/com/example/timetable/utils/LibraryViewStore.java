package com.example.timetable.utils;

import android.content.Context;
import android.content.SharedPreferences;

/** 자료함의 보기와 정렬을 휴대폰 안(SharedPreferences)에 저장하고 읽는다. */
public class LibraryViewStore implements LibraryViewOptions.Store {

    private static final String PREFS_NAME = "library_view";
    private static final String KEY_LAYOUT = "layout";
    private static final String KEY_SORT = "sort";

    private final SharedPreferences prefs;

    public LibraryViewStore(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @Override
    public LibraryViewOptions load() {
        return LibraryViewOptions.parse(
                prefs.getString(KEY_LAYOUT, null), prefs.getString(KEY_SORT, null));
    }

    @Override
    public void save(LibraryViewOptions options) {
        prefs.edit()
                .putString(KEY_LAYOUT, options.layout().name())
                .putString(KEY_SORT, options.sort().name())
                .apply();
    }
}
