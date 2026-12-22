package com.example.timetable.library;

import java.io.IOException;
import java.io.InputStream;

/** 진행 중인 넣기 하나. 취소는 화면 스레드에서, 나머지는 복사 스레드에서 부른다. */
public final class ImportJob {

    private volatile boolean cancelled;
    private volatile FileSource source;
    private volatile InputStream stream;

    /** 이미 넣은 파일은 그대로 두고 나머지를 그만둔다. */
    public void cancel() {
        cancelled = true;
        stopReading();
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
