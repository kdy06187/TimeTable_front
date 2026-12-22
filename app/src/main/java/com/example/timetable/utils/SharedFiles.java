package com.example.timetable.utils;

import com.example.timetable.library.ImportResult;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 공유로 받은 주소 가운데 자료함에 넣을 것.
 *
 * @param <T> 주소의 형식. 안드로이드 없이 계산하려고 정해 두지 않는다
 */
public final class SharedFiles<T> {

    public static final int MAX_FILES = 20;

    private final List<T> chosen;
    private final int leftOut;

    private SharedFiles(List<T> chosen, int leftOut) {
        this.chosen = chosen;
        this.leftOut = leftOut;
    }

    /**
     * 같은 주소는 한 번만 넣고, 앞에서부터 정해진 개수까지만 고른다. 목록에 null이 섞여 있어도 된다.
     *
     * @param clips streams에 주소가 하나도 없을 때만 쓴다
     */
    public static <T> SharedFiles<T> choose(List<? extends T> streams, List<? extends T> clips) {
        List<T> found = distinct(streams);
        if (found.isEmpty()) found = distinct(clips);
        int count = Math.min(found.size(), MAX_FILES);
        List<T> chosen = Collections.unmodifiableList(new ArrayList<>(found.subList(0, count)));
        return new SharedFiles<>(chosen, found.size() - count);
    }

    private static <T> List<T> distinct(List<? extends T> addresses) {
        Set<T> result = new LinkedHashSet<>(addresses);
        result.remove(null);
        return new ArrayList<>(result);
    }

    /** 사용자가 결과를 읽고 [확인]을 눌러야 하는지. 스스로 그만둔 넣기는 다시 묻지 않는다. */
    public static boolean needsConfirm(ImportResult result, int leftOut) {
        if (result.cancelled()) return false;
        return result.failure() != null || result.folderWasGone() || leftOut > 0;
    }

    public List<T> chosen() {
        return chosen;
    }

    /** 개수가 넘어서 뺀 수. 같은 주소라서 뺀 것은 세지 않는다. */
    public int leftOut() {
        return leftOut;
    }
}
