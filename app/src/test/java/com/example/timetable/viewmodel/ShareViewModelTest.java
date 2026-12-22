package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.LibraryDisk;
import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryStore;
import com.example.timetable.utils.LibraryText;
import com.example.timetable.viewmodel.ShareViewModel.Outcome;
import com.example.timetable.viewmodel.ShareViewModel.Step;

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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ShareViewModelTest {

    private static final Executor DIRECT = Runnable::run;
    private static final LibraryRepository.SavedCourses NO_COURSES = cb -> cb.accept(null);
    private static final long NOW = 1_760_000_000_000L;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void beforeStart_loadingAndNewerVersionStepsBlockStart() throws Exception {
        File loadingFolder = tempFolder.newFolder("share-loading");
        ManualExecutor listThread = new ManualExecutor();
        LibraryRepository repo = newRepository(
                loadingFolder, new LibraryDisk(), listThread, DIRECT, DIRECT);
        ShareViewModel vm = new ShareViewModel(
                repo, Collections.singletonList(sourceOf("a.pdf", "body")), 0, false);

        assertEquals(Step.LOADING, vm.step());
        assertNull(vm.tree());
        assertNull(vm.problemText());
        assertFalse(vm.isStarted());
        assertEquals("파일 1개", vm.getFilesText().getValue());

        vm.start("etc");
        assertEquals(Step.LOADING, vm.step());
        assertNull(vm.getProgress().getValue());

        listThread.runAll();
        assertEquals(Step.CHOOSING, vm.step());
        assertNotNull(vm.tree());
        assertNull(vm.problemText());

        File newerFolder = tempFolder.newFolder("share-newer");
        writeText(new File(newerFolder, "library.json"), "{\"version\":2,\"nodes\":[]}");
        ShareViewModel newerVm = new ShareViewModel(
                newRepository(newerFolder, new LibraryDisk()),
                Collections.singletonList(sourceOf("a.pdf", "body")), 0, false);

        assertEquals(Step.NEWER_VERSION, newerVm.step());
        assertNull(newerVm.tree());
        assertNotNull(newerVm.problemText());
        assertTrue(newerVm.problemText().contains("앱을 새 버전으로 바꿔 주세요"));
        newerVm.start("etc");
        assertEquals(Step.NEWER_VERSION, newerVm.step());
        assertNull(newerVm.getProgress().getValue());
    }

    @Test
    public void readError_blocksStartAndRetryRecoversToChoosing() throws Exception {
        File folder = tempFolder.newFolder("share-read-error");
        seedFolderHierarchy(folder);
        ControllableDisk disk = new ControllableDisk();
        disk.failRead = true;
        ManualExecutor listThread = new ManualExecutor();

        LibraryRepository repo = newRepository(folder, disk, listThread, DIRECT, DIRECT);
        ShareViewModel vm = new ShareViewModel(
                repo, Collections.singletonList(sourceOf("a.pdf", "body")), 0, false);
        listThread.runAll();

        assertEquals(Step.READ_ERROR, vm.step());
        assertNull(vm.tree());
        assertNotNull(vm.problemText());
        vm.start("etc");
        assertEquals(Step.READ_ERROR, vm.step());
        assertNull(vm.getProgress().getValue());

        disk.failRead = false;
        vm.retry();
        assertEquals(Step.LOADING, vm.step());

        listThread.runAll();
        assertEquals(Step.CHOOSING, vm.step());
        assertNotNull(vm.tree());
        assertNull(vm.problemText());
    }

    @Test
    public void start_chosenFolder_copiesFilesIntoStorageAndReportsToastOutcome()
            throws Exception {
        File folder = tempFolder.newFolder("share-choose-folder");
        seedFolderHierarchy(folder);
        ManualExecutor copyThread = new ManualExecutor();
        ManualExecutor main = new ManualExecutor();
        LibraryRepository repo = newRepository(
                folder, new LibraryDisk(), DIRECT, copyThread, main);
        ShareViewModel vm = new ShareViewModel(
                repo,
                Arrays.asList(sourceOf("1주차.pdf", "week-1"), sourceOf("2주차.pdf", "week-2")),
                0,
                false);
        main.runAll();

        assertEquals(Step.CHOOSING, vm.step());
        assertEquals("파일 2개", vm.getFilesText().getValue());

        vm.start("folder1");
        assertEquals(Step.COPYING, vm.step());
        assertTrue(vm.isStarted());
        assertNotNull(vm.getProgress().getValue());
        assertFalse(vm.getProgress().getValue().cancelling());
        assertNull(vm.getOutcome().getValue());

        copyThread.runAll();
        // 화면 스레드가 완료 알림을 받기 전에는 복사 중 단계를 유지한다.
        assertEquals(Step.COPYING, vm.step());

        main.runAll();
        assertEquals(Step.DONE, vm.step());
        Outcome outcome = vm.getOutcome().getValue();
        assertNotNull(outcome);
        assertEquals("강의자료에 2개를 넣었습니다.", outcome.text());
        assertFalse(outcome.needsConfirm());

        List<LibraryNode> added = vm.tree().children("folder1");
        assertEquals(2, added.size());
        File copiedFirst = repo.fileOf(added.get(0));
        File copiedSecond = repo.fileOf(added.get(1));
        assertTrue(copiedFirst.exists());
        assertTrue(copiedSecond.exists());
        assertEquals("week-1", readText(copiedFirst));
        assertEquals("week-2", readText(copiedSecond));
    }

    @Test
    public void start_withExcludedFiles_requiresConfirmAndMentionsLeftOutCount() throws Exception {
        File folder = tempFolder.newFolder("share-left-out");
        LibraryRepository repo = newRepository(folder, new LibraryDisk());
        ShareViewModel vm = new ShareViewModel(
                repo, Collections.singletonList(sourceOf("a.pdf", "abc")), 3, false);

        vm.start("etc");

        assertEquals(Step.DONE, vm.step());
        Outcome outcome = vm.getOutcome().getValue();
        assertNotNull(outcome);
        assertTrue(outcome.needsConfirm());
        assertEquals("기타에 1개를 넣었습니다.\n\n한 번에 20개까지 넣을 수 있어 3개는 뺐습니다.",
                outcome.text());
    }

    @Test
    public void start_calledMultipleTimesDuringAndAfterCopy_importsOnlyOnce() throws Exception {
        File folder = tempFolder.newFolder("share-start-once");
        ManualExecutor copyThread = new ManualExecutor();
        LibraryRepository repo = newRepository(
                folder, new LibraryDisk(), DIRECT, copyThread, DIRECT);
        AtomicInteger openCount = new AtomicInteger();
        FileSource counted = countingSource("한번만.pdf", "once", openCount);
        ShareViewModel vm = new ShareViewModel(
                repo, Collections.singletonList(counted), 0, false);

        vm.start("etc");
        vm.start("etc");
        assertEquals(1, copyThread.pendingCount());

        copyThread.runAll();
        assertEquals(Step.DONE, vm.step());

        vm.start("etc");
        assertEquals(0, copyThread.pendingCount());
        assertEquals(1, openCount.get());
        assertEquals(1, vm.tree().children("etc").size());
    }

    @Test
    public void cancel_beforeCopyStarts_waitsForFinishAndAddsNothing() throws Exception {
        File folder = tempFolder.newFolder("share-cancel-before");
        ManualExecutor copyThread = new ManualExecutor();
        ManualExecutor main = new ManualExecutor();
        LibraryRepository repo = newRepository(
                folder, new LibraryDisk(), DIRECT, copyThread, main);
        AtomicInteger openCount = new AtomicInteger();
        ShareViewModel vm = new ShareViewModel(
                repo,
                Arrays.asList(
                        countingSource("a.pdf", "1", openCount),
                        countingSource("b.pdf", "2", openCount)),
                0,
                false);
        main.runAll();

        vm.start("etc");
        vm.cancel();

        assertEquals(Step.COPYING, vm.step());
        assertTrue(vm.getProgress().getValue().cancelling());
        assertNull(vm.getOutcome().getValue());

        copyThread.runAll();
        main.runAll();

        assertEquals(Step.DONE, vm.step());
        Outcome outcome = vm.getOutcome().getValue();
        assertNotNull(outcome);
        assertFalse(outcome.needsConfirm());
        assertEquals("넣기를 그만두었습니다. 2개 중 0개를 넣었습니다.", outcome.text());
        assertEquals(0, openCount.get());
        assertTrue(vm.tree().children("etc").isEmpty());
    }

    @Test
    public void cancel_midwayThroughCopy_keepsFirstStopsRemainingAndCleansTemp() throws Exception {
        File folder = tempFolder.newFolder("share-cancel-midway");
        ManualExecutor copyThread = new ManualExecutor();
        LibraryRepository repo = newRepository(
                folder, new LibraryDisk(), DIRECT, copyThread, DIRECT);
        AtomicReference<ShareViewModel> vmRef = new AtomicReference<>();
        AtomicBoolean thirdOpened = new AtomicBoolean();
        FileSource secondCancels = new FileSource() {
            @Override
            public String name() {
                return "둘째.pdf";
            }

            @Override
            public InputStream open() {
                vmRef.get().cancel();
                return new ByteArrayInputStream("two".getBytes(StandardCharsets.UTF_8));
            }
        };
        FileSource third = new FileSource() {
            @Override
            public String name() {
                return "셋째.pdf";
            }

            @Override
            public InputStream open() {
                thirdOpened.set(true);
                return new ByteArrayInputStream("three".getBytes(StandardCharsets.UTF_8));
            }
        };

        ShareViewModel vm = new ShareViewModel(
                repo,
                Arrays.asList(sourceOf("첫째.pdf", "one"), secondCancels, third),
                0,
                false);
        vmRef.set(vm);

        vm.start("etc");
        copyThread.runAll();

        assertEquals(Step.DONE, vm.step());
        Outcome outcome = vm.getOutcome().getValue();
        assertNotNull(outcome);
        assertFalse(outcome.needsConfirm());
        assertEquals("넣기를 그만두었습니다. 3개 중 1개를 넣었습니다.", outcome.text());
        assertFalse(thirdOpened.get());

        List<LibraryNode> files = vm.tree().children("etc");
        assertEquals(1, files.size());
        assertEquals("첫째.pdf", files.get(0).name());
        assertTrue(repo.fileOf(files.get(0)).exists());
        assertFolderEmpty(new File(folder, "tmp"));
    }

    @Test
    public void cancel_afterCopyAlreadyCompleted_preservesSuccessOutcome() throws Exception {
        File folder = tempFolder.newFolder("share-cancel-late");
        ManualExecutor copyThread = new ManualExecutor();
        ManualExecutor main = new ManualExecutor();
        LibraryRepository repo = newRepository(
                folder, new LibraryDisk(), DIRECT, copyThread, main);
        ShareViewModel vm = new ShareViewModel(
                repo, Collections.singletonList(sourceOf("끝.pdf", "done")), 0, false);
        main.runAll();

        vm.start("etc");
        copyThread.runAll();
        // 복사가 끝난 직후 화면 스레드에 결과가 닿기 전에 취소가 눌린 상황을 흉내 낸다.
        vm.cancel();
        main.runAll();

        assertEquals(Step.DONE, vm.step());
        Outcome outcome = vm.getOutcome().getValue();
        assertNotNull(outcome);
        assertFalse(outcome.needsConfirm());
        assertEquals("기타에 1개를 넣었습니다.", outcome.text());
        assertEquals(1, vm.tree().children("etc").size());
    }

    @Test
    public void start_partialFailureMidRead_savesOthersLeavesNoPartialTempAndNeedsConfirm()
            throws Exception {
        File folder = tempFolder.newFolder("share-partial-fail");
        LibraryRepository repo = newRepository(folder, new LibraryDisk());
        ShareViewModel vm = new ShareViewModel(
                repo,
                Arrays.asList(
                        sourceOf("하나.pdf", "one"),
                        failingMidReadSource("둘.pdf"),
                        sourceOf("셋.pdf", "three")),
                0,
                false);

        vm.start("etc");

        assertEquals(Step.DONE, vm.step());
        Outcome outcome = vm.getOutcome().getValue();
        assertNotNull(outcome);
        assertTrue(outcome.needsConfirm());
        assertTrue(outcome.text().contains("기타에 2개를 넣었습니다."));
        assertTrue(outcome.text().contains("3개 중 1개를 넣지 못했습니다."));

        List<LibraryNode> files = vm.tree().children("etc");
        assertEquals(2, files.size());
        assertEquals(2, fileCount(new File(folder, "blobs")));
        assertFolderEmpty(new File(folder, "tmp"));
    }

    @Test
    public void wasCut_showsCutWarningImmediatelyAndRefusesToReimport() throws Exception {
        File folder = tempFolder.newFolder("share-was-cut");
        LibraryRepository repo = newRepository(folder, new LibraryDisk());
        AtomicInteger openCount = new AtomicInteger();
        ShareViewModel vm = new ShareViewModel(
                repo,
                Collections.singletonList(countingSource("중복금지.pdf", "data", openCount)),
                0,
                true);

        assertEquals(Step.DONE, vm.step());
        assertTrue(vm.isStarted());
        Outcome outcome = vm.getOutcome().getValue();
        assertNotNull(outcome);
        assertEquals(LibraryText.SHARE_WAS_CUT, outcome.text());
        assertTrue(outcome.needsConfirm());

        vm.start("etc");
        assertNull(vm.getProgress().getValue());
        assertEquals(0, openCount.get());
        if (vm.tree() != null) assertTrue(vm.tree().children("etc").isEmpty());
    }

    @Test
    public void readName_loadsCleanedNameOnBackgroundExecutorAndKeepsFallbackOnNull()
            throws Exception {
        File folder = tempFolder.newFolder("share-read-name");
        LibraryRepository repo = newRepository(folder, new LibraryDisk());
        ManualExecutor nameBg = new ManualExecutor();
        ShareViewModel vm = new ShareViewModel(
                repo, Collections.singletonList(sourceOf("강의노트.pdf", "body")), 0, false);

        vm.readName(sourceOf("  강의\u202E노트.pdf  ", "body"), nameBg);
        assertEquals("파일 1개", vm.getFilesText().getValue());

        nameBg.runAll();
        assertEquals("강의노트.pdf", vm.getFilesText().getValue());

        ShareViewModel nullNameVm = new ShareViewModel(
                repo, Collections.singletonList(sourceOf(null, "body")), 0, false);
        nullNameVm.readName(sourceOf(null, "body"), nameBg);
        nameBg.runAll();
        assertEquals("파일 1개", nullNameVm.getFilesText().getValue());
    }

    @Test
    public void readName_whenNameThrowsIoOrRuntimeException_keepsFallbackAndStillImports()
            throws Exception {
        File folder = tempFolder.newFolder("share-name-exception");
        LibraryRepository repo = newRepository(folder, new LibraryDisk());
        ManualExecutor nameBg = new ManualExecutor();

        FileSource ioFailingName = new FileSource() {
            @Override
            public String name() throws IOException {
                throw new IOException("이름 읽기 실패");
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream(new byte[0]);
            }
        };
        FileSource runtimeFailingName = new FileSource() {
            @Override
            public String name() {
                throw new SecurityException("권한 거부");
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream(new byte[0]);
            }
        };

        ShareViewModel ioVm = new ShareViewModel(
                repo, Collections.singletonList(sourceOf("정상.pdf", "ok")), 0, false);
        ioVm.readName(ioFailingName, nameBg);
        nameBg.runAll();
        assertEquals("파일 1개", ioVm.getFilesText().getValue());

        ShareViewModel runtimeVm = new ShareViewModel(
                repo, Collections.singletonList(sourceOf("정상2.pdf", "ok2")), 0, false);
        runtimeVm.readName(runtimeFailingName, nameBg);
        nameBg.runAll();
        assertEquals("파일 1개", runtimeVm.getFilesText().getValue());

        ioVm.start("etc");
        assertEquals(Step.DONE, ioVm.step());
        assertEquals(1, ioVm.tree().children("etc").size());
    }

    @Test
    public void onCleared_cancelsPendingNameReadAndActiveCopy() throws Exception {
        File folder = tempFolder.newFolder("share-cleared");
        ManualExecutor copyThread = new ManualExecutor();
        ManualExecutor nameBg = new ManualExecutor();
        LibraryRepository repo = newRepository(
                folder, new LibraryDisk(), DIRECT, copyThread, DIRECT);
        AtomicBoolean nameCancelled = new AtomicBoolean();
        FileSource nameSource = new FileSource() {
            @Override
            public String name() {
                return "이름.pdf";
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream(new byte[0]);
            }

            @Override
            public void cancel() {
                nameCancelled.set(true);
            }
        };

        ShareViewModel vm = new ShareViewModel(
                repo, Collections.singletonList(sourceOf("파일.pdf", "data")), 0, false);
        vm.readName(nameSource, nameBg);
        vm.start("etc");

        vm.onCleared();

        assertTrue(nameCancelled.get());
        assertTrue(vm.getProgress().getValue().cancelling());

        copyThread.runAll();
        assertTrue(vm.tree().children("etc").isEmpty());
    }

    // ============================ 도우미 ============================

    private static LibraryRepository newRepository(File folder, LibraryDisk disk) {
        return newRepository(folder, disk, DIRECT, DIRECT, DIRECT);
    }

    private static LibraryRepository newRepository(File folder, LibraryDisk disk,
                                                   Executor listThread, Executor copyThread,
                                                   Executor main) {
        Supplier<String> ids = sequenceIds("id");
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> NOW);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        return new LibraryRepository(store, importer, NO_COURSES, listThread, copyThread, main,
                () -> NOW);
    }

    private static Supplier<String> sequenceIds(String prefix) {
        AtomicInteger seq = new AtomicInteger();
        return () -> prefix + "-" + seq.incrementAndGet();
    }

    private static void seedFolderHierarchy(File folder) throws IOException {
        String json = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1000},"
                + "{\"id\":\"term1\",\"kind\":\"TERM\",\"name\":\"2026년 2학기\",\"termId\":20,"
                + "\"addedAt\":1001},"
                + "{\"id\":\"course1\",\"parentId\":\"term1\",\"kind\":\"COURSE\","
                + "\"name\":\"자료구조\",\"lmsId\":101,\"addedAt\":1002},"
                + "{\"id\":\"folder1\",\"parentId\":\"course1\",\"kind\":\"FOLDER\","
                + "\"name\":\"강의자료\",\"addedAt\":1003}"
                + "]}";
        writeText(new File(folder, "library.json"), json);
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

    private static FileSource countingSource(String name, String text, AtomicInteger openCount) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                openCount.incrementAndGet();
                return new ByteArrayInputStream(bytes);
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
                            return 'a';
                        }
                        throw new IOException("중간 읽기 오류");
                    }
                };
            }
        };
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

    private static int fileCount(File folder) {
        if (!folder.exists()) return 0;
        File[] files = folder.listFiles();
        return files == null ? 0 : files.length;
    }

    private static final class ManualExecutor implements Executor {
        private final ArrayDeque<Runnable> queue = new ArrayDeque<>();

        @Override
        public void execute(Runnable command) {
            queue.addLast(command);
        }

        boolean runNext() {
            Runnable next = queue.pollFirst();
            if (next == null) return false;
            next.run();
            return true;
        }

        void runAll() {
            while (runNext()) {
                // 큐에 새로 쌓인 작업까지 모두 실행한다.
            }
        }

        int pendingCount() {
            return queue.size();
        }
    }

    private static final class ControllableDisk extends LibraryDisk {
        boolean failRead;

        @Override
        public byte[] read(File file) throws IOException {
            if (failRead) throw new IOException("읽기 실패");
            return super.read(file);
        }
    }
}
