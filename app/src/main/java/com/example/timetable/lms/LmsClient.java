package com.example.timetable.lms;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** LMS용 통신 객체 두 개. 토큰을 붙이는 것과, 토큰을 모르는 파일 업로드·내려받기용이다. */
final class LmsClient {

    private static final int CONNECT_TIMEOUT_SECONDS = 15;
    private static final int READ_TIMEOUT_SECONDS = 30;
    private static final int WRITE_TIMEOUT_SECONDS = 30;

    private final LmsUrls urls;
    private final OkHttpClient api;
    private final OkHttpClient upload;

    LmsClient(LmsUrls urls, LmsAuthInterceptor.TokenSource tokens) {
        this.urls = urls;
        // 한쪽을 복사해 만들면 토큰 인터셉터까지 따라가므로 각각 새로 만든다.
        this.api = newClient(new LmsAuthInterceptor(urls, tokens));
        this.upload = newClient(this::checkUpload);
    }

    OkHttpClient api() {
        return api;
    }

    /** 파일을 올리거나 받는 주소는 LMS 밖일 수 있으므로 토큰을 붙이지 않는다. */
    OkHttpClient upload() {
        return upload;
    }

    void cancelAll() {
        api.dispatcher().cancelAll();
        upload.dispatcher().cancelAll();
    }

    private static OkHttpClient newClient(Interceptor interceptor) {
        return new OkHttpClient.Builder()
                .addInterceptor(interceptor)
                // 자동 이동은 주소 검사를 거치지 않고 다른 사이트로 갈 수 있어 끈다.
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build();
    }

    // 기준 주소가 https이면 업로드도 https만 된다.
    private Response checkUpload(Interceptor.Chain chain) throws IOException {
        Request request = chain.request();
        if (!urls.hasBaseScheme(request.url())) {
            throw new LmsUrls.BlockedAddressException();
        }
        // 실수로 토큰을 넣은 요청이 LMS 밖으로 나가지 않게 한다.
        if (request.header("Authorization") != null) {
            throw new UnexpectedTokenException();
        }
        return chain.proceed(request);
    }

    // IOException이 아니면 비동기 요청에서 앱이 죽는다.
    static final class UnexpectedTokenException extends IOException {
        UnexpectedTokenException() {
            super("업로드 요청에는 토큰을 넣을 수 없습니다");
        }
    }
}
