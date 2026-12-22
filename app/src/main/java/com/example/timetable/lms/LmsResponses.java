package com.example.timetable.lms;

import java.io.IOException;

import okhttp3.ResponseBody;
import retrofit2.Response;

/** 응답이 정상인지 확인하고 본문을 꺼낸다. */
final class LmsResponses {

    private LmsResponses() {
    }

    /** @param connecting 연결 화면에서 새 토큰을 확인하는 중이면 true */
    static <T> T bodyOf(Response<T> response, boolean connecting) throws IOException {
        LmsError.Kind error = LmsError.ofResponse(response.code(),
                response.headers().get("WWW-Authenticate"),
                response.headers().get("Content-Type"),
                readErrorBody(response), connecting);
        if (error != null) throw new RejectedException(error);

        T body = response.body();
        if (body == null) throw new RejectedException(LmsError.Kind.BAD_RESPONSE);
        return body;
    }

    private static String readErrorBody(Response<?> response) throws IOException {
        ResponseBody body = response.errorBody();
        return body == null ? null : body.string();
    }

    /** 응답은 왔지만 쓸 수 없음. 응답 내용은 담지 않는다. */
    static final class RejectedException extends IOException {
        private final LmsError.Kind kind;

        RejectedException(LmsError.Kind kind) {
            super("LMS 응답을 쓸 수 없습니다");
            this.kind = kind;
        }

        LmsError.Kind kind() {
            return kind;
        }
    }
}
