package com.example.timetable.library;

import com.example.timetable.library.LibraryNode.Kind;
import com.example.timetable.lms.LmsModels;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class LibraryTreeSyncTest {

    @Test
    public void syncCourses_newCourses_createsTermAndCourseFolders() {
        LmsModels.Term term = new LmsModels.Term(20L, "2026년 2학기", null, null);
        LmsModels.Course ds = LmsModels.Course.neverReceived(101L, "자료구조").withTerm(term);
        LmsModels.Course os = LmsModels.Course.neverReceived(102L, "운영체제").withTerm(term);

        LibraryTree tree = emptyTree().syncCourses(Arrays.asList(ds, os));

        assertEquals(Arrays.asList("2026년 2학기", "기타"), namesOf(tree.children(null)));
        LibraryNode termNode = findByName(tree.children(null), "2026년 2학기");
        assertEquals(Kind.TERM, termNode.kind());
        assertEquals(Long.valueOf(20L), termNode.termId());

        List<LibraryNode> courses = tree.children(termNode.id());
        assertEquals(Arrays.asList("운영체제", "자료구조"), namesOf(courses));
        assertEquals(Kind.COURSE, courses.get(0).kind());
        assertEquals(Long.valueOf(102L), courses.get(0).lmsId());
        assertEquals(Long.valueOf(101L), courses.get(1).lmsId());
    }

    @Test
    public void syncCourses_renamedCourse_updatesNameAndKeepsInsideContent() {
        LmsModels.Term term = new LmsModels.Term(20L, "2026년 2학기", null, null);
        LmsModels.Course before = LmsModels.Course.neverReceived(101L, "자료구조").withTerm(term);
        LibraryTree tree = emptyTree().syncCourses(Collections.singletonList(before));

        LibraryNode courseNode = findCourseByLmsId(tree, 101L);
        tree = tree.addFolder(courseNode.id(), "실습");
        String subFolderId = findByName(tree.children(courseNode.id()), "실습").id();
        tree = tree.addFile(subFolderId, new NewFile("1주차.pdf", "b1.pdf", 100));

        LmsModels.Course after = LmsModels.Course.neverReceived(101L, "자료구조 및 실습").withTerm(term);
        LibraryTree synced = tree.syncCourses(Collections.singletonList(after));

        LibraryNode updatedCourse = synced.find(courseNode.id());
        assertNotNull(updatedCourse);
        assertEquals("자료구조 및 실습", updatedCourse.name());
        assertEquals(courseNode.parentId(), updatedCourse.parentId());
        assertEquals(1, synced.children(subFolderId).size());
        assertEquals("1주차.pdf", synced.children(subFolderId).get(0).name());
    }

    @Test
    public void syncCourses_renamedTerm_updatesTermName() {
        LmsModels.Term termBefore = new LmsModels.Term(20L, "2026-2", null, null);
        LmsModels.Course courseBefore = LmsModels.Course.neverReceived(101L, "자료구조")
                .withTerm(termBefore);
        LibraryTree tree = emptyTree().syncCourses(Collections.singletonList(courseBefore));
        String termId = findByName(tree.children(null), "2026-2").id();

        LmsModels.Term termAfter = new LmsModels.Term(20L, "2026학년도 2학기", null, null);
        LmsModels.Course courseAfter = LmsModels.Course.neverReceived(101L, "자료구조")
                .withTerm(termAfter);
        LibraryTree synced = tree.syncCourses(Collections.singletonList(courseAfter));

        assertEquals("2026학년도 2학기", synced.find(termId).name());
        assertEquals(1, synced.children(termId).size());
    }

    @Test
    public void syncCourses_disappearedCourseOrNewSemester_keepsFoldersAndFiles() {
        LmsModels.Term term1 = new LmsModels.Term(10L, "2026년 1학기", null, null);
        LmsModels.Course dropped = LmsModels.Course.neverReceived(101L, "컴퓨터구조").withTerm(term1);
        LmsModels.Course kept = LmsModels.Course.neverReceived(102L, "자료구조").withTerm(term1);

        LibraryTree tree = emptyTree().syncCourses(Arrays.asList(dropped, kept));
        String droppedId = findCourseByLmsId(tree, 101L).id();
        tree = tree.addFolder(droppedId, "필기");
        String noteFolderId = findByName(tree.children(droppedId), "필기").id();
        tree = tree.addFile(noteFolderId, new NewFile("중간정리.pdf", "b1.pdf", 250));

        // 새 학기로 바뀌어 이전 과목들이 목록에서 사라진 경우
        LmsModels.Term term2 = new LmsModels.Term(20L, "2026년 2학기", null, null);
        LmsModels.Course nextCourse = LmsModels.Course.neverReceived(201L, "네트워크").withTerm(term2);
        LibraryTree nextSemester = tree.syncCourses(Collections.singletonList(nextCourse));

        assertNotNull(nextSemester.find(droppedId));
        assertEquals("컴퓨터구조", nextSemester.find(droppedId).name());
        assertEquals(1, nextSemester.children(noteFolderId).size());
        assertEquals("중간정리.pdf", nextSemester.children(noteFolderId).get(0).name());

        // 빈 목록으로 맞춰도 기존 폴더와 파일은 남는다.
        LibraryTree afterEmpty = nextSemester.syncCourses(Collections.emptyList());
        assertNotNull(afterEmpty.find(droppedId));
        assertEquals(1, afterEmpty.children(noteFolderId).size());
    }

    @Test
    public void syncCourses_coursesWithoutTermId_groupedIntoSingleUnknownTerm() {
        LmsModels.Term namedWithoutId = new LmsModels.Term(null, "알수없는학기", null, null);
        LmsModels.Course c1 = LmsModels.Course.neverReceived(101L, "특강A")
                .withTerm(LmsModels.Term.UNKNOWN);
        LmsModels.Course c2 = LmsModels.Course.neverReceived(102L, "특강B")
                .withTerm(namedWithoutId);

        LibraryTree tree = emptyTree().syncCourses(Arrays.asList(c1, c2));

        assertEquals(Arrays.asList("학기 미정", "기타"), namesOf(tree.children(null)));
        LibraryNode unknownTerm = findByName(tree.children(null), "학기 미정");
        assertNull(unknownTerm.termId());
        assertEquals(Arrays.asList("특강A", "특강B"), namesOf(tree.children(unknownTerm.id())));

        // 다시 맞춰도 "학기 미정" 이름이 바뀌지 않는다.
        LibraryTree resynced = tree.syncCourses(Collections.singletonList(c2));
        assertSame(tree, resynced);
        assertEquals("학기 미정", resynced.find(unknownTerm.id()).name());
    }

    @Test
    public void syncCourses_noChanges_returnsSameTreeInstance() {
        LmsModels.Term term = new LmsModels.Term(20L, "2026년 2학기", null, null);
        LmsModels.Course c1 = LmsModels.Course.neverReceived(101L, "자료구조").withTerm(term);
        LmsModels.Course c2 = LmsModels.Course.neverReceived(102L, "운영체제").withTerm(term);

        LibraryTree empty = emptyTree();
        assertSame(empty, empty.syncCourses(Collections.emptyList()));

        LibraryTree first = empty.syncCourses(Arrays.asList(c1, c2));
        assertNotSame(empty, first);
        assertSame(first, first.syncCourses(Arrays.asList(c1, c2)));
        assertSame(first, first.syncCourses(Collections.singletonList(c1)));
    }

    @Test
    public void syncCourses_pastTermCourseWithCurrentTerm_placedUnderPastTerm() {
        LmsModels.Term pastTerm = new LmsModels.Term(10L, "2026년 1학기", null, null);
        LmsModels.Term currentTerm = new LmsModels.Term(20L, "2026년 2학기", null, null);
        LmsModels.Course pastCourse = LmsModels.Course.neverReceived(101L, "지난과제과목")
                .withTerm(pastTerm);
        LmsModels.Course currentCourse = LmsModels.Course.neverReceived(201L, "이번학기과목")
                .withTerm(currentTerm);

        LibraryTree tree = emptyTree().syncCourses(Arrays.asList(pastCourse, currentCourse));

        assertEquals(
                Arrays.asList("2026년 2학기", "2026년 1학기", "기타"),
                namesOf(tree.children(null)));
        LibraryNode pastTermNode = findByName(tree.children(null), "2026년 1학기");
        LibraryNode currentTermNode = findByName(tree.children(null), "2026년 2학기");

        assertEquals(Collections.singletonList("지난과제과목"),
                namesOf(tree.children(pastTermNode.id())));
        assertEquals(Collections.singletonList("이번학기과목"),
                namesOf(tree.children(currentTermNode.id())));
    }

    @Test
    public void syncCourses_blankCourseOrTermName_usesDefaultNamesAndPreservesExistingTermName() {
        LmsModels.Term blankTerm = new LmsModels.Term(30L, "   ", null, null);
        LmsModels.Course blankCourse = LmsModels.Course.neverReceived(301L, "  ")
                .withTerm(blankTerm);

        LibraryTree tree = emptyTree().syncCourses(Collections.singletonList(blankCourse));
        LibraryNode termNode = findByName(tree.children(null), "이름 없는 학기");
        LibraryNode courseNode = findCourseByLmsId(tree, 301L);
        assertEquals("이름 없는 과목", courseNode.name());

        // 학기 이름이 생긴 뒤 다시 빈 학기 이름이 와도 기존 학기 이름을 유지한다.
        LibraryTree named = tree.syncCourses(Collections.singletonList(
                LmsModels.Course.neverReceived(301L, "캡스톤")
                        .withTerm(new LmsModels.Term(30L, "2026년 여름학기", null, null))));
        assertEquals("2026년 여름학기", named.find(termNode.id()).name());

        LibraryTree afterBlankTerm = named.syncCourses(Collections.singletonList(
                LmsModels.Course.neverReceived(301L, "캡스톤")
                        .withTerm(new LmsModels.Term(30L, null, null, null))));
        assertSame(named, afterBlankTerm);
    }

    @Test
    public void syncCourses_doesNotModifyOriginalTree() {
        LibraryTree original = emptyTree();
        LmsModels.Term term = new LmsModels.Term(20L, "2026년 2학기", null, null);
        LmsModels.Course course = LmsModels.Course.neverReceived(101L, "자료구조").withTerm(term);

        LibraryTree synced = original.syncCourses(Collections.singletonList(course));

        assertEquals(Collections.singletonList("기타"), namesOf(original.children(null)));
        assertEquals(Arrays.asList("2026년 2학기", "기타"), namesOf(synced.children(null)));
    }

    // ============================ 도우미 ============================

    private static LibraryTree emptyTree() {
        AtomicInteger seq = new AtomicInteger(1);
        AtomicLong time = new AtomicLong(1000L);
        return LibraryTree.empty(() -> "id-" + seq.getAndIncrement(), () -> time.getAndAdd(1000L));
    }

    private static LibraryNode findByName(List<LibraryNode> nodes, String name) {
        for (LibraryNode node : nodes) {
            if (node.name().equals(name)) return node;
        }
        throw new AssertionError("찾을 수 없는 이름: " + name);
    }

    private static LibraryNode findCourseByLmsId(LibraryTree tree, long lmsId) {
        for (LibraryNode node : tree.nodes()) {
            if (node.kind() == Kind.COURSE && Long.valueOf(lmsId).equals(node.lmsId())) return node;
        }
        throw new AssertionError("찾을 수 없는 과목: " + lmsId);
    }

    private static List<String> namesOf(List<LibraryNode> nodes) {
        List<String> names = new ArrayList<>();
        for (LibraryNode node : nodes) names.add(node.name());
        return names;
    }
}
