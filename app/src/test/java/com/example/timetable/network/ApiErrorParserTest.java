package com.example.timetable.network;

import org.junit.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;

import okhttp3.MediaType;
import okhttp3.ResponseBody;
import retrofit2.Response;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

// 완료 기준 (1) 검증: 서버 오류 JSON 파싱, 비정상 본문·통신 예외의 앱 안내 문장 변환, 내부 예외 노출 차단, 대상 없음 코드 판별
public class ApiErrorParserTest {

    private static final String JSON_MEDIA_TYPE = "application/json; charset=utf-8";
    private static final String HTML_MEDIA_TYPE = "text/html; charset=utf-8";
    private static final String TEXT_MEDIA_TYPE = "text/plain; charset=utf-8";

    private static Response<Void> errorResponse(int statusCode, String mediaType, String body) {
        return Response.error(statusCode, ResponseBody.create(MediaType.get(mediaType), body));
    }

    // 400 오류 JSON에 code와 message가 모두 있으면 서버 값을 그대로 반환한다.
    @Test
    public void fromResponse_validBadRequestJson_returnsServerCodeAndMessage() {
        String json = "{\"code\":\"VALIDATION_FAILED\",\"message\":\"과목명을 입력해 주세요.\"}";
        Response<Void> response = errorResponse(400, JSON_MEDIA_TYPE, json);

        ApiError error = ApiErrorParser.fromResponse(response);

        assertEquals("VALIDATION_FAILED", error.getCode());
        assertEquals("과목명을 입력해 주세요.", error.getMessage());
    }

    // 404·500 오류 JSON도 code와 message를 그대로 반환한다.
    @Test
    public void fromResponse_validNotFoundAndServerErrorJson_returnsServerCodeAndMessage() {
        Response<Void> notFound = errorResponse(
                404,
                JSON_MEDIA_TYPE,
                "{\"code\":\"COURSE_NOT_FOUND\",\"message\":\"과목을 찾을 수 없습니다.\"}"
        );
        Response<Void> serverError = errorResponse(
                500,
                JSON_MEDIA_TYPE,
                "{\"code\":\"INTERNAL_ERROR\",\"message\":\"일시적인 서버 오류가 발생했습니다.\"}"
        );

        ApiError notFoundError = ApiErrorParser.fromResponse(notFound);
        ApiError serverApiError = ApiErrorParser.fromResponse(serverError);

        assertEquals("COURSE_NOT_FOUND", notFoundError.getCode());
        assertEquals("과목을 찾을 수 없습니다.", notFoundError.getMessage());
        assertEquals("INTERNAL_ERROR", serverApiError.getCode());
        assertEquals("일시적인 서버 오류가 발생했습니다.", serverApiError.getMessage());
    }

    // 오류 본문이 HTML이면 UNKNOWN 코드와 앱 기본 문장을 반환한다.
    @Test
    public void fromResponse_htmlBody_returnsUnknownWithAppMessage() {
        Response<Void> response = errorResponse(
                502,
                HTML_MEDIA_TYPE,
                "<html><body><h1>502 Bad Gateway</h1></body></html>"
        );

        ApiError error = ApiErrorParser.fromResponse(response);

        assertEquals(ApiError.CODE_UNKNOWN, error.getCode());
        assertEquals(ApiErrorParser.UNKNOWN_MESSAGE, error.getMessage());
    }

    // 오류 본문이 빈 문자열이거나 공백이면 UNKNOWN 코드와 앱 기본 문장을 반환한다.
    @Test
    public void fromResponse_emptyOrBlankBody_returnsUnknownWithAppMessage() {
        ApiError emptyError = ApiErrorParser.fromResponse(errorResponse(500, TEXT_MEDIA_TYPE, ""));
        ApiError blankError = ApiErrorParser.fromResponse(errorResponse(500, TEXT_MEDIA_TYPE, "   "));

        assertEquals(ApiError.CODE_UNKNOWN, emptyError.getCode());
        assertEquals(ApiErrorParser.UNKNOWN_MESSAGE, emptyError.getMessage());
        assertEquals(ApiError.CODE_UNKNOWN, blankError.getCode());
        assertEquals(ApiErrorParser.UNKNOWN_MESSAGE, blankError.getMessage());
    }

