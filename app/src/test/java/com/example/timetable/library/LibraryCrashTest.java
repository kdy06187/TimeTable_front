package com.example.timetable.library;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryState.Phase;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class LibraryCrashTest {

    private static final Executor DIRECT = Runnable::run;
    private static final LibraryRepository.SavedCourses NO_COURSES = cb -> cb.accept(null);
    private static final AtomicInteger NEXT_ID = new AtomicInteger();

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void crashDuringImportSingleFile_everyStep_keepsOldOrNewAndReportedFileRemains()
            throws Exception {
        int totalOps = measureImportSingleFile();
        assertTrue(totalOps > 0);

        for (int failAt = 1; failAt <= totalOps + 1; failAt++) {
            File folder = tempFolder.newFolder("import-one-" + failAt);
            seedWithOneFile(folder, "기존.pdf", bytesOf("existing-content"));

            CrashingDisk disk = new CrashingDisk(failAt);
            LibraryRepository repo = newRepository(folder, disk);
            repo.load();
            disk.arm();

            AtomicReference<ImportResult> finished = new AtomicReference<>();
            boolean crashed = false;
            try {
                repo.importFiles(
                        Collections.singletonList(sourceOf("새파일.pdf", bytesOf("new-content"))),
                        repo.state().getValue().tree().etc().id(),
                        new RecordingImportListener(finished));
            } catch (CrashError expected) {
                crashed = true;
            }
            assertEquals(failAt <= totalOps, crashed);

            LibraryStore freshStore = newStore(folder, new LibraryDisk());
            LibraryState reloaded = freshStore.load();
            assertEquals(Phase.READY, reloaded.phase());

            Map<String, byte[]> expectedContents = new HashMap<>();
            expectedContents.put("기존.pdf", bytesOf("existing-content"));
            expectedContents.put("새파일.pdf", bytesOf("new-content"));
            assertAllFilesIntactAndNoLeftovers(folder, freshStore, reloaded, expectedContents);

            List<LibraryNode> files = reloaded.tree().children(reloaded.tree().etc().id());
            assertTrue("목록은 1개 또는 2개여야 합니다 (failAt=" + failAt + ")",
                    files.size() == 1 || files.size() == 2);
            assertTrue(containsName(files, "기존.pdf"));
            if (finished.get() != null && finished.get().added() > 0) {
                assertTrue("넣었습니다를 알린 파일은 반드시 남아야 합니다 (failAt=" + failAt + ")",
                        containsName(files, "새파일.pdf"));
            }
            if (!crashed) {
                assertNotNull(finished.get());
                assertEquals(1, finished.get().added());
                assertTrue(containsName(files, "새파일.pdf"));
            }
        }
    }

    @Test
    public void crashDuringImportMultipleFiles_everyStep_reportedFilesAlwaysRemain()
            throws Exception {
        int totalOps = measureImportTwoFiles();
        assertTrue(totalOps > 0);

        for (int failAt = 1; failAt <= totalOps + 1; failAt++) {
            File folder = tempFolder.newFolder("import-two-" + failAt);
            seedWithOneFile(folder, "기존.pdf", bytesOf("old"));

            CrashingDisk disk = new CrashingDisk(failAt);
            LibraryRepository repo = newRepository(folder, disk);
            repo.load();
            disk.arm();

            AtomicReference<ImportResult> finished = new AtomicReference<>();
            boolean crashed = false;
            try {
                repo.importFiles(
                        Arrays.asList(
                                sourceOf("첫째.pdf", bytesOf("first-file")),
                                sourceOf("둘째.pdf", bytesOf("second-file"))),
                        repo.state().getValue().tree().etc().id(),
                        new RecordingImportListener(finished));
            } catch (CrashError expected) {
                crashed = true;
            }
            assertEquals(failAt <= totalOps, crashed);

            LibraryStore freshStore = newStore(folder, new LibraryDisk());
            LibraryState reloaded = freshStore.load();
            assertEquals(Phase.READY, reloaded.phase());

            Map<String, byte[]> expectedContents = new HashMap<>();
            expectedContents.put("기존.pdf", bytesOf("old"));
            expectedContents.put("첫째.pdf", bytesOf("first-file"));
            expectedContents.put("둘째.pdf", bytesOf("second-file"));
            assertAllFilesIntactAndNoLeftovers(folder, freshStore, reloaded, expectedContents);

            List<LibraryNode> files = reloaded.tree().children(reloaded.tree().etc().id());
            assertTrue(containsName(files, "기존.pdf"));
            assertTrue(files.size() >= 1 && files.size() <= 3);
            if (containsName(files, "둘째.pdf")) {
                assertTrue(containsName(files, "첫째.pdf"));
            }
            if (finished.get() != null) {
                assertEquals(2, finished.get().added());
                assertTrue(containsName(files, "첫째.pdf"));
                assertTrue(containsName(files, "둘째.pdf"));
            }
        }
    }

    @Test
    public void crashDuringRename_everyStep_keepsOldOrNewNameWithIntactContent()
            throws Exception {
        int totalOps = measureRename();
        assertTrue(totalOps > 0);

        for (int failAt = 1; failAt <= totalOps + 1; failAt++) {
            File folder = tempFolder.newFolder("rename-" + failAt);
            seedWithOneFile(folder, "원래.pdf", bytesOf("rename-body"));

            CrashingDisk disk = new CrashingDisk(failAt);
            LibraryRepository repo = newRepository(folder, disk);
            repo.load();
            String fileId = repo.state().getValue().tree()
                    .children(repo.state().getValue().tree().etc().id()).get(0).id();
            disk.arm();

            boolean crashed = false;
            try {
                repo.change(tree -> tree.rename(fileId, "바뀐이름"), assertNoFailure());
            } catch (CrashError expected) {
                crashed = true;
            }
            assertEquals(failAt <= totalOps, crashed);

            LibraryStore freshStore = newStore(folder, new LibraryDisk());
            LibraryState reloaded = freshStore.load();
            assertEquals(Phase.READY, reloaded.phase());

            Map<String, byte[]> expectedContents = new HashMap<>();
            expectedContents.put("원래.pdf", bytesOf("rename-body"));
            expectedContents.put("바뀐이름.pdf", bytesOf("rename-body"));
            assertAllFilesIntactAndNoLeftovers(folder, freshStore, reloaded, expectedContents);

            List<LibraryNode> files = reloaded.tree().children(reloaded.tree().etc().id());
            assertEquals(1, files.size());
            String name = files.get(0).name();
            assertTrue("이름은 옛 것 또는 새 것이어야 합니다: " + name,
                    "원래.pdf".equals(name) || "바뀐이름.pdf".equals(name));
            if (!crashed) {
                assertEquals("바뀐이름.pdf", name);
            }
        }
    }

    @Test
    public void crashDuringMove_everyStep_keepsOldOrNewFolderWithIntactContent()
            throws Exception {
        int totalOps = measureMove();
        assertTrue(totalOps > 0);

        for (int failAt = 1; failAt <= totalOps + 1; failAt++) {
            File folder = tempFolder.newFolder("move-" + failAt);
            String[] ids = seedForMove(folder);
            String folderA = ids[0];
            String folderB = ids[1];
            String fileId = ids[2];

            CrashingDisk disk = new CrashingDisk(failAt);
            LibraryRepository repo = newRepository(folder, disk);
            repo.load();
            disk.arm();

            boolean crashed = false;
            try {
                repo.change(tree -> tree.move(Collections.singleton(fileId), folderB),
                        assertNoFailure());
            } catch (CrashError expected) {
                crashed = true;
            }
            assertEquals(failAt <= totalOps, crashed);

            LibraryStore freshStore = newStore(folder, new LibraryDisk());
            LibraryState reloaded = freshStore.load();
            assertEquals(Phase.READY, reloaded.phase());

            Map<String, byte[]> expectedContents = new HashMap<>();
            expectedContents.put("이동.pdf", bytesOf("move-body"));
            assertAllFilesIntactAndNoLeftovers(folder, freshStore, reloaded, expectedContents);

            List<LibraryNode> inA = reloaded.tree().children(folderA);
            List<LibraryNode> inB = reloaded.tree().children(folderB);
            boolean inOld = inA.size() == 1 && inB.isEmpty();
            boolean inNew = inA.isEmpty() && inB.size() == 1;
            assertTrue("파일은 원래 폴더 또는 새 폴더 한 곳에만 있어야 합니다", inOld || inNew);
            if (!crashed) {
                assertTrue(inNew);
            }
        }
    }

    @Test
    public void crashDuringDelete_everyStep_keepsOldOrDeletedAndCleansOrphans()
            throws Exception {
        int totalOps = measureDelete();
        assertTrue(totalOps > 0);

        for (int failAt = 1; failAt <= totalOps + 1; failAt++) {
            File folder = tempFolder.newFolder("delete-" + failAt);
            seedWithTwoFiles(folder);

            CrashingDisk disk = new CrashingDisk(failAt);
            LibraryRepository repo = newRepository(folder, disk);
            repo.load();
            LibraryNode target = findByName(repo.state().getValue().tree(), "지울파일.pdf");
            disk.arm();

            boolean crashed = false;
            try {
                repo.change(tree -> tree.delete(Collections.singleton(target.id()), 1),
                        assertNoFailure());
            } catch (CrashError expected) {
                crashed = true;
            }
            assertEquals(failAt <= totalOps, crashed);

            LibraryStore freshStore = newStore(folder, new LibraryDisk());
            LibraryState reloaded = freshStore.load();
            assertEquals(Phase.READY, reloaded.phase());

            Map<String, byte[]> expectedContents = new HashMap<>();
            expectedContents.put("지울파일.pdf", bytesOf("to-delete"));
            expectedContents.put("남길파일.pdf", bytesOf("to-keep"));
            assertAllFilesIntactAndNoLeftovers(folder, freshStore, reloaded, expectedContents);

            List<LibraryNode> files = reloaded.tree().children(reloaded.tree().etc().id());
            assertTrue(containsName(files, "남길파일.pdf"));
            assertTrue(files.size() == 1 || files.size() == 2);
            if (!crashed) {
                assertEquals(1, files.size());
                assertFalse(containsName(files, "지울파일.pdf"));
            }
        }
    }

    @Test
    public void crashDuringDeleteFolderWithNestedFiles_everyStep_isAllOrNothing()
            throws Exception {
        int totalOps = measureDeleteFolder();
        assertTrue(totalOps > 0);

        for (int failAt = 1; failAt <= totalOps + 1; failAt++) {
            File folder = tempFolder.newFolder("delete-folder-" + failAt);
            String folderId = seedWithFolderAndOutsideFile(folder);

            CrashingDisk disk = new CrashingDisk(failAt);
            LibraryRepository repo = newRepository(folder, disk);
            repo.load();
            int count = repo.state().getValue().tree()
                    .countInside(Collections.singleton(folderId));
            disk.arm();

            boolean crashed = false;
            try {
                repo.change(tree -> tree.delete(Collections.singleton(folderId), count),
                        assertNoFailure());
            } catch (CrashError expected) {
                crashed = true;
            }
            assertEquals(failAt <= totalOps, crashed);

            LibraryStore freshStore = newStore(folder, new LibraryDisk());
            LibraryState reloaded = freshStore.load();
            assertEquals(Phase.READY, reloaded.phase());

            Map<String, byte[]> expectedContents = new HashMap<>();
            expectedContents.put("안1.pdf", bytesOf("inside-1"));
            expectedContents.put("안2.pdf", bytesOf("inside-2"));
            expectedContents.put("밖.pdf", bytesOf("outside"));
            assertAllFilesIntactAndNoLeftovers(folder, freshStore, reloaded, expectedContents);

            LibraryTree tree = reloaded.tree();
            assertNotNull(findByName(tree, "밖.pdf"));
            LibraryNode subFolder = tree.find(folderId);
            if (subFolder != null) {
                assertEquals(2, tree.children(folderId).size());
            } else {
                assertTrue(findByName(tree, "안1.pdf") == null
                        && findByName(tree, "안2.pdf") == null);
            }
        }
    }

    @Test
    public void crashDuringRecoverySave_everyStep_preservesBackupAndRecoversOnNextLoad()
            throws Exception {
        int totalOps = measureRecovery();
        assertTrue(totalOps > 0);

        for (int failAt = 1; failAt <= totalOps + 1; failAt++) {
            File folder = tempFolder.newFolder("recover-" + failAt);
            seedBrokenWithBackupAndOrphan(folder);

            CrashingDisk disk = new CrashingDisk(failAt);
            disk.arm();
            boolean crashed = false;
            try {
                newStore(folder, disk).load();
            } catch (CrashError expected) {
                crashed = true;
            }
            assertEquals(failAt <= totalOps, crashed);

            LibraryStore freshStore = newStore(folder, new LibraryDisk());
            LibraryState reloaded = freshStore.load();
            assertEquals(Phase.READY, reloaded.phase());

            Map<String, byte[]> expectedContents = new HashMap<>();
            expectedContents.put("백업파일.pdf", bytesOf("backup-body"));
            expectedContents.put("되찾은 파일.txt", bytesOf("orphan-body"));
            assertAllFilesIntactAndNoLeftovers(folder, freshStore, reloaded, expectedContents);
            assertNotNull(findByName(reloaded.tree(), "백업파일.pdf"));
            assertNotNull(findByName(reloaded.tree(), "되찾은 파일.txt"));
        }
    }

    // ============================ 작업 횟수 측정 ============================

    private int measureImportSingleFile() throws Exception {
        File folder = tempFolder.newFolder("measure-import-one");
        seedWithOneFile(folder, "기존.pdf", bytesOf("existing-content"));
        CrashingDisk disk = new CrashingDisk(Integer.MAX_VALUE);
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();
        disk.arm();
        repo.importFiles(
                Collections.singletonList(sourceOf("새파일.pdf", bytesOf("new-content"))),
                repo.state().getValue().tree().etc().id(),
                new RecordingImportListener(new AtomicReference<>()));
        return disk.count;
    }

    private int measureImportTwoFiles() throws Exception {
        File folder = tempFolder.newFolder("measure-import-two");
        seedWithOneFile(folder, "기존.pdf", bytesOf("old"));
        CrashingDisk disk = new CrashingDisk(Integer.MAX_VALUE);
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();
        disk.arm();
        repo.importFiles(
                Arrays.asList(
                        sourceOf("첫째.pdf", bytesOf("first-file")),
                        sourceOf("둘째.pdf", bytesOf("second-file"))),
                repo.state().getValue().tree().etc().id(),
                new RecordingImportListener(new AtomicReference<>()));
        return disk.count;
    }

    private int measureRename() throws Exception {
        File folder = tempFolder.newFolder("measure-rename");
        seedWithOneFile(folder, "원래.pdf", bytesOf("rename-body"));
        CrashingDisk disk = new CrashingDisk(Integer.MAX_VALUE);
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();
        String fileId = repo.state().getValue().tree()
                .children(repo.state().getValue().tree().etc().id()).get(0).id();
        disk.arm();
        repo.change(tree -> tree.rename(fileId, "바뀐이름"), assertNoFailure());
        return disk.count;
    }

    private int measureMove() throws Exception {
        File folder = tempFolder.newFolder("measure-move");
        String[] ids = seedForMove(folder);
        CrashingDisk disk = new CrashingDisk(Integer.MAX_VALUE);
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();
        disk.arm();
        repo.change(tree -> tree.move(Collections.singleton(ids[2]), ids[1]), assertNoFailure());
        return disk.count;
    }

    private int measureDelete() throws Exception {
        File folder = tempFolder.newFolder("measure-delete");
        seedWithTwoFiles(folder);
        CrashingDisk disk = new CrashingDisk(Integer.MAX_VALUE);
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();
        LibraryNode target = findByName(repo.state().getValue().tree(), "지울파일.pdf");
        disk.arm();
        repo.change(tree -> tree.delete(Collections.singleton(target.id()), 1), assertNoFailure());
        return disk.count;
    }

    private int measureDeleteFolder() throws Exception {
        File folder = tempFolder.newFolder("measure-delete-folder");
        String folderId = seedWithFolderAndOutsideFile(folder);
        CrashingDisk disk = new CrashingDisk(Integer.MAX_VALUE);
        LibraryRepository repo = newRepository(folder, disk);
        repo.load();
        int count = repo.state().getValue().tree().countInside(Collections.singleton(folderId));
        disk.arm();
        repo.change(tree -> tree.delete(Collections.singleton(folderId), count), assertNoFailure());
        return disk.count;
    }

    private int measureRecovery() throws Exception {
        File folder = tempFolder.newFolder("measure-recover");
        seedBrokenWithBackupAndOrphan(folder);
        CrashingDisk disk = new CrashingDisk(Integer.MAX_VALUE);
        disk.arm();
        newStore(folder, disk).load();
        return disk.count;
    }

    // ============================ 초기 상태 준비 ============================

    private void seedWithOneFile(File folder, String name, byte[] content) {
        LibraryRepository repo = newRepository(folder, new UnlimitedSpaceDisk());
        repo.load();
        repo.importFiles(
                Collections.singletonList(sourceOf(name, content)),
                repo.state().getValue().tree().etc().id(),
                new RecordingImportListener(new AtomicReference<>()));
    }

    private void seedWithTwoFiles(File folder) {
        LibraryRepository repo = newRepository(folder, new UnlimitedSpaceDisk());
        repo.load();
        repo.importFiles(
                Arrays.asList(
                        sourceOf("지울파일.pdf", bytesOf("to-delete")),
                        sourceOf("남길파일.pdf", bytesOf("to-keep"))),
                repo.state().getValue().tree().etc().id(),
                new RecordingImportListener(new AtomicReference<>()));
    }

    private String[] seedForMove(File folder) {
        LibraryRepository repo = newRepository(folder, new UnlimitedSpaceDisk());
        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();
        repo.change(tree -> tree.addFolder(etcId, "폴더A").addFolder(etcId, "폴더B"),
                assertNoFailure());
        List<LibraryNode> folders = repo.state().getValue().tree().children(etcId);
        String folderA = folders.get(0).id();
        String folderB = folders.get(1).id();
        repo.importFiles(
                Collections.singletonList(sourceOf("이동.pdf", bytesOf("move-body"))),
                folderA,
                new RecordingImportListener(new AtomicReference<>()));
        String fileId = repo.state().getValue().tree().children(folderA).get(0).id();
        return new String[]{folderA, folderB, fileId};
    }

    private String seedWithFolderAndOutsideFile(File folder) {
        LibraryRepository repo = newRepository(folder, new UnlimitedSpaceDisk());
        repo.load();
        String etcId = repo.state().getValue().tree().etc().id();
        repo.change(tree -> tree.addFolder(etcId, "하위폴더"), assertNoFailure());
        String folderId = repo.state().getValue().tree().children(etcId).get(0).id();
        repo.importFiles(
                Arrays.asList(
                        sourceOf("안1.pdf", bytesOf("inside-1")),
                        sourceOf("안2.pdf", bytesOf("inside-2"))),
                folderId,
                new RecordingImportListener(new AtomicReference<>()));
        repo.importFiles(
                Collections.singletonList(sourceOf("밖.pdf", bytesOf("outside"))),
                etcId,
                new RecordingImportListener(new AtomicReference<>()));
        return folderId;
    }

    private void seedBrokenWithBackupAndOrphan(File folder) throws IOException {
        seedWithOneFile(folder, "백업파일.pdf", bytesOf("backup-body"));
        byte[] validList = readBytes(new File(folder, "library.json"));
        writeBytes(new File(folder, "library.json.bak"), validList);
        writeBytes(new File(folder, "library.json"), bytesOf("{corrupted"));
        writeBytes(new File(new File(folder, "blobs"), "orphan1.txt"), bytesOf("orphan-body"));
    }

    // ============================ 검증 도우미 ============================

    private static void assertAllFilesIntactAndNoLeftovers(File folder, LibraryStore store,
                                                           LibraryState state,
                                                           Map<String, byte[]> expectedContents)
            throws IOException {
        LibraryTree tree = state.tree();
        Set<String> listedBlobs = new HashSet<>();
        for (LibraryNode node : tree.nodes()) {
            if (!node.isFile()) continue;
            assertFalse("파일이 손상되지 않아야 합니다: " + node.name(), state.isDamaged(node));
            File blobFile = store.fileOf(node);
            assertNotNull(blobFile);
            assertTrue(blobFile.exists());
            listedBlobs.add(node.blob());
            byte[] expected = expectedContents.get(node.name());
            assertNotNull("예상 목록에 없는 파일: " + node.name(), expected);
            assertArrayEquals(expected, readBytes(blobFile));
        }

        File tmpDir = new File(folder, LibraryStore.TEMP_FOLDER);
        if (tmpDir.exists()) {
            File[] tmpFiles = tmpDir.listFiles();
            assertTrue(tmpFiles == null || tmpFiles.length == 0);
        }

        File blobsDir = new File(folder, LibraryStore.BLOB_FOLDER);
        Set<String> diskBlobs = new HashSet<>();
        if (blobsDir.exists()) {
            File[] files = blobsDir.listFiles();
            if (files != null) {
                for (File f : files) diskBlobs.add(f.getName());
            }
        }
        assertEquals(listedBlobs, diskBlobs);
    }

    private static boolean containsName(List<LibraryNode> nodes, String name) {
        for (LibraryNode node : nodes) {
            if (name.equals(node.name())) return true;
        }
        return false;
    }

    private static LibraryNode findByName(LibraryTree tree, String name) {
        for (LibraryNode node : tree.nodes()) {
            if (name.equals(node.name())) return node;
        }
        return null;
    }

    private static LibraryRepository newRepository(File folder, LibraryDisk disk) {
        Supplier<String> ids = sequenceIds("n");
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> 1_000L);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        return new LibraryRepository(store, importer, NO_COURSES, DIRECT, DIRECT, DIRECT,
                () -> 1_000L);
    }

    private static LibraryStore newStore(File folder, LibraryDisk disk) {
        return new LibraryStore(folder, disk, sequenceIds("r"), () -> 2_000L);
    }

    private static Supplier<String> sequenceIds(String prefix) {
        return () -> prefix + "-" + NEXT_ID.incrementAndGet();
    }

    private static LibraryRepository.ResultCallback assertNoFailure() {
        return new LibraryRepository.ResultCallback() {
            @Override
            public void onSuccess() {
            }

            @Override
            public void onFailure(Reason reason) {
                fail("예상하지 못한 실패: " + reason);
            }
        };
    }

    private static FileSource sourceOf(String name, byte[] content) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream(content);
            }
        };
    }

    private static byte[] bytesOf(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static void writeBytes(File file, byte[] bytes) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("폴더를 만들지 못했습니다");
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
    }

    private static byte[] readBytes(File file) throws IOException {
        byte[] data = new byte[(int) file.length()];
        try (FileInputStream in = new FileInputStream(file)) {
            int offset = 0;
            while (offset < data.length) {
                int count = in.read(data, offset, data.length - offset);
                if (count < 0) break;
                offset += count;
            }
        }
        return data;
    }

    private static final class RecordingImportListener implements LibraryRepository.ImportListener {
        private final AtomicReference<ImportResult> finished;

        RecordingImportListener(AtomicReference<ImportResult> finished) {
            this.finished = finished;
        }

        @Override
        public void onProgress(int number, int total) {
        }

        @Override
        public void onFinished(ImportResult result) {
            finished.set(result);
        }
    }

    private static final class CrashError extends Error {
    }

    private static class UnlimitedSpaceDisk extends LibraryDisk {
        @Override
        public long freeSpace(File folder) throws IOException {
            super.freeSpace(folder);
            return FileImporter.KEEP_FREE_BYTES + 1024L * 1024 * 1024;
        }
    }

    // 정리 코드(IOException·RuntimeException)를 타지 않도록 Error를 던져 강제 종료를 흉내 낸다.
    private static final class CrashingDisk extends UnlimitedSpaceDisk {
        private final int failAt;
        private boolean armed;
        int count;

        CrashingDisk(int failAt) {
            this.failAt = failAt;
        }

        void arm() {
            armed = true;
            count = 0;
        }

        private void hit() {
            if (!armed) return;
            count++;
            if (count == failAt) throw new CrashError();
        }

        @Override
        public FileOutputStream create(File file) throws IOException {
            hit();
            return super.create(file);
        }

        @Override
        public void sync(FileOutputStream out) throws IOException {
            hit();
            super.sync(out);
            hit();
        }

        @Override
        public boolean rename(File source, File target) throws IOException {
            hit();
            boolean result = super.rename(source, target);
            hit();
            return result;
        }

        @Override
        public boolean delete(File file) {
            hit();
            boolean result = super.delete(file);
            hit();
            return result;
        }
    }
}
