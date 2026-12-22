package com.example.timetable.lms;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class LmsClientTest {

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
    public void api_doesNotFollow302Redirect() throws Exception {
        lmsServer.enqueue(new MockResponse()
                .setResponseCode(302)
                .addHeader("Location", otherServer.url("/steal").toString()));
        LmsClient client = new LmsClient(new LmsUrls(lmsServer.url("/")), () -> "fake-token-123");

        Request request = new Request.Builder()
                .url(lmsServer.url("/api/v1/courses"))
                .build();
        try (Response response = client.api().newCall(request).execute()) {
            assertEquals(302, response.code());
        }

        assertEquals(1, lmsServer.getRequestCount());
        assertEquals(0, otherServer.getRequestCount());
    }

    @Test
    public void upload_doesNotFollow302Redirect() throws Exception {
        lmsServer.enqueue(new MockResponse()
                .setResponseCode(302)
                .addHeader("Location", otherServer.url("/redirected").toString()));
        LmsClient client = new LmsClient(new LmsUrls(lmsServer.url("/")), () -> "fake-token-123");

        Request request = new Request.Builder()
                .url(lmsServer.url("/upload"))
                .post(RequestBody.create(MediaType.get("application/octet-stream"), "fake-body"))
                .build();
        try (Response response = client.upload().newCall(request).execute()) {
            assertEquals(302, response.code());
        }

        assertEquals(1, lmsServer.getRequestCount());
        assertEquals(0, otherServer.getRequestCount());
    }

    @Test
    public void upload_sendsNoAuthorizationHeaderAndNeverReadsToken() throws Exception {
        otherServer.enqueue(new MockResponse().setResponseCode(200).setBody("uploaded"));
        AtomicInteger tokenReads = new AtomicInteger(0);
        LmsClient client = new LmsClient(new LmsUrls(lmsServer.url("/")), () -> {
            tokenReads.incrementAndGet();
            return "fake-token-123";
        });

        Request request = new Request.Builder()
                .url(otherServer.url("/upload-slot"))
                .post(RequestBody.create(MediaType.get("application/octet-stream"), "fake-file"))
                .build();
        try (Response response = client.upload().newCall(request).execute()) {
            assertEquals(200, response.code());
        }

        assertEquals(0, tokenReads.get());
        assertEquals(1, otherServer.getRequestCount());
        RecordedRequest recorded = otherServer.takeRequest();
        assertNull(recorded.getHeader("Authorization"));
    }

    @Test
    public void upload_blocksHttpAddressWhenBaseIsHttps() throws Exception {
        LmsUrls httpsUrls = new LmsUrls(HttpUrl.get(LmsUrls.PRODUCTION_BASE));
        LmsClient httpsClient = new LmsClient(httpsUrls, () -> "fake-token-123");

        Request request = new Request.Builder()
                .url(otherServer.url("/upload-slot"))
                .post(RequestBody.create(MediaType.get("application/octet-stream"), "fake-file"))
                .build();
        try {
            httpsClient.upload().newCall(request).execute();
            fail("BlockedAddressException should be thrown for http upload under https base");
        } catch (LmsUrls.BlockedAddressException expected) {
            assertNotNull(expected.getMessage());
        }

        assertEquals(0, otherServer.getRequestCount());
    }

    @Test
    public void upload_blocksRequestWithAuthorizationHeaderWithoutLeakingToken() throws Exception {
        LmsClient client = new LmsClient(new LmsUrls(lmsServer.url("/")), () -> "fake-token-123");
        String manualToken = "fake-manual-token-456";

        Request request = new Request.Builder()
                .url(otherServer.url("/upload-slot"))
                .header("Authorization", "Bearer " + manualToken)
                .post(RequestBody.create(MediaType.get("application/octet-stream"), "fake-file"))
                .build();
        try {
            client.upload().newCall(request).execute();
            fail("UnexpectedTokenException should be thrown when Authorization header is set");
        } catch (LmsClient.UnexpectedTokenException expected) {
            assertNotNull(expected.getMessage());
            assertFalse(expected.getMessage().contains(manualToken));
            assertFalse(expected.getMessage().contains("Bearer"));
        }

        assertEquals(0, otherServer.getRequestCount());
        assertEquals(0, lmsServer.getRequestCount());
    }

    @Test
    public void pagination_stopsBeforeSecondRequestWhenNextPageIsOnOtherServer() throws Exception {
        LmsUrls urls = new LmsUrls(lmsServer.url("/"));
        LmsClient client = new LmsClient(urls, () -> "fake-token-123");

        lmsServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Link", "<" + otherServer.url("/api/v1/courses?page=2") + ">; rel=\"next\"")
                .setBody("page-1"));

        Request firstRequest = new Request.Builder()
                .url(lmsServer.url("/api/v1/courses?page=1"))
                .build();
        try (Response first = client.api().newCall(firstRequest).execute()) {
            assertEquals(200, first.code());
            try {
                urls.nextPage(first.headers("Link"));
                fail("BlockedAddressException should stop pagination to another server");
            } catch (LmsUrls.BlockedAddressException expected) {
                assertNotNull(expected.getMessage());
            }
        }

        assertEquals(1, lmsServer.getRequestCount());
        assertEquals(0, otherServer.getRequestCount());
    }

    @Test
    public void pagination_fetchesValidNextPageOnSameServer() throws Exception {
        LmsUrls urls = new LmsUrls(lmsServer.url("/"));
        LmsClient client = new LmsClient(urls, () -> "fake-token-123");

        HttpUrl page2Url = lmsServer.url("/api/v1/courses?page=2");
        lmsServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Link", "<" + page2Url + ">; rel=\"next\"")
                .setBody("page-1"));
        lmsServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("page-2"));

        HttpUrl nextUrl;
        Request firstRequest = new Request.Builder()
                .url(lmsServer.url("/api/v1/courses?page=1"))
                .build();
        try (Response first = client.api().newCall(firstRequest).execute()) {
            assertEquals("page-1", first.body().string());
            nextUrl = urls.nextPage(first.headers("Link"));
        }

        assertEquals(page2Url, nextUrl);

        Request secondRequest = new Request.Builder().url(nextUrl).build();
        try (Response second = client.api().newCall(secondRequest).execute()) {
            assertEquals(200, second.code());
            assertEquals("page-2", second.body().string());
        }

        assertEquals(2, lmsServer.getRequestCount());
        assertEquals("Bearer fake-token-123", lmsServer.takeRequest().getHeader("Authorization"));
        assertEquals("Bearer fake-token-123", lmsServer.takeRequest().getHeader("Authorization"));
    }

    @Test
    public void apiAndUploadClients_haveNoLoggingInterceptorAndExplicitTimeouts() {
        LmsClient client = new LmsClient(new LmsUrls(lmsServer.url("/")), () -> "fake-token-123");

        assertNoLoggingInterceptor(client.api());
        assertNoLoggingInterceptor(client.upload());

        for (Interceptor interceptor : client.upload().interceptors()) {
            assertFalse(interceptor instanceof LmsAuthInterceptor);
        }

        assertFalse(client.api().followRedirects());
        assertFalse(client.api().followSslRedirects());
        assertFalse(client.upload().followRedirects());
        assertFalse(client.upload().followSslRedirects());
        assertTrue(client.api().connectTimeoutMillis() > 0);
        assertTrue(client.api().readTimeoutMillis() > 0);
        assertTrue(client.api().writeTimeoutMillis() > 0);
        assertTrue(client.upload().connectTimeoutMillis() > 0);
        assertTrue(client.upload().readTimeoutMillis() > 0);
        assertTrue(client.upload().writeTimeoutMillis() > 0);
    }

    private static void assertNoLoggingInterceptor(OkHttpClient client) {
        for (Interceptor interceptor : client.interceptors()) {
            assertNotHttpLoggingInterceptor(interceptor);
        }
        for (Interceptor interceptor : client.networkInterceptors()) {
            assertNotHttpLoggingInterceptor(interceptor);
        }
    }

    private static void assertNotHttpLoggingInterceptor(Interceptor interceptor) {
        Class<?> type = interceptor.getClass();
        while (type != null) {
            assertFalse(type.getName().contains("HttpLoggingInterceptor"));
            type = type.getSuperclass();
        }
    }
}
