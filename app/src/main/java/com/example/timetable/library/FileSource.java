package com.example.timetable.library;

import java.io.IOException;
import java.io.InputStream;

/** 자료함에 넣을 파일 하나. 다른 앱이 내용을 주므로 어떤 예외든 날 수 있고, 답이 없을 수도 있다. */
public interface FileSource {

    /** 원래 이름. 모르면 null. */
    String name() throws IOException;

    InputStream open() throws IOException;

    /** 다른 스레드가 이름이나 내용을 기다리고 있으면 그만두게 한다. */
    default void cancel() {
    }

    /** 목록에 저장하기 직전에 묻는다. false이면 다 받았어도 넣지 않는다. */
    default boolean isStillAllowed() {
        return true;
    }
}
