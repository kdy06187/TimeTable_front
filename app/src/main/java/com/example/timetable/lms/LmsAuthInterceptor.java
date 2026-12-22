package com.example.timetable.lms;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/** LMS API로 가는 요청에만 토큰을 붙인다. LMS의 일반 웹 페이지나 다른 주소면 요청 자체를 막는다. */
final class LmsAuthInterceptor implements Interceptor {

    interface TokenSource {
        String token() throws IOException;
    }

    private final LmsUrls urls;
    private final TokenSource tokens;

    LmsAuthInterceptor(LmsUrls urls, TokenSource tokens) {
        this.urls = urls;
        this.tokens = tokens;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = chain.request();
        // 토큰을 꺼내기 전에 주소부터 확인한다.
        if (!urls.isLmsApi(request.url())) {
            throw new LmsUrls.BlockedAddressException();
        }

        String token = cleanToken(tokens.token());
        if (token == null) {
            throw new MissingTokenException();
        }

        Request authorized = request.newBuilder()
                .header("Authorization", "Bearer " + token)
                .build();
        return chain.proceed(authorized);
    }

    /** 앞뒤 공백을 지운 토큰. 비었거나 헤더에 넣을 수 없는 글자가 있으면 null. */
    static String cleanToken(String raw) {
        if (raw == null) return null;
        String token = raw.trim();
        if (token.isEmpty()) return null;

        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            // 눈에 보이는 영문·숫자·기호의 범위. 공백, 한글, 제어 문자는 이 밖에 있다.
            if (c < 0x21 || c > 0x7E) return null;
        }
        return token;
    }

    static final class MissingTokenException extends IOException {
        MissingTokenException() {
            super("쓸 수 있는 토큰이 없습니다");
        }
    }
}
