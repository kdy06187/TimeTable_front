package com.example.timetable.lms;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.HttpUrl;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class AttachmentStopTest {

    private static final Executor DIRECT = Runnable::run;
    private static final long BASE_TIME = 1798000000000L;

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private MockWebServer server;
    private LmsCacheStore cacheStore;
    private FakeTokenStore tokenStore;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        File cacheFolder = tempFolder.newFolder("lms");
        cacheStore = new LmsCacheStore(cacheFolder);
        tokenStore = new FakeTokenStore();
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void disconnect_whileBodyReadStalls_finishesReadWithinTwoSeconds() throws Exception {
        seedConnected(1001L, "fake-token");
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/pdf")
                .setBody("abcdefgh")
                .throttleBody(1, 4, TimeUnit.SECONDS));

        LmsRepository repository = createRepository();
        LmsModels.Attachment attachment = new LmsModels.Attachment(
                10L, "stalled.pdf", 8L,
                server.url("/files/10/download?verifier=stall-key").toString());
        AttachmentDownload download = repository.downloadOf(attachment);

        CountDownLatch firstByteRead = new CountDownLatch(1);
        CountDownLatch readDone = new CountDownLatch(1);
        AtomicReference<Throwable> readError = new AtomicReference<>();

        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            worker.execute(() -> {
                try (InputStream in = download.open()) {
                    assertEquals('a', in.read());
                    firstByteRead.countDown();
                    in.read(new byte[64]);
                    readError.set(new AssertionError("해제된 받기의 읽기가 끝나지 않았습니다"));
                } catch (Throwable t) {
                    readError.set(t);
                } finally {
                    firstByteRead.countDown();
                    readDone.countDown();
                }
            });

            assertTrue("첫 바이트 수신 대기 시간 초과", firstByteRead.await(5, TimeUnit.SECONDS));
            disconnectSync(repository);

            assertTrue("해제 뒤 읽기가 2초 안에 끝나야 합니다", readDone.await(2, TimeUnit.SECONDS));
            assertTrue("CancelledException이 예상됨: " + readError.get(),
                    readError.get() instanceof LmsCallGuard.CancelledException);
            assertTrue(download.isStopped());
            assertFalse(download.isConnectionSame());
        } finally {
            worker.shutdownNow();
            worker.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    public void read_whenBodyExceedsExpectedSize_failsWithoutReadingToEnd() throws Exception {
        seedConnected(1001L, "fake-token");
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/octet-stream")
                .setBody("012345678901234567890123456789")
                .throttleBody(10, 4, TimeUnit.SECONDS));

        LmsRepository repository = createRepository();
        LmsModels.Attachment attachment = new LmsModels.Attachment(
                20L, "oversize.bin", 5L,
                server.url("/files/20/download?verifier=size-secret").toString());

        CountDownLatch done = new CountDownLatch(1);
        AtomicLong readBeforeFailure = new AtomicLong();
        AtomicReference<Throwable> error = new AtomicReference<>();

        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            worker.execute(() -> {
                byte[] buffer = new byte[4];
                try (InputStream in = repository.downloadOf(attachment).open()) {
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        readBeforeFailure.addAndGet(count);
                    }
                    error.set(new AssertionError("적힌 크기를 넘는데도 읽기가 성공했습니다"));
                } catch (Throwable t) {
                    error.set(t);
                } finally {
                    done.countDown();
                }
            });

            assertTrue("적힌 크기를 넘으면 끝까지 기다리지 않고 실패해야 합니다",
                    done.await(2, TimeUnit.SECONDS));
            assertTrue("RejectedException이 예상됨: " + error.get(),
                    error.get() instanceof LmsResponses.RejectedException);
            assertEquals(LmsError.Kind.BAD_RESPONSE, LmsError.ofException(error.get()));
            assertTrue(readBeforeFailure.get() <= 5L);
            assertMessageHidesUrlAndName(error.get(), "size-secret", "oversize.bin");
        } finally {
            worker.shutdownNow();
            worker.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    public void open_rejectsEmptyAndBlankRedirectLocationsAfterSingleRequest() throws Exception {
        LmsRepository repository = createRepository();
        AtomicReference<String> redirectLocation = new AtomicReference<>();
        AtomicInteger requestCount = new AtomicInteger();

        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                if (requestCount.incrementAndGet() == 1) {
                    return new MockResponse()
                            .setResponseCode(302)
                            .addHeader("Location", redirectLocation.get());
                }
                return new MockResponse()
                        .setResponseCode(200)
                        .addHeader("Content-Type", "application/pdf")
                        .setBody("should-not-be-requested");
            }
        });

        String startUrl = server.url("/files/30/download?verifier=blank-key").toString();
        for (String location : new String[]{"", "   "}) {
            redirectLocation.set(location);
            requestCount.set(0);
            LmsModels.Attachment attachment = new LmsModels.Attachment(
                    30L, "blank-move.pdf", null, startUrl);
            try (InputStream ignored = repository.downloadOf(attachment).open()) {
                fail("비어 있거나 공백뿐인 Location은 거절되어야 합니다: [" + location + "]");
            } catch (LmsUrls.BlockedAddressException expected) {
                assertMessageHidesUrlAndName(expected, "blank-key", "blank-move.pdf");
            }
            assertEquals(1, requestCount.get());
        }

        // HTTP 헤더 트림을 거치지 않은 공백뿐인 Location도 downloadMove에서 바로 거절한다.
        LmsUrls urls = new LmsUrls(server.url("/"));
        HttpUrl current = server.url("/files/30/download");
        for (String blank : new String[]{"", "   ", "\t  "}) {
            try {
                urls.downloadMove(current, blank);
                fail("공백뿐인 Location은 거절되어야 합니다: [" + blank + "]");
            } catch (LmsUrls.BlockedAddressException expected) {
                assertNotNull(expected.getMessage());
            }
        }
    }

    @Test
    public void attachment_negativeSize_becomesNullWhileZeroAndPositiveRemain() throws Exception {
        String url = "https://lms.suwon.ac.kr/files/40/download";
        assertNull(new LmsModels.Attachment(1L, "neg.pdf", -1L, url).size());
        assertNull(new LmsModels.Attachment(2L, "min.pdf", Long.MIN_VALUE, url).size());
        assertEquals(Long.valueOf(0L), new LmsModels.Attachment(3L, "zero.pdf", 0L, url).size());
        assertEquals(Long.valueOf(42L), new LmsModels.Attachment(4L, "pos.pdf", 42L, url).size());

        LmsDtos.Attachment dto = new LmsDtos.Attachment();
        dto.id = 40L;
        dto.displayName = "negative-size.pdf";
        dto.size = -10L;
        dto.url = url;

        LmsDtos.Notice notice = new LmsDtos.Notice();
        notice.id = 1L;
        notice.title = "공지";
        notice.attachments = Collections.singletonList(dto);

        LmsMapper mapper = new LmsMapper(new LmsUrls(HttpUrl.get(LmsUrls.PRODUCTION_BASE)));
        List<LmsModels.Notice> mapped = mapper.toNotices(Collections.singletonList(notice));
        assertEquals(1, mapped.size());
        assertEquals(1, mapped.get(0).attachments().size());
        assertNull(mapped.get(0).attachments().get(0).size());
    }

    @Test
    public void mapper_lmsAttachmentUrlWithUserInfo_becomesUndownloadable() throws Exception {
        LmsDtos.Attachment withUser = attachmentDto(
                1L, "user.pdf", "https://user@lms.suwon.ac.kr/files/1/download");
        LmsDtos.Attachment withUserPass = attachmentDto(
                2L, "user-pass.pdf", "https://user:pass@lms.suwon.ac.kr/files/2/download");
        LmsDtos.Attachment withPassOnly = attachmentDto(
                3L, "pass-only.pdf", "https://:pass@lms.suwon.ac.kr/files/3/download");
        LmsDtos.Attachment clean = attachmentDto(
                4L, "clean.pdf", "https://lms.suwon.ac.kr/files/4/download");

        LmsDtos.Notice notice = new LmsDtos.Notice();
        notice.id = 100L;
        notice.title = "첨부 공지";
        notice.htmlUrl = "https://user@lms.suwon.ac.kr/courses/1/discussion_topics/100";
        notice.attachments = Arrays.asList(withUser, withUserPass, withPassOnly, clean);

        LmsMapper mapper = new LmsMapper(new LmsUrls(HttpUrl.get(LmsUrls.PRODUCTION_BASE)));
        List<LmsModels.Notice> mapped = mapper.toNotices(Collections.singletonList(notice));

        assertEquals(1, mapped.size());
        LmsModels.Notice result = mapped.get(0);
        assertNull(result.htmlUrl());
        assertEquals(4, result.attachments().size());
        assertNull(result.attachments().get(0).url());
        assertEquals("user.pdf", result.attachments().get(0).name());
        assertNull(result.attachments().get(1).url());
        assertNull(result.attachments().get(2).url());
        assertEquals("https://lms.suwon.ac.kr/files/4/download",
                result.attachments().get(3).url());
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

    private static LmsDtos.Attachment attachmentDto(long id, String name, String url) {
        LmsDtos.Attachment dto = new LmsDtos.Attachment();
        dto.id = id;
        dto.displayName = name;
        dto.size = 100L;
        dto.url = url;
        return dto;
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
