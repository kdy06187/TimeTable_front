package com.example.timetable.lms;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;

import retrofit2.Call;
import retrofit2.Response;

/**
 * 해제한 뒤에 늦게 온 결과를 걸러 내고, 기다리던 요청을 바로 끊는다.
 * 요청은 배경 스레드 하나에서만 보내고, 해제는 어느 스레드에서나 부를 수 있다.
 */
final class LmsCallGuard {

    // 연결하거나 해제할 때마다 1 오른다. 시작할 때와 다르면 늦게 온 결과이므로 버린다.
    private final AtomicLong connectionNumber = new AtomicLong();
    // 토큰을 아는 통신 객체와 이어져 있어 끝나면 비운다.
    private volatile Call<?> pendingCall;

    long currentNumber() {
        return connectionNumber.get();
    }

    boolean isCurrent(long startNumber) {
        return connectionNumber.get() == startNumber;
    }

    void check(long startNumber) throws CancelledException {
        if (!isCurrent(startNumber)) throw new CancelledException();
    }

    /** 그 사이에 해제되었으면 false. 확인과 올리기를 한 번에 해야 사이에 끼어든 해제를 놓치지 않는다. */
    boolean advanceFrom(long startNumber) {
        return connectionNumber.compareAndSet(startNumber, startNumber + 1);
    }

    void cancelAll() {
        connectionNumber.incrementAndGet();
        Call<?> call = pendingCall;
        if (call != null) call.cancel();
    }

    <T> Response<T> execute(Call<T> call, long startNumber) throws IOException {
        // 취소할 수 있게 먼저 내놓고 번호를 본다. 순서가 바뀌면 그 틈의 해제를 놓친다.
        pendingCall = call;
        try {
            check(startNumber);
            return call.execute();
        } finally {
            pendingCall = null;
        }
    }

    static final class CancelledException extends IOException {
        CancelledException() {
            super("그 사이에 연결이 바뀌었습니다");
        }
    }
}
