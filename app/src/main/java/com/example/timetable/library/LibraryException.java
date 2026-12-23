package com.example.timetable.library;

/** 자료함 규칙에 어긋나거나 저장하지 못한 까닭. */
public final class LibraryException extends RuntimeException {

    public enum Reason {
        NAME_EMPTY("이름을 입력해 주세요."),
        NAME_TOO_LONG("이름은 60자까지 쓸 수 있습니다."),
        NAME_INVALID("이름에 /나 \\는 쓸 수 없고, 점만으로 지을 수도 없습니다."),
        NAME_TAKEN("같은 이름이 이미 있습니다."),
        NOT_FOUND("이미 지워졌거나 옮겨진 항목입니다."),
        FIXED_FOLDER("학기, 과목, 기타 폴더는 바꿀 수 없습니다."),
        CANNOT_HOLD("여기에는 넣을 수 없습니다. 과목이나 기타 폴더를 골라 주세요."),
        INTO_ITSELF("폴더를 자기 안으로 옮길 수 없습니다."),
        TOO_DEEP("폴더는 10단계까지만 만들 수 있습니다."),
        CANNOT_LINK("과목 폴더에 든 파일만 과제에 연결할 수 있습니다."),
        COUNT_CHANGED("그 사이에 안에 든 것이 바뀌었습니다."),
        NOT_READY("자료함을 읽지 못해 처리하지 못했습니다."),
        SAVE_FAILED("저장하지 못했습니다."),
        NOT_ALLOWED("이 앱의 파일이거나 읽을 수 없는 주소입니다."),
        TOO_BIG("파일 하나는 500MB까지 넣을 수 있습니다."),
        NO_SPACE("휴대폰에 남은 공간이 부족합니다."),
        READ_FAILED("파일을 읽지 못했습니다."),
        OFFLINE("인터넷에 연결할 수 없습니다."),
        DOWNLOAD_FAILED("LMS에서 파일을 받지 못했습니다."),
        CANCELLED("넣기를 그만두었습니다.");

        private final String message;

        Reason(String message) {
            this.message = message;
        }

        public String message() {
            return message;
        }
    }

    private final Reason reason;

    public LibraryException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
