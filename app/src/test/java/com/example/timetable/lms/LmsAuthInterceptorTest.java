package com.example.timetable.lms;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

public class LmsAuthInterceptorTest {

    private MockWebServer lmsServer;
    private MockWebServer otherServer;

    @Before
    public void setUp() throws Exception {
        lmsServer = new MockWebServer();
        otherServer = new MockWebServer();
        lmsServer.start();
        otherServer.start();
    }

    @After
    public void tearDown() throws Exception {
        lmsServer.shutdown();
        otherServer.shutdown();
    }

    @Test
    public void cleanToken_validatesAndTrimsTokens() {
        assertNull(LmsAuthInterceptor.cleanToken(null));
        assertNull(LmsAuthInterceptor.cleanToken(""));
        assertNull(LmsAuthInterceptor.cleanToken("   \t\r\n  "));
        assertNull(LmsAuthInterceptor.cleanToken("fake token 123"));
        assertNull(LmsAuthInterceptor.cleanToken("가짜토큰-123"));
        assertNull(LmsAuthInterceptor.cleanToken("fake-토큰-123"));
        assertNull(LmsAuthInterceptor.cleanToken("fake-token\n123"));
        assertNull(LmsAuthInterceptor.cleanToken("fake-token\r\nX-Injected: 1"));

        assertEquals("fake-token-123", LmsAuthInterceptor.cleanToken("  fake-token-123  "));
        assertEquals("fake-token-123", LmsAuthInterceptor.cleanToken("\tfake-token-123\n"));
        assertEquals("fake-token-123~._+=/!", LmsAuthInterceptor.cleanToken("fake-token-123~._+=/!"));
    }

    @Test
    public void intercept_attachesBearerAuthorizationHeaderForLmsHost() throws Exception {
        lmsServer.enqueue(new MockResponse().setResponseCode(200).setBody("ok"));
        OkHttpClient client = clientFor(() -> "  fake-token-123  ");

        Request request = new Request.Builder()
                .url(lmsServer.url("/api/v1/courses"))
                .build();
        try (Response response = client.newCall(request).execute()) {
            assertEquals(200, response.code());
        }

        assertEquals(1, lmsServer.getRequestCount());
        RecordedRequest recorded = lmsServer.takeRequest();
        assertEquals("Bearer fake-token-123", recorded.getHeader("Authorization"));
    }

    @Test
    public void intercept_blocksRequestWhenTokenIsMissingOrInvalidWithoutLeakingToken() throws Exception {
        String[] badTokens = {
                null,
                "",
                "   ",
                "fake token 123",
                "fake-토큰-123",
                "fake-token\r\nEvil: 1"
        };

        for (String badToken : badTokens) {
            OkHttpClient client = clientFor(() -> badToken);
            Request request = new Request.Builder()
                    .url(lmsServer.url("/api/v1/courses"))
                    .build();
            try {
                client.newCall(request).execute();
                fail("MissingTokenException should be thrown for invalid token");
            } catch (LmsAuthInterceptor.MissingTokenException expected) {
                assertNotNull(expected.getMessage());
                if (badToken != null && !badToken.trim().isEmpty()) {
                    assertFalse(expected.getMessage().contains(badToken.trim()));
                    assertFalse(expected.getMessage().contains("fake"));
                }
            }
        }

        assertEquals(0, lmsServer.getRequestCount());
    }

    @Test
    public void intercept_blocksDifferentHostBeforeReadingToken() throws Exception {
        AtomicInteger tokenReads = new AtomicInteger(0);
        String fakeToken = "fake-secret-token-999";
        OkHttpClient client = clientFor(() -> {
            tokenReads.incrementAndGet();
            return fakeToken;
        });

        Request request = new Request.Builder()
                .url(otherServer.url("/api/v1/courses"))
                .build();
        try {
            client.newCall(request).execute();
            fail("BlockedAddressException should be thrown for non-LMS server");
        } catch (LmsUrls.BlockedAddressException expected) {
            assertNotNull(expected.getMessage());
            assertFalse(expected.getMessage().contains(fakeToken));
            assertFalse(expected.getMessage().contains(otherServer.getHostName()));
            assertFalse(expected.getMessage().contains(String.valueOf(otherServer.getPort())));
        }

        assertEquals(0, tokenReads.get());
        assertEquals(0, otherServer.getRequestCount());
        assertEquals(0, lmsServer.getRequestCount());
    }

    @Test
    public void intercept_blocksOutsideApiPathOnSameHostBeforeReadingToken() throws Exception {
        AtomicInteger tokenReads = new AtomicInteger(0);
        String fakeToken = "fake-secret-token-999";
        OkHttpClient client = clientFor(() -> {
            tokenReads.incrementAndGet();
            return fakeToken;
        });

        Request request = new Request.Builder()
                .url(lmsServer.url("/login/x"))
                .build();
        try {
            client.newCall(request).execute();
            fail("BlockedAddressException should be thrown for path outside /api/v1/");
        } catch (LmsUrls.BlockedAddressException expected) {
            assertNotNull(expected.getMessage());
            assertFalse(expected.getMessage().contains(fakeToken));
            assertFalse(expected.getMessage().contains("/login/x"));
        }

        assertEquals(0, tokenReads.get());
        assertEquals(0, lmsServer.getRequestCount());
    }

    private OkHttpClient clientFor(LmsAuthInterceptor.TokenSource tokenSource) {
        LmsUrls urls = new LmsUrls(lmsServer.url("/"));
        return new OkHttpClient.Builder()
                .addInterceptor(new LmsAuthInterceptor(urls, tokenSource))
                .build();
    }
}
