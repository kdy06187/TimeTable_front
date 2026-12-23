package com.example.timetable.lms;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.HttpUrl;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class AttachmentDownloadTest {

    private static final Executor DIRECT = Runnable::run;
    private static final long BASE_TIME = 1798000000000L;

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private MockWebServer server;
    private MockWebServer externalServer;
    private LmsCacheStore cacheStore;
    private FakeTokenStore tokenStore;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        externalServer = new MockWebServer();
        externalServer.start();
        File cacheFolder = tempFolder.newFolder("lms");
        cacheStore = new LmsCacheStore(cacheFolder);
        tokenStore = new FakeTokenStore();
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
        externalServer.shutdown();
    }

    @Test
    public void open_downloadsFileWithoutAuthorizationHeaderEvenWhenConnected() throws Exception {
        seedConnected(1001L, "fake-secret-token");
        String body = "PDF-binary-content-12345";
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/pdf")
                .setBody(body));

        LmsRepository repository = createRepository();
        LmsModels.Attachment attachment = new LmsModels.Attachment(
                10L, "강의자료.pdf", (long) payload.length,
                server.url("/files/10/download?verifier=temp-key").toString());
        AttachmentDownload download = repository.downloadOf(attachment);

        assertTrue(download.isConnectionSame());
        byte[] actual;
        try (InputStream in = download.open()) {
            int firstByte = in.read();
            assertEquals(payload[0] & 0xFF, firstByte);
            byte[] rest = readAll(in);
            actual = new byte[1 + rest.length];
            actual[0] = (byte) firstByte;
            System.arraycopy(rest, 0, actual, 1, rest.length);
        }

        assertArrayEquals(payload, actual);
        assertEquals(1, server.getRequestCount());
        RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("GET", request.getMethod());
        assertEquals("/files/10/download?verifier=temp-key", request.getPath());
        assertNull(request.getHeader("Authorization"));
    }

    @Test
    public void open_whenSizeIsNullOrZeroWithEmptyBody_succeeds() throws Exception {
        seedConnected(1001L, "fake-token");
        String body = "unknown-size-body";
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody(body));
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/octet-stream")
                .setBody(""));

        LmsRepository repository = createRepository();

        LmsModels.Attachment nullSize = new LmsModels.Attachment(
                1L, "no-size.bin", null, server.url("/files/1/download").toString());
        try (InputStream in = repository.downloadOf(nullSize).open()) {
            assertArrayEquals(payload, readAll(in));
        }

        LmsModels.Attachment emptyFile = new LmsModels.Attachment(
                2L, "empty.bin", 0L, server.url("/files/2/download").toString());
        try (InputStream in = repository.downloadOf(emptyFile).open()) {
            assertEquals(0, readAll(in).length);
        }
    }

    @Test
    public void open_followsFiveRedirectsIncludingExternalHostWithoutAuthorizationHeader()
            throws Exception {
        seedConnected(1001L, "fake-secret-token");
        String body = "final-cdn-file";
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);

        int[] moveCodes = new int[]{301, 302, 303, 307, 308};
        for (int i = 0; i < 4; i++) {
            server.enqueue(new MockResponse()
                    .setResponseCode(moveCodes[i])
                    .addHeader("Location", server.url("/hop/" + (i + 1)).toString()));
        }
        server.enqueue(new MockResponse()
                .setResponseCode(moveCodes[4])
                .addHeader("Location", externalServer.url("/cdn/file.pdf").toString()));
        externalServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/pdf")
                .setBody(body));

        LmsRepository repository = createRepository();
        LmsModels.Attachment attachment = new LmsModels.Attachment(
                20L, "file.pdf", (long) payload.length,
                server.url("/files/20/download").toString());

        try (InputStream in = repository.downloadOf(attachment).open()) {
            assertArrayEquals(payload, readAll(in));
        }

        assertEquals(5, server.getRequestCount());
        assertEquals(1, externalServer.getRequestCount());
        for (int i = 0; i < 5; i++) {
            RecordedRequest req = server.takeRequest(5, TimeUnit.SECONDS);
            assertNotNull(req);
            assertNull(req.getHeader("Authorization"));
        }
        RecordedRequest externalReq = externalServer.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(externalReq);
        assertEquals("/cdn/file.pdf", externalReq.getPath());
        assertNull(externalReq.getHeader("Authorization"));
    }

    @Test
    public void open_rejectsSixthRedirectWithoutMakingSeventhRequest() throws Exception {
        for (int i = 1; i <= 6; i++) {
            server.enqueue(new MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location",
                            server.url("/hop/" + i + "?verifier=secret-hop").toString()));
        }
        server.enqueue(new MockResponse().setResponseCode(200).setBody("too-late"));

        LmsRepository repository = createRepository();
        LmsModels.Attachment attachment = new LmsModels.Attachment(
                21L, "loop.pdf", null, server.url("/files/21/download").toString());

        try (InputStream ignored = repository.downloadOf(attachment).open()) {
            fail("6번째 이동은 거절되어야 합니다");
        } catch (LmsResponses.RejectedException expected) {
            assertEquals(LmsError.Kind.BAD_RESPONSE, LmsError.ofException(expected));
            assertMessageHidesUrlAndName(expected, "secret-hop", "loop.pdf");
        }

        assertEquals(6, server.getRequestCount());
    }

    @Test
    public void open_resolvesRelativeRedirectLocations() throws Exception {
        String body = "relative-target";
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        server.enqueue(new MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "/storage/step1/index"));
        server.enqueue(new MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "step2/file.pdf"));
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/pdf")
                .setBody(body));

        LmsRepository repository = createRepository();
        LmsModels.Attachment attachment = new LmsModels.Attachment(
                22L, "file.pdf", (long) payload.length,
                server.url("/files/22/download").toString());

        try (InputStream in = repository.downloadOf(attachment).open()) {
            assertArrayEquals(payload, readAll(in));
        }

        assertEquals("/files/22/download", server.takeRequest(5, TimeUnit.SECONDS).getPath());
        assertEquals("/storage/step1/index", server.takeRequest(5, TimeUnit.SECONDS).getPath());
        assertEquals("/storage/step1/step2/file.pdf",
                server.takeRequest(5, TimeUnit.SECONDS).getPath());
    }

    @Test
    public void open_rejectsRedirectWithDifferentSchemeUserInfoOrMissingLocation() throws Exception {
        LmsRepository repository = createRepository();
        String startUrl = server.url("/files/30/download?verifier=start-key").toString();
        String externalHostPort = externalServer.getHostName() + ":" + externalServer.getPort();
        String[] badLocations = new String[]{
                "https://cdn.example/files/30?verifier=scheme-key",
                "file:///etc/passwd",
                "ftp://cdn.example/file.pdf",
                "http://user@" + externalHostPort + "/file?verifier=user-key",
                "http://user:pass@" + externalHostPort + "/file",
                "//user@" + externalHostPort + "/file",
                null
        };

        for (String location : badLocations) {
            MockResponse redirect = new MockResponse().setResponseCode(302);
            if (location != null) redirect.addHeader("Location", location);
            server.enqueue(redirect);

            LmsModels.Attachment attachment = new LmsModels.Attachment(
                    30L, "secret-name.pdf", null, startUrl);
            try (InputStream ignored = repository.downloadOf(attachment).open()) {
                fail("허용되지 않은 이동이 통과됨: " + location);
            } catch (LmsUrls.BlockedAddressException expected) {
                assertMessageHidesUrlAndName(expected, "start-key", "secret-name.pdf");
                assertMessageHidesUrlAndName(expected, "scheme-key", "user-key");
            }
        }

        assertEquals(badLocations.length, server.getRequestCount());
        assertEquals(0, externalServer.getRequestCount());

        // 운영 기준 주소(https)에서 평문 http로 내려가는 이동도 거절한다.
        LmsUrls productionUrls = new LmsUrls(HttpUrl.get(LmsUrls.PRODUCTION_BASE));
        HttpUrl current = HttpUrl.get("https://lms.suwon.ac.kr/files/30/download");
        try {
            productionUrls.downloadMove(current, "http://cdn.example/file.pdf?token=downgrade");
            fail("https에서 http로의 이동은 거절되어야 합니다");
        } catch (LmsUrls.BlockedAddressException expected) {
            assertMessageHidesUrlAndName(expected, "downgrade", "cdn.example");
        }
    }

    @Test
    public void open_whenStartUrlIsNotLmsHostOrInvalid_rejectsWithoutSendingRequest() {
        LmsRepository repository = createRepository();
        String serverHostPort = server.getHostName() + ":" + server.getPort();
        String[] badStartUrls = new String[]{
                null,
                "",
                "not-a-url",
                "http://other.example/files/1/download?verifier=ext-key",
                "https://" + serverHostPort + "/files/1/download",
                externalServer.url("/files/1/download").toString(),
                "http://user@" + serverHostPort + "/files/1/download?verifier=at-key",
                "http://" + server.getHostName() + "@other.example/files/1/download"
        };

        for (String url : badStartUrls) {
            LmsModels.Attachment attachment = new LmsModels.Attachment(
                    40L, "blocked.pdf", null, url);
            try (InputStream ignored = repository.downloadOf(attachment).open()) {
                fail("LMS 밖 첫 주소가 통과됨: " + url);
            } catch (LmsUrls.BlockedAddressException expected) {
                assertMessageHidesUrlAndName(expected, "ext-key", "blocked.pdf");
                assertMessageHidesUrlAndName(expected, "at-key", "other.example");
            } catch (IOException unexpected) {
                fail("BlockedAddressException이 예상되었지만 다른 예외 발생: " + unexpected);
            }
        }

        assertEquals(0, server.getRequestCount());
        assertEquals(0, externalServer.getRequestCount());
    }

    @Test
    public void open_rejectsHtmlAndXhtmlResponsesRegardlessOfCaseAndCharset() {
        LmsRepository repository = createRepository();
        String[] htmlTypes = new String[]{
                "text/html",
                "TEXT/HTML",
                "  Text/Html; charset=UTF-8",
                "text/html;charset=euc-kr",
                "application/xhtml+xml",
                "APPLICATION/XHTML+XML; charset=utf-8"
        };

        for (String contentType : htmlTypes) {
            server.enqueue(new MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", contentType)
                    .setBody("<html><body>Login</body></html>"));

            LmsModels.Attachment attachment = new LmsModels.Attachment(
                    50L, "login-page.html", null,
                    server.url("/files/50/download?verifier=html-key").toString());
            try (InputStream ignored = repository.downloadOf(attachment).open()) {
                fail("HTML 응답이 통과됨: " + contentType);
            } catch (LmsResponses.RejectedException expected) {
                assertEquals(LmsError.Kind.BAD_RESPONSE, LmsError.ofException(expected));
                assertMessageHidesUrlAndName(expected, "html-key", "login-page.html");
            } catch (IOException unexpected) {
                fail("RejectedException이 예상되었지만 다른 예외 발생: " + unexpected);
            }
        }
    }

    @Test
    public void open_rejectsNon200StatusCodesIncluding404_401_206() {
        LmsRepository repository = createRepository();
        int[] rejectedCodes = new int[]{404, 401, 206, 403, 500};

        for (int code : rejectedCodes) {
            server.enqueue(new MockResponse()
                    .setResponseCode(code)
                    .addHeader("Content-Type", "application/octet-stream")
                    .setBody("partial-or-error"));

            LmsModels.Attachment attachment = new LmsModels.Attachment(
                    60L, "denied.pdf", null,
                    server.url("/files/60/download?verifier=status-key").toString());
            try (InputStream ignored = repository.downloadOf(attachment).open()) {
                fail("상태 코드 " + code + "가 통과됨");
            } catch (LmsResponses.RejectedException expected) {
                assertEquals(LmsError.Kind.BAD_RESPONSE, LmsError.ofException(expected));
                assertMessageHidesUrlAndName(expected, "status-key", "denied.pdf");
            } catch (IOException unexpected) {
                fail("RejectedException이 예상되었지만 다른 예외 발생: " + unexpected);
            }
        }
    }

    @Test
    public void read_failsWhenReceivedByteCountIsLessOrMoreThanExpectedSize() {
        LmsRepository repository = createRepository();
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/octet-stream")
                .setBody("123456789"));
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/octet-stream")
                .setBody("12345678901"));

        String url = server.url("/files/70/download?verifier=size-key").toString();

        LmsModels.Attachment expectTenShort = new LmsModels.Attachment(70L, "short.bin", 10L, url);
        try (InputStream in = repository.downloadOf(expectTenShort).open()) {
            readAll(in);
            fail("예상보다 적은 바이트는 실패해야 합니다");
        } catch (LmsResponses.RejectedException expected) {
            assertEquals(LmsError.Kind.BAD_RESPONSE, LmsError.ofException(expected));
            assertMessageHidesUrlAndName(expected, "size-key", "short.bin");
        } catch (IOException unexpected) {
            fail("RejectedException이 예상되었지만 다른 예외 발생: " + unexpected);
        }

        LmsModels.Attachment expectTenLong = new LmsModels.Attachment(71L, "long.bin", 10L, url);
        try (InputStream in = repository.downloadOf(expectTenLong).open()) {
            readAll(in);
            fail("예상보다 많은 바이트는 실패해야 합니다");
        } catch (LmsResponses.RejectedException expected) {
            assertEquals(LmsError.Kind.BAD_RESPONSE, LmsError.ofException(expected));
            assertMessageHidesUrlAndName(expected, "size-key", "long.bin");
        } catch (IOException unexpected) {
            fail("RejectedException이 예상되었지만 다른 예외 발생: " + unexpected);
        }
    }

    @Test
    public void cancel_blocksBeforeOpenInterruptsInFlightRequestAndStopsRead() throws Exception {
        LmsRepository repository = createRepository();
        String url = server.url("/files/80/download").toString();
        LmsModels.Attachment attachment = new LmsModels.Attachment(80L, "cancel.pdf", null, url);

        // 1. open 전에 취소하면 요청을 보내지 않는다.
        AttachmentDownload cancelledBeforeOpen = repository.downloadOf(attachment);
        cancelledBeforeOpen.cancel();
        try (InputStream ignored = cancelledBeforeOpen.open()) {
            fail("취소된 받기는 open에 실패해야 합니다");
        } catch (LmsCallGuard.CancelledException expected) {
            assertMessageHidesUrlAndName(expected, "/files/80/download", "cancel.pdf");
        }
        assertEquals(0, server.getRequestCount());

        // 2. open 후 read 전에 취소하면 읽기에 실패한다.
        server.enqueue(new MockResponse().setResponseCode(200).setBody("abcdef"));
        AttachmentDownload cancelledBeforeRead = repository.downloadOf(attachment);
        try (InputStream in = cancelledBeforeRead.open()) {
            cancelledBeforeRead.cancel();
            in.read(new byte[8]);
            fail("취소된 뒤 읽기는 실패해야 합니다");
        } catch (LmsCallGuard.CancelledException expected) {
            assertMessageHidesUrlAndName(expected, "/files/80/download", "cancel.pdf");
        }

        // 3. 응답 대기 중 다른 스레드에서 취소하면 즉시 중단된다.
        CountDownLatch requestArrived = new CountDownLatch(1);
        CountDownLatch releaseServer = new CountDownLatch(1);
        CountDownLatch openDone = new CountDownLatch(1);
        AtomicReference<Throwable> openError = new AtomicReference<>();

        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                requestArrived.countDown();
                releaseServer.await(5, TimeUnit.SECONDS);
                return new MockResponse().setResponseCode(200).setBody("late");
            }
        });

        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            AttachmentDownload inFlight = repository.downloadOf(attachment);
            worker.execute(() -> {
                try (InputStream ignored = inFlight.open()) {
                    openError.set(new AssertionError("취소된 요청이 성공하면 안 됩니다"));
                } catch (Throwable t) {
                    openError.set(t);
                } finally {
                    openDone.countDown();
                }
            });

            assertTrue(requestArrived.await(5, TimeUnit.SECONDS));
            inFlight.cancel();
            assertTrue(openDone.await(5, TimeUnit.SECONDS));
            assertTrue("IOException이 발생해야 함: " + openError.get(),
                    openError.get() instanceof IOException);
        } finally {
            releaseServer.countDown();
            worker.shutdownNow();
        }
    }

    @Test
    public void disconnect_causesOpenAndSubsequentReadToFail() throws Exception {
        seedConnected(1001L, "fake-token");
        LmsRepository repository = createRepository();
        String url = server.url("/files/90/download").toString();

        // 1. 연결 해제 뒤 open 실패(요청 0건)
        AttachmentDownload beforeDisconnect = repository.downloadOf(
                new LmsModels.Attachment(90L, "doc.pdf", null, url));
        assertTrue(beforeDisconnect.isConnectionSame());

        disconnectSync(repository);
        assertFalse(beforeDisconnect.isConnectionSame());

        try (InputStream ignored = beforeDisconnect.open()) {
            fail("연결 해제 뒤 open은 실패해야 합니다");
        } catch (LmsCallGuard.CancelledException expected) {
            assertMessageHidesUrlAndName(expected, "/files/90/download", "doc.pdf");
        }
        assertEquals(0, server.getRequestCount());

        // 2. open 성공 뒤 연결 해제하면 다음 read 실패
        seedConnected(1001L, "fake-token");
        server.enqueue(new MockResponse().setResponseCode(200).setBody("hello-world"));
        AttachmentDownload openThenDisconnect = repository.downloadOf(
                new LmsModels.Attachment(91L, "doc2.pdf", 11L, url));
        try (InputStream in = openThenDisconnect.open()) {
            assertEquals('h', in.read());
            disconnectSync(repository);
            assertFalse(openThenDisconnect.isConnectionSame());
            in.read(new byte[16]);
            fail("연결 해제 뒤 읽기는 실패해야 합니다");
        } catch (LmsCallGuard.CancelledException expected) {
            assertMessageHidesUrlAndName(expected, "/files/90/download", "doc2.pdf");
        }
    }

    // ============================ 도우미 ============================

    private LmsRepository createRepository() {
        return new LmsRepository(server.url("/"), tokenStore, cacheStore, DIRECT, DIRECT,
                () -> BASE_TIME);
    }

    private void seedConnected(long userId, String token) {
        tokenStore.seed(token, LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(userId, false)));
    }

    private static void disconnectSync(LmsRepository repository) {
        AtomicReference<Boolean> done = new AtomicReference<>();
        repository.disconnect(done::set);
        assertEquals(Boolean.TRUE, done.get());
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[256];
        int count;
        while ((count = in.read(buffer)) != -1) {
            out.write(buffer, 0, count);
        }
        return out.toByteArray();
    }

    private static void assertMessageHidesUrlAndName(Throwable error, String forbiddenSecret,
                                                     String forbiddenName) {
        String message = error.getMessage();
        assertNotNull(message);
        assertFalse(message.contains("http://"));
        assertFalse(message.contains("https://"));
        assertFalse(message.contains(forbiddenSecret));
        assertFalse(message.contains(forbiddenName));
    }

    private static final class FakeTokenStore implements LmsRepository.TokenStore {
        private String savedToken;
        private LmsTokenStore.State currentState = LmsTokenStore.State.NONE;

        synchronized void seed(String token, LmsTokenStore.State state) {
            this.savedToken = token;
            this.currentState = state;
        }

        @Override
        public synchronized void save(String token) {
            savedToken = token;
            currentState = LmsTokenStore.State.OK;
        }

        @Override
        public synchronized String token() throws IOException {
            if (savedToken == null) throw new IOException("fake token missing");
            return savedToken;
        }

        @Override
        public synchronized LmsTokenStore.State state() {
            return currentState;
        }

        @Override
        public synchronized boolean clear() {
            savedToken = null;
            currentState = LmsTokenStore.State.NONE;
            return true;
        }
    }
}
