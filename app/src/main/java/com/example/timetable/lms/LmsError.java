package com.example.timetable.lms;

import com.google.gson.JsonParseException;
import com.google.gson.stream.MalformedJsonException;

import java.io.EOFException;
import java.io.IOException;
import java.text.ParseException;
import java.util.Locale;

import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;

/** 응답이나 예외를 화면에 보여 줄 오류 종류로 바꾼다. */
public final class LmsError {

    public enum Kind {
        BAD_TOKEN("토큰이 맞지 않습니다. LMS에서 만든 토큰을 다시 확인해 주세요."),
        TOKEN_EXPIRED("LMS 연결이 끊겼습니다. 다시 연결해 주세요."),
        NO_PERMISSION("이 과목은 볼 수 없습니다."),
        TOO_MANY("LMS 요청이 많아 잠시 멈췄습니다. 잠시 후 새로고침해 주세요."),
        NOT_FOUND("LMS에서 찾을 수 없습니다."),
        BAD_RESPONSE("LMS 응답을 읽지 못했습니다."),
        SERVER("LMS에 문제가 있습니다. 잠시 후 다시 시도해 주세요."),
        OFFLINE("인터넷에 연결할 수 없습니다."),
        UNSAFE_CONNECTION("안전한 연결을 확인하지 못했습니다. 다른 네트워크에서 다시 시도해 주세요."),
        STORAGE("휴대폰의 보안 저장소를 읽지 못했습니다. 잠시 후 다시 시도해 주세요."),
        SAVE_FAILED("이 휴대폰에 안전하게 저장하지 못했습니다.");

        private final String message;

        Kind(String message) {
            this.message = message;
        }

        public String message() {
            return message;
        }
    }

    private LmsError() {
    }

    /**
     * 정상 응답이면 null.
     *
     * @param connecting 연결 화면에서 새 토큰을 확인하는 중이면 true
     */
    public static Kind ofResponse(int code, String wwwAuthenticate, String contentType,
                                  String body, boolean connecting) {
        if (code >= 200 && code < 300) {
            // 점검 화면은 성공 코드와 함께 HTML로 올 수 있다.
            return isHtml(contentType) ? Kind.BAD_RESPONSE : null;
        }
        if (code == 401) return ofUnauthorized(wwwAuthenticate, body, connecting);
        if (code == 429) return Kind.TOO_MANY;
        if (code == 403) {
            // 요청이 너무 많을 때도 403이 올 수 있어 본문으로 구분한다.
            boolean tooMany = containsIgnoreCase(body, "rate limit exceeded");
            if (tooMany) return Kind.TOO_MANY;
            // 연결할 때는 과목이 아니라 토큰 주인을 묻는 요청이라 토큰 문제로 본다.
            return connecting ? Kind.BAD_TOKEN : Kind.NO_PERMISSION;
        }
        if (code == 404) return Kind.NOT_FOUND;
        if (code >= 500 && code < 600) return Kind.SERVER;
        return Kind.BAD_RESPONSE;
    }

    // 401은 토큰이 무효일 때뿐 아니라 그 과목만 볼 권한이 없을 때도 온다.
    private static Kind ofUnauthorized(String wwwAuthenticate, String body, boolean connecting) {
        if (connecting) return Kind.BAD_TOKEN;
        boolean invalidToken = wwwAuthenticate != null
                || containsIgnoreCase(body, "invalid access token.");
        return invalidToken ? Kind.TOKEN_EXPIRED : Kind.NO_PERMISSION;
    }

    public static Kind ofException(Throwable error) {
        if (error instanceof LmsResponses.RejectedException) {
            return ((LmsResponses.RejectedException) error).kind();
        }
        // 아래 예외 대부분이 IOException의 자식이라 OFFLINE 판단은 맨 뒤에 둔다.
        if (error instanceof LmsAuthInterceptor.MissingTokenException) return Kind.TOKEN_EXPIRED;
        if (error instanceof LmsTokenStore.StorageException) return Kind.STORAGE;
        if (error instanceof LmsTokenStore.SaveException) return Kind.SAVE_FAILED;
        if (error instanceof LmsUrls.BlockedAddressException) return Kind.BAD_RESPONSE;
        if (error instanceof LmsClient.UnexpectedTokenException) return Kind.BAD_RESPONSE;
        if (isUnreadableData(error)) return Kind.BAD_RESPONSE;
        if (isUnsafeConnection(error)) return Kind.UNSAFE_CONNECTION;
        if (error instanceof IOException) return Kind.OFFLINE;
        return Kind.BAD_RESPONSE;
    }

    // 상대가 진짜 LMS인지 인증서로 확인하지 못한 경우다.
    private static boolean isUnsafeConnection(Throwable error) {
        return error instanceof SSLHandshakeException
                || error instanceof SSLPeerUnverifiedException;
    }

    private static boolean isUnreadableData(Throwable error) {
        return error instanceof JsonParseException
                || error instanceof MalformedJsonException
                || error instanceof EOFException // JSON이 중간에 끝남
                || error instanceof ParseException;
    }

    private static boolean isHtml(String contentType) {
        return contentType != null
                && contentType.trim().toLowerCase(Locale.ROOT).startsWith("text/html");
    }

    private static boolean containsIgnoreCase(String text, String lowerCasePhrase) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(lowerCasePhrase);
    }
}
