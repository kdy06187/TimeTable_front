package com.example.timetable.library;

import com.example.timetable.library.LibraryNode.Kind;
import com.example.timetable.library.LibraryTree.Sort;
import com.example.timetable.lms.LmsModels;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LibrarySortTest {

    @Test
    public void sortByName_ordersFilesNaturallyByNumberAndStem() {
        LibraryTree tree = LibraryTree.empty(idGenerator(), clockGenerator());
        String etcId = tree.etc().id();
        tree = tree.addFile(etcId, file("10주차.pdf", "b1.pdf", 10))
                .addFile(etcId, file("2주차.pdf", "b2.pdf", 10))
                .addFile(etcId, file("1주차.pdf", "b3.pdf", 10))
                .addFile(etcId, file("정리 (2).pdf", "b4.pdf", 10))
                .addFile(etcId, file("정리.pdf", "b5.pdf", 10))
                .addFile(etcId, file("강의.pdf", "b6.pdf", 10));

        assertEquals(
                Arrays.asList("1주차.pdf", "2주차.pdf", "10주차.pdf", "강의.pdf", "정리.pdf",
                        "정리 (2).pdf"),
                namesOf(tree.children(etcId, Sort.NAME)));
    }

    @Test
    public void sortByRecent_ordersNewestAddedAtFirst() {
        AtomicLong now = new AtomicLong(1000L);
        LibraryTree tree = LibraryTree.empty(idGenerator(), now::get);
        String etcId = tree.etc().id();

        now.set(1000L);
        tree = tree.addFile(etcId, file("가.pdf", "b1.pdf", 500));
        now.set(3000L);
        tree = tree.addFile(etcId, file("다.pdf", "b2.pdf", 100));
        now.set(2000L);
        tree = tree.addFile(etcId, file("나.pdf", "b3.pdf", 900));

        assertEquals(
                Arrays.asList("다.pdf", "나.pdf", "가.pdf"),
                namesOf(tree.children(etcId, Sort.RECENT)));
    }

    @Test
    public void sortBySize_ordersLargestFirstIncludingSizesAboveIntMax() {
        LibraryTree tree = LibraryTree.empty(idGenerator(), clockGenerator());
        String etcId = tree.etc().id();
        tree = tree.addFile(etcId, file("영바이트.txt", "b1.txt", 0L))
                .addFile(etcId, file("중간.pdf", "b2.pdf", 2_000_000L))
                .addFile(etcId, file("초대형.zip", "b3.zip", 3_000_000_000L))
                .addFile(etcId, file("작음.pdf", "b4.pdf", 500L));

        assertEquals(
                Arrays.asList("초대형.zip", "중간.pdf", "작음.pdf", "영바이트.txt"),
                namesOf(tree.children(etcId, Sort.SIZE)));
    }

    @Test
    public void sortByRecent_breaksTiesWithNaturalNameOrder() {
        AtomicLong now = new AtomicLong(5000L);
        LibraryTree tree = LibraryTree.empty(idGenerator(), now::get);
        String etcId = tree.etc().id();

        now.set(2000L);
        tree = tree.addFile(etcId, file("10주차.pdf", "b1.pdf", 10))
                .addFile(etcId, file("정리 (2).pdf", "b2.pdf", 20))
                .addFile(etcId, file("2주차.pdf", "b3.pdf", 30))
                .addFile(etcId, file("정리.pdf", "b4.pdf", 40));
        now.set(3000L);
        tree = tree.addFile(etcId, file("가장최근.pdf", "b5.pdf", 5));
        now.set(1000L);
        tree = tree.addFile(etcId, file("가장오래됨.pdf", "b6.pdf", 999));

        assertEquals(
                Arrays.asList("가장최근.pdf", "2주차.pdf", "10주차.pdf", "정리.pdf", "정리 (2).pdf",
                        "가장오래됨.pdf"),
                namesOf(tree.children(etcId, Sort.RECENT)));
    }

    @Test
    public void sortBySize_breaksTiesWithNaturalNameOrder() {
        LibraryTree tree = LibraryTree.empty(idGenerator(), clockGenerator());
        String etcId = tree.etc().id();
        tree = tree.addFile(etcId, file("10주차.pdf", "b1.pdf", 1024L))
                .addFile(etcId, file("정리 (2).pdf", "b2.pdf", 1024L))
                .addFile(etcId, file("2주차.pdf", "b3.pdf", 1024L))
                .addFile(etcId, file("정리.pdf", "b4.pdf", 1024L))
                .addFile(etcId, file("제일큼.pdf", "b5.pdf", 4096L))
                .addFile(etcId, file("제일작음.pdf", "b6.pdf", 128L));

        assertEquals(
                Arrays.asList("제일큼.pdf", "2주차.pdf", "10주차.pdf", "정리.pdf", "정리 (2).pdf",
                        "제일작음.pdf"),
                namesOf(tree.children(etcId, Sort.SIZE)));
    }

    @Test
    public void foldersStayBeforeFilesInCreationOrderAcrossAllSorts() {
        AtomicLong now = new AtomicLong(1000L);
        LibraryTree tree = LibraryTree.empty(idGenerator(), now::get);
        String etcId = tree.etc().id();

        now.set(1000L);
        tree = tree.addFolder(etcId, "다폴더");
        now.set(2000L);
        tree = tree.addFile(etcId, file("b.pdf", "b1.pdf", 500L));
        now.set(3000L);
        tree = tree.addFolder(etcId, "가폴더");
        now.set(4000L);
        tree = tree.addFile(etcId, file("a.pdf", "b2.pdf", 100L));
        now.set(5000L);
        tree = tree.addFolder(etcId, "나폴더");
        now.set(6000L);
        tree = tree.addFile(etcId, file("c.pdf", "b3.pdf", 900L));

        assertEquals(
                Arrays.asList("다폴더", "가폴더", "나폴더", "a.pdf", "b.pdf", "c.pdf"),
                namesOf(tree.children(etcId, Sort.NAME)));
        assertEquals(
                Arrays.asList("다폴더", "가폴더", "나폴더", "c.pdf", "a.pdf", "b.pdf"),
                namesOf(tree.children(etcId, Sort.RECENT)));
        assertEquals(
                Arrays.asList("다폴더", "가폴더", "나폴더", "c.pdf", "b.pdf", "a.pdf"),
                namesOf(tree.children(etcId, Sort.SIZE)));
    }

    @Test
    public void rootAndTermFoldersKeepDisplayOrderAcrossAllSorts() {
        LmsModels.Term olderTerm = new LmsModels.Term(10L, "2026년 1학기", null, null);
        LmsModels.Term newerTerm = new LmsModels.Term(20L, "2026년 2학기", null, null);
        LmsModels.Course c1 = LmsModels.Course.neverReceived(101L, "자료구조").withTerm(newerTerm);
        LmsModels.Course c2 = LmsModels.Course.neverReceived(102L, "알고리즘").withTerm(newerTerm);
        LmsModels.Course c3 = LmsModels.Course.neverReceived(103L, "운영체제").withTerm(olderTerm);

        LibraryTree tree = LibraryTree.empty(idGenerator(), clockGenerator())
                .syncCourses(Arrays.asList(c3, c1, c2));
        String newerTermId = tree.findCourse(101L).parentId();

        List<String> expectedRoot = namesOf(tree.children(null));
        List<String> expectedCourses = namesOf(tree.children(newerTermId));
        for (Sort sort : Sort.values()) {
            assertEquals(expectedRoot, namesOf(tree.children(null, sort)));
            assertEquals(expectedCourses, namesOf(tree.children(newerTermId, sort)));
        }
    }

    @Test
    public void defaultChildrenMethod_isNotAffectedBySortedCalls() {
        AtomicLong now = new AtomicLong(1000L);
        LibraryTree tree = LibraryTree.empty(idGenerator(), now::get);
        String etcId = tree.etc().id();

        tree = tree.addFolder(etcId, "나폴더");
        now.set(1000L);
        tree = tree.addFile(etcId, file("가.pdf", "b1.pdf", 100L));
        now.set(2000L);
        tree = tree.addFile(etcId, file("다.pdf", "b2.pdf", 900L));
        now.set(3000L);
        tree = tree.addFile(etcId, file("나.pdf", "b3.pdf", 500L));
        tree = tree.addFolder(etcId, "가폴더");

        List<String> before = namesOf(tree.children(etcId));
        List<LibraryNode> byRecent = tree.children(etcId, Sort.RECENT);
        byRecent.clear();
        tree.children(etcId, Sort.SIZE);

        assertEquals(before, namesOf(tree.children(etcId)));
        assertEquals(
                Arrays.asList("나폴더", "가폴더", "가.pdf", "나.pdf", "다.pdf"),
                namesOf(tree.children(etcId)));
    }

    @Test
    public void emptyFolderAndSingleFile_returnConsistentResultsAcrossAllSorts() {
        LibraryTree emptyTree = LibraryTree.empty(idGenerator(), clockGenerator());
        String etcId = emptyTree.etc().id();
        for (Sort sort : Sort.values()) {
            assertTrue(emptyTree.children(etcId, sort).isEmpty());
        }

        LibraryTree oneFileTree = emptyTree.addFile(etcId, file("혼자.pdf", "b1.pdf", 10L));
        for (Sort sort : Sort.values()) {
            assertEquals(
                    Collections.singletonList("혼자.pdf"),
                    namesOf(oneFileTree.children(etcId, sort)));
        }
    }

    @Test
    public void missingFolderOrNullSort_handledWithoutException() {
        LibraryTree tree = LibraryTree.empty(idGenerator(), clockGenerator());
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "폴더")
                .addFile(etcId, file("10주차.pdf", "b1.pdf", 10L))
                .addFile(etcId, file("2주차.pdf", "b2.pdf", 500L));

        assertTrue(tree.children("missing-folder", Sort.RECENT).isEmpty());
        assertEquals(
                Arrays.asList("폴더", "2주차.pdf", "10주차.pdf"),
                namesOf(tree.children(etcId, null)));
    }

    @Test
    public void sortBySize_fileWithNullSizeTreatedAsZeroAndTieBrokenByName() {
        // 손상된 목록에서 크기가 빠진 파일이 들어와도 예외 없이 0바이트로 비교한다.
        LibraryNode etc = LibraryNode.etc("etc", 1L);
        LibraryNode normal = new LibraryNode(
                "f1", "etc", Kind.FILE, "다.pdf", null, null, "b1.pdf", 100L, 2L, null);
        LibraryNode nullSize = new LibraryNode(
                "f2", "etc", Kind.FILE, "나.pdf", null, null, "b2.pdf", null, 3L, null);
        LibraryNode zeroSize = new LibraryNode(
                "f3", "etc", Kind.FILE, "가.pdf", null, null, "b3.pdf", 0L, 4L, null);

        LibraryTree restored = LibraryTree.restore(
                Arrays.asList(etc, normal, nullSize, zeroSize),
                idGenerator(), clockGenerator());

        assertEquals(
                Arrays.asList("다.pdf", "가.pdf", "나.pdf"),
                namesOf(restored.children("etc", Sort.SIZE)));
    }

    // ============================ 도우미 ============================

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

    private static List<String> namesOf(List<LibraryNode> nodes) {
        List<String> names = new ArrayList<>();
        for (LibraryNode node : nodes) names.add(node.name());
        return names;
    }
}
