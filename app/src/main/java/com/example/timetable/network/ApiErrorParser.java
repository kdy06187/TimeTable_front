package com.example.timetable.network;

import com.example.timetable.dto.ErrorResponse;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.IOException;

import okhttp3.ResponseBody;
import retrofit2.Response;

// 서버 오류 응답과 통신 예외를 화면에 보여 줄 ApiError로 바꾼다.
// 안드로이드 클래스를 쓰지 않아 JVM 테스트로 바로 확인할 수 있다.
public final class ApiErrorParser {
    static final String UNKNOWN_MESSAGE = "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.";
    static final String NETWORK_MESSAGE = "서버에 연결할 수 없습니다. 네트워크 상태를 확인해 주세요.";

    private static final Gson GSON = new Gson();

    private ApiErrorParser() {
    }

    public static ApiError fromResponse(Response<?> response) {
        ErrorResponse body = readErrorBody(response.errorBody());
        if (body == null || isBlank(body.getCode()) || isBlank(body.getMessage())) {
            return unknown();
        }
        return new ApiError(body.getCode(), body.getMessage());
    }

    // t.getMessage()에는 주소·내부 정보가 섞일 수 있어 사용자 문장에 쓰지 않는다.
    public static ApiError fromThrowable(Throwable t) {
        if (t instanceof IOException) {
            return new ApiError(ApiError.CODE_NETWORK, NETWORK_MESSAGE);
        }
        return unknown();
    }

    // 성공 코드인데 본문이 비어 화면에 쓸 데이터가 없을 때
    public static ApiError emptyBody() {
        return unknown();
    }

    private static ErrorResponse readErrorBody(ResponseBody errorBody) {
        if (errorBody == null) {
            return null;
        }
        // 서버가 아닌 프록시 등이 HTML을 돌려줄 수도 있어 읽기 실패는 모두 null로 처리한다.
        try {
            return GSON.fromJson(errorBody.string(), ErrorResponse.class);
        } catch (IOException | JsonParseException e) {
            return null;
        }
    }

    private static ApiError unknown() {
        return new ApiError(ApiError.CODE_UNKNOWN, UNKNOWN_MESSAGE);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
