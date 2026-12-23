package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.Observer;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.ImportResult;
import com.example.timetable.library.LibraryDisk;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryStore;
import com.example.timetable.lms.LmsCacheStore;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Attachment;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.Notice;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.lms.LmsTokenStore;
import com.example.timetable.utils.LibraryText;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Queue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class AttachmentViewModelTest {

    private static final Executor DIRECT = Runnable::run;
    private static final long NOW = 1_760_000_000_000L;
    private static final long THIRTY_MINUTES = 30 * 60 * 1000L;
    private static final long COURSE_ID = 101L;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private MockWebServer server;
    private LmsCacheStore cacheStore;
    private FakeTokenStore tokenStore;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        cacheStore = new LmsCacheStore(tempFolder.newFolder("lms"));
        tokenStore = new FakeTokenStore();
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void receive_downloadsIntoCourseFolderAndClearsResult() throws Exception {
        seedConnected(1001L);
        server.enqueue(pdfOk("lecture-slides"));

        File libraryFolder = tempFolder.newFolder("lib-normal");
        ManualExecutor copyThread = new ManualExecutor();
        LmsRepository lms = createLms(DIRECT, DIRECT, () -> NOW);
        LibraryRepository library = createLibrary(
                libraryFolder, cb -> cb.accept(currentCourseData(NOW)),
                DIRECT, copyThread, DIRECT);
        AttachmentViewModel viewModel = new AttachmentViewModel(lms, library);
        try {
            CourseNotice notice = sampleNotice(10L);
            Attachment attachment = sampleAttachment(1L, "강의자료.pdf", 14L, "/files/1/download");

            viewModel.receive(notice, attachment);
            AttachmentState receiving = viewModel.getState().getValue();
            assertTrue(receiving.isReceiving());
            assertFalse(receiving.isCancelling());
            assertEquals("첨부 파일을 받는 중", receiving.progressText(10L));
            assertEquals("다른 공지의 첨부 파일을 받는 중", receiving.progressText(20L));

            // 이미 받는 중이면 두 번째 요청은 무시한다.
            viewModel.receive(sampleNotice(20L), attachment);
            assertEquals("첨부 파일을 받는 중", viewModel.getState().getValue().progressText(10L));

            copyThread.runAll();

            AttachmentState finished = viewModel.getState().getValue();
            assertFalse(finished.isReceiving());
            assertNull(finished.progressText(10L));
            assertEquals("자료함의 자료구조 폴더에 넣었습니다.", finished.resultText(10L));
            assertFalse(finished.isLmsNeeded(10L));
            assertNull(finished.resultText(20L));
            assertFalse(finished.isLmsNeeded(20L));
            assertEquals(1, server.getRequestCount());
            assertEquals(1, fileCount(new File(libraryFolder, "blobs")));
            assertFolderEmpty(new File(libraryFolder, "tmp"));

            viewModel.clearResult();
            assertSame(AttachmentState.IDLE, viewModel.getState().getValue());
        } finally {
            viewModel.onCleared();
        }
    }

    @Test
    public void cancel_whileConnectionBreaks_showsStoppedMessageWithoutLmsGuide() throws Exception {
        seedConnected(1001L);
        CountDownLatch requestArrived = new CountDownLatch(1);
        CountDownLatch releaseServer = new CountDownLatch(1);
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                requestArrived.countDown();
                releaseServer.await(5, TimeUnit.SECONDS);
                return new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST);
            }
        });

        File libraryFolder = tempFolder.newFolder("lib-cancel-net");
        ExecutorService listThread = Executors.newSingleThreadExecutor();
        ExecutorService copyThread = Executors.newSingleThreadExecutor();
        BlockingMainExecutor main = new BlockingMainExecutor();
        LmsRepository lms = createLms(DIRECT, DIRECT, () -> NOW);
        LibraryRepository library = createLibrary(
                libraryFolder, cb -> cb.accept(currentCourseData(NOW)),
                listThread, copyThread, main);
        AttachmentViewModel viewModel = new AttachmentViewModel(lms, library);
        try {
            CourseNotice notice = sampleNotice(10L);
            Attachment attachment = sampleAttachment(2L, "big.pdf", null, "/files/2/download");

            viewModel.receive(notice, attachment);
            assertTrue(viewModel.getState().getValue().isReceiving());

            long arriveDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (requestArrived.getCount() > 0) {
                long remainingMs = TimeUnit.NANOSECONDS.toMillis(arriveDeadline - System.nanoTime());
                assertTrue("다운로드 요청 도착 대기 시간 초과", remainingMs > 0);
                main.runNext(Math.min(remainingMs, 50L), TimeUnit.MILLISECONDS);
            }

            viewModel.cancel();
            assertTrue(viewModel.getState().getValue().isReceiving());
            assertTrue(viewModel.getState().getValue().isCancelling());
            assertEquals("그만두는 중", viewModel.getState().getValue().progressText(10L));

            releaseServer.countDown();
            long finishDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (viewModel.getState().getValue().isReceiving()) {
                long remainingMs = TimeUnit.NANOSECONDS.toMillis(finishDeadline - System.nanoTime());
                assertTrue("취소 완료 대기 시간 초과", remainingMs > 0);
                assertTrue(main.runNext(remainingMs, TimeUnit.MILLISECONDS));
            }

            AttachmentState finished = viewModel.getState().getValue();
            assertEquals("받기를 그만두었습니다.", finished.resultText(10L));
            assertFalse(finished.isLmsNeeded(10L));
            assertEquals(0, fileCount(new File(libraryFolder, "blobs")));
            assertFolderEmpty(new File(libraryFolder, "tmp"));
        } finally {
            releaseServer.countDown();
            viewModel.onCleared();
            listThread.shutdownNow();
            copyThread.shutdownNow();
            listThread.awaitTermination(5, TimeUnit.SECONDS);
            copyThread.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    public void disconnect_whileReceivingAndAfterFinished_resetsStateToIdle() throws Exception {
        seedConnected(1001L);
        File libraryFolder = tempFolder.newFolder("lib-disconnect-idle");
        ManualExecutor copyThread = new ManualExecutor();
        LmsRepository lms = createLms(DIRECT, DIRECT, () -> NOW);
        LibraryRepository library = createLibrary(
                libraryFolder, cb -> cb.accept(currentCourseData(NOW)),
                DIRECT, copyThread, DIRECT);
        AttachmentViewModel viewModel = new AttachmentViewModel(lms, library);
        try {
            CourseNotice notice = sampleNotice(10L);
            Attachment attachment = sampleAttachment(3L, "file.pdf", 4L, "/files/3/download");

            // 1. 받는 중 해제하면 곧바로 IDLE이 되고, 남은 작업이 끝나도 IDLE을 유지한다.
            viewModel.receive(notice, attachment);
            assertTrue(viewModel.getState().getValue().isReceiving());

            disconnectSync(lms);
            assertSame(AttachmentState.IDLE, viewModel.getState().getValue());

            copyThread.runAll();
            assertSame(AttachmentState.IDLE, viewModel.getState().getValue());
            assertEquals(0, server.getRequestCount());

            // 2. 끝난 뒤 해제해도 지난 결과를 지우고 IDLE이 된다.
            seedConnected(1001L);
            server.enqueue(pdfOk("done"));
            viewModel.receive(notice, attachment);
            copyThread.runAll();
            assertEquals("자료함의 자료구조 폴더에 넣었습니다.",
                    viewModel.getState().getValue().resultText(10L));

            disconnectSync(lms);
            assertSame(AttachmentState.IDLE, viewModel.getState().getValue());
            assertNull(viewModel.getState().getValue().resultText(10L));
        } finally {
            viewModel.onCleared();
        }
    }

    @Test
    public void disconnect_lateResultFromPreviousReceive_doesNotMixIntoNewReceive()
            throws Exception {
        seedConnected(1001L);
        File libraryFolder = tempFolder.newFolder("lib-late-result");
        ManualExecutor copyThread = new ManualExecutor();
        ManualExecutor main = new ManualExecutor();
        LmsRepository lms = createLms(DIRECT, DIRECT, () -> NOW);
        LibraryRepository library = createLibrary(
                libraryFolder, cb -> cb.accept(currentCourseData(NOW)),
                DIRECT, copyThread, main);
        library.load();
        main.runAll();

        AttachmentViewModel viewModel = new AttachmentViewModel(lms, library);
        try {
            server.enqueue(new MockResponse().setResponseCode(500).setBody("error"));
            CourseNotice firstNotice = sampleNotice(10L);
            Attachment firstAttachment = sampleAttachment(10L, "first.pdf", null, "/files/10");

            viewModel.receive(firstNotice, firstAttachment);
            main.runAll();
            // 첫 받기의 실패 결과가 메인 실행기에 쌓여 아직 전달되지 않은 상태를 만든다.
            copyThread.runAll();

            disconnectSync(lms);
            assertSame(AttachmentState.IDLE, viewModel.getState().getValue());

            seedConnected(1001L);
            server.enqueue(pdfOk("second-ok"));
            CourseNotice secondNotice = sampleNotice(20L);
            Attachment secondAttachment = sampleAttachment(20L, "second.pdf", 9L, "/files/20");
            viewModel.receive(secondNotice, secondAttachment);

            // 늦게 도착한 첫 결과를 먼저 처리해도 새 받기 상태에 섞이지 않는다.
            main.runAll();
            AttachmentState stillReceiving = viewModel.getState().getValue();
            assertTrue(stillReceiving.isReceiving());
            assertEquals("첨부 파일을 받는 중", stillReceiving.progressText(20L));
            assertNull(stillReceiving.resultText(10L));
            assertNull(stillReceiving.resultText(20L));

            copyThread.runAll();
            main.runAll();

            AttachmentState finished = viewModel.getState().getValue();
            assertFalse(finished.isReceiving());
            assertEquals("자료함의 자료구조 폴더에 넣었습니다.", finished.resultText(20L));
            assertFalse(finished.isLmsNeeded(20L));
            assertNull(finished.resultText(10L));
        } finally {
            viewModel.onCleared();
        }
    }

    @Test
    public void cancel_whileWaitingForSavedCourses_finishesImmediatelyAndReportsOnce()
            throws Exception {
        seedConnected(1001L);
        File libraryFolder = tempFolder.newFolder("lib-wait-courses");
        AtomicBoolean deferCourses = new AtomicBoolean(false);
        AtomicReference<Consumer<AssignmentData>> pendingCourses = new AtomicReference<>();
        LibraryRepository.SavedCourses savedCourses = cb -> {
            if (deferCourses.get()) {
                pendingCourses.set(cb);
            } else {
                cb.accept(null);
            }
        };

        LmsRepository lms = createLms(DIRECT, DIRECT, () -> NOW);
        LibraryRepository library = createLibrary(
                libraryFolder, savedCourses, DIRECT, DIRECT, DIRECT);
        library.load();
        deferCourses.set(true);

        AttachmentViewModel viewModel = new AttachmentViewModel(lms, library);
        AtomicInteger finishedCount = new AtomicInteger();
        Observer<AttachmentState> observer = state -> {
            if (!state.isReceiving() && state.resultText(10L) != null) {
                finishedCount.incrementAndGet();
            }
        };
        viewModel.getState().observeForever(observer);
        try {
            CourseNotice notice = sampleNotice(10L);
            Attachment attachment = sampleAttachment(5L, "wait.pdf", 4L, "/files/5/download");

            viewModel.receive(notice, attachment);
            assertTrue(viewModel.getState().getValue().isReceiving());
            assertNotNull(pendingCourses.get());
            assertEquals(0, finishedCount.get());

            // 과목 자료 콜백이 오기 전에 취소하면 기다리지 않고 바로 끝난다.
            viewModel.cancel();
            AttachmentState cancelled = viewModel.getState().getValue();
            assertFalse(cancelled.isReceiving());
            assertEquals("받기를 그만두었습니다.", cancelled.resultText(10L));
            assertFalse(cancelled.isLmsNeeded(10L));
            assertEquals(1, finishedCount.get());

            // 늦게 도착한 과목 자료가 들어와도 받기를 시작하지 않고 결과가 다시 오지 않는다.
            pendingCourses.get().accept(currentCourseData(NOW));
            assertEquals(1, finishedCount.get());
            assertEquals(0, server.getRequestCount());
            assertEquals(0, fileCount(new File(libraryFolder, "blobs")));
        } finally {
            viewModel.getState().removeObserver(observer);
            viewModel.onCleared();
        }
    }

    @Test
    public void importToCourse_whenPermissionRevokedBeforeSave_marksResultCancelled()
            throws Exception {
        File libraryFolder = tempFolder.newFolder("lib-revoked");
        LibraryRepository library = createLibrary(
                libraryFolder, cb -> cb.accept(currentCourseData(NOW)),
                DIRECT, DIRECT, DIRECT);

        AtomicBoolean allowed = new AtomicBoolean(true);
        FileSource revokingSource = new FileSource() {
            @Override
            public String name() {
                return "revoked.pdf";
            }

            @Override
            public InputStream open() {
                allowed.set(false);
                return new ByteArrayInputStream("content".getBytes(StandardCharsets.UTF_8));
            }

            @Override
            public boolean isStillAllowed() {
                return allowed.get();
            }
        };

        AtomicReference<ImportResult> resultRef = new AtomicReference<>();
        library.importToCourse(revokingSource, COURSE_ID, new LibraryRepository.ImportListener() {
            @Override
            public void onProgress(int number, int total) {
            }

            @Override
            public void onFinished(ImportResult result) {
                resultRef.set(result);
            }
        });

        ImportResult result = resultRef.get();
        assertNotNull(result);
        assertTrue(result.cancelled());
        assertEquals(0, result.added());
        assertNull(result.failure());
        assertNull(result.folderName());
        assertEquals("받기를 그만두었습니다.", LibraryText.received(result));
        assertFalse(LibraryText.isLmsNeeded(result));
        assertEquals(0, fileCount(new File(libraryFolder, "blobs")));
        assertFolderEmpty(new File(libraryFolder, "tmp"));
    }

    @Test
    public void openModules_calledTwiceDoesNotAddRequestsAndReopenFollowsThirtyMinuteRule() {
        AtomicLong clock = new AtomicLong(NOW);
        seedConnected(1001L);
        assertTrue(cacheStore.saveAssignments(currentCourseData(NOW)));

        LmsViewModel viewModel = new LmsViewModel(createLms(DIRECT, DIRECT, clock::get));
        assertEquals(0, server.getRequestCount());

        server.enqueue(jsonOk("[{\"id\":1,\"name\":\"1주차\"}]"));
        viewModel.openModules(COURSE_ID);
        assertEquals(1, server.getRequestCount());
        assertEquals("1주차", viewModel.getModules().getValue().data().modules().get(0).name());

        // 이미 연 상태에서 다시 열면 30분이 지났더라도 추가 요청을 보내지 않는다.
        clock.set(NOW + THIRTY_MINUTES);
        viewModel.openModules(COURSE_ID);
        assertEquals(1, server.getRequestCount());

        // 닫고 다시 열면 30분이 지났으므로 새로 받는다.
        viewModel.closeModules();
        assertNull(viewModel.getModules().getValue().courseId());
        server.enqueue(jsonOk("[{\"id\":2,\"name\":\"2주차\"}]"));
        viewModel.openModules(COURSE_ID);
        assertEquals(2, server.getRequestCount());
        assertEquals("2주차", viewModel.getModules().getValue().data().modules().get(0).name());

        // 닫고 30분 안에 다시 열면 저장된 목록을 쓰고 요청하지 않는다.
        viewModel.closeModules();
        clock.set(NOW + 2 * THIRTY_MINUTES - 1L);
        viewModel.openModules(COURSE_ID);
        assertEquals(2, server.getRequestCount());
        assertEquals("2주차", viewModel.getModules().getValue().data().modules().get(0).name());

        // 닫고 정확히 30분 뒤에 다시 열면 새로 받는다.
        viewModel.closeModules();
        clock.set(NOW + 2 * THIRTY_MINUTES);
        server.enqueue(jsonOk("[{\"id\":3,\"name\":\"3주차\"}]"));
        viewModel.openModules(COURSE_ID);
        assertEquals(3, server.getRequestCount());
        assertEquals("3주차", viewModel.getModules().getValue().data().modules().get(0).name());
    }

    @Test
    public void attachmentName_stripsDirectionCharacters() {
        Attachment rloSpoof = new Attachment(1L, "강의\u202Efdp.exe", 10L, null);
        Attachment trimmedWithRlo = new Attachment(2L, "  강의\u202E노트.pdf  ", 10L, null);
        Attachment allDirections = new Attachment(
                3L,
                "\u200E\u200F\u202A\u202B\u202C\u202D\u202E\u2066\u2067\u2068\u2069안전.pdf",
                10L,
                null);
        Attachment plain = new Attachment(4L, "강의자료.pdf", 10L, null);

        assertEquals("강의fdp.exe", LibraryText.attachmentName(rloSpoof));
        assertEquals("강의노트.pdf", LibraryText.attachmentName(trimmedWithRlo));
        assertEquals("안전.pdf", LibraryText.attachmentName(allDirections));
        assertEquals("강의자료.pdf", LibraryText.attachmentName(plain));
    }

    // ============================ 도우미 ============================

    private void seedConnected(long userId) {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(userId, false)));
    }

    private LmsRepository createLms(Executor background, Executor main, LongSupplier clock) {
        return new LmsRepository(server.url("/"), tokenStore, cacheStore, background, main, clock);
    }

    private static LibraryRepository createLibrary(File folder,
                                                   LibraryRepository.SavedCourses savedCourses,
                                                   Executor listThread, Executor copyThread,
                                                   Executor main) {
        Supplier<String> ids = sequenceIds("id");
        LibraryDisk disk = new LibraryDisk();
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> NOW);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        return new LibraryRepository(store, importer, savedCourses, listThread, copyThread, main,
                () -> NOW);
    }

    private static Supplier<String> sequenceIds(String prefix) {
        AtomicInteger seq = new AtomicInteger();
        return () -> prefix + "-" + seq.incrementAndGet();
    }

    private static AssignmentData currentCourseData(long fetchedAt) {
        Term currentTerm = new Term(20L, "2026년 2학기", NOW - 10_000L, NOW + 10_000L);
        Assignment task = new Assignment(
                500L, "과제", NOW + 10_000L, null,
                Collections.singletonList("online_upload"), Submission.NONE);
        Course course = new Course(COURSE_ID, "자료구조", fetchedAt, Collections.singletonList(task))
                .withTerm(currentTerm);
        return new AssignmentData(fetchedAt, Collections.singletonList(course));
    }

    private static CourseNotice sampleNotice(long noticeId) {
        Notice notice = new Notice(noticeId, "공지", NOW, "<p>본문</p>", true, null);
        return new CourseNotice(COURSE_ID, "자료구조", notice);
    }

    private Attachment sampleAttachment(long id, String name, Long size, String path) {
        return new Attachment(id, name, size, server.url(path).toString());
    }

    private static MockResponse pdfOk(String body) {
        return new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/pdf")
                .setBody(body);
    }

    private static MockResponse jsonOk(String body) {
        return new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .setBody(body);
    }

    private static void disconnectSync(LmsRepository repository) {
        AtomicReference<Boolean> done = new AtomicReference<>();
        repository.disconnect(done::set);
        assertEquals(Boolean.TRUE, done.get());
    }

    private static void assertFolderEmpty(File folder) {
        if (!folder.exists()) return;
        File[] files = folder.listFiles();
        assertTrue(files == null || files.length == 0);
    }

    private static int fileCount(File folder) {
        if (!folder.exists()) return 0;
        File[] files = folder.listFiles();
        return files == null ? 0 : files.length;
    }

    private static final class ManualExecutor implements Executor {
        private final Queue<Runnable> tasks = new ArrayDeque<>();

        @Override
        public void execute(Runnable command) {
            tasks.add(command);
        }

        void runAll() {
            while (!tasks.isEmpty()) {
                tasks.poll().run();
            }
        }
    }

    private static final class BlockingMainExecutor implements Executor {
        private final LinkedBlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();

        @Override
        public void execute(Runnable command) {
            tasks.add(command);
        }

        boolean runNext(long timeout, TimeUnit unit) throws InterruptedException {
            Runnable task = tasks.poll(timeout, unit);
            if (task == null) return false;
            task.run();
            return true;
        }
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
