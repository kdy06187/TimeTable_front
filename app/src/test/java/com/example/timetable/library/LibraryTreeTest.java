package com.example.timetable.library;

import com.example.timetable.library.LibraryException.Reason;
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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class LibraryTreeTest {

    // ============================ 고정 폴더 보호 ============================

    @Test
    public void rename_fixedFolders_rejectedWithFixedFolder() {
        LibraryTree tree = treeWithOneCourse();
        LibraryNode term = firstByKind(tree, Kind.TERM);
        LibraryNode course = firstByKind(tree, Kind.COURSE);
        LibraryNode etc = tree.etc();

        assertThrowsReason(Reason.FIXED_FOLDER, () -> tree.rename(term.id(), "새 학기"));
        assertThrowsReason(Reason.FIXED_FOLDER, () -> tree.rename(course.id(), "새 과목"));
        assertThrowsReason(Reason.FIXED_FOLDER, () -> tree.rename(etc.id(), "다른 이름"));
    }

    @Test
    public void move_fixedFolders_rejectedWithFixedFolder() {
        LibraryTree tree = treeWithOneCourse();
        LibraryNode term = firstByKind(tree, Kind.TERM);
        LibraryNode course = firstByKind(tree, Kind.COURSE);
        LibraryNode etc = tree.etc();
        LibraryTree withTarget = tree.addFolder(etc.id(), "대상");
        String targetId = childByName(withTarget, etc.id(), "대상").id();

        assertThrowsReason(Reason.FIXED_FOLDER,
                () -> withTarget.move(Collections.singletonList(term.id()), targetId));
        assertThrowsReason(Reason.FIXED_FOLDER,
                () -> withTarget.move(Collections.singletonList(course.id()), targetId));
        assertThrowsReason(Reason.FIXED_FOLDER,
                () -> withTarget.move(Collections.singletonList(etc.id()), targetId));
    }

    @Test
    public void delete_fixedFolders_rejectedWithFixedFolder() {
        LibraryTree tree = treeWithOneCourse();
        LibraryNode term = firstByKind(tree, Kind.TERM);
        LibraryNode course = firstByKind(tree, Kind.COURSE);
        LibraryNode etc = tree.etc();

        int termCount = tree.countInside(Collections.singletonList(term.id()));
        int courseCount = tree.countInside(Collections.singletonList(course.id()));
        int etcCount = tree.countInside(Collections.singletonList(etc.id()));

        assertThrowsReason(Reason.FIXED_FOLDER,
                () -> tree.delete(Collections.singletonList(term.id()), termCount));
        assertThrowsReason(Reason.FIXED_FOLDER,
                () -> tree.delete(Collections.singletonList(course.id()), courseCount));
        assertThrowsReason(Reason.FIXED_FOLDER,
                () -> tree.delete(Collections.singletonList(etc.id()), etcCount));
    }

    @Test
    public void move_mixedEditableAndFixedFolder_rejectedWithFixedFolder() {
        LibraryTree tree = treeWithOneCourse();
        String courseId = firstByKind(tree, Kind.COURSE).id();
        String etcId = tree.etc().id();
        tree = tree.addFile(courseId, file("강의.pdf", "b1.pdf", 100));
        String fileId = childByName(tree, courseId, "강의.pdf").id();
        LibraryTree finalTree = tree;

        assertThrowsReason(Reason.FIXED_FOLDER,
                () -> finalTree.move(Arrays.asList(fileId, courseId), etcId));
    }

    // ============================ 넣을 수 없는 위치 거절 ============================

    @Test
    public void addFolder_intoRootTermOrFile_rejectedWithCannotHold() {
        LibraryTree tree = treeWithOneCourse();
        String termId = firstByKind(tree, Kind.TERM).id();
        String etcId = tree.etc().id();
        tree = tree.addFile(etcId, file("노트.pdf", "b1.pdf", 10));
        String fileId = childByName(tree, etcId, "노트.pdf").id();
        LibraryTree finalTree = tree;

        assertThrowsReason(Reason.CANNOT_HOLD, () -> finalTree.addFolder(null, "새 폴더"));
        assertThrowsReason(Reason.CANNOT_HOLD, () -> finalTree.addFolder(termId, "새 폴더"));
        assertThrowsReason(Reason.CANNOT_HOLD, () -> finalTree.addFolder(fileId, "새 폴더"));
    }

    @Test
    public void addFile_intoRootTermOrFile_rejectedWithCannotHold() {
        LibraryTree tree = treeWithOneCourse();
        String termId = firstByKind(tree, Kind.TERM).id();
        String etcId = tree.etc().id();
        tree = tree.addFile(etcId, file("노트.pdf", "b1.pdf", 10));
        String fileId = childByName(tree, etcId, "노트.pdf").id();
        LibraryTree finalTree = tree;

        assertThrowsReason(Reason.CANNOT_HOLD,
                () -> finalTree.addFile(null, file("a.pdf", "b2.pdf", 20)));
        assertThrowsReason(Reason.CANNOT_HOLD,
                () -> finalTree.addFile(termId, file("a.pdf", "b2.pdf", 20)));
        assertThrowsReason(Reason.CANNOT_HOLD,
                () -> finalTree.addFile(fileId, file("a.pdf", "b2.pdf", 20)));
    }

    @Test
    public void move_intoRootTermOrFile_rejectedWithCannotHold() {
        LibraryTree tree = treeWithOneCourse();
        String termId = firstByKind(tree, Kind.TERM).id();
        String etcId = tree.etc().id();
        tree = tree.addFile(etcId, file("a.pdf", "b1.pdf", 10));
        tree = tree.addFile(etcId, file("b.pdf", "b2.pdf", 10));
        String fileA = childByName(tree, etcId, "a.pdf").id();
        String fileB = childByName(tree, etcId, "b.pdf").id();
        LibraryTree finalTree = tree;

        assertThrowsReason(Reason.CANNOT_HOLD,
                () -> finalTree.move(Collections.singletonList(fileA), null));
        assertThrowsReason(Reason.CANNOT_HOLD,
                () -> finalTree.move(Collections.singletonList(fileA), termId));
        assertThrowsReason(Reason.CANNOT_HOLD,
                () -> finalTree.move(Collections.singletonList(fileA), fileB));
    }

    @Test
    public void addFolderAndMove_unknownTarget_rejectedWithNotFound() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFile(etcId, file("a.pdf", "b1.pdf", 10));
        String fileId = childByName(tree, etcId, "a.pdf").id();
        LibraryTree finalTree = tree;

        assertThrowsReason(Reason.NOT_FOUND, () -> finalTree.addFolder("missing", "폴더"));
        assertThrowsReason(Reason.NOT_FOUND,
                () -> finalTree.move(Collections.singletonList(fileId), "missing"));
        assertThrowsReason(Reason.NOT_FOUND,
                () -> finalTree.move(Collections.singletonList("missing"), etcId));
    }

    // ============================ 폴더 안 폴더 ============================

    @Test
    public void addFolder_nestedUnderCourseAndEtc_createsHierarchy() {
        LibraryTree tree = treeWithOneCourse();
        String courseId = firstByKind(tree, Kind.COURSE).id();
        String etcId = tree.etc().id();

        tree = tree.addFolder(courseId, "중간고사");
        String midId = childByName(tree, courseId, "중간고사").id();
        tree = tree.addFolder(midId, "기출");
        String examId = childByName(tree, midId, "기출").id();
        tree = tree.addFile(examId, file("2025.pdf", "b1.pdf", 50));

        tree = tree.addFolder(etcId, "개인");
        String personalId = childByName(tree, etcId, "개인").id();
        tree = tree.addFolder(personalId, "증명서");
        String certId = childByName(tree, personalId, "증명서").id();

        assertEquals(1, tree.children(examId).size());
        assertEquals("2025.pdf", tree.children(examId).get(0).name());
        assertEquals(personalId, tree.find(certId).parentId());
    }

    // ============================ 깊이 10단계 제한 ============================

    @Test
    public void addFolder_courseDepthTenAllowedAndElevenRejected() {
        LibraryTree tree = treeWithOneCourse();
        String parentId = firstByKind(tree, Kind.COURSE).id();

        for (int depth = 1; depth <= 10; depth++) {
            String name = "단계" + depth;
            tree = tree.addFolder(parentId, name);
            parentId = childByName(tree, parentId, name).id();
        }

        String tenthId = parentId;
        LibraryTree tenthTree = tree;
        assertThrowsReason(Reason.TOO_DEEP, () -> tenthTree.addFolder(tenthId, "단계11"));

        // 10단계 폴더 안에도 파일은 넣을 수 있다.
        LibraryTree withFile = tenthTree.addFile(tenthId, file("끝.pdf", "b1.pdf", 12));
        assertEquals(1, withFile.children(tenthId).size());
    }

    @Test
    public void addFolder_etcDepthTenAllowedAndElevenRejected() {
        LibraryTree tree = emptyTree();
        String parentId = tree.etc().id();

        for (int depth = 1; depth <= 10; depth++) {
            String name = "기타" + depth;
            tree = tree.addFolder(parentId, name);
            parentId = childByName(tree, parentId, name).id();
        }

        String tenthId = parentId;
        LibraryTree tenthTree = tree;
        assertThrowsReason(Reason.TOO_DEEP, () -> tenthTree.addFolder(tenthId, "기타11"));
    }

    @Test
    public void move_leafFolderAndFile_enforcesTenLevelBoundary() {
        LibraryTree tree = treeWithOneCourse();
        String courseId = firstByKind(tree, Kind.COURSE).id();
        String etcId = tree.etc().id();

        String parentId = courseId;
        String ninthId = null;
        for (int depth = 1; depth <= 10; depth++) {
            String name = "깊이" + depth;
            tree = tree.addFolder(parentId, name);
            parentId = childByName(tree, parentId, name).id();
            if (depth == 9) ninthId = parentId;
        }
        String tenthId = parentId;

        tree = tree.addFolder(etcId, "단일폴더");
        String leafFolderId = childByName(tree, etcId, "단일폴더").id();
        tree = tree.addFile(etcId, file("자료.pdf", "b1.pdf", 10));
        String fileId = childByName(tree, etcId, "자료.pdf").id();

        LibraryTree ready = tree;
        assertThrowsReason(Reason.TOO_DEEP,
                () -> ready.move(Collections.singletonList(leafFolderId), tenthId));

        LibraryTree movedFolder = ready.move(Collections.singletonList(leafFolderId), ninthId);
        assertEquals(ninthId, movedFolder.find(leafFolderId).parentId());

        LibraryTree movedFile = ready.move(Collections.singletonList(fileId), tenthId);
        assertEquals(tenthId, movedFile.find(fileId).parentId());
    }

    @Test
    public void move_nestedFolderSubtree_checksTargetDepthPlusSubtreeHeight() {
        LibraryTree tree = treeWithOneCourse();
        String courseId = firstByKind(tree, Kind.COURSE).id();
        String etcId = tree.etc().id();

        String parentId = courseId;
        String eighthId = null;
        String ninthId = null;
        for (int depth = 1; depth <= 9; depth++) {
            String name = "층" + depth;
            tree = tree.addFolder(parentId, name);
            parentId = childByName(tree, parentId, name).id();
            if (depth == 8) eighthId = parentId;
            if (depth == 9) ninthId = parentId;
        }

        // 높이 2짜리 폴더 묶음(상위 -> 하위)
        tree = tree.addFolder(etcId, "상위");
        String outerId = childByName(tree, etcId, "상위").id();
        tree = tree.addFolder(outerId, "하위");

        LibraryTree ready = tree;
        String finalNinthId = ninthId;
        assertThrowsReason(Reason.TOO_DEEP,
                () -> ready.move(Collections.singletonList(outerId), finalNinthId));

        LibraryTree moved = ready.move(Collections.singletonList(outerId), eighthId);
        assertEquals(eighthId, moved.find(outerId).parentId());
    }

    // ============================ 자기 자신·자기 안으로 옮기기 ============================

    @Test
    public void move_folderIntoSelfOrDescendant_rejectedWithIntoItself() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "상위");
        String parentId = childByName(tree, etcId, "상위").id();
        tree = tree.addFolder(parentId, "자식");
        String childId = childByName(tree, parentId, "자식").id();
        tree = tree.addFolder(childId, "손자");
        String grandChildId = childByName(tree, childId, "손자").id();
        LibraryTree finalTree = tree;

        assertThrowsReason(Reason.INTO_ITSELF,
                () -> finalTree.move(Collections.singletonList(parentId), parentId));
        assertThrowsReason(Reason.INTO_ITSELF,
                () -> finalTree.move(Collections.singletonList(parentId), childId));
        assertThrowsReason(Reason.INTO_ITSELF,
                () -> finalTree.move(Collections.singletonList(parentId), grandChildId));
    }

    @Test
    public void foldersExcept_excludesFolderAndAllDescendants() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "옮길폴더");
        String excludedId = childByName(tree, etcId, "옮길폴더").id();
        tree = tree.addFolder(excludedId, "하위폴더");
        tree = tree.addFolder(etcId, "다른폴더");
        tree = tree.addFile(etcId, file("파일.pdf", "b1.pdf", 10));

        List<String> names = namesOf(tree.foldersExcept(Collections.singletonList(excludedId)));
        assertEquals(Arrays.asList("기타", "다른폴더"), names);
    }

    // ============================ 이름 겹침과 이름 바꾸기 ============================

    @Test
    public void addFolder_duplicateNameInSameParent_rejectedAndDifferentParentAllowed() {
        LibraryTree tree = treeWithOneCourse();
        String courseId = firstByKind(tree, Kind.COURSE).id();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "과제");
        tree = tree.addFile(etcId, file("요약", "b1.pdf", 10));
        LibraryTree ready = tree;

        assertThrowsReason(Reason.NAME_TAKEN, () -> ready.addFolder(etcId, "과제"));
        assertThrowsReason(Reason.NAME_TAKEN, () -> ready.addFolder(etcId, "요약"));

        LibraryTree inCourse = ready.addFolder(courseId, "과제");
        assertNotNull(childByName(inCourse, courseId, "과제"));
    }

    @Test
    public void rename_duplicateNameRejectedAndDifferentExtensionAllowed() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "폴더A");
        tree = tree.addFolder(etcId, "폴더B");
        tree = tree.addFile(etcId, file("강의.pdf", "b1.pdf", 10));
        tree = tree.addFile(etcId, file("요약.pdf", "b2.pdf", 10));
        tree = tree.addFile(etcId, file("정리.txt", "b3.txt", 10));

        String folderA = childByName(tree, etcId, "폴더A").id();
        String lecturePdf = childByName(tree, etcId, "강의.pdf").id();
        LibraryTree ready = tree;

        assertThrowsReason(Reason.NAME_TAKEN, () -> ready.rename(folderA, "폴더B"));
        assertThrowsReason(Reason.NAME_TAKEN, () -> ready.rename(lecturePdf, "요약"));

        // 확장자가 다르면 같은 앞부분으로 바꿀 수 있다.
        LibraryTree renamed = ready.rename(lecturePdf, "정리");
        assertEquals("정리.pdf", renamed.find(lecturePdf).name());
    }

    @Test
    public void rename_keepsExtensionReplacesExtensionlessAndReturnsSameWhenUnchanged() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFile(etcId, file("보고서.pdf", "b1.pdf", 10));
        tree = tree.addFile(etcId, file(".gitignore", "b2", 10));
        String reportId = childByName(tree, etcId, "보고서.pdf").id();
        String dotfileId = childByName(tree, etcId, ".gitignore").id();

        assertSame(tree, tree.rename(reportId, "보고서"));

        LibraryTree renamedPdf = tree.rename(reportId, "최종보고서");
        assertEquals("최종보고서.pdf", renamedPdf.find(reportId).name());

        LibraryTree renamedDotfile = renamedPdf.rename(dotfileId, "설정보관");
        assertEquals("설정보관", renamedDotfile.find(dotfileId).name());
    }

    @Test
    public void rename_existingFileLongerThan60_allowsUpToCurrentStemLength() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        String stem75 = repeat('가', 75);
        tree = tree.addFile(etcId, file(stem75 + ".pdf", "b1.pdf", 10));
        String fileId = childByName(tree, etcId, stem75 + ".pdf").id();

        String newStem75 = repeat('나', 75);
        LibraryTree renamed = tree.rename(fileId, newStem75);
        assertEquals(newStem75 + ".pdf", renamed.find(fileId).name());

        LibraryTree finalTree = tree;
        assertThrowsReason(Reason.NAME_TOO_LONG,
                () -> finalTree.rename(fileId, repeat('나', 76)));
    }

    @Test
    public void rename_invalidNamesOrUnknownId_rejected() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "폴더");
        String folderId = childByName(tree, etcId, "폴더").id();
        LibraryTree ready = tree;

        assertThrowsReason(Reason.NAME_EMPTY, () -> ready.rename(folderId, "   "));
        assertThrowsReason(Reason.NAME_INVALID, () -> ready.rename(folderId, "a/b"));
        assertThrowsReason(Reason.NAME_INVALID, () -> ready.rename(folderId, ".."));
        assertThrowsReason(Reason.NAME_TOO_LONG, () -> ready.rename(folderId, repeat('가', 61)));
        assertThrowsReason(Reason.NOT_FOUND, () -> ready.rename("missing", "새이름"));
    }

    @Test
    public void addFile_duplicateNames_appendsTwoAndThreeBeforeExtension() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();

        tree = tree.addFile(etcId, file("강의.pdf", "b1.pdf", 10));
        tree = tree.addFile(etcId, file("강의.pdf", "b2.pdf", 20));
        tree = tree.addFile(etcId, file("강의.pdf", "b3.pdf", 30));
        tree = tree.addFile(etcId, file("메모", "b4", 5));
        tree = tree.addFile(etcId, file("메모", "b5", 5));

        List<String> names = namesOf(tree.children(etcId));
        assertTrue(names.contains("강의.pdf"));
        assertTrue(names.contains("강의 (2).pdf"));
        assertTrue(names.contains("강의 (3).pdf"));
        assertTrue(names.contains("메모"));
        assertTrue(names.contains("메모 (2)"));
    }

    @Test
    public void move_duplicateNames_appendsTwoAndThreeIncludingBatchMove() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "출발1");
        tree = tree.addFolder(etcId, "출발2");
        tree = tree.addFolder(etcId, "도착");
        String src1 = childByName(tree, etcId, "출발1").id();
        String src2 = childByName(tree, etcId, "출발2").id();
        String dst = childByName(tree, etcId, "도착").id();

        tree = tree.addFile(dst, file("과제.pdf", "b0.pdf", 10));
        tree = tree.addFile(src1, file("과제.pdf", "b1.pdf", 10));
        tree = tree.addFile(src2, file("과제.pdf", "b2.pdf", 10));
        tree = tree.addFolder(dst, "참고");
        tree = tree.addFolder(src1, "참고");

        String file1 = childByName(tree, src1, "과제.pdf").id();
        String file2 = childByName(tree, src2, "과제.pdf").id();
        String folder1 = childByName(tree, src1, "참고").id();

        LibraryTree moved = tree.move(Arrays.asList(file1, file2, folder1), dst);

        assertEquals("과제 (2).pdf", moved.find(file1).name());
        assertEquals("과제 (3).pdf", moved.find(file2).name());
        assertEquals("참고 (2)", moved.find(folder1).name());
    }

    @Test
    public void move_duplicateFolderWithDotInName_appendsSuffixAtEnd() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "출발1");
        tree = tree.addFolder(etcId, "출발2");
        tree = tree.addFolder(etcId, "도착");
        String src1 = childByName(tree, etcId, "출발1").id();
        String src2 = childByName(tree, etcId, "출발2").id();
        String dst = childByName(tree, etcId, "도착").id();

        tree = tree.addFolder(dst, "1. 중간고사");
        tree = tree.addFolder(src1, "1. 중간고사");
        tree = tree.addFolder(src2, "1. 중간고사");

        String folder1 = childByName(tree, src1, "1. 중간고사").id();
        String folder2 = childByName(tree, src2, "1. 중간고사").id();

        LibraryTree moved = tree.move(Arrays.asList(folder1, folder2), dst);

        assertEquals("1. 중간고사 (2)", moved.find(folder1).name());
        assertEquals("1. 중간고사 (3)", moved.find(folder2).name());
    }

    @Test
    public void move_duplicateFileWithDotInName_keepsSuffixBeforeExtension() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "출발");
        tree = tree.addFolder(etcId, "도착");
        String src = childByName(tree, etcId, "출발").id();
        String dst = childByName(tree, etcId, "도착").id();

        tree = tree.addFile(dst, file("1. 중간고사.pdf", "b0.pdf", 10));
        tree = tree.addFile(src, file("1. 중간고사.pdf", "b1.pdf", 10));
        String fileId = childByName(tree, src, "1. 중간고사.pdf").id();

        LibraryTree moved = tree.move(Collections.singletonList(fileId), dst);

        assertEquals("1. 중간고사 (2).pdf", moved.find(fileId).name());
    }

    @Test
    public void move_intoSameParent_keepsNameWithoutDuplicateSuffix() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFile(etcId, file("강의.pdf", "b1.pdf", 10));
        String fileId = childByName(tree, etcId, "강의.pdf").id();

        LibraryTree moved = tree.move(Collections.singletonList(fileId), etcId);
        assertEquals("강의.pdf", moved.find(fileId).name());
    }

    @Test
    public void move_folderAndItsChildTogether_keepsChildInsideFolder() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "상자");
        tree = tree.addFolder(etcId, "도착");
        String boxId = childByName(tree, etcId, "상자").id();
        String dstId = childByName(tree, etcId, "도착").id();
        tree = tree.addFile(boxId, file("내용.pdf", "b1.pdf", 10));
        String fileId = childByName(tree, boxId, "내용.pdf").id();

        LibraryTree moved = tree.move(Arrays.asList(boxId, fileId), dstId);
        assertEquals(dstId, moved.find(boxId).parentId());
        assertEquals(boxId, moved.find(fileId).parentId());
    }

    // ============================ 안에 든 개수와 삭제 확인 ============================

    @Test
    public void countInside_countsNestedItemsWithoutDoubleCounting() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "묶음");
        String outerId = childByName(tree, etcId, "묶음").id();
        tree = tree.addFolder(outerId, "안쪽");
        String innerId = childByName(tree, outerId, "안쪽").id();
        tree = tree.addFile(outerId, file("a.pdf", "b1.pdf", 10));
        tree = tree.addFile(innerId, file("b.pdf", "b2.pdf", 10));
        String fileB = childByName(tree, innerId, "b.pdf").id();

        assertEquals(1, tree.countInside(Collections.singletonList(fileB)));
        assertEquals(4, tree.countInside(Collections.singletonList(outerId)));
        assertEquals(4, tree.countInside(Arrays.asList(outerId, innerId, fileB)));
        assertEquals(0, tree.countInside(Collections.singletonList("missing")));
    }

    @Test
    public void delete_matchingCount_removesFolderAndDescendants() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "지울폴더");
        tree = tree.addFile(etcId, file("남길파일.pdf", "b0.pdf", 10));
        String targetId = childByName(tree, etcId, "지울폴더").id();
        tree = tree.addFolder(targetId, "하위");
        String childId = childByName(tree, targetId, "하위").id();
        tree = tree.addFile(childId, file("안쪽.pdf", "b1.pdf", 20));
        String innerFileId = childByName(tree, childId, "안쪽.pdf").id();

        int confirmed = tree.countInside(Collections.singletonList(targetId));
        assertEquals(3, confirmed);

        LibraryTree deleted = tree.delete(Collections.singletonList(targetId), confirmed);
        assertNull(deleted.find(targetId));
        assertNull(deleted.find(childId));
        assertNull(deleted.find(innerFileId));
        assertEquals(1, deleted.children(etcId).size());
        assertEquals("남길파일.pdf", deleted.children(etcId).get(0).name());
    }

    @Test
    public void delete_mismatchedConfirmedCount_rejectedWithCountChanged() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();
        tree = tree.addFolder(etcId, "폴더");
        String folderId = childByName(tree, etcId, "폴더").id();
        tree = tree.addFile(folderId, file("1.pdf", "b1.pdf", 10));

        // 확인 창을 띄웠을 때는 2개였는데, 그 사이에 파일이 하나 더 들어온 상황
        int staleCount = tree.countInside(Collections.singletonList(folderId));
        LibraryTree updated = tree.addFile(folderId, file("2.pdf", "b2.pdf", 10));

        assertThrowsReason(Reason.COUNT_CHANGED,
                () -> updated.delete(Collections.singletonList(folderId), staleCount));
        assertThrowsReason(Reason.COUNT_CHANGED,
                () -> updated.delete(Collections.singletonList(folderId), staleCount + 2));
    }

    @Test
    public void delete_unknownNode_rejectedWithNotFound() {
        LibraryTree tree = emptyTree();
        assertThrowsReason(Reason.NOT_FOUND,
                () -> tree.delete(Collections.singletonList("missing"), 1));
    }

    // ============================ 정렬 ============================

    @Test
    public void children_root_ordersNewestTermThenUnknownTermThenEtc() {
        LmsModels.Term oldTerm = new LmsModels.Term(10L, "2025년 2학기", null, null);
        LmsModels.Term newTerm = new LmsModels.Term(20L, "2026년 1학기", null, null);
        LmsModels.Term newestTerm = new LmsModels.Term(30L, "2026년 2학기", null, null);

        LibraryTree tree = emptyTree().syncCourses(Arrays.asList(
                LmsModels.Course.neverReceived(1L, "미정과목").withTerm(LmsModels.Term.UNKNOWN),
                LmsModels.Course.neverReceived(2L, "옛과목").withTerm(oldTerm),
                LmsModels.Course.neverReceived(3L, "최신과목").withTerm(newestTerm),
                LmsModels.Course.neverReceived(4L, "중간과목").withTerm(newTerm)
        ));

        assertEquals(
                Arrays.asList("2026년 2학기", "2026년 1학기", "2025년 2학기", "학기 미정", "기타"),
                namesOf(tree.children(null)));
    }

    @Test
    public void children_insideTerm_ordersCoursesByNaturalName() {
        LmsModels.Term term = new LmsModels.Term(10L, "2026년 2학기", null, null);
        LibraryTree withTerm = emptyTree().syncCourses(Arrays.asList(
                LmsModels.Course.neverReceived(1L, "창의설계").withTerm(term),
                LmsModels.Course.neverReceived(2L, "강의10반").withTerm(term),
                LmsModels.Course.neverReceived(3L, "강의2반").withTerm(term),
                LmsModels.Course.neverReceived(4L, "자료구조").withTerm(term)
        ));
        String termId = firstByKind(withTerm, Kind.TERM).id();

        assertEquals(
                Arrays.asList("강의2반", "강의10반", "자료구조", "창의설계"),
                namesOf(withTerm.children(termId)));
    }

    @Test
    public void children_insideHolder_foldersInCreationOrderBeforeFilesInNaturalOrder() {
        LibraryTree tree = emptyTree();
        String etcId = tree.etc().id();

        // 파일과 폴더를 섞어 넣고, 폴더 이름은 가나다 역순으로 만든다.
        tree = tree.addFile(etcId, file("10주차.pdf", "b1.pdf", 10));
        tree = tree.addFolder(etcId, "하하폴더");
        tree = tree.addFile(etcId, file("정리 (2).pdf", "b2.pdf", 10));
        tree = tree.addFolder(etcId, "가나폴더");
        tree = tree.addFile(etcId, file("2주차.pdf", "b3.pdf", 10));
        tree = tree.addFile(etcId, file("정리.pdf", "b4.pdf", 10));
        tree = tree.addFile(etcId, file("가이드.pdf", "b5.pdf", 10));
        tree = tree.addFolder(etcId, "다라폴더");

        assertEquals(
                Arrays.asList(
                        "하하폴더", "가나폴더", "다라폴더",
                        "2주차.pdf", "10주차.pdf", "가이드.pdf", "정리.pdf", "정리 (2).pdf"),
                namesOf(tree.children(etcId)));

        // 사용자 폴더 이름을 바꿔도 만든 순서가 유지된다.
        String firstFolderId = childByName(tree, etcId, "하하폴더").id();
        LibraryTree renamed = tree.rename(firstFolderId, "zzz폴더");
        assertEquals(
                Arrays.asList("zzz폴더", "가나폴더", "다라폴더"),
                namesOf(renamed.children(etcId)).subList(0, 3));
    }

    // ============================ 경로 ============================

    @Test
    public void pathOf_returnsFromTopToNodeAndEmptyForMissing() {
        LibraryTree tree = treeWithOneCourse();
        LibraryNode term = firstByKind(tree, Kind.TERM);
        LibraryNode course = firstByKind(tree, Kind.COURSE);
        tree = tree.addFolder(course.id(), "실습");
        String folderId = childByName(tree, course.id(), "실습").id();
        tree = tree.addFile(folderId, file("1주차.pdf", "b1.pdf", 10));
        String fileId = childByName(tree, folderId, "1주차.pdf").id();

        assertTrue(tree.pathOf(null).isEmpty());
        assertTrue(tree.pathOf("missing").isEmpty());
        assertEquals(Collections.singletonList("기타"), namesOf(tree.pathOf(tree.etc().id())));
        assertEquals(
                Arrays.asList(term.name(), course.name(), "실습", "1주차.pdf"),
                namesOf(tree.pathOf(fileId)));
    }

    // ============================ 깨진 부모·순환 되살리기 ============================

    @Test
    public void restore_orphanAndMisplacedNodes_rescuedWithoutLosingData() {
        LibraryNode etc = LibraryNode.etc("etc", 1L);
        LibraryNode term = LibraryNode.term("t1", 10L, "2026년 2학기", 2L).withParent("etc");
        LibraryNode orphanCourse = LibraryNode.course("c1", "missing-term", 101L, "알고리즘", 3L);
        LibraryNode existingInEtc = LibraryNode.file(
                "f0", "etc", "중복.pdf", file("중복.pdf", "b0.pdf", 10), 4L);
        LibraryNode orphanFile = LibraryNode.file(
                "f1", "missing-folder", "중복.pdf", file("중복.pdf", "b1.pdf", 20), 5L);
        LibraryNode fileUnderTerm = LibraryNode.file(
                "f2", "t1", "잘못된위치.pdf", file("잘못된위치.pdf", "b2.pdf", 30), 6L);
        LibraryNode orphanFolder = LibraryNode.folder("d1", "missing-parent", "잃은폴더", 7L);

        LibraryTree restored = LibraryTree.restore(
                Arrays.asList(etc, term, orphanCourse, existingInEtc, orphanFile,
                        fileUnderTerm, orphanFolder),
                idGenerator(), clockGenerator());

        assertNull(restored.find("t1").parentId());
        LibraryNode restoredCourse = restored.find("c1");
        assertNotNull(restoredCourse.parentId());
        assertEquals("학기 미정", restored.find(restoredCourse.parentId()).name());

        assertEquals("etc", restored.find("f1").parentId());
        assertEquals("중복 (2).pdf", restored.find("f1").name());
        assertEquals("etc", restored.find("f2").parentId());
        assertEquals("etc", restored.find("d1").parentId());
    }

    @Test
    public void restore_cyclicFoldersAndSelfLoop_breaksLoopsAndKeepsFiles() {
        LibraryNode etc = LibraryNode.etc("etc", 1L);
        LibraryNode folderA = LibraryNode.folder("a", "b", "폴더A", 2L);
        LibraryNode folderB = LibraryNode.folder("b", "a", "폴더B", 3L);
        LibraryNode fileInB = LibraryNode.file("f1", "b", "자료.pdf", file("자료.pdf", "b1.pdf", 50), 4L);
        LibraryNode selfLoop = LibraryNode.folder("c", "c", "자기순환", 5L);

        LibraryTree restored = LibraryTree.restore(
                Arrays.asList(etc, folderA, folderB, fileInB, selfLoop),
                idGenerator(), clockGenerator());

        // 순환이 끊겨 모든 항목이 기타 아래에서 경로가 끝나야 한다.
        List<LibraryNode> pathFile = restored.pathOf("f1");
        assertFalse(pathFile.isEmpty());
        assertEquals("etc", pathFile.get(0).id());
        assertEquals("f1", pathFile.get(pathFile.size() - 1).id());

        List<LibraryNode> pathSelf = restored.pathOf("c");
        assertEquals(Arrays.asList("기타", "자기순환"), namesOf(pathSelf));
        assertEquals(50L, restored.totalSize());
    }

    @Test
    public void restore_withoutEtc_createsEtcAutomatically() {
        LibraryTree restored = LibraryTree.restore(
                Collections.emptyList(), idGenerator(), clockGenerator());
        assertNotNull(restored.etc());
        assertEquals("기타", restored.etc().name());
        assertEquals(1, restored.children(null).size());
    }

    // ============================ 불변성 ============================

    @Test
    public void mutations_leaveOriginalTreeUnchanged() {
        LibraryTree original = emptyTree();
        String etcId = original.etc().id();
        LibraryTree withFolder = original.addFolder(etcId, "폴더");
        String folderId = childByName(withFolder, etcId, "폴더").id();
        LibraryTree withFile = withFolder.addFile(folderId, file("문서.pdf", "b1.pdf", 123));
        String fileId = childByName(withFile, folderId, "문서.pdf").id();

        LibraryTree renamed = withFile.rename(fileId, "바뀐문서");
        LibraryTree moved = withFile.move(Collections.singletonList(fileId), etcId);
        LibraryTree deleted = withFile.delete(Collections.singletonList(folderId), 2);

        assertTrue(original.children(etcId).isEmpty());
        assertEquals(0L, original.totalSize());

        assertEquals(1, withFolder.children(etcId).size());
        assertTrue(withFolder.children(folderId).isEmpty());

        assertEquals("문서.pdf", withFile.find(fileId).name());
        assertEquals(folderId, withFile.find(fileId).parentId());
        assertEquals(123L, withFile.totalSize());

        assertEquals("바뀐문서.pdf", renamed.find(fileId).name());
        assertEquals(etcId, moved.find(fileId).parentId());
        assertNull(deleted.find(folderId));
        assertNull(deleted.find(fileId));
    }

    // ============================ 도우미 ============================

    private static LibraryTree emptyTree() {
        return LibraryTree.empty(idGenerator(), clockGenerator());
    }

    private static LibraryTree treeWithOneCourse() {
        LmsModels.Term term = new LmsModels.Term(10L, "2026년 2학기", null, null);
        LmsModels.Course course = LmsModels.Course.neverReceived(101L, "자료구조").withTerm(term);
        return emptyTree().syncCourses(Collections.singletonList(course));
    }

    private static java.util.function.Supplier<String> idGenerator() {
        AtomicInteger seq = new AtomicInteger(1);
        return () -> "id-" + seq.getAndIncrement();
    }

    private static java.util.function.LongSupplier clockGenerator() {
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
        fail("찾을 수 없는 자식: " + name);
        return null;
    }

    private static List<String> namesOf(List<LibraryNode> nodes) {
        List<String> names = new ArrayList<>();
        for (LibraryNode node : nodes) names.add(node.name());
        return names;
    }

    private static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
    }

    private static void assertThrowsReason(Reason expected, Runnable action) {
        try {
            action.run();
            fail("예외가 나야 함: " + expected);
        } catch (LibraryException e) {
            assertEquals(expected, e.reason());
        }
    }
}
