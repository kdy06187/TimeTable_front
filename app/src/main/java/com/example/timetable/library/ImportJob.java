package com.example.timetable.library;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicReference;

/** 진행 중인 넣기 하나. 취소는 화면 스레드에서, 나머지는 복사 스레드에서 부른다. */
public final class ImportJob {

    private volatile boolean cancelled;
    private volatile FileSource source;
    private volatile InputStream stream;
    // 시작하는 쪽과 취소하는 쪽 가운데 먼저 꺼낸 하나만 결과를 책임진다.
    private final AtomicReference<Runnable> cancelledWhileWaiting = new AtomicReference<>();

    /** 이미 넣은 파일은 그대로 두고 나머지를 그만둔다. */
    public void cancel() {
        cancelled = true;
        stopReading();
        Runnable report = cancelledWhileWaiting.getAndSet(null);
        if (report != null) report.run();
    }

    /** @param onCancelled 시작하기 전에 취소되면 기다리지 않고 바로 할 일 */
    void waitForStart(Runnable onCancelled) {
        cancelledWhileWaiting.set(onCancelled);
    }

    /** waitForStart 뒤에 한 번 부른다. 그 사이에 취소되어 이미 끝났으면 false. */
    boolean start() {
        return cancelledWhileWaiting.getAndSet(null) != null;
    }

    boolean isCancelled() {
        return cancelled;
    }

    // 알려 준 직후에 취소되면 cancel()이, 그 전에 취소되었으면 여기서 멈춘다.
    void waitingFor(FileSource newSource) {
        source = newSource;
        if (cancelled) stopReading();
    }

    void reading(InputStream newStream) {
        stream = newStream;
        if (cancelled) stopReading();
    }

    void finished() {
        source = null;
        stream = null;
    }

    // 보내는 앱이 멈추면 read()가 돌아오지 않는다. 밖에서 닫아야 복사 스레드가 풀려난다.
    private void stopReading() {
        FileSource currentSource = source;
        InputStream currentStream = stream;
        try {
            if (currentSource != null) currentSource.cancel();
        } catch (RuntimeException e) {
            // 알리지 못했어도 아래에서 스트림은 닫아야 한다.
        }
        try {
            if (currentStream != null) currentStream.close();
        } catch (IOException | RuntimeException e) {
            // 읽던 쪽이 오류를 받아 정리한다.
        }
    }
}
