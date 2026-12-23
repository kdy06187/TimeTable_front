package com.example.timetable.library;

import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryNode.Kind;
import com.example.timetable.library.LibraryState.Phase;
import com.example.timetable.lms.LmsModels;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class LibraryTaskLinkTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void linkTask_fileInCourseAndSubfolder_linksSwitchesUnlinksAndKeepsImmutability() {
        LibraryTree tree = treeWithTwoCourses();
        String courseA = tree.findCourse(101L).id();
        tree = tree.addFolder(courseA, "실습");
        String folderId = childByName(tree, courseA, "실습").id();
        tree = tree.addFile(courseA, file("개요.pdf", "b1.pdf", 10));
        tree = tree.addFile(folderId, file("보고서.pdf", "b2.pdf", 20));
        String rootFileId = childByName(tree, courseA, "개요.pdf").id();
        String nestedFileId = childByName(tree, folderId, "보고서.pdf").id();

        LibraryTree linked = tree.linkTask(rootFileId, 501L).linkTask(nestedFileId, 501L);
        assertNull(tree.find(rootFileId).taskId());
        assertNull(tree.find(nestedFileId).taskId());
        assertEquals(Long.valueOf(501L), linked.find(rootFileId).taskId());
        assertEquals(Long.valueOf(501L), linked.find(nestedFileId).taskId());

        assertSame(linked, linked.linkTask(rootFileId, 501L));

        LibraryTree switched = linked.linkTask(rootFileId, 502L);
        assertEquals(Long.valueOf(502L), switched.find(rootFileId).taskId());
        assertEquals(Long.valueOf(501L), switched.find(nestedFileId).taskId());

        LibraryTree unlinked = switched.linkTask(rootFileId, null);
        assertNull(unlinked.find(rootFileId).taskId());
        assertSame(unlinked, unlinked.linkTask(rootFileId, null));
    }

    @Test
    public void linkTask_fileOutsideCourse_rejectedWithCannotLink() {
        LibraryTree tree = treeWithTwoCourses();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "개인");
        String etcSubId = childByName(tree, etcId, "개인").id();
        tree = tree.addFile(etcId, file("메모.pdf", "b1.pdf", 10));
        tree = tree.addFile(etcSubId, file("증명.pdf", "b2.pdf", 10));
        String etcFileId = childByName(tree, etcId, "메모.pdf").id();
        String etcSubFileId = childByName(tree, etcSubId, "증명.pdf").id();
        LibraryTree ready = tree;

        assertThrowsReason(Reason.CANNOT_LINK, () -> ready.linkTask(etcFileId, 501L));
        assertThrowsReason(Reason.CANNOT_LINK, () -> ready.linkTask(etcSubFileId, 501L));
        assertSame(ready, ready.linkTask(etcFileId, null));
    }

    @Test
    public void linkTask_foldersOrMissingId_rejectedWithCannotLinkOrNotFound() {
        LibraryTree tree = treeWithTwoCourses();
        String termId = firstByKind(tree, Kind.TERM).id();
        String courseId = tree.findCourse(101L).id();
        String etcId = tree.etc().id();
        tree = tree.addFolder(courseId, "폴더");
        String userFolderId = childByName(tree, courseId, "폴더").id();
        LibraryTree ready = tree;

        assertThrowsReason(Reason.CANNOT_LINK, () -> ready.linkTask(termId, 501L));
        assertThrowsReason(Reason.CANNOT_LINK, () -> ready.linkTask(courseId, 501L));
        assertThrowsReason(Reason.CANNOT_LINK, () -> ready.linkTask(etcId, 501L));
        assertThrowsReason(Reason.CANNOT_LINK, () -> ready.linkTask(userFolderId, 501L));
        assertThrowsReason(Reason.CANNOT_LINK, () -> ready.linkTask(userFolderId, null));

        assertThrowsReason(Reason.NOT_FOUND, () -> ready.linkTask("missing", 501L));
        assertThrowsReason(Reason.NOT_FOUND, () -> ready.linkTask(null, 501L));
    }

    @Test
    public void move_withinSameCourse_preservesTaskLinksForFilesAndFolders() {
        LibraryTree tree = treeWithTwoCourses();
        String courseA = tree.findCourse(101L).id();
        tree = tree.addFolder(courseA, "폴더1");
        tree = tree.addFolder(courseA, "폴더2");
        String folder1 = childByName(tree, courseA, "폴더1").id();
        String folder2 = childByName(tree, courseA, "폴더2").id();
        tree = tree.addFolder(folder1, "안쪽");
        String innerFolder = childByName(tree, folder1, "안쪽").id();

        tree = tree.addFile(courseA, file("단독.pdf", "b1.pdf", 10));
        tree = tree.addFile(innerFolder, file("깊은파일.pdf", "b2.pdf", 10));
        String soloFile = childByName(tree, courseA, "단독.pdf").id();
        String deepFile = childByName(tree, innerFolder, "깊은파일.pdf").id();
        tree = tree.linkTask(soloFile, 701L).linkTask(deepFile, 702L);

        LibraryTree toSub = tree.move(Collections.singletonList(soloFile), folder1);
        assertEquals(Long.valueOf(701L), toSub.find(soloFile).taskId());

        LibraryTree toSameParent = toSub.move(Collections.singletonList(soloFile), folder1);
        assertEquals(Long.valueOf(701L), toSameParent.find(soloFile).taskId());

        LibraryTree backToCourse = toSameParent.move(Collections.singletonList(soloFile), courseA);
        assertEquals(Long.valueOf(701L), backToCourse.find(soloFile).taskId());

        LibraryTree folderMoved = backToCourse.move(Collections.singletonList(folder1), folder2);
        assertEquals(Long.valueOf(702L), folderMoved.find(deepFile).taskId());
    }

    @Test
    public void move_fileToAnotherCourseOrEtc_clearsTaskLink() {
        LibraryTree tree = treeWithTwoCourses();
        String courseA = tree.findCourse(101L).id();
        String courseB = tree.findCourse(102L).id();
        String etcId = tree.etc().id();
        tree = tree.addFolder(courseB, "다른과목폴더");
        tree = tree.addFolder(etcId, "기타폴더");
        String courseBSub = childByName(tree, courseB, "다른과목폴더").id();
        String etcSub = childByName(tree, etcId, "기타폴더").id();

        tree = tree.addFile(courseA, file("과제1.pdf", "b1.pdf", 10));
        tree = tree.addFile(courseA, file("과제2.pdf", "b2.pdf", 10));
        tree = tree.addFile(courseA, file("과제3.pdf", "b3.pdf", 10));
        tree = tree.addFile(courseA, file("과제4.pdf", "b4.pdf", 10));
        String f1 = childByName(tree, courseA, "과제1.pdf").id();
        String f2 = childByName(tree, courseA, "과제2.pdf").id();
        String f3 = childByName(tree, courseA, "과제3.pdf").id();
        String f4 = childByName(tree, courseA, "과제4.pdf").id();
        tree = tree.linkTask(f1, 801L).linkTask(f2, 801L).linkTask(f3, 801L).linkTask(f4, 801L);

        LibraryTree moved = tree
                .move(Collections.singletonList(f1), courseB)
                .move(Collections.singletonList(f2), courseBSub)
                .move(Collections.singletonList(f3), etcId)
                .move(Collections.singletonList(f4), etcSub);

        assertNull(moved.find(f1).taskId());
        assertNull(moved.find(f2).taskId());
        assertNull(moved.find(f3).taskId());
        assertNull(moved.find(f4).taskId());
        assertTrue(moved.filesForTask(801L).isEmpty());
    }

    @Test
    public void move_folderToAnotherCourseOrEtc_clearsTaskLinksAcrossNestedDepths() {
        LibraryTree tree = treeWithTwoCourses();
        String courseA = tree.findCourse(101L).id();
        String courseB = tree.findCourse(102L).id();
        String etcId = tree.etc().id();

        tree = tree.addFolder(courseA, "상위");
        String level1 = childByName(tree, courseA, "상위").id();
        tree = tree.addFolder(level1, "중간");
        String level2 = childByName(tree, level1, "중간").id();
        tree = tree.addFolder(level2, "최하위");
        String level3 = childByName(tree, level2, "최하위").id();

        tree = tree.addFile(level1, file("1단계.pdf", "b1.pdf", 10));
        tree = tree.addFile(level2, file("2단계.pdf", "b2.pdf", 10));
        tree = tree.addFile(level3, file("3단계.pdf", "b3.pdf", 10));
        String f1 = childByName(tree, level1, "1단계.pdf").id();
        String f2 = childByName(tree, level2, "2단계.pdf").id();
        String f3 = childByName(tree, level3, "3단계.pdf").id();
        tree = tree.linkTask(f1, 901L).linkTask(f2, 902L).linkTask(f3, 903L);

        LibraryTree toCourseB = tree.move(Collections.singletonList(level1), courseB);
        assertNull(toCourseB.find(f1).taskId());
        assertNull(toCourseB.find(f2).taskId());
        assertNull(toCourseB.find(f3).taskId());
        assertTrue(toCourseB.filesForTask(901L).isEmpty());
        assertTrue(toCourseB.filesForTask(902L).isEmpty());
        assertTrue(toCourseB.filesForTask(903L).isEmpty());

        LibraryTree toEtc = tree.move(Collections.singletonList(level1), etcId);
        assertNull(toEtc.find(f1).taskId());
        assertNull(toEtc.find(f2).taskId());
        assertNull(toEtc.find(f3).taskId());
    }

    @Test
    public void move_batchWithMixedCourses_keepsSameCourseLinkAndClearsOtherCourseLinks() {
        LibraryTree tree = treeWithTwoCourses();
        String courseA = tree.findCourse(101L).id();
        String courseB = tree.findCourse(102L).id();

        tree = tree.addFolder(courseA, "도착");
        String targetInA = childByName(tree, courseA, "도착").id();
        tree = tree.addFile(courseA, file("같은과목.pdf", "b1.pdf", 10));
        String fileInA = childByName(tree, courseA, "같은과목.pdf").id();

        tree = tree.addFile(courseB, file("다른과목.pdf", "b2.pdf", 10));
        String fileInB = childByName(tree, courseB, "다른과목.pdf").id();
        tree = tree.addFolder(courseB, "다른폴더");
        String folderInB = childByName(tree, courseB, "다른폴더").id();
        tree = tree.addFile(folderInB, file("안쪽.pdf", "b3.pdf", 10));
        String nestedInB = childByName(tree, folderInB, "안쪽.pdf").id();

        tree = tree.linkTask(fileInA, 10L)
                .linkTask(fileInB, 20L)
                .linkTask(nestedInB, 30L);

        LibraryTree moved = tree.move(Arrays.asList(fileInA, fileInB, folderInB), targetInA);
        assertEquals(Long.valueOf(10L), moved.find(fileInA).taskId());
        assertNull(moved.find(fileInB).taskId());
        assertNull(moved.find(nestedInB).taskId());

        // 옮길 수 없는 항목이 섞이면 예외가 나고 원래 연결은 바뀌지 않는다.
        LibraryTree ready = tree;
        assertThrowsReason(Reason.FIXED_FOLDER,
                () -> ready.move(Arrays.asList(fileInB, courseB), targetInA));
        assertEquals(Long.valueOf(20L), ready.find(fileInB).taskId());
    }

    @Test
    public void rename_linkedFileOrAncestorFolder_preservesTaskLink() {
        LibraryTree tree = treeWithTwoCourses();
        String courseA = tree.findCourse(101L).id();
        tree = tree.addFolder(courseA, "실습");
        String folderId = childByName(tree, courseA, "실습").id();
        tree = tree.addFile(folderId, file("초안.pdf", "b1.pdf", 10));
        String fileId = childByName(tree, folderId, "초안.pdf").id();
        tree = tree.linkTask(fileId, 601L);

        LibraryTree renamedFile = tree.rename(fileId, "최종본");
        assertEquals("최종본.pdf", renamedFile.find(fileId).name());
        assertEquals(Long.valueOf(601L), renamedFile.find(fileId).taskId());

        LibraryTree renamedFolder = renamedFile.rename(folderId, "과제모음");
        assertEquals("과제모음", renamedFolder.find(folderId).name());
        assertEquals(Long.valueOf(601L), renamedFolder.find(fileId).taskId());
    }

    @Test
    public void filesForTask_collectsAcrossFoldersInNaturalNameOrderAndExcludesOtherTasks() {
        LibraryTree tree = treeWithTwoCourses();
        String courseA = tree.findCourse(101L).id();
        tree = tree.addFolder(courseA, "폴더A");
        tree = tree.addFolder(courseA, "폴더B");
        String folderA = childByName(tree, courseA, "폴더A").id();
        String folderB = childByName(tree, courseA, "폴더B").id();

        tree = tree.addFile(courseA, file("10주차.pdf", "b1.pdf", 10));
        tree = tree.addFile(folderA, file("정리 (2).pdf", "b2.pdf", 10));
        tree = tree.addFile(folderB, file("2주차.pdf", "b3.pdf", 10));
        tree = tree.addFile(folderB, file("정리.pdf", "b4.pdf", 10));
        tree = tree.addFile(folderA, file("다른과제.pdf", "b5.pdf", 10));
        tree = tree.addFile(courseA, file("미연결.pdf", "b6.pdf", 10));

        String f10 = childByName(tree, courseA, "10주차.pdf").id();
        String fDup = childByName(tree, folderA, "정리 (2).pdf").id();
        String f2 = childByName(tree, folderB, "2주차.pdf").id();
        String fBase = childByName(tree, folderB, "정리.pdf").id();
        String fOther = childByName(tree, folderA, "다른과제.pdf").id();

        tree = tree.linkTask(f10, 100L)
                .linkTask(fDup, 100L)
                .linkTask(f2, 100L)
                .linkTask(fBase, 100L)
                .linkTask(fOther, 200L);

        assertEquals(
                Arrays.asList("2주차.pdf", "10주차.pdf", "정리.pdf", "정리 (2).pdf"),
                namesOf(tree.filesForTask(100L)));
        assertEquals(Collections.singletonList("다른과제.pdf"), namesOf(tree.filesForTask(200L)));
        assertTrue(tree.filesForTask(999L).isEmpty());
    }

    @Test
    public void courseOfAndFindCourse_resolvesCourseOrReturnsNullOutside() {
        LibraryTree tree = treeWithTwoCourses();
        LibraryNode term = firstByKind(tree, Kind.TERM);
        LibraryNode courseA = tree.findCourse(101L);
        LibraryNode courseB = tree.findCourse(102L);
        String etcId = tree.etc().id();

        tree = tree.addFolder(courseA.id(), "실습");
        String courseFolder = childByName(tree, courseA.id(), "실습").id();
        tree = tree.addFile(courseFolder, file("보고서.pdf", "b1.pdf", 10));
        String courseFile = childByName(tree, courseFolder, "보고서.pdf").id();

        tree = tree.addFolder(etcId, "개인");
        String etcFolder = childByName(tree, etcId, "개인").id();
        tree = tree.addFile(etcFolder, file("메모.pdf", "b2.pdf", 10));
        String etcFile = childByName(tree, etcFolder, "메모.pdf").id();

        assertEquals(courseA.id(), tree.courseOf(courseA.id()).id());
        assertEquals(courseA.id(), tree.courseOf(courseFolder).id());
        assertEquals(courseA.id(), tree.courseOf(courseFile).id());
        assertEquals(courseB.id(), tree.courseOf(courseB.id()).id());

        assertNull(tree.courseOf(term.id()));
        assertNull(tree.courseOf(etcId));
        assertNull(tree.courseOf(etcFolder));
        assertNull(tree.courseOf(etcFile));
        assertNull(tree.courseOf("missing"));
        assertNull(tree.courseOf(null));

        assertEquals("자료구조", tree.findCourse(101L).name());
        assertEquals("알고리즘", tree.findCourse(102L).name());
        assertNull(tree.findCourse(999L));
    }

    @Test
    public void restore_orphanOrCyclicLinkedFilesMovedToEtc_clearsTaskLinks() {
        LibraryNode etc = LibraryNode.etc("etc", 1L);
        LibraryNode orphan = LibraryNode.file(
                "f1", "missing-parent", "잃은파일.pdf", file("잃은파일.pdf", "b1.pdf", 10), 2L)
                .withTaskId(401L);
        LibraryNode loopA = LibraryNode.folder("a", "b", "순환A", 3L);
        LibraryNode loopB = LibraryNode.folder("b", "a", "순환B", 4L);
        LibraryNode insideLoop = LibraryNode.file(
                "f2", "b", "안쪽.pdf", file("안쪽.pdf", "b2.pdf", 10), 5L)
                .withTaskId(402L);

        LibraryTree restored = LibraryTree.restore(
                Arrays.asList(etc, orphan, loopA, loopB, insideLoop),
                idGenerator(), clockGenerator());

        assertNull(restored.find("f1").taskId());
        assertNull(restored.find("f2").taskId());
        assertTrue(restored.filesForTask(401L).isEmpty());
        assertTrue(restored.filesForTask(402L).isEmpty());
    }

    @Test
    public void storeSaveAndLoad_persistsTaskLinkAndUnlinkAcrossRestart() throws Exception {
        File folder = tempFolder.newFolder("link-persist");
        writeBytes(new File(new File(folder, "blobs"), "b1.pdf"), "hello");
        LibraryStore writer = new LibraryStore(folder, new LibraryDisk(), idGenerator(),
                clockGenerator());

        LibraryTree tree = treeWithTwoCourses();
        String courseA = tree.findCourse(101L).id();
        tree = tree.addFile(courseA, file("제출용.pdf", "b1.pdf", 5));
        String fileId = childByName(tree, courseA, "제출용.pdf").id();
        tree = tree.linkTask(fileId, 555L);
        writer.save(tree);

        LibraryStore reloadedStore = new LibraryStore(folder, new LibraryDisk(), idGenerator(),
                clockGenerator());
        LibraryState loaded = reloadedStore.load();
        assertEquals(Phase.READY, loaded.phase());
        assertEquals(Long.valueOf(555L), loaded.tree().find(fileId).taskId());
        assertEquals(Collections.singletonList("제출용.pdf"),
                namesOf(loaded.tree().filesForTask(555L)));

        LibraryTree unlinked = loaded.tree().linkTask(fileId, null);
        reloadedStore.save(unlinked);

        LibraryState afterUnlink = new LibraryStore(folder, new LibraryDisk(), idGenerator(),
                clockGenerator()).load();
        assertNull(afterUnlink.tree().find(fileId).taskId());
        assertTrue(afterUnlink.tree().filesForTask(555L).isEmpty());
    }

    // ============================ 도우미 ============================

    private static LibraryTree treeWithTwoCourses() {
        LmsModels.Term term = new LmsModels.Term(20L, "2026년 2학기", null, null);
        LmsModels.Course courseA = LmsModels.Course.neverReceived(101L, "자료구조").withTerm(term);
        LmsModels.Course courseB = LmsModels.Course.neverReceived(102L, "알고리즘").withTerm(term);
        return LibraryTree.empty(idGenerator(), clockGenerator())
                .syncCourses(Arrays.asList(courseA, courseB));
    }

    private static Supplier<String> idGenerator() {
        AtomicInteger seq = new AtomicInteger(1);
        return () -> "id-" + seq.getAndIncrement();
    }

    private static LongSupplier clockGenerator() {
        AtomicLong time = new AtomicLong(1000L);
        return () -> time.getAndAdd(1000L);
    }

    private static NewFile file(String name, String blob, long size) {
        return new NewFile(name, blob, size);
    }

    private static LibraryNode firstByKind(LibraryTree tree, Kind kind) {
        for (LibraryNode node : tree.nodes()) {
            if (node.kind() == kind) return node;
        }
        fail("종류가 없는 항목: " + kind);
        return null;
    }

    private static LibraryNode childByName(LibraryTree tree, String parentId, String name) {
        for (LibraryNode child : tree.children(parentId)) {
            if (child.name().equals(name)) return child;
        }
        fail("이름이 없는 항목: " + name);
        return null;
    }

    private static List<String> namesOf(List<LibraryNode> nodes) {
        List<String> names = new ArrayList<>();
        for (LibraryNode node : nodes) names.add(node.name());
        return names;
    }

    private static void writeBytes(File file, String content) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("폴더를 만들지 못했습니다");
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void assertThrowsReason(Reason expected, Runnable action) {
        try {
            action.run();
            fail("예외가 나야 합니다: " + expected);
        } catch (LibraryException actual) {
            assertEquals(expected, actual.reason());
        }
    }
}
