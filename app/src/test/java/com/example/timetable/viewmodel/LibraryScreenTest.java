package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.SavedStateHandle;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.LibraryDisk;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryState;
import com.example.timetable.library.LibraryState.Phase;
import com.example.timetable.library.LibraryStore;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LibraryScreenTest {

    private static final Executor DIRECT = Runnable::run;
    private static final LibraryRepository.SavedCourses NO_COURSES = cb -> cb.accept(null);
    private static final long NOW = 1_760_000_000_000L;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void screen_loadingState_showsProgressAndHidesListRetryAndAddFolder() {
        LibraryScreen screen = LibraryScreen.of(LibraryState.LOADING, null, NOW);

        assertEquals(LibraryScreen.TITLE, screen.title());
        assertTrue(screen.path().isEmpty());
        assertTrue(screen.progressVisible());
        assertFalse(screen.listVisible());
        assertFalse(screen.retryVisible());
        assertNull(screen.centerMessage());
        assertFalse(screen.canAddFolder());
        assertTrue(screen.lines().isEmpty());
    }

    @Test
    public void screen_emptyFolder_showsEmptyMessageWithoutCountOrRootNote() throws Exception {
        File folder = tempFolder.newFolder("screen-empty");
        LibraryViewModel vm = newViewModel(folder, new LibraryDisk());
        String etcId = vm.tree().etc().id();

        vm.openFolder(etcId);
        LibraryScreen screen = vm.screen();

        assertEquals("기타", screen.title());
        assertEquals(1, screen.path().size());
        assertTrue(screen.listVisible());
        assertFalse(screen.progressVisible());
        assertFalse(screen.retryVisible());
        assertNull(screen.centerMessage());
        assertEquals(1, screen.lines().size());
        assertEquals(LibraryLine.Type.EMPTY, screen.lines().get(0).type());
        assertEquals("폴더가 비어 있습니다", screen.lines().get(0).text());
    }

    @Test
    public void screen_rootScreen_showsTitleCountNodesAndPhoneOnlyNote() throws Exception {
        File folder = tempFolder.newFolder("screen-root");
        seedFullHierarchy(folder);
        LibraryViewModel vm = newViewModel(folder, new LibraryDisk());

        LibraryScreen screen = vm.screen();

        assertEquals(LibraryScreen.TITLE, screen.title());
        assertTrue(screen.path().isEmpty());
        assertTrue(screen.listVisible());
        assertFalse(screen.canAddFolder());
        assertEquals(LibraryLine.Type.COUNT, screen.lines().get(0).type());
        assertEquals("2개", screen.lines().get(0).text());
        LibraryLine last = screen.lines().get(screen.lines().size() - 1);
        assertEquals(LibraryLine.Type.NOTE, last.type());
        assertTrue(last.text().contains("앱을 지우면"));
    }

    @Test
    public void screen_readError_showsErrorAndRetryDistinctFromEmptyFolderAndRetryRecovers()
            throws Exception {
        File folder = tempFolder.newFolder("screen-read-err");
        seedFullHierarchy(folder);
        ControllableDisk disk = new ControllableDisk();
        disk.failRead = true;

        LibraryViewModel vm = newViewModel(folder, disk);
        LibraryScreen errorScreen = vm.screen();

        assertEquals(Phase.READ_ERROR, vm.getState().getValue().phase());
        assertFalse(errorScreen.listVisible());
        assertFalse(errorScreen.progressVisible());
        assertTrue(errorScreen.retryVisible());
        assertNotNull(errorScreen.centerMessage());
        assertFalse(errorScreen.canAddFolder());
        assertTrue(errorScreen.lines().isEmpty());

        disk.failRead = false;
        vm.retry();
        LibraryScreen recovered = vm.screen();
        assertEquals(Phase.READY, vm.getState().getValue().phase());
        assertTrue(recovered.listVisible());
        assertFalse(recovered.retryVisible());
        assertNull(recovered.centerMessage());
    }

    @Test
    public void screen_newerVersion_showsUpdateMessageWithoutRetryOrList() throws Exception {
        File folder = tempFolder.newFolder("screen-newer");
        writeText(new File(folder, "library.json"), "{\"version\":2,\"nodes\":[]}");
        LibraryViewModel vm = newViewModel(folder, new LibraryDisk());

        LibraryScreen screen = vm.screen();

        assertEquals(Phase.NEWER_VERSION, vm.getState().getValue().phase());
        assertFalse(screen.listVisible());
        assertFalse(screen.progressVisible());
        assertFalse(screen.retryVisible());
        assertNotNull(screen.centerMessage());
        assertTrue(screen.centerMessage().contains("앱을 새 버전으로 바꿔 주세요"));
        assertFalse(screen.canAddFolder());
        assertTrue(screen.lines().isEmpty());
    }

    @Test
    public void screen_afterRecovery_showsReportLineAndDismissRemovesIt() throws Exception {
        File folder = tempFolder.newFolder("screen-recover");
        writeText(new File(folder, "library.json"), "{broken");
        writeText(new File(new File(folder, "blobs"), "lost1.pdf"), "recovered-bytes");

        LibraryViewModel vm = newViewModel(folder, new LibraryDisk());
        LibraryScreen beforeDismiss = vm.screen();

        assertTrue(beforeDismiss.listVisible());
        assertEquals(LibraryLine.Type.REPORT, beforeDismiss.lines().get(0).type());
        assertTrue(beforeDismiss.lines().get(0).text().contains("되찾"));

        vm.dismissReport();
        LibraryScreen afterDismiss = vm.screen();
        for (LibraryLine line : afterDismiss.lines()) {
            assertFalse(line.type() == LibraryLine.Type.REPORT);
        }
    }

    @Test
    public void screen_afterCutImport_showsReportLineWithCounts() throws Exception {
        File folder = tempFolder.newFolder("screen-cut-import");
        writeText(new File(folder, "import.json"), "{\"total\":5,\"done\":2}");

        LibraryViewModel vm = newViewModel(folder, new LibraryDisk());
        LibraryScreen screen = vm.screen();

        assertEquals(LibraryLine.Type.REPORT, screen.lines().get(0).type());
        assertTrue(screen.lines().get(0).text().contains("5"));
        assertTrue(screen.lines().get(0).text().contains("2"));
    }

    @Test
    public void screen_canAddFolder_trueOnlyInHoldingFoldersAndFalseElsewhere() throws Exception {
        File folder = tempFolder.newFolder("screen-add-btn");
        seedFullHierarchy(folder);
        LibraryViewModel vm = newViewModel(folder, new LibraryDisk());
        LibraryState ready = vm.getState().getValue();

        // 첫 화면과 학기 폴더에서는 새 폴더 단추가 보이지 않는다.
        assertFalse(LibraryScreen.of(ready, null, NOW).canAddFolder());
        assertFalse(LibraryScreen.of(ready, "term1", NOW).canAddFolder());

        // 과목, 기타, 사용자 폴더에서는 새 폴더 단추가 보인다.
        assertTrue(LibraryScreen.of(ready, "course1", NOW).canAddFolder());
        assertTrue(LibraryScreen.of(ready, "etc", NOW).canAddFolder());
        assertTrue(LibraryScreen.of(ready, "folder1", NOW).canAddFolder());

        // 없는 폴더는 첫 화면으로 돌아가고 새 폴더 단추가 보이지 않는다.
        LibraryScreen missing = LibraryScreen.of(ready, "deleted-folder", NOW);
        assertEquals(LibraryScreen.TITLE, missing.title());
        assertTrue(missing.path().isEmpty());
        assertFalse(missing.canAddFolder());

        // 파일 번호가 넘어와도 새 폴더 단추는 보이지 않는다.
        assertFalse(LibraryScreen.of(ready, "fileOk", NOW).canAddFolder());
    }

    @Test
    public void menuAvailability_fixedFoldersNotEditableAndUserItemsEditable() throws Exception {
        File folder = tempFolder.newFolder("screen-menu");
        seedFullHierarchy(folder);
        LibraryViewModel vm = newViewModel(folder, new LibraryDisk());

        assertFalse(vm.find("term1").isEditable());
        assertFalse(vm.find("course1").isEditable());
        assertFalse(vm.find("etc").isEditable());
        assertTrue(vm.find("folder1").isEditable());
        assertTrue(vm.find("fileOk").isEditable());

        // 고정 폴더 이름 바꾸기와 넣을 수 없는 폴더에 새 폴더 만들기는 거부된다.
        assertNotNull(vm.rename("term1", "새학기"));
        assertNotNull(vm.rename("course1", "새과목"));
        assertNotNull(vm.rename("etc", "새기타"));
        assertNotNull(vm.createFolder(null, "루트폴더"));
        assertNotNull(vm.createFolder("term1", "학기안폴더"));

        // 사용자 폴더와 넣을 수 있는 폴더에서는 허용된다.
        assertNull(vm.createFolder("course1", "과제모음"));
        assertNull(vm.rename("folder1", "변경된폴더"));
        assertEquals("변경된폴더", vm.find("folder1").name());
    }

    @Test
    public void menuAvailability_damagedFileMarkedDamagedAndCannotBeOpened() throws Exception {
        File folder = tempFolder.newFolder("screen-damaged");
        seedFullHierarchy(folder);
        LibraryViewModel vm = newViewModel(folder, new LibraryDisk());
        vm.openFolder("folder1");

        LibraryScreen screen = vm.screen();
        LibraryLine okLine = findNodeLine(screen, "fileOk");
        LibraryLine damagedLine = findNodeLine(screen, "fileDamaged");
        assertNotNull(okLine);
        assertNotNull(damagedLine);

        assertTrue(damagedLine.text().contains("손상"));
        assertTrue(damagedLine.node().isEditable());

        File openedOk = vm.fileToOpen(okLine.node());
        assertNotNull(openedOk);
        assertTrue(openedOk.exists());

        File openedDamaged = vm.fileToOpen(damagedLine.node());
        assertNull(openedDamaged);
        assertNotNull(vm.getMessage().getValue());
    }

    @Test
    public void viewModel_deleteWithChangedCount_requestsConfirmAgain() throws Exception {
        File folder = tempFolder.newFolder("vm-delete-again");
        seedFullHierarchy(folder);
        LibraryViewModel vm = newViewModel(folder, new LibraryDisk());

        // folder1은 자신과 파일 2개를 합쳐 3개인데, 1개로 삭제를 시도하면 다시 확인을 요청한다.
        vm.delete("folder1", 1);

        assertNotNull(vm.getDeleteAgain().getValue());
        assertNotNull(vm.find("folder1"));
    }

    @Test
    public void viewModel_openFolderAndGoUp_updatesPathAndPersistsInSavedState()
            throws Exception {
        File folder = tempFolder.newFolder("vm-nav");
        seedFullHierarchy(folder);
        SavedStateHandle saved = new SavedStateHandle();
        LibraryRepository repo = newRepository(folder, new LibraryDisk());
        LibraryViewModel vm = new LibraryViewModel(repo, saved, () -> NOW);

        vm.openFolder("folder1");
        LibraryScreen deep = vm.screen();
        assertEquals("강의자료", deep.title());
        assertEquals(3, deep.path().size());
        assertEquals("term1", deep.path().get(0).id());
        assertEquals("course1", deep.path().get(1).id());
        assertEquals("folder1", deep.path().get(2).id());

        // 같은 저장 상태로 ViewModel을 다시 만들어도 보던 폴더를 유지한다.
        LibraryViewModel recreated = new LibraryViewModel(repo, saved, () -> NOW);
        assertEquals("folder1", recreated.getFolderId().getValue());

        recreated.goUp();
        assertEquals("course1", recreated.getFolderId().getValue());
        recreated.goUp();
        assertEquals("term1", recreated.getFolderId().getValue());
        recreated.goUp();
        assertNull(recreated.getFolderId().getValue());
    }

    @Test
    public void screen_whenLoadPendingOnBackground_staysLoadingUntilCompleted() throws Exception {
        File folder = tempFolder.newFolder("screen-pending");
        List<Runnable> queued = new ArrayList<>();
        Supplier<String> ids = sequenceIds("p");
        LibraryDisk disk = new LibraryDisk();
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> NOW);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        LibraryRepository repo = new LibraryRepository(
                store, importer, NO_COURSES, queued::add, DIRECT, DIRECT, () -> NOW);
        LibraryViewModel vm = new LibraryViewModel(repo, new SavedStateHandle(), () -> NOW);

        LibraryScreen before = vm.screen();
        assertTrue(before.progressVisible());
        assertFalse(before.listVisible());
        assertFalse(before.canAddFolder());

        for (Runnable task : queued) task.run();
        LibraryScreen after = vm.screen();
        assertFalse(after.progressVisible());
        assertTrue(after.listVisible());
    }

    // ============================ 도우미 ============================

    private static void seedFullHierarchy(File folder) throws IOException {
        writeText(new File(new File(folder, "blobs"), "ok1.pdf"), "123456");
        writeText(new File(new File(folder, "blobs"), "bad1.pdf"), "12");
        String json = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1000},"
                + "{\"id\":\"term1\",\"kind\":\"TERM\",\"name\":\"2026년 2학기\",\"termId\":20,"
                + "\"addedAt\":1001},"
                + "{\"id\":\"course1\",\"parentId\":\"term1\",\"kind\":\"COURSE\","
                + "\"name\":\"자료구조\",\"lmsId\":101,\"addedAt\":1002},"
                + "{\"id\":\"folder1\",\"parentId\":\"course1\",\"kind\":\"FOLDER\","
                + "\"name\":\"강의자료\",\"addedAt\":1003},"
                + "{\"id\":\"fileOk\",\"parentId\":\"folder1\",\"kind\":\"FILE\","
                + "\"name\":\"1주차.pdf\",\"blob\":\"ok1.pdf\",\"size\":6,\"addedAt\":1004},"
                + "{\"id\":\"fileDamaged\",\"parentId\":\"folder1\",\"kind\":\"FILE\","
                + "\"name\":\"깨진파일.pdf\",\"blob\":\"bad1.pdf\",\"size\":99,\"addedAt\":1005}"
                + "]}";
        writeText(new File(folder, "library.json"), json);
    }

    private static LibraryViewModel newViewModel(File folder, LibraryDisk disk) {
        return new LibraryViewModel(newRepository(folder, disk), new SavedStateHandle(),
                () -> NOW);
    }

    private static LibraryRepository newRepository(File folder, LibraryDisk disk) {
        Supplier<String> ids = sequenceIds("id");
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> NOW);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        return new LibraryRepository(store, importer, NO_COURSES, DIRECT, DIRECT, DIRECT,
                () -> NOW);
    }

    private static Supplier<String> sequenceIds(String prefix) {
        AtomicInteger seq = new AtomicInteger();
        return () -> prefix + "-" + seq.incrementAndGet();
    }

    private static LibraryLine findNodeLine(LibraryScreen screen, String nodeId) {
        for (LibraryLine line : screen.lines()) {
            if (line.type() == LibraryLine.Type.NODE && line.node() != null
                    && nodeId.equals(line.node().id())) {
                return line;
            }
        }
        return null;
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

    private static final class ControllableDisk extends LibraryDisk {
        boolean failRead;

        @Override
        public byte[] read(File file) throws IOException {
            if (failRead) throw new IOException("읽기 실패");
            return super.read(file);
        }
    }
}