    // 오류 JSON에 code나 message가 없거나 공백이면 UNKNOWN 코드와 앱 기본 문장을 반환한다.
    @Test
    public void fromResponse_missingOrBlankCodeOrMessage_returnsUnknownWithAppMessage() {
        ApiError missingCode = ApiErrorParser.fromResponse(
                errorResponse(400, JSON_MEDIA_TYPE, "{\"message\":\"오류 메시지\"}")
        );
        ApiError blankCode = ApiErrorParser.fromResponse(
                errorResponse(400, JSON_MEDIA_TYPE, "{\"code\":\"  \",\"message\":\"오류 메시지\"}")
        );
        ApiError missingMessage = ApiErrorParser.fromResponse(
                errorResponse(400, JSON_MEDIA_TYPE, "{\"code\":\"VALIDATION_FAILED\"}")
        );
        ApiError blankMessage = ApiErrorParser.fromResponse(
                errorResponse(400, JSON_MEDIA_TYPE, "{\"code\":\"VALIDATION_FAILED\",\"message\":\" \"}")
        );
        ApiError brokenJson = ApiErrorParser.fromResponse(
                errorResponse(400, JSON_MEDIA_TYPE, "{not-valid-json")
        );

        assertEquals(ApiError.CODE_UNKNOWN, missingCode.getCode());
        assertEquals(ApiErrorParser.UNKNOWN_MESSAGE, missingCode.getMessage());
        assertEquals(ApiError.CODE_UNKNOWN, blankCode.getCode());
        assertEquals(ApiErrorParser.UNKNOWN_MESSAGE, blankCode.getMessage());
        assertEquals(ApiError.CODE_UNKNOWN, missingMessage.getCode());
        assertEquals(ApiErrorParser.UNKNOWN_MESSAGE, missingMessage.getMessage());
        assertEquals(ApiError.CODE_UNKNOWN, blankMessage.getCode());
        assertEquals(ApiErrorParser.UNKNOWN_MESSAGE, blankMessage.getMessage());
        assertEquals(ApiError.CODE_UNKNOWN, brokenJson.getCode());
        assertEquals(ApiErrorParser.UNKNOWN_MESSAGE, brokenJson.getMessage());
    }

    // IOException 계열 예외는 NETWORK 코드와 네트워크 연결 안내 문장을 반환한다.
    @Test
    public void fromThrowable_ioException_returnsNetworkWithGuidanceMessage() {
        ApiError ioError = ApiErrorParser.fromThrowable(new IOException("Connection refused"));
        ApiError timeoutError = ApiErrorParser.fromThrowable(new SocketTimeoutException("Read timed out"));

        assertEquals(ApiError.CODE_NETWORK, ioError.getCode());
        assertEquals(ApiErrorParser.NETWORK_MESSAGE, ioError.getMessage());
        assertEquals(ApiError.CODE_NETWORK, timeoutError.getCode());
        assertEquals(ApiErrorParser.NETWORK_MESSAGE, timeoutError.getMessage());
    }

    // IOException이 아닌 예외는 UNKNOWN 코드와 앱 기본 문장을 반환한다.
    @Test
    public void fromThrowable_otherException_returnsUnknownWithAppMessage() {
        ApiError error = ApiErrorParser.fromThrowable(new IllegalStateException("unexpected state"));

        assertEquals(ApiError.CODE_UNKNOWN, error.getCode());
        assertEquals(ApiErrorParser.UNKNOWN_MESSAGE, error.getMessage());
    }

    // 예외 메시지에 포함된 호스트·포트 등 내부 정보는 사용자 문장에 노출되지 않는다.
    @Test
    public void fromThrowable_doesNotExposeInternalExceptionDetailsInMessage() {
        String internalDetail = "secret-host:3306";
        ApiError networkError = ApiErrorParser.fromThrowable(
                new IOException("Failed to connect to " + internalDetail)
        );
        ApiError unknownError = ApiErrorParser.fromThrowable(
                new RuntimeException("DB error on " + internalDetail)
        );

        assertEquals(ApiError.CODE_NETWORK, networkError.getCode());
        assertEquals(ApiErrorParser.NETWORK_MESSAGE, networkError.getMessage());
        assertFalse(networkError.getMessage().contains(internalDetail));
        assertFalse(networkError.getMessage().contains("secret-host"));
        assertFalse(networkError.getMessage().contains("3306"));

        assertEquals(ApiError.CODE_UNKNOWN, unknownError.getCode());
        assertEquals(ApiErrorParser.UNKNOWN_MESSAGE, unknownError.getMessage());
        assertFalse(unknownError.getMessage().contains(internalDetail));
        assertFalse(unknownError.getMessage().contains("secret-host"));
        assertFalse(unknownError.getMessage().contains("3306"));
    }

    // isNotFound는 대상 없음 코드(*_NOT_FOUND)에서만 참이고 그 외 코드에서는 거짓이다.
    @Test
    public void isNotFound_returnsTrueOnlyForResourceNotFoundCodes() {
        assertTrue(new ApiError("COURSE_NOT_FOUND", "과목을 찾을 수 없습니다.").isNotFound());
        assertTrue(new ApiError("SCHEDULE_NOT_FOUND", "일정을 찾을 수 없습니다.").isNotFound());

        assertFalse(new ApiError("NOT_FOUND", "경로를 찾을 수 없습니다.").isNotFound());
        assertFalse(new ApiError("VALIDATION_FAILED", "입력값이 올바르지 않습니다.").isNotFound());
        assertFalse(new ApiError(ApiError.CODE_NETWORK, ApiErrorParser.NETWORK_MESSAGE).isNotFound());
        assertFalse(new ApiError(ApiError.CODE_UNKNOWN, ApiErrorParser.UNKNOWN_MESSAGE).isNotFound());
        assertFalse(new ApiError(null, "오류").isNotFound());
    }
}
