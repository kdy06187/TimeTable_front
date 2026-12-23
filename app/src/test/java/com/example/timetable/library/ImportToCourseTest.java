package com.example.timetable.library;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryState.Phase;
import com.example.timetable.lms.LmsModels;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ImportToCourseTest {

    private static final Executor DIRECT = Runnable::run;
    private static final long NOW = 1_760_000_000_000L;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void importToCourse_beforeLoad_loadsLibrarySyncsCoursesAndSavesInCourse()
            throws Exception {
        File folder = tempFolder.newFolder("import-before-load");
        LmsModels.AssignmentData courses = assignmentDataWithCurrentAndPast();
        LibraryRepository repo = newRepository(folder, new ControllableDisk(),
                cb -> cb.accept(courses), DIRECT, DIRECT, DIRECT);

        assertEquals(Phase.LOADING, repo.state().getValue().phase());

        RecordingImportListener listener = new RecordingImportListener();
        repo.importToCourse(sourceOf("공지첨부.pdf", "hello"), 101L, listener);

        ImportResult result = listener.result;
        assertNotNull(result);
        assertEquals(1, result.total());
        assertEquals(1, result.added());
        assertFalse(result.cancelled());
        assertNull(result.failure());
        assertEquals("자료구조", result.folderName());
        assertFalse(result.folderWasGone());

        LibraryTree tree = repo.state().getValue().tree();
        LibraryNode course = tree.findCourse(101L);
        assertNotNull(course);
        List<LibraryNode> files = tree.children(course.id());
        assertEquals(1, files.size());
        assertEquals("공지첨부.pdf", files.get(0).name());
        assertEquals("hello", readText(repo.fileOf(files.get(0))));
    }

    @Test
    public void importToCourse_loadedWithoutCourseFolder_syncsCoursesThenSavesInCourse()
            throws Exception {
        File folder = tempFolder.newFolder("import-sync-missing-course");
        AtomicReference<LmsModels.AssignmentData> saved = new AtomicReference<>(null);
        LibraryRepository repo = newRepository(folder, new ControllableDisk(),
                cb -> cb.accept(saved.get()), DIRECT, DIRECT, DIRECT);

        repo.load();
        assertNull(repo.state().getValue().tree().findCourse(101L));

        // 자료함을 연 뒤에 LMS 과목이 저장된 상황을 흉내 낸다.
        saved.set(assignmentDataWithCurrentAndPast());

        RecordingImportListener listener = new RecordingImportListener();
        repo.importToCourse(sourceOf("강의자료.pdf", "slides"), 101L, listener);

        assertEquals(1, listener.result.added());
        assertNull(listener.result.failure());
        assertEquals("자료구조", listener.result.folderName());
        assertFalse(listener.result.folderWasGone());

        LibraryTree tree = repo.state().getValue().tree();
        LibraryNode course = tree.findCourse(101L);
        assertNotNull(course);
        assertEquals(1, tree.children(course.id()).size());
        assertTrue(tree.children(tree.etc().id()).isEmpty());
    }

    @Test
    public void importToCourse_courseStillMissingAfterSync_fallsBackToEtcAndMarksGone()
            throws Exception {
        File folder = tempFolder.newFolder("import-fallback-etc");
        LmsModels.AssignmentData courses = assignmentDataWithCurrentAndPast();
        LibraryRepository repo = newRepository(folder, new ControllableDisk(),
                cb -> cb.accept(courses), DIRECT, DIRECT, DIRECT);

        // 존재하지 않는 과목과 지난 학기(숨겨진) 과목 모두 기타로 들어간다.
        RecordingImportListener unknownCourse = new RecordingImportListener();
        repo.importToCourse(sourceOf("없음.pdf", "a"), 999L, unknownCourse);

        assertEquals(1, unknownCourse.result.added());
        assertNull(unknownCourse.result.failure());
        assertEquals("기타", unknownCourse.result.folderName());
        assertTrue(unknownCourse.result.folderWasGone());

        RecordingImportListener hiddenPastCourse = new RecordingImportListener();
        repo.importToCourse(sourceOf("지난학기.pdf", "b"), 102L, hiddenPastCourse);

        assertEquals(1, hiddenPastCourse.result.added());
        assertNull(hiddenPastCourse.result.failure());
        assertEquals("기타", hiddenPastCourse.result.folderName());
        assertTrue(hiddenPastCourse.result.folderWasGone());

        LibraryTree tree = repo.state().getValue().tree();
        assertNull(tree.findCourse(999L));
        assertNull(tree.findCourse(102L));
        assertEquals(2, tree.children(tree.etc().id()).size());
    }

    @Test
    public void importToCourse_readErrorOrNewerVersion_doesNotOpenSourceAndReportsNotReady()
            throws Exception {
        File readErrorFolder = tempFolder.newFolder("import-read-error");
        writeText(new File(readErrorFolder, "library.json"), "{\"version\":1,\"nodes\":[]}");
        ControllableDisk failingDisk = new ControllableDisk();
        failingDisk.failRead = true;
        LibraryRepository readErrorRepo = newRepository(readErrorFolder, failingDisk,
                cb -> cb.accept(assignmentDataWithCurrentAndPast()), DIRECT, DIRECT, DIRECT);

        AtomicBoolean nameCalled = new AtomicBoolean();
        AtomicBoolean openCalled = new AtomicBoolean();
        FileSource trackingSource = new FileSource() {
            @Override
            public String name() {
                nameCalled.set(true);
                return "첨부.pdf";
            }

            @Override
            public InputStream open() {
                openCalled.set(true);
                return new ByteArrayInputStream("data".getBytes(StandardCharsets.UTF_8));
            }
        };

        RecordingImportListener readErrorListener = new RecordingImportListener();
        readErrorRepo.importToCourse(trackingSource, 101L, readErrorListener);

        assertEquals(0, readErrorListener.result.added());
        assertEquals(Reason.NOT_READY, readErrorListener.result.failure());
        assertNull(readErrorListener.result.folderName());
        assertFalse(nameCalled.get());
        assertFalse(openCalled.get());

        File newerFolder = tempFolder.newFolder("import-newer-version");
        writeText(new File(newerFolder, "library.json"), "{\"version\":2,\"nodes\":[]}");
        LibraryRepository newerRepo = newRepository(newerFolder, new ControllableDisk(),
                cb -> cb.accept(assignmentDataWithCurrentAndPast()), DIRECT, DIRECT, DIRECT);

        RecordingImportListener newerListener = new RecordingImportListener();
        newerRepo.importToCourse(trackingSource, 101L, newerListener);

        assertEquals(0, newerListener.result.added());
        assertEquals(Reason.NOT_READY, newerListener.result.failure());
        assertFalse(nameCalled.get());
        assertFalse(openCalled.get());
    }

    @Test
    public void importToCourse_notAllowedRightBeforeSave_leavesNothingInTreeOrOnDisk()
            throws Exception {
        File folder = tempFolder.newFolder("import-not-allowed");
        LibraryRepository repo = newRepository(folder, new ControllableDisk(),
                cb -> cb.accept(assignmentDataWithCurrentAndPast()), DIRECT, DIRECT, DIRECT);

        AtomicBoolean allowed = new AtomicBoolean(true);
        AtomicBoolean opened = new AtomicBoolean();
        FileSource revokingSource = new FileSource() {
            @Override
            public String name() {
                return "해제직전.pdf";
            }

            @Override
            public InputStream open() {
                opened.set(true);
                // 내용을 다 읽기 직전 연결이 해제된 상황을 흉내 낸다.
                allowed.set(false);
                return new ByteArrayInputStream("secret".getBytes(StandardCharsets.UTF_8));
            }

            @Override
            public boolean isStillAllowed() {
                return allowed.get();
            }
        };

        RecordingImportListener listener = new RecordingImportListener();
        repo.importToCourse(revokingSource, 101L, listener);

        assertTrue(opened.get());
        assertEquals(0, listener.result.added());
        assertNull(listener.result.failure());
        assertNull(listener.result.folderName());

        LibraryTree tree = repo.state().getValue().tree();
        assertTrue(tree.children(tree.findCourse(101L).id()).isEmpty());
        assertTrue(tree.children(tree.etc().id()).isEmpty());
        assertFolderEmpty(new File(folder, "blobs"));
        assertFolderEmpty(new File(folder, "tmp"));
    }

    @Test
    public void importToCourse_cancelledBeforeStart_doesNotOpenSourceAndAddsNothing()
            throws Exception {
        File folder = tempFolder.newFolder("import-cancel-before");
        ManualExecutor copyThread = new ManualExecutor();
        LibraryRepository repo = newRepository(folder, new ControllableDisk(),
                cb -> cb.accept(assignmentDataWithCurrentAndPast()), DIRECT, copyThread, DIRECT);

        AtomicBoolean opened = new AtomicBoolean();
        FileSource source = new FileSource() {
            @Override
            public String name() {
                return "취소.pdf";
            }

            @Override
            public InputStream open() {
                opened.set(true);
                return new ByteArrayInputStream("body".getBytes(StandardCharsets.UTF_8));
            }
        };

        RecordingImportListener listener = new RecordingImportListener();
        ImportJob job = repo.importToCourse(source, 101L, listener);
        job.cancel();
        copyThread.runAll();

        assertFalse(opened.get());
        assertEquals(0, listener.result.added());
        assertTrue(listener.result.cancelled());
        assertNull(listener.result.failure());
        LibraryTree tree = repo.state().getValue().tree();
        assertTrue(tree.children(tree.findCourse(101L).id()).isEmpty());
        assertFolderEmpty(new File(folder, "blobs"));
        assertFolderEmpty(new File(folder, "tmp"));
    }

    @Test
    public void importToCourse_cancelledMidRead_stopsSourceAndCleansPartialTempFile()
            throws Exception {
        File folder = tempFolder.newFolder("import-cancel-mid-read");
        ExecutorService listThread = Executors.newSingleThreadExecutor();
        ExecutorService copyThread = Executors.newSingleThreadExecutor();
        try {
            LibraryRepository repo = newRepository(folder, new ControllableDisk(),
                    cb -> cb.accept(assignmentDataWithCurrentAndPast()),
                    listThread, copyThread, DIRECT);

            CountDownLatch readingStarted = new CountDownLatch(1);
            CountDownLatch unblockRead = new CountDownLatch(1);
            CountDownLatch finished = new CountDownLatch(1);
            AtomicBoolean sourceCancelled = new AtomicBoolean();
            AtomicReference<ImportResult> resultRef = new AtomicReference<>();

            FileSource blockingSource = new FileSource() {
                @Override
                public String name() {
                    return "큰파일.pdf";
                }

                @Override
                public InputStream open() {
                    return new InputStream() {
                        private boolean firstChunk = true;

                        @Override
                        public int read() throws IOException {
                            byte[] one = new byte[1];
                            int count = read(one, 0, 1);
                            return count == -1 ? -1 : one[0] & 0xFF;
                        }

                        @Override
                        public int read(byte[] b, int off, int len) throws IOException {
                            if (firstChunk) {
                                firstChunk = false;
                                b[off] = 'a';
                                return 1;
                            }
                            readingStarted.countDown();
                            try {
                                unblockRead.await(5, TimeUnit.SECONDS);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                            }
                            throw new IOException("취소로 닫힘");
                        }

                        @Override
                        public void close() {
                            unblockRead.countDown();
                        }
                    };
                }

                @Override
                public void cancel() {
                    sourceCancelled.set(true);
                    unblockRead.countDown();
                }
            };

            ImportJob job = repo.importToCourse(blockingSource, 101L,
                    new LibraryRepository.ImportListener() {
                        @Override
                        public void onProgress(int number, int total) {
                        }

                        @Override
                        public void onFinished(ImportResult result) {
                            resultRef.set(result);
                            finished.countDown();
                        }
                    });

            assertTrue(readingStarted.await(5, TimeUnit.SECONDS));
            job.cancel();
            assertTrue(finished.await(5, TimeUnit.SECONDS));

            ImportResult result = resultRef.get();
            assertNotNull(result);
            assertTrue(sourceCancelled.get());
            assertEquals(0, result.added());
            assertTrue(result.cancelled());
            assertNull(result.failure());
            LibraryTree tree = repo.state().getValue().tree();
            assertTrue(tree.children(tree.findCourse(101L).id()).isEmpty());
            assertFolderEmpty(new File(folder, "blobs"));
            assertFolderEmpty(new File(folder, "tmp"));
        } finally {
            listThread.shutdownNow();
            copyThread.shutdownNow();
        }
    }

    @Test
    public void importToCourse_duplicateFileName_appendsNumberSuffixAndKeepsAllContents()
            throws Exception {
        File folder = tempFolder.newFolder("import-duplicate");
        LibraryRepository repo = newRepository(folder, new ControllableDisk(),
                cb -> cb.accept(assignmentDataWithCurrentAndPast()), DIRECT, DIRECT, DIRECT);

        RecordingImportListener first = new RecordingImportListener();
        RecordingImportListener second = new RecordingImportListener();
        RecordingImportListener third = new RecordingImportListener();

        repo.importToCourse(sourceOf("공지.pdf", "v1"), 101L, first);
        repo.importToCourse(sourceOf("공지.pdf", "v2"), 101L, second);
        repo.importToCourse(sourceOf("공지.pdf", "v3"), 101L, third);

        assertEquals(1, first.result.added());
        assertEquals(1, second.result.added());
        assertEquals(1, third.result.added());

        LibraryTree tree = repo.state().getValue().tree();
        List<LibraryNode> files = tree.children(tree.findCourse(101L).id());
        assertEquals(
                Arrays.asList("공지.pdf", "공지 (2).pdf", "공지 (3).pdf"),
                namesOf(files));
        assertEquals("v1", readText(repo.fileOf(files.get(0))));
        assertEquals("v2", readText(repo.fileOf(files.get(1))));
        assertEquals("v3", readText(repo.fileOf(files.get(2))));
    }

    @Test
    public void importToCourse_readErrorsAtOpenOrMidStream_leaveNoFileInTreeOrOnDisk()
            throws Exception {
        File folder = tempFolder.newFolder("import-read-errors");
        LibraryRepository repo = newRepository(folder, new ControllableDisk(),
                cb -> cb.accept(assignmentDataWithCurrentAndPast()), DIRECT, DIRECT, DIRECT);

        RecordingImportListener openFail = new RecordingImportListener();
        repo.importToCourse(failingOpenSource("열기실패.pdf"), 101L, openFail);
        assertEquals(0, openFail.result.added());
        assertEquals(Reason.READ_FAILED, openFail.result.failure());
        assertNull(openFail.result.folderName());

        RecordingImportListener midFail = new RecordingImportListener();
        repo.importToCourse(failingMidReadSource("중간끊김.pdf"), 101L, midFail);
        assertEquals(0, midFail.result.added());
        assertEquals(Reason.READ_FAILED, midFail.result.failure());

        RecordingImportListener nullStream = new RecordingImportListener();
        repo.importToCourse(nullStreamSource("빈스트림.pdf"), 101L, nullStream);
        assertEquals(0, nullStream.result.added());
        assertEquals(Reason.READ_FAILED, nullStream.result.failure());

        RecordingImportListener downloadFail = new RecordingImportListener();
        repo.importToCourse(throwingReasonSource("다운실패.pdf", Reason.DOWNLOAD_FAILED),
                101L, downloadFail);
        assertEquals(0, downloadFail.result.added());
        assertEquals(Reason.DOWNLOAD_FAILED, downloadFail.result.failure());

        LibraryTree tree = repo.state().getValue().tree();
        assertTrue(tree.children(tree.findCourse(101L).id()).isEmpty());
        assertTrue(tree.children(tree.etc().id()).isEmpty());
        assertFolderEmpty(new File(folder, "blobs"));
        assertFolderEmpty(new File(folder, "tmp"));
        assertFalse(new File(folder, "import.json").exists());
    }

    @Test
    public void importToCourse_whenListSaveFails_deletesCopiedBlobAndReportsSaveFailed()
            throws Exception {
        File folder = tempFolder.newFolder("import-save-fail");
        ControllableDisk disk = new ControllableDisk();
        LibraryRepository repo = newRepository(folder, disk,
                cb -> cb.accept(assignmentDataWithCurrentAndPast()), DIRECT, DIRECT, DIRECT);
        repo.load();
        disk.failSave = true;

        RecordingImportListener listener = new RecordingImportListener();
        repo.importToCourse(sourceOf("저장실패.pdf", "body"), 101L, listener);

        assertEquals(0, listener.result.added());
        assertEquals(Reason.SAVE_FAILED, listener.result.failure());
        assertTrue(repo.state().getValue().tree()
                .children(repo.state().getValue().tree().findCourse(101L).id()).isEmpty());
        assertFolderEmpty(new File(folder, "blobs"));
        assertFolderEmpty(new File(folder, "tmp"));
    }

    // ============================ 도우미 ============================

    private static LmsModels.AssignmentData assignmentDataWithCurrentAndPast() {
        LmsModels.Term currentTerm = new LmsModels.Term(
                20L, "2026년 2학기", NOW - 10_000L, NOW + 10_000L);
        LmsModels.Term pastTerm = new LmsModels.Term(
                10L, "2026년 1학기", NOW - 100_000L, NOW - 50_000L);
        LmsModels.Course current = new LmsModels.Course(
                101L, "자료구조", NOW, Collections.emptyList()).withTerm(currentTerm);
        LmsModels.Course past = new LmsModels.Course(
                102L, "이전과목", NOW, Collections.emptyList()).withTerm(pastTerm);
        return new LmsModels.AssignmentData(NOW, Arrays.asList(current, past));
    }

    private static LibraryRepository newRepository(File folder, LibraryDisk disk,
                                                   LibraryRepository.SavedCourses savedCourses,
                                                   Executor listThread, Executor copyThread,
                                                   Executor main) {
        Supplier<String> ids = sequenceIds("id");
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> NOW);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        return new LibraryRepository(store, importer, savedCourses, listThread, copyThread, main,
                () -> NOW);
    }

    private static Supplier<String> sequenceIds(String prefix) {
        AtomicInteger seq = new AtomicInteger();
        return () -> prefix + "-" + seq.incrementAndGet();
    }

    private static FileSource sourceOf(String name, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream(bytes);
            }
        };
    }

    private static FileSource failingOpenSource(String name) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() throws IOException {
                throw new IOException("열기 오류");
            }
        };
    }

    private static FileSource failingMidReadSource(String name) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                return new InputStream() {
                    private int emitted;

                    @Override
                    public int read() throws IOException {
                        if (emitted < 4) {
                            emitted++;
                            return 'x';
                        }
                        throw new IOException("중간 읽기 오류");
                    }
                };
            }
        };
    }

    private static FileSource nullStreamSource(String name) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                return null;
            }
        };
    }

    private static FileSource throwingReasonSource(String name, Reason reason) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                throw new LibraryException(reason);
            }
        };
    }

    private static List<String> namesOf(List<LibraryNode> nodes) {
        List<String> names = new ArrayList<>();
        for (LibraryNode node : nodes) names.add(node.name());
        return names;
    }

    private static void writeText(File file, String content) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("폴더를 만들지 못했습니다");
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String readText(File file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        try (FileInputStream in = new FileInputStream(file)) {
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void assertFolderEmpty(File folder) {
        if (!folder.exists()) return;
        File[] files = folder.listFiles();
        assertTrue(files == null || files.length == 0);
    }

    private static final class RecordingImportListener implements LibraryRepository.ImportListener {
        ImportResult result;

        @Override
        public void onProgress(int number, int total) {
        }

        @Override
        public void onFinished(ImportResult result) {
            this.result = result;
        }
    }

    private static final class ManualExecutor implements Executor {
        private final ArrayDeque<Runnable> queue = new ArrayDeque<>();

        @Override
        public void execute(Runnable command) {
            queue.addLast(command);
        }

        void runAll() {
            while (!queue.isEmpty()) queue.pollFirst().run();
        }
    }

    private static final class ControllableDisk extends LibraryDisk {
        boolean failRead;
        boolean failSave;

        @Override
        public byte[] read(File file) throws IOException {
            if (failRead) throw new IOException("읽기 실패");
            return super.read(file);
        }

        @Override
        public void write(File file, byte[] content) throws IOException {
            if (failSave && file.getName().startsWith("library.json")) {
                throw new IOException("목록 저장 실패");
            }
            super.write(file, content);
        }

        @Override
        public long freeSpace(File folder) throws IOException {
            super.freeSpace(folder);
            return FileImporter.KEEP_FREE_BYTES + 1024L * 1024 * 1024;
        }
    }
}
