package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.SavedStateHandle;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.LibraryDisk;
import com.example.timetable.library.LibraryNode;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryStore;
import com.example.timetable.library.LibraryTree.Sort;
import com.example.timetable.utils.LibraryViewOptions;
import com.example.timetable.utils.LibraryViewOptions.Layout;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LibraryPickingViewModelTest {

    private static final Executor DIRECT = Runnable::run;
    private static final LibraryRepository.SavedCourses NO_COURSES = cb -> cb.accept(null);
    private static final long NOW = 1_760_000_000_000L;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void startPicking_withFirstItem_selectsThatItemAndStartsWithEmptyWhenNull()
            throws Exception {
        File folder = tempFolder.newFolder("vm-start-pick");
        seedWorkspace(folder, 3);
        LibraryViewModel vm = newViewModel(folder);
        vm.openFolder("folder1");

        assertFalse(vm.isPicking());
        assertTrue(vm.pickedNodes().isEmpty());

        vm.startPicking("f1");
        assertTrue(vm.isPicking());
        assertEquals(Collections.singletonList("f1"), idsOf(vm.pickedNodes()));
        assertEquals(1, vm.screen().picking().count());

        vm.startPicking(null);
        assertTrue(vm.isPicking());
        assertTrue(vm.pickedNodes().isEmpty());
        assertEquals(0, vm.screen().picking().count());
    }

    @Test
    public void togglePicked_picksUnpicksAndKeepsPickingModeWhenZeroSelected() throws Exception {
        File folder = tempFolder.newFolder("vm-toggle-pick");
        seedWorkspace(folder, 3);
        LibraryViewModel vm = newViewModel(folder);
        vm.openFolder("folder1");

        // 고르는 중이 아닐 때는 눌러도 고르기가 켜지지 않는다.
        vm.togglePicked("f1");
        assertFalse(vm.isPicking());

        vm.startPicking("f1");
        vm.togglePicked("f2");
        assertEquals(Arrays.asList("f1", "f2"), idsOf(vm.pickedNodes()));

        vm.togglePicked("f1");
        assertEquals(Collections.singletonList("f2"), idsOf(vm.pickedNodes()));

        vm.togglePicked("f2");
        assertTrue(vm.isPicking());
        assertTrue(vm.pickedNodes().isEmpty());
        assertEquals(0, vm.screen().picking().count());

        vm.endPicking();
        assertFalse(vm.isPicking());
        assertNull(vm.screen().picking());
    }

    @Test
    public void folderNavigation_openFolderAndGoUp_endsPicking() throws Exception {
        File folder = tempFolder.newFolder("vm-nav-end-pick");
        seedWorkspace(folder, 2);
        LibraryViewModel vm = newViewModel(folder);
        vm.openFolder("folder1");

        vm.startPicking("f1");
        assertTrue(vm.isPicking());
        vm.openFolder("etc");
        assertFalse(vm.isPicking());
        assertTrue(vm.pickedNodes().isEmpty());

        vm.openFolder("folder1");
        vm.startPicking("f2");
        assertTrue(vm.isPicking());
        vm.goUp();
        assertFalse(vm.isPicking());
        assertEquals("course1", vm.getFolderId().getValue());
    }

    @Test
    public void recreateViewModel_withSavedState_preservesPickingAndStartsOffWhenFresh()
            throws Exception {
        File folder = tempFolder.newFolder("vm-saved-pick");
        seedWorkspace(folder, 3);
        SavedStateHandle saved = new SavedStateHandle();
        LibraryRepository repo = newRepository(folder);

        LibraryViewModel first = new LibraryViewModel(repo, saved, () -> NOW);
        first.openFolder("folder1");
        first.startPicking("f1");
        first.togglePicked("f3");

        LibraryViewModel rotated = new LibraryViewModel(repo, saved, () -> NOW);
        assertTrue(rotated.isPicking());
        assertEquals("folder1", rotated.getFolderId().getValue());
        assertEquals(Arrays.asList("f1", "f3"), idsOf(rotated.pickedNodes()));

        // 0개 고른 상태도 회전 뒤 고르기 모드로 남는다.
        rotated.togglePicked("f1");
        rotated.togglePicked("f3");
        LibraryViewModel rotatedEmpty = new LibraryViewModel(repo, saved, () -> NOW);
        assertTrue(rotatedEmpty.isPicking());
        assertTrue(rotatedEmpty.pickedNodes().isEmpty());

        LibraryViewModel fresh = new LibraryViewModel(repo, new SavedStateHandle(), () -> NOW);
        assertFalse(fresh.isPicking());
    }

    @Test
    public void moveMultiple_onSuccess_endsPickingMovesPickedAndLeavesUnpicked()
            throws Exception {
        File folder = tempFolder.newFolder("vm-move-ok");
        seedWorkspace(folder, 3);
        LibraryViewModel vm = newViewModel(folder);
        vm.openFolder("folder1");

        vm.startPicking("f1");
        vm.togglePicked("f2");
        vm.move(Arrays.asList("f1", "f2"), "etc");

        assertFalse(vm.isPicking());
        assertEquals("etc", vm.find("f1").parentId());
        assertEquals("etc", vm.find("f2").parentId());
        assertEquals("folder1", vm.find("f3").parentId());
        assertEquals("folder1", vm.find("sub1").parentId());
        assertNotNull(vm.getMessage().getValue());
    }

    @Test
    public void moveMultiple_onFailure_keepsPickedSelectionAndMovesNothing() throws Exception {
        File folder = tempFolder.newFolder("vm-move-fail");
        seedWorkspace(folder, 2);
        LibraryViewModel vm = newViewModel(folder);
        vm.openFolder("folder1");

        // 없는 도착 폴더
        vm.startPicking("f1");
        vm.togglePicked("f2");
        vm.move(Arrays.asList("f1", "f2"), "missing-target");
        assertTrue(vm.isPicking());
        assertEquals(Arrays.asList("f1", "f2"), idsOf(vm.pickedNodes()));
        assertEquals("folder1", vm.find("f1").parentId());
        assertEquals("folder1", vm.find("f2").parentId());
        assertNotNull(vm.getMessage().getValue());

        // 자기 자신 안으로 옮기기(하나라도 실패하면 함께 고른 파일도 옮기지 않는다)
        vm.startPicking("sub1");
        vm.togglePicked("f1");
        vm.move(Arrays.asList("sub1", "f1"), "sub1");
        assertTrue(vm.isPicking());
        assertEquals(Arrays.asList("sub1", "f1"), idsOf(vm.pickedNodes()));
        assertEquals("folder1", vm.find("sub1").parentId());
        assertEquals("folder1", vm.find("f1").parentId());

        // 파일이나 학기 폴더처럼 넣을 수 없는 곳으로 옮기기
        vm.move(Arrays.asList("sub1", "f1"), "term1");
        assertTrue(vm.isPicking());
        assertEquals("folder1", vm.find("sub1").parentId());
        assertEquals("folder1", vm.find("f1").parentId());
    }

    @Test
    public void deleteMultiple_onSuccess_endsPickingDeletesPickedAndLeavesUnpicked()
            throws Exception {
        File folder = tempFolder.newFolder("vm-delete-ok");
        seedWorkspace(folder, 3);
        LibraryViewModel vm = newViewModel(folder);
        vm.openFolder("folder1");

        // sub1 안에 nested1이 있어 f1 + sub1의 총 개수는 3개다.
        vm.startPicking("f1");
        vm.togglePicked("sub1");
        vm.delete(Arrays.asList("f1", "sub1"), 3);

        assertFalse(vm.isPicking());
        assertNull(vm.find("f1"));
        assertNull(vm.find("sub1"));
        assertNull(vm.find("nested1"));
        assertNotNull(vm.find("f2"));
        assertNotNull(vm.find("f3"));
        assertNotNull(vm.getMessage().getValue());
    }

    @Test
    public void deleteMultiple_withMismatchedCount_deletesNothingAndNotifiesDeleteAgain()
            throws Exception {
        File folder = tempFolder.newFolder("vm-delete-mismatch");
        seedWorkspace(folder, 2);
        LibraryViewModel vm = newViewModel(folder);
        vm.openFolder("folder1");

        vm.startPicking("f1");
        vm.togglePicked("sub1");
        vm.delete(Arrays.asList("f1", "sub1"), 2);

        assertTrue(vm.isPicking());
        assertEquals(Arrays.asList("sub1", "f1"), idsOf(vm.pickedNodes()));
        assertNotNull(vm.find("f1"));
        assertNotNull(vm.find("sub1"));
        assertNotNull(vm.find("nested1"));
        Event<Collection<String>> deleteAgain = vm.getDeleteAgain().getValue();
        assertNotNull(deleteAgain);
        Collection<String> againIds = deleteAgain.peekContent();
        assertNotNull(againIds);
        assertEquals(2, againIds.size());
        assertEquals(new LinkedHashSet<>(Arrays.asList("f1", "sub1")),
                new LinkedHashSet<>(againIds));
    }

    @Test
    public void viewOptions_changesPersistToFakeStoreAndNewViewModelReadsThem() throws Exception {
        File folder = tempFolder.newFolder("vm-view-options");
        seedWorkspace(folder, 2);
        FakeViewStore viewStore = new FakeViewStore(LibraryViewOptions.DEFAULT);
        LibraryRepository repo = newRepository(folder);

        LibraryViewModel first = new LibraryViewModel(
                repo, new SavedStateHandle(), () -> NOW, viewStore);
        assertEquals(Layout.LIST, first.getViewOptions().getValue().layout());
        assertEquals(Sort.NAME, first.getViewOptions().getValue().sort());
        assertEquals(0, viewStore.saveCount);

        first.switchLayout();
        first.sortBy(Sort.RECENT);
        assertEquals(2, viewStore.saveCount);
        assertEquals(Layout.GRID, viewStore.saved.layout());
        assertEquals(Sort.RECENT, viewStore.saved.sort());

        LibraryViewModel reopened = new LibraryViewModel(
                repo, new SavedStateHandle(), () -> NOW, viewStore);
        assertEquals(Layout.GRID, reopened.getViewOptions().getValue().layout());
        assertEquals(Sort.RECENT, reopened.getViewOptions().getValue().sort());

        reopened.sortBy(Sort.SIZE);
        reopened.switchLayout();
        LibraryViewModel third = new LibraryViewModel(
                repo, new SavedStateHandle(), () -> NOW, viewStore);
        assertEquals(Layout.LIST, third.getViewOptions().getValue().layout());
        assertEquals(Sort.SIZE, third.getViewOptions().getValue().sort());
    }

    @Test
    public void filesToShare_validFilesUpToTwenty_returnsExistingFilesInRequestedOrder()
            throws Exception {
        File folder = tempFolder.newFolder("vm-share-ok");
        seedWorkspace(folder, 20);
        LibraryViewModel vm = newViewModel(folder);

        LibraryNode f2 = vm.find("f2");
        LibraryNode f1 = vm.find("f1");
        List<File> pair = vm.filesToShare(Arrays.asList(f2, f1));
        assertNotNull(pair);
        assertEquals(2, pair.size());
        assertEquals(f2.blob(), pair.get(0).getName());
        assertEquals(f1.blob(), pair.get(1).getName());
        assertTrue(pair.get(0).exists());
        assertTrue(pair.get(1).exists());

        List<LibraryNode> twenty = new ArrayList<>();
        for (int i = 1; i <= 20; i++) twenty.add(vm.find("f" + i));
        List<File> sharedTwenty = vm.filesToShare(twenty);
        assertNotNull(sharedTwenty);
        assertEquals(20, sharedTwenty.size());
    }

    @Test
    public void filesToShare_removedFileFromTree_returnsNullAndNotifies() throws Exception {
        File folder = tempFolder.newFolder("vm-share-removed");
        seedWorkspace(folder, 2);
        LibraryViewModel vm = newViewModel(folder);

        LibraryNode f1 = vm.find("f1");
        LibraryNode f2 = vm.find("f2");
        vm.delete(Collections.singletonList("f2"), 1);
        assertNull(vm.find("f2"));
        Event<String> deleteMessage = vm.getMessage().getValue();

        assertNull(vm.filesToShare(Arrays.asList(f1, f2)));
        assertNotNull(vm.getMessage().getValue());
        assertNotSame(deleteMessage, vm.getMessage().getValue());
    }

    @Test
    public void filesToShare_contentMissingOnDisk_returnsNullAndNotifies() throws Exception {
        File folder = tempFolder.newFolder("vm-share-missing-disk");
        seedWorkspace(folder, 2);
        LibraryViewModel vm = newViewModel(folder);

        LibraryNode f1 = vm.find("f1");
        LibraryNode f2 = vm.find("f2");
        assertTrue(new File(new File(folder, "blobs"), f2.blob()).delete());

        assertNull(vm.filesToShare(Arrays.asList(f1, f2)));
        assertNotNull(vm.getMessage().getValue());

        assertNull(vm.filesToShare(Collections.singletonList(f2)));
    }

    @Test
    public void filesToShare_folderMixedDamagedOrOverTwentyOne_returnsNullAndNotifies()
            throws Exception {
        File folder = tempFolder.newFolder("vm-share-blocked");
        seedWorkspace(folder, 21);
        LibraryViewModel vm = newViewModel(folder);

        LibraryNode f1 = vm.find("f1");
        LibraryNode sub1 = vm.find("sub1");
        LibraryNode damaged = vm.find("damaged1");

        assertNull(vm.filesToShare(Arrays.asList(f1, sub1)));
        Event<String> folderMsg = vm.getMessage().getValue();
        assertNotNull(folderMsg);

        assertNull(vm.filesToShare(Arrays.asList(f1, damaged)));
        Event<String> damagedMsg = vm.getMessage().getValue();
        assertNotNull(damagedMsg);
        assertNotSame(folderMsg, damagedMsg);

        List<LibraryNode> twentyOne = new ArrayList<>();
        for (int i = 1; i <= 21; i++) twentyOne.add(vm.find("f" + i));
        assertNull(vm.filesToShare(twentyOne));
        Event<String> overLimitMsg = vm.getMessage().getValue();
        assertNotNull(overLimitMsg);
        assertNotSame(damagedMsg, overLimitMsg);

        assertNull(vm.filesToShare(Collections.emptyList()));
        assertNotSame(overLimitMsg, vm.getMessage().getValue());
    }

    // ============================ 도우미 ============================

    private static void seedWorkspace(File folder, int validFileCount) throws IOException {
        File blobs = new File(folder, "blobs");
        writeText(new File(blobs, "nested.pdf"), "1234");
        writeText(new File(blobs, "bad1.pdf"), "12");

        StringBuilder nodes = new StringBuilder();
        nodes.append("{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1000},");
        nodes.append("{\"id\":\"term1\",\"kind\":\"TERM\",\"name\":\"2026년 2학기\",")
                .append("\"termId\":20,\"addedAt\":1001},");
        nodes.append("{\"id\":\"course1\",\"parentId\":\"term1\",\"kind\":\"COURSE\",")
                .append("\"name\":\"자료구조\",\"lmsId\":101,\"addedAt\":1002},");
        nodes.append("{\"id\":\"folder1\",\"parentId\":\"course1\",\"kind\":\"FOLDER\",")
                .append("\"name\":\"강의자료\",\"addedAt\":1003},");
        nodes.append("{\"id\":\"sub1\",\"parentId\":\"folder1\",\"kind\":\"FOLDER\",")
                .append("\"name\":\"하위폴더\",\"addedAt\":1004},");
        nodes.append("{\"id\":\"nested1\",\"parentId\":\"sub1\",\"kind\":\"FILE\",")
                .append("\"name\":\"안쪽파일.pdf\",\"blob\":\"nested.pdf\",\"size\":4,")
                .append("\"addedAt\":1005},");
        nodes.append("{\"id\":\"damaged1\",\"parentId\":\"folder1\",\"kind\":\"FILE\",")
                .append("\"name\":\"손상파일.pdf\",\"blob\":\"bad1.pdf\",\"size\":99,")
                .append("\"addedAt\":1006}");

        for (int i = 1; i <= validFileCount; i++) {
            String blob = "ok" + i + ".pdf";
            writeText(new File(blobs, blob), "123456");
            nodes.append(",{\"id\":\"f").append(i)
                    .append("\",\"parentId\":\"folder1\",\"kind\":\"FILE\",\"name\":\"파일")
                    .append(i).append(".pdf\",\"blob\":\"").append(blob)
                    .append("\",\"size\":6,\"addedAt\":").append(2000 + i).append("}");
        }

        writeText(new File(folder, "library.json"),
                "{\"version\":1,\"nodes\":[" + nodes + "]}");
    }

    private static LibraryViewModel newViewModel(File folder) {
        return new LibraryViewModel(newRepository(folder), new SavedStateHandle(), () -> NOW);
    }

    private static LibraryRepository newRepository(File folder) {
        AtomicInteger seq = new AtomicInteger();
        Supplier<String> ids = () -> "id-" + seq.incrementAndGet();
        LibraryDisk disk = new LibraryDisk();
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> NOW);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        return new LibraryRepository(store, importer, NO_COURSES, DIRECT, DIRECT, DIRECT,
                () -> NOW);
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

    private static final class FakeViewStore implements LibraryViewOptions.Store {
        LibraryViewOptions saved;
        int saveCount;

        FakeViewStore(LibraryViewOptions initial) {
            this.saved = initial;
        }

        @Override
        public LibraryViewOptions load() {
            return saved;
        }

        @Override
        public void save(LibraryViewOptions options) {
            this.saved = options;
            this.saveCount++;
        }
    }
}
