package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.SavedStateHandle;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.LibraryDisk;
import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryStore;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LibraryPickingSafetyTest {

    private static final Executor DIRECT = Runnable::run;
    private static final LibraryRepository.SavedCourses NO_COURSES = cb -> cb.accept(null);
    private static final long NOW = 1_760_000_000_000L;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void whileSavingPicked_ignoresMoveDeleteAndShareAndDisablesPickingButtons()
            throws Exception {
        File folder = tempFolder.newFolder("safety-saving-guard");
        seedWorkspace(folder);
        QueuedExecutor listQueue = new QueuedExecutor();
        LibraryViewModel vm = newLoadedViewModel(folder, listQueue);
        vm.openFolder("folder1");
        vm.startPicking("f1");
        LibraryNode f1 = vm.find("f1");

        vm.delete(Collections.singletonList("f1"), 1);

        assertTrue(vm.getSavingPicked().getValue());
        assertEquals(1, listQueue.pending());
        LibraryPicking whileSaving = vm.screen().picking();
        assertNotNull(whileSaving);
        assertFalse(whileSaving.canMove());
        assertFalse(whileSaving.canDelete());
        assertFalse(whileSaving.canShare());

        vm.move(Collections.singletonList("f1"), "etc");
        vm.delete(Collections.singletonList("f1"), 1);
        List<File> shareResult = vm.filesToShare(Collections.singletonList(f1));

        assertEquals(1, listQueue.pending());
        assertNull(shareResult);
        assertNull(vm.getMessage().getValue());
        LibraryPicking stillSaving = vm.screen().picking();
        assertNotNull(stillSaving);
        assertFalse(stillSaving.canMove());
        assertFalse(stillSaving.canDelete());
        assertFalse(stillSaving.canShare());

        listQueue.runAll();
        assertFalse(vm.getSavingPicked().getValue());
        assertNull(vm.find("f1"));
    }

    @Test
    public void savingPicked_resetsToFalseAfterSuccess() throws Exception {
        File folder = tempFolder.newFolder("safety-save-success");
        seedWorkspace(folder);
        QueuedExecutor listQueue = new QueuedExecutor();
        LibraryViewModel vm = newLoadedViewModel(folder, listQueue);
        vm.openFolder("folder1");
        vm.startPicking("f1");

        vm.move(Collections.singletonList("f1"), "etc");
        assertTrue(vm.getSavingPicked().getValue());

        listQueue.runAll();
        assertFalse(vm.getSavingPicked().getValue());
        assertFalse(vm.isPicking());
        assertEquals("etc", vm.find("f1").parentId());
    }

    @Test
    public void savingPicked_resetsAfterMoveIntoSelfFailure_keepsPicksAndAllowsRetry()
            throws Exception {
        File folder = tempFolder.newFolder("safety-save-fail");
        seedWorkspace(folder);
        QueuedExecutor listQueue = new QueuedExecutor();
        LibraryViewModel vm = newLoadedViewModel(folder, listQueue);
        vm.openFolder("folder1");
        vm.startPicking("sub1");

        vm.move(Collections.singletonList("sub1"), "sub1");
        assertTrue(vm.getSavingPicked().getValue());

        listQueue.runAll();
        assertFalse(vm.getSavingPicked().getValue());
        assertTrue(vm.isPicking());
        assertEquals(Collections.singletonList("sub1"), idsOf(vm.pickedNodes()));
        assertEquals("folder1", vm.find("sub1").parentId());

        vm.move(Collections.singletonList("sub1"), "etc");
        assertEquals(1, listQueue.pending());
        assertTrue(vm.getSavingPicked().getValue());

        listQueue.runAll();
        assertFalse(vm.getSavingPicked().getValue());
        assertFalse(vm.isPicking());
        assertEquals("etc", vm.find("sub1").parentId());
    }

    @Test
    public void savingPicked_resetsAfterCountMismatch_keepsPicksAndAllowsRetry()
            throws Exception {
        File folder = tempFolder.newFolder("safety-save-mismatch");
        seedWorkspace(folder);
        QueuedExecutor listQueue = new QueuedExecutor();
        LibraryViewModel vm = newLoadedViewModel(folder, listQueue);
        vm.openFolder("folder1");
        vm.startPicking("sub1");

        // sub1 안에 nested1이 있어 실제 개수는 2개다.
        vm.delete(Collections.singletonList("sub1"), 1);
        assertTrue(vm.getSavingPicked().getValue());

        listQueue.runAll();
        assertFalse(vm.getSavingPicked().getValue());
        assertTrue(vm.isPicking());
        assertEquals(Collections.singletonList("sub1"), idsOf(vm.pickedNodes()));
        assertNotNull(vm.find("sub1"));
        assertNotNull(vm.getDeleteAgain().getValue());

        vm.delete(Collections.singletonList("sub1"), 2);
        assertEquals(1, listQueue.pending());
        assertTrue(vm.getSavingPicked().getValue());

        listQueue.runAll();
        assertFalse(vm.getSavingPicked().getValue());
        assertFalse(vm.isPicking());
        assertNull(vm.find("sub1"));
    }

    @Test
    public void restartPickingWhileSaving_keepsNewPickingAfterEarlierSaveSucceeds()
            throws Exception {
        File folder = tempFolder.newFolder("safety-restart-picking");
        seedWorkspace(folder);
        QueuedExecutor listQueue = new QueuedExecutor();
        LibraryViewModel vm = newLoadedViewModel(folder, listQueue);
        vm.openFolder("folder1");

        vm.startPicking("f1");
        vm.delete(Collections.singletonList("f1"), 1);
        assertTrue(vm.getSavingPicked().getValue());

        vm.endPicking();
        vm.startPicking("f2");

        listQueue.runAll();
        assertNull(vm.find("f1"));
        assertFalse(vm.getSavingPicked().getValue());
        assertTrue(vm.isPicking());
        assertEquals(Collections.singletonList("f2"), idsOf(vm.pickedNodes()));
        assertNotNull(vm.screen().picking());
        assertEquals(1, vm.screen().picking().count());
    }

    @Test
    public void deleteStartedBeforePicking_keepsLockUntilPickedMoveFinishes()
            throws Exception {
        File folder = tempFolder.newFolder("safety-earlier-delete");
        seedWorkspace(folder);
        QueuedExecutor listQueue = new QueuedExecutor();
        LibraryViewModel vm = newLoadedViewModel(folder, listQueue);
        vm.openFolder("folder1");

        vm.delete("f1", 1);
        assertFalse(vm.getSavingPicked().getValue());
        assertEquals(1, listQueue.pending());

        vm.startPicking("f2");
        vm.move(Collections.singletonList("f2"), "etc");
        assertTrue(vm.getSavingPicked().getValue());
        assertEquals(2, listQueue.pending());

        // 고르기 전에 시작한 삭제가 먼저 끝나도 고르기에서 시작한 옮기기 잠금은 유지된다.
        listQueue.runNext();
        assertNull(vm.find("f1"));
        assertTrue(vm.getSavingPicked().getValue());
        assertTrue(vm.isPicking());
        assertFalse(vm.screen().picking().canMove());
        assertFalse(vm.screen().picking().canDelete());
        assertFalse(vm.screen().picking().canShare());

        listQueue.runNext();
        assertEquals("etc", vm.find("f2").parentId());
        assertFalse(vm.getSavingPicked().getValue());
        assertFalse(vm.isPicking());
        assertEquals(0, listQueue.pending());
    }

    @Test
    public void missingFolder_startPicking_leavesScreenPickingNull() throws Exception {
        File folder = tempFolder.newFolder("safety-missing-folder");
        seedWorkspace(folder);
        LibraryViewModel vm = new LibraryViewModel(
                newRepository(folder, DIRECT), new SavedStateHandle(), () -> NOW);

        vm.openFolder("missing-folder");
        vm.startPicking("f1");
        assertNull(vm.screen().picking());

        vm.startPicking(null);
        assertNull(vm.screen().picking());
    }

    @Test
    public void filesToShare_singleFolderRemovedOrMissingContent_returnsNullWithDistinctMessages()
            throws Exception {
        File folder = tempFolder.newFolder("safety-share-single-reasons");
        seedWorkspace(folder);
        LibraryViewModel vm = new LibraryViewModel(
                newRepository(folder, DIRECT), new SavedStateHandle(), () -> NOW);

        LibraryNode sub1 = vm.find("sub1");
        LibraryNode removedFile = vm.find("f1");
        LibraryNode missingContentFile = vm.find("f2");

        vm.delete("f1", 1);
        assertNull(vm.find("f1"));
        assertTrue(new File(new File(folder, "blobs"), missingContentFile.blob()).delete());

        assertNull(vm.filesToShare(Collections.singletonList(sub1)));
        Event<String> folderEvent = vm.getMessage().getValue();
        assertNotNull(folderEvent);
        String folderMessage = folderEvent.peekContent();

        assertNull(vm.filesToShare(Collections.singletonList(removedFile)));
        Event<String> removedEvent = vm.getMessage().getValue();
        assertNotNull(removedEvent);
        assertNotSame(folderEvent, removedEvent);
        String removedMessage = removedEvent.peekContent();

        assertNull(vm.filesToShare(Collections.singletonList(missingContentFile)));
        Event<String> missingContentEvent = vm.getMessage().getValue();
        assertNotNull(missingContentEvent);
        assertNotSame(removedEvent, missingContentEvent);
        String missingContentMessage = missingContentEvent.peekContent();

        assertNotNull(folderMessage);
        assertFalse(folderMessage.isEmpty());
        assertNotNull(removedMessage);
        assertFalse(removedMessage.isEmpty());
        assertNotNull(missingContentMessage);
        assertFalse(missingContentMessage.isEmpty());
        assertNotEquals(folderMessage, removedMessage);
        assertNotEquals(folderMessage, missingContentMessage);
        assertNotEquals(removedMessage, missingContentMessage);
    }

    @Test
    public void corruptedSavedStateValues_openRootWithoutPickingAndWithoutException()
            throws Exception {
        File numericFolder = tempFolder.newFolder("safety-corrupted-numbers");
        seedWorkspace(numericFolder);

        Map<String, Object> numericValues = new HashMap<>();
        numericValues.put("library_folder", 123);
        numericValues.put("library_import_folder", 456);
        numericValues.put("library_picked", 789);
        LibraryViewModel numericVm = new LibraryViewModel(
                newRepository(numericFolder, DIRECT), new SavedStateHandle(numericValues),
                () -> NOW);

        assertNull(numericVm.getFolderId().getValue());
        assertEquals(LibraryScreen.TITLE, numericVm.screen().title());
        assertTrue(numericVm.screen().path().isEmpty());
        assertFalse(numericVm.isPicking());
        assertNull(numericVm.getPickedIds().getValue());
        assertNull(numericVm.screen().picking());
        numericVm.importFiles(Collections.singletonList(dummySource("imported1.pdf")));
        assertNull(numericVm.getImportProgress().getValue());

        File mixedFolder = tempFolder.newFolder("safety-corrupted-mixed");
        seedWorkspace(mixedFolder);

        Map<String, Object> mixedListValues = new HashMap<>();
        mixedListValues.put("library_folder", new ArrayList<Object>(Arrays.asList("folder1", 10)));
        mixedListValues.put("library_import_folder",
                new ArrayList<Object>(Arrays.asList("folder1", 20)));
        mixedListValues.put("library_picked", new ArrayList<Object>(Arrays.asList("f1", 30)));
        LibraryViewModel mixedVm = new LibraryViewModel(
                newRepository(mixedFolder, DIRECT), new SavedStateHandle(mixedListValues),
                () -> NOW);

        assertNull(mixedVm.getFolderId().getValue());
        assertEquals(LibraryScreen.TITLE, mixedVm.screen().title());
        assertTrue(mixedVm.screen().path().isEmpty());
        assertFalse(mixedVm.isPicking());
        assertNull(mixedVm.getPickedIds().getValue());
        assertNull(mixedVm.screen().picking());
        mixedVm.importFiles(Collections.singletonList(dummySource("imported2.pdf")));
        assertNull(mixedVm.getImportProgress().getValue());
    }

    // ============================ 도우미 ============================

    private static void seedWorkspace(File folder) throws IOException {
        File blobs = new File(folder, "blobs");
        writeText(new File(blobs, "nested.pdf"), "1234");
        writeText(new File(blobs, "ok1.pdf"), "123456");
        writeText(new File(blobs, "ok2.pdf"), "123456");

        String json = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1000},"
                + "{\"id\":\"term1\",\"kind\":\"TERM\",\"name\":\"2026년 2학기\",\"termId\":20,"
                + "\"addedAt\":1001},"
                + "{\"id\":\"course1\",\"parentId\":\"term1\",\"kind\":\"COURSE\","
                + "\"name\":\"자료구조\",\"lmsId\":101,\"addedAt\":1002},"
                + "{\"id\":\"folder1\",\"parentId\":\"course1\",\"kind\":\"FOLDER\","
                + "\"name\":\"강의자료\",\"addedAt\":1003},"
                + "{\"id\":\"sub1\",\"parentId\":\"folder1\",\"kind\":\"FOLDER\","
                + "\"name\":\"하위폴더\",\"addedAt\":1004},"
                + "{\"id\":\"nested1\",\"parentId\":\"sub1\",\"kind\":\"FILE\","
                + "\"name\":\"안쪽파일.pdf\",\"blob\":\"nested.pdf\",\"size\":4,\"addedAt\":1005},"
                + "{\"id\":\"f1\",\"parentId\":\"folder1\",\"kind\":\"FILE\","
                + "\"name\":\"파일1.pdf\",\"blob\":\"ok1.pdf\",\"size\":6,\"addedAt\":2001},"
                + "{\"id\":\"f2\",\"parentId\":\"folder1\",\"kind\":\"FILE\","
                + "\"name\":\"파일2.pdf\",\"blob\":\"ok2.pdf\",\"size\":6,\"addedAt\":2002}"
                + "]}";
        writeText(new File(folder, "library.json"), json);
    }

    private static LibraryViewModel newLoadedViewModel(File folder, QueuedExecutor listQueue) {
        LibraryViewModel vm = new LibraryViewModel(
                newRepository(folder, listQueue), new SavedStateHandle(), () -> NOW);
        listQueue.runAll();
        return vm;
    }

    private static LibraryRepository newRepository(File folder, Executor listExecutor) {
        AtomicInteger seq = new AtomicInteger();
        Supplier<String> ids = () -> "id-" + seq.incrementAndGet();
        LibraryDisk disk = new LibraryDisk();
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> NOW);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        return new LibraryRepository(
                store, importer, NO_COURSES, listExecutor, DIRECT, DIRECT, () -> NOW);
    }

    private static FileSource dummySource(String name) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8));
            }
        };
    }

    private static List<String> idsOf(List<LibraryNode> nodes) {
        List<String> ids = new ArrayList<>();
        for (LibraryNode node : nodes) ids.add(node.id());
        return ids;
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

    private static final class QueuedExecutor implements Executor {
        private final ArrayDeque<Runnable> queue = new ArrayDeque<>();

        @Override
        public void execute(Runnable command) {
            queue.add(command);
        }

        int pending() {
            return queue.size();
        }

        void runNext() {
            Runnable next = queue.poll();
            if (next == null) throw new AssertionError("실행할 작업이 없습니다");
            next.run();
        }

        void runAll() {
            while (!queue.isEmpty()) queue.poll().run();
        }
    }
}
