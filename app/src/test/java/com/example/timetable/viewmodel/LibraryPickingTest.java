package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.LibraryDisk;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryState;
import com.example.timetable.library.LibraryStore;
import com.example.timetable.library.LibraryTree.Sort;
import com.example.timetable.lms.CurrentTermFilter;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.utils.LibraryText;
import com.example.timetable.utils.LibraryViewOptions;
import com.example.timetable.utils.LibraryViewOptions.Layout;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LibraryPickingTest {

    private static final Executor DIRECT = Runnable::run;
    private static final LibraryRepository.SavedCourses NO_COURSES = cb -> cb.accept(null);
    private static final long NOW = 1_760_000_000_000L;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void notPicking_returnsNullPickingAndPickNoneForAllNodes() throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-off"), 2));

        LibraryScreen screen = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT, null);

        assertNull(screen.picking());
        assertTrue(screen.canPick());
        for (LibraryLine line : screen.lines()) {
            assertEquals(LibraryLine.Pick.NONE, line.pick());
        }
    }

    @Test
    public void picking_zeroItems_staysInPickingModeWithAllActionsDisabled() throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-zero"), 2));

        LibraryScreen screen = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                Collections.emptySet());

        LibraryPicking picking = screen.picking();
        assertNotNull(picking);
        assertEquals(0, picking.count());
        assertEquals("0개 고름", picking.title());
        assertFalse(picking.canMove());
        assertFalse(picking.canShare());
        assertFalse(picking.canDelete());
        assertNull(picking.notice());
        assertEquals(LibraryLine.Pick.OFF, findNodeLine(screen, "f1").pick());
        assertEquals(LibraryLine.Pick.OFF, findNodeLine(screen, "sub1").pick());
    }

    @Test
    public void picking_oneValidFile_enablesMoveShareAndDeleteWithoutNotice() throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-one"), 2));

        LibraryScreen screen = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                Collections.singleton("f1"));

        LibraryPicking picking = screen.picking();
        assertNotNull(picking);
        assertEquals(1, picking.count());
        assertEquals("1개 고름", picking.title());
        assertTrue(picking.canMove());
        assertTrue(picking.canShare());
        assertTrue(picking.canDelete());
        assertNull(picking.notice());
        assertEquals(LibraryLine.Pick.ON, findNodeLine(screen, "f1").pick());
        assertEquals(LibraryLine.Pick.OFF, findNodeLine(screen, "f2").pick());
    }

    @Test
    public void picking_twentyValidFiles_enablesShareAtExactLimit() throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-20"), 21));
        Set<String> twentyIds = fileIdSet(20);

        LibraryScreen screen = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT, twentyIds);

        LibraryPicking picking = screen.picking();
        assertEquals(20, picking.count());
        assertEquals("20개 고름", picking.title());
        assertTrue(picking.canMove());
        assertTrue(picking.canShare());
        assertTrue(picking.canDelete());
        assertNull(picking.notice());
    }

    @Test
    public void picking_twentyOneValidFiles_disablesShareWithLimitNotice() throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-21"), 21));
        Set<String> twentyOneIds = fileIdSet(21);

        LibraryScreen screen = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT, twentyOneIds);

        LibraryPicking picking = screen.picking();
        assertEquals(21, picking.count());
        assertEquals("21개 고름", picking.title());
        assertTrue(picking.canMove());
        assertFalse(picking.canShare());
        assertTrue(picking.canDelete());
        assertNotNull(picking.notice());
        assertTrue(picking.notice().contains("20개"));
    }

    @Test
    public void picking_folderMixedIn_allowsMoveAndDeleteButDisablesShare() throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-folder"), 2));

        LibraryScreen onlyFolder = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                Collections.singleton("sub1"));
        assertEquals(1, onlyFolder.picking().count());
        assertTrue(onlyFolder.picking().canMove());
        assertFalse(onlyFolder.picking().canShare());
        assertTrue(onlyFolder.picking().canDelete());
        assertNotNull(onlyFolder.picking().notice());
        assertTrue(onlyFolder.picking().notice().contains("폴더"));

        LibraryScreen mixed = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                Arrays.asList("f1", "sub1"));
        assertEquals(2, mixed.picking().count());
        assertTrue(mixed.picking().canMove());
        assertFalse(mixed.picking().canShare());
        assertTrue(mixed.picking().canDelete());
        assertTrue(mixed.picking().notice().contains("폴더"));
    }

    @Test
    public void picking_damagedFileMixedIn_allowsOnlyDelete() throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-damaged"), 2));

        LibraryScreen onlyDamaged = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                Collections.singleton("damaged1"));
        assertEquals(1, onlyDamaged.picking().count());
        assertFalse(onlyDamaged.picking().canMove());
        assertFalse(onlyDamaged.picking().canShare());
        assertTrue(onlyDamaged.picking().canDelete());
        assertNotNull(onlyDamaged.picking().notice());
        assertTrue(onlyDamaged.picking().notice().contains("손상"));

        LibraryScreen mixed = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                Arrays.asList("f1", "damaged1"));
        assertEquals(2, mixed.picking().count());
        assertFalse(mixed.picking().canMove());
        assertFalse(mixed.picking().canShare());
        assertTrue(mixed.picking().canDelete());
        assertTrue(mixed.picking().notice().contains("손상"));
    }

    @Test
    public void picking_noticePriority_damagedBeatsFolderAndFolderBeatsOverLimit()
            throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-priority"), 21));

        // 손상 + 폴더 + 20개 초과가 모두 겹치면 손상 문구가 우선한다.
        Set<String> allThree = fileIdSet(21);
        allThree.add("sub1");
        allThree.add("damaged1");
        LibraryPicking damagedWins = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT, allThree)
                .picking();
        assertFalse(damagedWins.canMove());
        assertFalse(damagedWins.canShare());
        assertTrue(damagedWins.canDelete());
        assertTrue(damagedWins.notice().contains("손상"));

        // 폴더 + 20개 초과가 겹치면 폴더 문구가 우선한다.
        Set<String> folderAndOverLimit = fileIdSet(21);
        folderAndOverLimit.add("sub1");
        LibraryPicking folderWins = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                folderAndOverLimit).picking();
        assertTrue(folderWins.canMove());
        assertFalse(folderWins.canShare());
        assertTrue(folderWins.canDelete());
        assertTrue(folderWins.notice().contains("폴더"));
    }

    @Test
    public void picking_fixedFoldersCannotBePickedAndKeepPickNone() throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-fixed"), 1));

        LibraryScreen root = LibraryScreen.of(
                state, null, NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                Arrays.asList("term1", "etc"));
        assertFalse(root.canPick());
        assertNull(root.picking());
        assertEquals(LibraryLine.Pick.NONE, findNodeLine(root, "term1").pick());
        assertEquals(LibraryLine.Pick.NONE, findNodeLine(root, "etc").pick());

        LibraryScreen term = LibraryScreen.of(
                state, "term1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                Collections.singleton("course1"));
        assertFalse(term.canPick());
        assertEquals(0, term.picking().count());
        assertFalse(term.picking().canMove());
        assertFalse(term.picking().canShare());
        assertFalse(term.picking().canDelete());
        assertEquals(LibraryLine.Pick.NONE, findNodeLine(term, "course1").pick());
    }

    @Test
    public void picking_missingOrOtherFolderIds_excludedFromCountAndActions() throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-missing"), 2));

        // 다른 폴더의 손상 파일과 없는 ID가 섞여도 현재 폴더의 정상 파일 1개만 계산한다.
        LibraryScreen partial = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                Arrays.asList("f1", "gone-id", "etcFile", "etcDamaged"));
        assertEquals(1, partial.picking().count());
        assertTrue(partial.picking().canMove());
        assertTrue(partial.picking().canShare());
        assertTrue(partial.picking().canDelete());
        assertNull(partial.picking().notice());

        LibraryScreen allMissing = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT,
                Arrays.asList("gone-1", "gone-2"));
        assertEquals(0, allMissing.picking().count());
        assertFalse(allMissing.picking().canDelete());
    }

    @Test
    public void picking_inCourseFolder_hasNoModulesLineAndRetainsSortWhenTwoFilesPresent()
            throws Exception {
        File folder = tempFolder.newFolder("pick-course");
        writeText(new File(new File(folder, "blobs"), "c1.pdf"), "1234");
        writeText(new File(new File(folder, "blobs"), "c2.pdf"), "123456");
        String json = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1000},"
                + "{\"id\":\"term1\",\"kind\":\"TERM\",\"name\":\"2026년 2학기\",\"termId\":20,"
                + "\"addedAt\":1001},"
                + "{\"id\":\"course1\",\"parentId\":\"term1\",\"kind\":\"COURSE\","
                + "\"name\":\"자료구조\",\"lmsId\":101,\"addedAt\":1002},"
                + "{\"id\":\"cf1\",\"parentId\":\"course1\",\"kind\":\"FILE\","
                + "\"name\":\"1주차.pdf\",\"blob\":\"c1.pdf\",\"size\":4,\"addedAt\":1003},"
                + "{\"id\":\"cf2\",\"parentId\":\"course1\",\"kind\":\"FILE\","
                + "\"name\":\"2주차.pdf\",\"blob\":\"c2.pdf\",\"size\":6,\"addedAt\":1004}"
                + "]}";
        writeText(new File(folder, "library.json"), json);
        LibraryState state = loadState(folder);
        LibraryViewOptions bySize = new LibraryViewOptions(Layout.LIST, Sort.SIZE);

        LibraryScreen screen = LibraryScreen.of(
                state, "course1", NOW, LmsLinks.NONE, bySize, Collections.singleton("cf1"));

        for (LibraryLine line : screen.lines()) {
            assertFalse(line.type() == LibraryLine.Type.MODULES);
        }
        LibraryLine countLine = findLineByType(screen, LibraryLine.Type.COUNT);
        assertNotNull(countLine);
        assertEquals(Sort.SIZE, countLine.sort());
    }

    @Test
    public void courseFolderWithModules_showsModulesLineBeforePickingAndHidesWhilePicking()
            throws Exception {
        LibraryState state = loadState(seedRichFolder(tempFolder.newFolder("pick-modules"), 1));
        Term currentTerm = new Term(20L, "2026년 2학기", NOW - 10_000L, NOW + 10_000L);
        Course course = new Course(101L, "자료구조", NOW, Collections.emptyList())
                .withTerm(currentTerm);
        AssignmentData data = new AssignmentData(NOW, Collections.singletonList(course));
        LmsLinks links = linksOf(data, CurrentTermFilter.visible(data, NOW), NOW);
        assertTrue(links.hasModules(101L));

        LibraryScreen beforePicking = LibraryScreen.of(
                state, "course1", NOW, links, LibraryViewOptions.DEFAULT, null);
        assertNotNull(findLineByType(beforePicking, LibraryLine.Type.MODULES));

        LibraryScreen whilePicking = LibraryScreen.of(
                state, "course1", NOW, links, LibraryViewOptions.DEFAULT,
                Collections.singleton("folder1"));
        assertNull(findLineByType(whilePicking, LibraryLine.Type.MODULES));

        LibraryScreen whilePickingEmpty = LibraryScreen.of(
                state, "course1", NOW, links, LibraryViewOptions.DEFAULT,
                Collections.emptySet());
        assertNull(findLineByType(whilePickingEmpty, LibraryLine.Type.MODULES));
    }

    @Test
    public void sortIndicator_shownOnlyWhenFolderHasAtLeastTwoFiles() throws Exception {
        File folder = tempFolder.newFolder("sort-visibility");
        writeText(new File(new File(folder, "blobs"), "a.pdf"), "1234");
        writeText(new File(new File(folder, "blobs"), "b.pdf"), "12345678");
        String json = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1000},"
                + "{\"id\":\"emptyDir\",\"parentId\":\"etc\",\"kind\":\"FOLDER\","
                + "\"name\":\"빈폴더\",\"addedAt\":1001},"
                + "{\"id\":\"foldersOnly\",\"parentId\":\"etc\",\"kind\":\"FOLDER\","
                + "\"name\":\"폴더만\",\"addedAt\":1002},"
                + "{\"id\":\"subA\",\"parentId\":\"foldersOnly\",\"kind\":\"FOLDER\","
                + "\"name\":\"하위A\",\"addedAt\":1003},"
                + "{\"id\":\"subB\",\"parentId\":\"foldersOnly\",\"kind\":\"FOLDER\","
                + "\"name\":\"하위B\",\"addedAt\":1004},"
                + "{\"id\":\"oneFileDir\",\"parentId\":\"etc\",\"kind\":\"FOLDER\","
                + "\"name\":\"파일하나\",\"addedAt\":1005},"
                + "{\"id\":\"subC\",\"parentId\":\"oneFileDir\",\"kind\":\"FOLDER\","
                + "\"name\":\"하위C\",\"addedAt\":1006},"
                + "{\"id\":\"onlyFile\",\"parentId\":\"oneFileDir\",\"kind\":\"FILE\","
                + "\"name\":\"하나.pdf\",\"blob\":\"a.pdf\",\"size\":4,\"addedAt\":1007},"
                + "{\"id\":\"twoFilesDir\",\"parentId\":\"etc\",\"kind\":\"FOLDER\","
                + "\"name\":\"파일둘\",\"addedAt\":1008},"
                + "{\"id\":\"small\",\"parentId\":\"twoFilesDir\",\"kind\":\"FILE\","
                + "\"name\":\"가.pdf\",\"blob\":\"a.pdf\",\"size\":4,\"addedAt\":1009},"
                + "{\"id\":\"large\",\"parentId\":\"twoFilesDir\",\"kind\":\"FILE\","
                + "\"name\":\"나.pdf\",\"blob\":\"b.pdf\",\"size\":8,\"addedAt\":1010}"
                + "]}";
        writeText(new File(folder, "library.json"), json);
        LibraryState state = loadState(folder);
        LibraryViewOptions bySize = new LibraryViewOptions(Layout.LIST, Sort.SIZE);

        LibraryScreen emptyScreen = LibraryScreen.of(
                state, "emptyDir", NOW, LmsLinks.NONE, bySize, null);
        assertNull(findLineByType(emptyScreen, LibraryLine.Type.COUNT));

        LibraryScreen foldersOnlyScreen = LibraryScreen.of(
                state, "foldersOnly", NOW, LmsLinks.NONE, bySize, null);
        assertNull(findLineByType(foldersOnlyScreen, LibraryLine.Type.COUNT).sort());

        LibraryScreen oneFileScreen = LibraryScreen.of(
                state, "oneFileDir", NOW, LmsLinks.NONE, bySize, null);
        assertNull(findLineByType(oneFileScreen, LibraryLine.Type.COUNT).sort());

        LibraryScreen twoFilesScreen = LibraryScreen.of(
                state, "twoFilesDir", NOW, LmsLinks.NONE, bySize, null);
        assertEquals(Sort.SIZE, findLineByType(twoFilesScreen, LibraryLine.Type.COUNT).sort());
        List<LibraryLine> nodeLines = nodeLinesOf(twoFilesScreen);
        assertEquals("large", nodeLines.get(0).node().id());
        assertEquals("small", nodeLines.get(1).node().id());
    }

    @Test
    public void gridView_fullWidthLinesAndShortFileInfo() throws Exception {
        File folder = tempFolder.newFolder("grid-full-width");
        seedRichFolder(folder, 1);
        writeText(new File(folder, "import.json"), "{\"total\":3,\"done\":1}");
        LibraryState state = loadState(folder);
        LibraryViewOptions grid = new LibraryViewOptions(Layout.GRID, Sort.NAME);

        // 첫 화면: REPORT, COUNT, NODE, NOTE
        LibraryScreen rootGrid = LibraryScreen.of(state, null, NOW, LmsLinks.NONE, grid, null);
        assertTrue(findLineByType(rootGrid, LibraryLine.Type.REPORT).isFullWidth());
        assertTrue(findLineByType(rootGrid, LibraryLine.Type.COUNT).isFullWidth());
        assertTrue(findLineByType(rootGrid, LibraryLine.Type.NOTE).isFullWidth());
        assertFalse(findNodeLine(rootGrid, "etc").isFullWidth());

        // 빈 폴더: EMPTY
        LibraryScreen emptyGrid = LibraryScreen.of(state, "sub1", NOW, LmsLinks.NONE, grid, null);
        assertTrue(findLineByType(emptyGrid, LibraryLine.Type.EMPTY).isFullWidth());

        // LMS 학습 목록 줄은 아이콘 보기에서 한 칸으로 표시된다.
        assertFalse(LibraryLine.text(LibraryLine.Type.MODULES, "바로가기").isFullWidth());

        // 아이콘 보기 파일 설명은 크기만, 손상 파일은 손상 문구를 보인다.
        LibraryScreen folderGrid = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, grid, null);
        LibraryLine fileInGrid = findNodeLine(folderGrid, "f1");
        LibraryLine damagedInGrid = findNodeLine(folderGrid, "damaged1");
        assertFalse(fileInGrid.isFullWidth());
        assertFalse(fileInGrid.text().contains(" · "));
        assertEquals(LibraryText.DAMAGED, damagedInGrid.text());

        LibraryScreen folderList = LibraryScreen.of(
                state, "folder1", NOW, LmsLinks.NONE, LibraryViewOptions.DEFAULT, null);
        assertTrue(findNodeLine(folderList, "f1").text().contains(" · "));
    }

    // ============================ 도우미 ============================

    private static File seedRichFolder(File folder, int validFileCount) throws IOException {
        File blobs = new File(folder, "blobs");
        writeText(new File(blobs, "bad1.pdf"), "12");
        writeText(new File(blobs, "etc1.pdf"), "1234");
        writeText(new File(blobs, "etcBad.pdf"), "1");

        StringBuilder nodes = new StringBuilder();
        nodes.append("{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1000},");
        nodes.append("{\"id\":\"etcFile\",\"parentId\":\"etc\",\"kind\":\"FILE\",")
                .append("\"name\":\"기타파일.pdf\",\"blob\":\"etc1.pdf\",\"size\":4,")
                .append("\"addedAt\":1001},");
        nodes.append("{\"id\":\"etcDamaged\",\"parentId\":\"etc\",\"kind\":\"FILE\",")
                .append("\"name\":\"기타손상.pdf\",\"blob\":\"etcBad.pdf\",\"size\":50,")
                .append("\"addedAt\":1002},");
        nodes.append("{\"id\":\"term1\",\"kind\":\"TERM\",\"name\":\"2026년 2학기\",")
                .append("\"termId\":20,\"addedAt\":1003},");
        nodes.append("{\"id\":\"course1\",\"parentId\":\"term1\",\"kind\":\"COURSE\",")
                .append("\"name\":\"자료구조\",\"lmsId\":101,\"addedAt\":1004},");
        nodes.append("{\"id\":\"folder1\",\"parentId\":\"course1\",\"kind\":\"FOLDER\",")
                .append("\"name\":\"강의자료\",\"addedAt\":1005},");
        nodes.append("{\"id\":\"sub1\",\"parentId\":\"folder1\",\"kind\":\"FOLDER\",")
                .append("\"name\":\"하위폴더\",\"addedAt\":1006},");
        nodes.append("{\"id\":\"damaged1\",\"parentId\":\"folder1\",\"kind\":\"FILE\",")
                .append("\"name\":\"손상파일.pdf\",\"blob\":\"bad1.pdf\",\"size\":99,")
                .append("\"addedAt\":1007}");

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
        return folder;
    }

    private static LibraryState loadState(File folder) {
        AtomicInteger seq = new AtomicInteger();
        Supplier<String> ids = () -> "id-" + seq.incrementAndGet();
        LibraryDisk disk = new LibraryDisk();
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> NOW);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        LibraryRepository repo = new LibraryRepository(
                store, importer, NO_COURSES, DIRECT, DIRECT, DIRECT, () -> NOW);
        repo.load();
        return repo.state().getValue();
    }

    // LmsLinks 생성자가 private이어서 학습 목록이 있는 연결 상태를 구성한다.
    private static LmsLinks linksOf(AssignmentData all, AssignmentData withModules, long now)
            throws Exception {
        Constructor<LmsLinks> ctor = LmsLinks.class.getDeclaredConstructor(
                AssignmentData.class, AssignmentData.class, long.class);
        ctor.setAccessible(true);
        return ctor.newInstance(all, withModules, now);
    }

    private static Set<String> fileIdSet(int count) {
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 1; i <= count; i++) ids.add("f" + i);
        return ids;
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

    private static LibraryLine findLineByType(LibraryScreen screen, LibraryLine.Type type) {
        for (LibraryLine line : screen.lines()) {
            if (line.type() == type) return line;
        }
        return null;
    }

    private static List<LibraryLine> nodeLinesOf(LibraryScreen screen) {
        List<LibraryLine> result = new ArrayList<>();
        for (LibraryLine line : screen.lines()) {
            if (line.type() == LibraryLine.Type.NODE) result.add(line);
        }
        return result;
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
}
