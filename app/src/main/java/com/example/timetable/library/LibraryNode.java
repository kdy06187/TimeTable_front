package com.example.timetable.library;

/** 자료함의 폴더나 파일 하나. 바뀌지 않는 값이라 스레드끼리 그대로 넘겨도 된다. */
public final class LibraryNode {

    public enum Kind {
        /** 학기 */
        TERM,
        /** 과목 */
        COURSE,
        /** 늘 하나 있는 "기타" */
        ETC,
        /** 사용자가 만든 폴더 */
        FOLDER,
        FILE
    }

    private final String id;
    private final String parentId;
    private final Kind kind;
    private final String name;
    private final Long lmsId;
    private final Long termId;
    private final String blob;
    private final Long size;
    private final long addedAt;
    private final Long taskId;

    LibraryNode(String id, String parentId, Kind kind, String name, Long lmsId, Long termId,
                String blob, Long size, long addedAt, Long taskId) {
        this.id = id;
        this.parentId = parentId;
        this.kind = kind;
        this.name = name;
        this.lmsId = lmsId;
        this.termId = termId;
        this.blob = blob;
        this.size = size;
        this.addedAt = addedAt;
        this.taskId = taskId;
    }

    static LibraryNode term(String id, Long termId, String name, long addedAt) {
        return new LibraryNode(id, null, Kind.TERM, name, null, termId, null, null, addedAt, null);
    }

    static LibraryNode course(String id, String parentId, long lmsId, String name, long addedAt) {
        return new LibraryNode(id, parentId, Kind.COURSE, name, lmsId, null, null, null, addedAt,
                null);
    }

    static LibraryNode etc(String id, long addedAt) {
        return new LibraryNode(id, null, Kind.ETC, "기타", null, null, null, null, addedAt, null);
    }

    static LibraryNode folder(String id, String parentId, String name, long addedAt) {
        return new LibraryNode(id, parentId, Kind.FOLDER, name, null, null, null, null, addedAt,
                null);
    }

    static LibraryNode file(String id, String parentId, String name, NewFile file, long addedAt) {
        return new LibraryNode(id, parentId, Kind.FILE, name, null, null, file.blob(), file.size(),
                addedAt, null);
    }

    LibraryNode withName(String newName) {
        return new LibraryNode(id, parentId, kind, newName, lmsId, termId, blob, size, addedAt,
                taskId);
    }

    LibraryNode withParent(String newParentId) {
        return new LibraryNode(id, newParentId, kind, name, lmsId, termId, blob, size, addedAt,
                taskId);
    }

    /** @param newTaskId 연결을 풀려면 null */
    LibraryNode withTaskId(Long newTaskId) {
        return new LibraryNode(id, parentId, kind, name, lmsId, termId, blob, size, addedAt,
                newTaskId);
    }

    public String id() {
        return id;
    }

    /** 첫 화면에 있는 폴더이면 null. */
    public String parentId() {
        return parentId;
    }

    public Kind kind() {
        return kind;
    }

    public String name() {
        return name;
    }

    /** LMS 과목 번호. 과목 폴더가 아니면 null. */
    public Long lmsId() {
        return lmsId;
    }

    /** LMS 학기 번호. 학기 폴더가 아니거나 번호를 모르면 null. */
    public Long termId() {
        return termId;
    }

    /** 디스크에 저장한 파일 이름. 목록 파일에서 온 값이라 경로로 쓰기 전에 검사해야 한다. */
    public String blob() {
        return blob;
    }

    /** 바이트 수. 폴더이면 null. */
    public Long size() {
        return size;
    }

    public long addedAt() {
        return addedAt;
    }

    /** 연결한 과제 번호. 없으면 null. */
    public Long taskId() {
        return taskId;
    }

    public boolean isFile() {
        return kind == Kind.FILE;
    }

    /** 이름 바꾸기, 옮기기, 삭제를 할 수 있는지. */
    public boolean isEditable() {
        return kind == Kind.FOLDER || kind == Kind.FILE;
    }

    /** 바로 안에 파일이나 사용자 폴더를 넣을 수 있는지. */
    public boolean canHold() {
        return kind == Kind.COURSE || kind == Kind.ETC || kind == Kind.FOLDER;
    }
}
