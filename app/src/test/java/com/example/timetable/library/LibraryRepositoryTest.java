package com.example.timetable.library;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryState.Phase;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class LibraryRepositoryTest {

    private static final Executor DIRECT = Runnable::run;
    private static final LibraryRepository.SavedCourses NO_COURSES = cb -> cb.accept(null);

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void change_whenSaveFails_keepsStateTreeUnchangedAndReportsSaveFailed()
            throws Exception {
        File folder = tempFolder.newFolder("repo-save-fail");
        ControllableDisk disk = new ControllableDisk();
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();

        String etcId = repo.state().getValue().tree().etc().id();
        RecordingCallback addOk = new RecordingCallback();
        repo.change(tree -> tree.addFolder(etcId, "원래폴더"), addOk);
        assertTrue(addOk.succeeded);

        LibraryTree before = repo.state().getValue().tree();
        String folderId = before.children(etcId).get(0).id();

        disk.failSave = true;

        RecordingCallback addFail = new RecordingCallback();
        repo.change(tree -> tree.addFolder(etcId, "새폴더"), addFail);
        assertEquals(Reason.SAVE_FAILED, addFail.failure);
        assertSame(before, repo.state().getValue().tree());

        RecordingCallback renameFail = new RecordingCallback();
        repo.change(tree -> tree.rename(folderId, "바뀐폴더"), renameFail);
        assertEquals(Reason.SAVE_FAILED, renameFail.failure);
        assertSame(before, repo.state().getValue().tree());
        assertEquals("원래폴더", repo.state().getValue().tree().find(folderId).name());
    }

    @Test
    public void change_beforeLoadOrAfterReadError_reportsNotReadyAndKeepsNullTree()
            throws Exception {
        File folder = tempFolder.newFolder("repo-not-ready");
        writeText(new File(folder, "library.json"), "{\"version\":1,\"nodes\":[]}");
        ControllableDisk disk = new ControllableDisk();
        disk.failRead = true;

        LibraryRepository repo = newRepository(folder, disk);
        RecordingCallback beforeLoad = new RecordingCallback();
        repo.change(tree -> tree.addFolder(tree.etc().id(), "A"), beforeLoad);
        assertEquals(Reason.NOT_READY, beforeLoad.failure);
        assertNull(repo.state().getValue().tree());

        repo.load();
        assertEquals(Phase.READ_ERROR, repo.state().getValue().phase());

        RecordingCallback afterError = new RecordingCallback();
        repo.change(tree -> tree.addFolder(tree.etc().id(), "B"), afterError);
        assertEquals(Reason.NOT_READY, afterError.failure);
        assertNull(repo.state().getValue().tree());
    }

    @Test
    public void change_ruleViolation_reportsReasonWithoutWritingToDisk() throws Exception {
        File folder = tempFolder.newFolder("repo-rule");
        ControllableDisk disk = new ControllableDisk();
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();
        repo.change(tree -> tree.addFolder(etcId, "폴더1"), new RecordingCallback());
        LibraryTree before = repo.state().getValue().tree();
        String folderId = before.children(etcId).get(0).id();
        int writesBefore = disk.writeCount;

        RecordingCallback renameEtc = new RecordingCallback();
        repo.change(tree -> tree.rename(etcId, "다른이름"), renameEtc);
        assertEquals(Reason.FIXED_FOLDER, renameEtc.failure);

        RecordingCallback wrongCount = new RecordingCallback();
        repo.change(tree -> tree.delete(Collections.singleton(folderId), 99), wrongCount);
        assertEquals(Reason.COUNT_CHANGED, wrongCount.failure);

        RecordingCallback intoSelf = new RecordingCallback();
        repo.change(tree -> tree.move(Collections.singleton(folderId), folderId), intoSelf);
        assertEquals(Reason.INTO_ITSELF, intoSelf.failure);

        assertSame(before, repo.state().getValue().tree());
        assertEquals(writesBefore, disk.writeCount);
    }

    @Test
    public void importFiles_oneOfThreeFailsWithIoException_addsOtherTwoAndReportsCounts()
            throws Exception {
        File folder = tempFolder.newFolder("repo-partial-io");
        ControllableDisk disk = new ControllableDisk();
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();

        RecordingImportListener listener = new RecordingImportListener();
        repo.importFiles(
                Arrays.asList(
                        sourceOf("하나.pdf", "one"),
                        failingIoSource("둘.pdf"),
                        sourceOf("셋.pdf", "three")),
                etcId,
                listener);

        ImportResult result = listener.result;
        assertNotNull(result);
        assertEquals(3, result.total());
        assertEquals(2, result.added());
        assertFalse(result.cancelled());
        assertEquals(Reason.READ_FAILED, result.failure());
        assertEquals("기타", result.folderName());
        assertFalse(result.folderWasGone());
        assertEquals(Arrays.asList("1/3", "2/3", "3/3"), listener.progress);

        List<LibraryNode> files = repo.state().getValue().tree().children(etcId);
        assertEquals(2, files.size());
        assertEquals("셋.pdf", files.get(0).name());
        assertEquals("하나.pdf", files.get(1).name());
        assertTrue(repo.fileOf(files.get(0)).exists());
        assertTrue(repo.fileOf(files.get(1)).exists());
        assertFalse(new File(folder, "import.json").exists());
    }

    @Test
    public void importFiles_oneOfThreeFailsWithRuntimeException_addsOtherTwoAndReportsCounts()
            throws Exception {
        File folder = tempFolder.newFolder("repo-partial-rt");
        LibraryRepository repo = newRepository(folder, new ControllableDisk());
        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();

        RecordingImportListener listener = new RecordingImportListener();
        repo.importFiles(
                Arrays.asList(
                        sourceOf("a.pdf", "a"),
                        failingRuntimeSource("b.pdf"),
                        sourceOf("c.pdf", "c")),
                etcId,
                listener);

        assertEquals(3, listener.result.total());
        assertEquals(2, listener.result.added());
        assertEquals(Reason.READ_FAILED, listener.result.failure());
        assertEquals(2, repo.state().getValue().tree().children(etcId).size());
    }

    @Test
    public void importFiles_allFailOrNotLoaded_reportsZeroAddedAndNullFolderName()
            throws Exception {
        File folder = tempFolder.newFolder("repo-all-fail");
        LibraryRepository repo = newRepository(folder, new ControllableDisk());

        RecordingImportListener beforeLoad = new RecordingImportListener();
        repo.importFiles(Collections.singletonList(sourceOf("a.pdf", "a")), "etc", beforeLoad);
        assertEquals(1, beforeLoad.result.total());
        assertEquals(0, beforeLoad.result.added());
        assertEquals(Reason.NOT_READY, beforeLoad.result.failure());
        assertNull(beforeLoad.result.folderName());

        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();
        RecordingImportListener allFail = new RecordingImportListener();
        repo.importFiles(
                Arrays.asList(failingIoSource("x.pdf"), failingRuntimeSource("y.pdf")),
                etcId,
                allFail);

        assertEquals(2, allFail.result.total());
        assertEquals(0, allFail.result.added());
        assertEquals(Reason.READ_FAILED, allFail.result.failure());
        assertNull(allFail.result.folderName());
        assertTrue(repo.state().getValue().tree().children(etcId).isEmpty());
    }

    @Test
    public void importFiles_whenListSaveFails_deletesCopiedBlobAndReportsSaveFailed()
            throws Exception {
        File folder = tempFolder.newFolder("repo-import-save-fail");
        ControllableDisk disk = new ControllableDisk();
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();
        disk.failSave = true;

        RecordingImportListener listener = new RecordingImportListener();
        repo.importFiles(Collections.singletonList(sourceOf("실패.pdf", "data")), etcId, listener);

        assertEquals(1, listener.result.total());
        assertEquals(0, listener.result.added());
        assertEquals(Reason.SAVE_FAILED, listener.result.failure());
        assertTrue(repo.state().getValue().tree().children(etcId).isEmpty());
        assertFolderEmpty(new File(folder, "blobs"));
        assertFolderEmpty(new File(folder, "tmp"));
    }

    @Test
    public void importFiles_folderDeletedDuringImport_putsFileInEtcAndMarksFolderGone()
            throws Exception {
        File folder = tempFolder.newFolder("repo-folder-gone");
        LibraryRepository repo = newRepository(folder, new ControllableDisk());
        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();
        repo.change(tree -> tree.addFolder(etcId, "임시폴더"), new RecordingCallback());
        String targetFolderId = repo.state().getValue().tree().children(etcId).get(0).id();

        // 복사 도중에 대상 폴더가 지워지는 상황을 흉내 낸다.
        FileSource sourceDeletingTarget = new FileSource() {
            @Override
            public String name() {
                return "보고서.pdf";
            }

            @Override
            public InputStream open() {
                repo.change(tree -> tree.delete(Collections.singleton(targetFolderId), 1),
                        new RecordingCallback());
                return new ByteArrayInputStream("body".getBytes(StandardCharsets.UTF_8));
            }
        };

        RecordingImportListener listener = new RecordingImportListener();
        repo.importFiles(Collections.singletonList(sourceDeletingTarget), targetFolderId, listener);

        assertEquals(1, listener.result.added());
        assertNull(listener.result.failure());
        assertTrue(listener.result.folderWasGone());
        assertEquals("기타", listener.result.folderName());
        assertNull(repo.state().getValue().tree().find(targetFolderId));
        List<LibraryNode> etcChildren = repo.state().getValue().tree().children(etcId);
        assertEquals(1, etcChildren.size());
        assertEquals("보고서.pdf", etcChildren.get(0).name());
        assertTrue(repo.fileOf(etcChildren.get(0)).exists());
    }

    @Test
    public void importFiles_invalidOrNonHoldingFolder_fallsBackToEtc() throws Exception {
        File folder = tempFolder.newFolder("repo-invalid-target");
        String json = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1},"
                + "{\"id\":\"term1\",\"kind\":\"TERM\",\"name\":\"2026년 2학기\",\"termId\":10,"
                + "\"addedAt\":2}"
                + "]}";
        writeText(new File(folder, "library.json"), json);

        LibraryRepository repo = newRepository(folder, new ControllableDisk());
        repo.load();

        RecordingImportListener listener = new RecordingImportListener();
        repo.importFiles(Collections.singletonList(sourceOf("문서.pdf", "abc")), "term1", listener);

        assertEquals(1, listener.result.added());
        assertTrue(listener.result.folderWasGone());
        assertEquals("기타", listener.result.folderName());
        assertEquals(1, repo.state().getValue().tree().children("etc").size());
        assertTrue(repo.state().getValue().tree().children("term1").isEmpty());
    }

    @Test
    public void importFiles_cancelledMidway_keepsFirstFileAndStopsRemaining() throws Exception {
        File folder = tempFolder.newFolder("repo-cancel");
        List<Runnable> pendingCopy = new ArrayList<>();
        LibraryRepository repo = newRepository(folder, new ControllableDisk(),
                DIRECT, pendingCopy::add, DIRECT);
        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();

        AtomicReference<ImportJob> jobRef = new AtomicReference<>();
        AtomicBoolean thirdOpened = new AtomicBoolean();
        FileSource secondCancels = new FileSource() {
            @Override
            public String name() {
                return "둘째.pdf";
            }

            @Override
            public InputStream open() {
                jobRef.get().cancel();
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

        RecordingImportListener listener = new RecordingImportListener();
        // copyThread를 한 번 미루어 취소할 작업 참조를 먼저 채운다.
        ImportJob job = repo.importFiles(
                Arrays.asList(sourceOf("첫째.pdf", "one"), secondCancels, third),
                etcId,
                listener);
        jobRef.set(job);
        for (Runnable task : pendingCopy) task.run();

        assertEquals(3, listener.result.total());
        assertEquals(1, listener.result.added());
        assertTrue(listener.result.cancelled());
        assertNull(listener.result.failure());
        assertFalse(thirdOpened.get());
        List<LibraryNode> files = repo.state().getValue().tree().children(etcId);
        assertEquals(1, files.size());
        assertEquals("첫째.pdf", files.get(0).name());
        assertTrue(repo.fileOf(files.get(0)).exists());
    }

    @Test
    public void load_afterReadError_retrySucceedsAndSubsequentLoadDoesNotReread()
            throws Exception {
        File folder = tempFolder.newFolder("repo-retry");
        LibraryStore seed = new LibraryStore(folder, new LibraryDisk(), sequenceIds("s"),
                () -> 1000L);
        seed.save(LibraryTree.empty(sequenceIds("s"), () -> 1000L)
                .addFolder(LibraryTree.ETC_ID, "보관함"));

        ControllableDisk disk = new ControllableDisk();
        disk.failRead = true;
        LibraryRepository repo = newRepository(folder, disk);

        repo.load();
        assertEquals(Phase.READ_ERROR, repo.state().getValue().phase());
        assertNull(repo.state().getValue().tree());

        disk.failRead = false;
        repo.load();
        assertEquals(Phase.READY, repo.state().getValue().phase());
        assertEquals(1, repo.state().getValue().tree()
                .children(repo.state().getValue().tree().etc().id()).size());

        int readsAfterReady = disk.readCount;
        repo.load();
        assertEquals(readsAfterReady, disk.readCount);
    }

    @Test
    public void delete_whenSaveSucceeds_removesNodeAndDeletesBlobFiles() throws Exception {
        File folder = tempFolder.newFolder("repo-delete-ok");
        LibraryRepository repo = newRepository(folder, new ControllableDisk());
        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();

        repo.importFiles(Collections.singletonList(sourceOf("단일.pdf", "one")), etcId,
                new RecordingImportListener());
        LibraryNode singleFile = repo.state().getValue().tree().children(etcId).get(0);
        File singleBlob = repo.fileOf(singleFile);
        assertTrue(singleBlob.exists());

        RecordingCallback deleteSingle = new RecordingCallback();
        repo.change(tree -> tree.delete(Collections.singleton(singleFile.id()), 1), deleteSingle);
        assertTrue(deleteSingle.succeeded);
        assertNull(repo.state().getValue().tree().find(singleFile.id()));
        assertFalse(singleBlob.exists());

        // 폴더를 지우면 안에 든 파일의 디스크 내용도 함께 지워진다.
        repo.change(tree -> tree.addFolder(etcId, "묶음"), new RecordingCallback());
        String subFolderId = repo.state().getValue().tree().children(etcId).get(0).id();
        repo.importFiles(
                Arrays.asList(sourceOf("안1.pdf", "1"), sourceOf("안2.pdf", "2")),
                subFolderId,
                new RecordingImportListener());
        List<LibraryNode> nested = repo.state().getValue().tree().children(subFolderId);
        File blob1 = repo.fileOf(nested.get(0));
        File blob2 = repo.fileOf(nested.get(1));
        assertTrue(blob1.exists());
        assertTrue(blob2.exists());

        RecordingCallback deleteFolder = new RecordingCallback();
        repo.change(tree -> tree.delete(Collections.singleton(subFolderId), 3), deleteFolder);
        assertTrue(deleteFolder.succeeded);
        assertNull(repo.state().getValue().tree().find(subFolderId));
        assertFalse(blob1.exists());
        assertFalse(blob2.exists());
    }

    @Test
    public void delete_whenListSaveFails_keepsNodeAndDoesNotDeleteBlobFile() throws Exception {
        File folder = tempFolder.newFolder("repo-delete-fail");
        ControllableDisk disk = new ControllableDisk();
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();

        repo.importFiles(Collections.singletonList(sourceOf("중요.pdf", "important")), etcId,
                new RecordingImportListener());
        LibraryNode file = repo.state().getValue().tree().children(etcId).get(0);
        File blob = repo.fileOf(file);
        assertTrue(blob.exists());
        LibraryTree before = repo.state().getValue().tree();

        disk.failSave = true;
        RecordingCallback deleteCallback = new RecordingCallback();
        repo.change(tree -> tree.delete(Collections.singleton(file.id()), 1), deleteCallback);

        assertEquals(Reason.SAVE_FAILED, deleteCallback.failure);
        assertSame(before, repo.state().getValue().tree());
        assertNotNull(repo.state().getValue().tree().find(file.id()));
        assertTrue(blob.exists());
        assertEquals(9L, blob.length());
    }

    // ============================ 도우미 ============================

    private static LibraryRepository newRepository(File folder, LibraryDisk disk) {
        return newRepository(folder, disk, DIRECT, DIRECT, DIRECT);
    }

    private static LibraryRepository newRepository(File folder, LibraryDisk disk,
                                                   Executor listThread, Executor copyThread,
                                                   Executor main) {
        Supplier<String> ids = sequenceIds("id");
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> 1_000L);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        return new LibraryRepository(store, importer, NO_COURSES, listThread, copyThread, main,
                () -> 1_000L);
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

    private static FileSource failingIoSource(String name) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() throws IOException {
                throw new IOException("열기 실패");
            }
        };
    }

    private static FileSource failingRuntimeSource(String name) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                throw new SecurityException("권한 없음");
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

    private static void assertFolderEmpty(File folder) {
        if (!folder.exists()) return;
        File[] files = folder.listFiles();
        assertTrue(files == null || files.length == 0);
    }

    private static final class RecordingCallback implements LibraryRepository.ResultCallback {
        boolean succeeded;
        Reason failure;

        @Override
        public void onSuccess() {
            succeeded = true;
        }

        @Override
        public void onFailure(Reason reason) {
            failure = reason;
        }
    }

    private static final class RecordingImportListener implements LibraryRepository.ImportListener {
        final List<String> progress = new ArrayList<>();
        ImportResult result;

        @Override
        public void onProgress(int number, int total) {
            progress.add(number + "/" + total);
        }

        @Override
        public void onFinished(ImportResult result) {
            this.result = result;
        }
    }

    private static final class ControllableDisk extends LibraryDisk {
        boolean failRead;
        boolean failSave;
        int readCount;
        int writeCount;

        @Override
        public byte[] read(File file) throws IOException {
            readCount++;
            if (failRead) throw new IOException("읽기 오류");
            return super.read(file);
        }

        @Override
        public void write(File file, byte[] content) throws IOException {
            writeCount++;
            if (failSave && file.getName().startsWith("library.json")) {
                throw new IOException("목록 저장 오류");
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
