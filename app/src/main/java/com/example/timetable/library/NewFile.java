package com.example.timetable.library;

/** 복사를 마쳤지만 아직 목록에는 없는 파일. */
public final class NewFile {
    private final String name;
    private final String blob;
    private final long size;

    public NewFile(String name, String blob, long size) {
        this.name = name;
        this.blob = blob;
        this.size = size;
    }

    public String name() {
        return name;
    }

    /** 디스크에 저장한 이름. */
    public String blob() {
        return blob;
    }

    public long size() {
        return size;
    }
}
