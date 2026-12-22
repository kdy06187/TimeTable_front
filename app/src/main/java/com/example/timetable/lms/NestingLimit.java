package com.example.timetable.lms;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** 동시에 열려 있는 태그의 수를 제한한다. 닫는 태그가 없거나 순서가 어긋나도 견딘다. */
final class NestingLimit {

    private final int max;
    private final Deque<String> open = new ArrayDeque<>();
    // 너무 깊어서 버린 여는 태그의 수. 짝이 되는 닫는 태그도 같은 수만큼 버린다.
    private final Map<String, Integer> dropped = new HashMap<>();

    NestingLimit(int max) {
        this.max = max;
    }

    /** 이미 너무 깊어서 이 여는 태그를 버려야 하면 false. */
    boolean open(String name) {
        if (open.size() >= max) {
            dropped.merge(name, 1, Integer::sum);
            return false;
        }
        open.addLast(name);
        return true;
    }

    /** 짝이 되는 여는 태그를 남기지 않았으면 false. 이때는 닫는 태그도 버린다. */
    boolean close(String name) {
        int droppedCount = dropped.getOrDefault(name, 0);
        if (droppedCount > 0) {
            dropped.put(name, droppedCount - 1);
            return false;
        }
        return open.removeLastOccurrence(name);
    }

    int size() {
        return open.size();
    }
}
