package com.example.timetable.library;

import com.example.timetable.library.LibraryNode.Kind;
import com.example.timetable.library.LibraryState.Phase;
import com.example.timetable.library.LibraryState.Report;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class LibraryStoreTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void load_readErrorOnList_writesAndDeletesNothing() throws Exception {
        File folder = tempFolder.newFolder("lib");
        File listFile = new File(folder, "library.json");
        File backupFile = new File(folder, "library.json.bak");
        File blobFile = new File(new File(folder, "blobs"), "a1.pdf");
        File tempFile = new File(new File(folder, "tmp"), "half");
        File importFile = new File(folder, "import.json");
        writeText(listFile, "{\"version\":1,\"nodes\":[]}");
        writeText(backupFile, "{\"version\":1,\"nodes\":[]}");
        writeText(blobFile, "pdf-bytes");
        writeText(tempFile, "partial");
        writeText(importFile, "{\"total\":3,\"done\":1}");

        RecordingDisk disk = new RecordingDisk();
        disk.failReadOf = listFile;

        LibraryState state = newStore(folder, disk).load();

        assertEquals(Phase.READ_ERROR, state.phase());
        assertNull(state.tree());
        assertEquals(0, disk.mutations);
        assertTrue(listFile.exists());
        assertTrue(backupFile.exists());
        assertTrue(blobFile.exists());
        assertTrue(tempFile.exists());
        assertTrue(importFile.exists());
    }

    @Test
    public void load_readErrorOnBlobsList_writesAndDeletesNothing() throws Exception {
        File folder = tempFolder.newFolder("lib");
        File listFile = new File(folder, "library.json");
        File tempFile = new File(new File(folder, "tmp"), "half");
        writeText(listFile, "{\"version\":1,\"nodes\":[]}");
        writeText(tempFile, "partial");

        RecordingDisk disk = new RecordingDisk();
        disk.failListOf = new File(folder, "blobs");

        LibraryState state = newStore(folder, disk).load();

        assertEquals(Phase.READ_ERROR, state.phase());
        assertNull(state.tree());
        assertEquals(0, disk.mutations);
        assertTrue(tempFile.exists());
    }

    @Test
    public void load_readErrorOnBackupWhenListBroken_writesAndDeletesNothing() throws Exception {
        File folder = tempFolder.newFolder("lib");
        File listFile = new File(folder, "library.json");
        File backupFile = new File(folder, "library.json.bak");
        File brokenFile = new File(folder, "library.json.broken");
        writeText(listFile, "{broken");
        writeText(backupFile, "{\"version\":1,\"nodes\":[]}");

        RecordingDisk disk = new RecordingDisk();
        disk.failReadOf = backupFile;

        LibraryState state = newStore(folder, disk).load();

        assertEquals(Phase.READ_ERROR, state.phase());
        assertNull(state.tree());
        assertEquals(0, disk.mutations);
        assertTrue(listFile.exists());
        assertFalse(brokenFile.exists());
    }

    @Test
    public void load_newerVersionInList_leavesFilesUntouched() throws Exception {
        File folder = tempFolder.newFolder("lib");
        File listFile = new File(folder, "library.json");
        File blobFile = new File(new File(folder, "blobs"), "orphan.pdf");
        File tempFile = new File(new File(folder, "tmp"), "half");
        String newerJson = "{\"version\":2,\"nodes\":[{\"future\":true}]}";
        writeText(listFile, newerJson);
        writeText(blobFile, "keep-me");
        writeText(tempFile, "keep-tmp");

        RecordingDisk disk = new RecordingDisk();
        LibraryState state = newStore(folder, disk).load();

        assertEquals(Phase.NEWER_VERSION, state.phase());
        assertNull(state.tree());
        assertEquals(0, disk.mutations);
        assertEquals(newerJson, readText(listFile));
        assertTrue(blobFile.exists());
        assertTrue(tempFile.exists());
    }

    @Test
    public void load_newerVersionInBackupWhenListMissing_leavesFilesUntouched() throws Exception {
        File folder = tempFolder.newFolder("lib");
        File backupFile = new File(folder, "library.json.bak");
        String newerJson = "{\"version\":3,\"nodes\":[]}";
        writeText(backupFile, newerJson);

        RecordingDisk disk = new RecordingDisk();
        LibraryState state = newStore(folder, disk).load();

        assertEquals(Phase.NEWER_VERSION, state.phase());
        assertNull(state.tree());
        assertEquals(0, disk.mutations);
        assertEquals(newerJson, readText(backupFile));
    }

    @Test
    public void load_normal_deletesOnlyOrphanBlobsAndKeepsListed() throws Exception {
        File folder = tempFolder.newFolder("lib");
        File keptBlob = new File(new File(folder, "blobs"), "keep1.pdf");
        File orphanBlob = new File(new File(folder, "blobs"), "orphan1.pdf");
        writeText(keptBlob, "hello");
        writeText(orphanBlob, "stale");

        LibraryStore writer = newStore(folder, new LibraryDisk());
        LibraryTree tree = LibraryTree.empty(sequenceIds("w"), () -> 1000L);
        tree = tree.addFile(tree.etc().id(), new NewFile("노트.pdf", "keep1.pdf", 5L));
        writer.save(tree);

        LibraryState state = newStore(folder, new LibraryDisk()).load();

        assertEquals(Phase.READY, state.phase());
        assertFalse(state.report().listWasBroken());
        assertEquals(0, state.report().recoveredFiles());
        assertTrue(keptBlob.exists());
        assertFalse(orphanBlob.exists());
        List<LibraryNode> files = state.tree().children(state.tree().etc().id());
        assertEquals(1, files.size());
        assertEquals("노트.pdf", files.get(0).name());
        assertFalse(state.isDamaged(files.get(0)));
    }

    @Test
    public void load_brokenListWithValidBackup_preservesBrokenAndRecoversOrphans()
            throws Exception {
        File folder = tempFolder.newFolder("lib");
        File listedBlob = new File(new File(folder, "blobs"), "saved1.pdf");
        File orphanBlob = new File(new File(folder, "blobs"), "extra1.txt");
        writeText(listedBlob, "saved-body");
        writeText(orphanBlob, "orphan-body");

        LibraryStore seedStore = newStore(folder, new LibraryDisk());
        LibraryTree savedTree = LibraryTree.empty(sequenceIds("s"), () -> 1000L);
        savedTree = savedTree.addFile(savedTree.etc().id(),
                new NewFile("강의.pdf", "saved1.pdf", 10L));
        seedStore.save(savedTree);
        byte[] validBytes = readBytes(new File(folder, "library.json"));
        writeBytes(new File(folder, "library.json.bak"), validBytes);

        String brokenPayload = "{\"version\":1,\"nodes\":[broken";
        writeText(new File(folder, "library.json"), brokenPayload);

        LibraryState state = newStore(folder, new LibraryDisk()).load();

        assertEquals(Phase.READY, state.phase());
        assertTrue(state.report().listWasBroken());
        assertEquals(1, state.report().recoveredFiles());
        assertEquals(brokenPayload, readText(new File(folder, "library.json.broken")));
        assertTrue(listedBlob.exists());
        assertTrue(orphanBlob.exists());

        LibraryNode etc = state.tree().etc();
        List<LibraryNode> etcChildren = state.tree().children(etc.id());
        assertEquals(2, etcChildren.size());
        LibraryNode recoveredFolder = etcChildren.get(0);
        LibraryNode restoredFile = etcChildren.get(1);
        assertEquals(Kind.FOLDER, recoveredFolder.kind());
        assertEquals(LibraryTree.RECOVERED_FOLDER, recoveredFolder.name());
        assertEquals("강의.pdf", restoredFile.name());
        assertFalse(state.isDamaged(restoredFile));

        List<LibraryNode> recoveredFiles = state.tree().children(recoveredFolder.id());
        assertEquals(1, recoveredFiles.size());
        assertEquals("extra1.txt", recoveredFiles.get(0).blob());
        assertEquals(Long.valueOf(11L), recoveredFiles.get(0).size());
        assertFalse(state.isDamaged(recoveredFiles.get(0)));

        // 복구 직후 바로 저장된 목록을 새 저장소로 정상 읽기할 수 있다.
        LibraryState reloaded = newStore(folder, new LibraryDisk()).load();
        assertEquals(Phase.READY, reloaded.phase());
        assertFalse(reloaded.report().listWasBroken());
        assertEquals(2, reloaded.tree().children(reloaded.tree().etc().id()).size());
    }

    @Test
    public void load_brokenListAndBrokenBackupWithBlobs_recoversAllBlobsIntoEtc()
            throws Exception {
        File folder = tempFolder.newFolder("lib");
        File blob1 = new File(new File(folder, "blobs"), "b1.pdf");
        File blob2 = new File(new File(folder, "blobs"), "b2.png");
        writeText(blob1, "one");
        writeText(blob2, "two2");
        writeText(new File(folder, "library.json"), "not-json");
        writeText(new File(folder, "library.json.bak"), "{also-broken");

        LibraryState state = newStore(folder, new LibraryDisk()).load();

        assertEquals(Phase.READY, state.phase());
        assertTrue(state.report().listWasBroken());
        assertEquals(2, state.report().recoveredFiles());
        assertEquals("not-json", readText(new File(folder, "library.json.broken")));

        List<LibraryNode> etcChildren = state.tree().children(state.tree().etc().id());
        assertEquals(1, etcChildren.size());
        assertEquals(LibraryTree.RECOVERED_FOLDER, etcChildren.get(0).name());
        List<LibraryNode> recovered = state.tree().children(etcChildren.get(0).id());
        assertEquals(2, recovered.size());
        for (LibraryNode file : recovered) {
            assertFalse(state.isDamaged(file));
        }
    }

    @Test
    public void load_missingListWithBackupOrBlobs_recoversWithoutBrokenFile() throws Exception {
        File folderWithBak = tempFolder.newFolder("lib-bak");
        File blobA = new File(new File(folderWithBak, "blobs"), "a1.pdf");
        writeText(blobA, "abc");
        LibraryStore seed = newStore(folderWithBak, new LibraryDisk());
        LibraryTree t = LibraryTree.empty(sequenceIds("s"), () -> 1000L)
                .addFile(LibraryTree.ETC_ID, new NewFile("자료.pdf", "a1.pdf", 3L));
        seed.save(t);
        assertTrue(new File(folderWithBak, "library.json")
                .renameTo(new File(folderWithBak, "library.json.bak")));

        LibraryState fromBak = newStore(folderWithBak, new LibraryDisk()).load();
        assertEquals(Phase.READY, fromBak.phase());
        assertTrue(fromBak.report().listWasBroken());
        assertEquals(0, fromBak.report().recoveredFiles());
        assertFalse(new File(folderWithBak, "library.json.broken").exists());
        assertEquals(1, fromBak.tree().children(fromBak.tree().etc().id()).size());

        File folderWithBlobsOnly = tempFolder.newFolder("lib-blobs");
        writeText(new File(new File(folderWithBlobsOnly, "blobs"), "only1.pdf"), "xyz");

        LibraryState fromBlobs = newStore(folderWithBlobsOnly, new LibraryDisk()).load();
        assertEquals(Phase.READY, fromBlobs.phase());
        assertTrue(fromBlobs.report().listWasBroken());
        assertEquals(1, fromBlobs.report().recoveredFiles());
        assertFalse(new File(folderWithBlobsOnly, "library.json.broken").exists());
    }

    @Test
    public void load_invalidVersionOrMalformedSchema_treatedAsBrokenNotNewerVersion()
            throws Exception {
        File folderZero = tempFolder.newFolder("lib-v0");
        writeText(new File(folderZero, "library.json"), "{\"version\":0,\"nodes\":[]}");
        LibraryState zeroState = newStore(folderZero, new LibraryDisk()).load();
        assertEquals(Phase.READY, zeroState.phase());
        assertTrue(zeroState.report().listWasBroken());
        assertTrue(new File(folderZero, "library.json.broken").exists());

        File folderTwoEtc = tempFolder.newFolder("lib-two-etc");
        String twoEtc = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"e1\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1},"
                + "{\"id\":\"e2\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":2}"
                + "]}";
        writeText(new File(folderTwoEtc, "library.json"), twoEtc);
        LibraryState twoEtcState = newStore(folderTwoEtc, new LibraryDisk()).load();
        assertEquals(Phase.READY, twoEtcState.phase());
        assertTrue(twoEtcState.report().listWasBroken());
        assertTrue(new File(folderTwoEtc, "library.json.broken").exists());
    }

    @Test
    public void load_firstRunEmptyFolder_returnsEmptyTreeWithoutWritingList() throws Exception {
        File folder = tempFolder.newFolder("empty-lib");
        RecordingDisk disk = new RecordingDisk();

        LibraryState state = newStore(folder, disk).load();

        assertEquals(Phase.READY, state.phase());
        assertFalse(state.report().listWasBroken());
        assertEquals(0, state.report().recoveredFiles());
        assertFalse(state.report().importWasCut());
        assertNotNull(state.tree().etc());
        assertEquals(1, state.tree().children(null).size());
        assertFalse(new File(folder, "library.json").exists());
        assertFalse(new File(folder, "library.json.bak").exists());
    }

    @Test
    public void save_backupRules_firstRunNormalAndFirstSaveAfterRecovery() throws Exception {
        // 첫 실행: 첫 저장은 .bak을 만들지 않고, 두 번째 저장에서 첫 목록을 .bak에 남긴다.
        File firstFolder = tempFolder.newFolder("bak-first");
        LibraryStore firstStore = newStore(firstFolder, new LibraryDisk());
        LibraryTree t0 = firstStore.load().tree();
        LibraryTree t1 = t0.addFolder(t0.etc().id(), "1번");
        firstStore.save(t1);
        File firstList = new File(firstFolder, "library.json");
        File firstBak = new File(firstFolder, "library.json.bak");
        assertTrue(firstList.exists());
        assertFalse(firstBak.exists());
        byte[] t1Bytes = readBytes(firstList);

        LibraryTree t2 = t1.addFolder(t1.etc().id(), "2번");
        firstStore.save(t2);
        assertTrue(firstBak.exists());
        assertArrayEquals(t1Bytes, readBytes(firstBak));

        // 정상 읽기 뒤 저장은 방금 읽은 정상 목록을 .bak에 남긴다.
        byte[] t2Bytes = readBytes(firstList);
        LibraryStore reopened = newStore(firstFolder, new LibraryDisk());
        LibraryTree loaded = reopened.load().tree();
        reopened.save(loaded.addFolder(loaded.etc().id(), "3번"));
        assertArrayEquals(t2Bytes, readBytes(firstBak));

        // .bak으로 되돌린 직후의 첫 저장에서는 .bak을 건드리지 않는다.
        File recoverFolder = tempFolder.newFolder("bak-recover");
        File recoverList = new File(recoverFolder, "library.json");
        File recoverBak = new File(recoverFolder, "library.json.bak");
        writeText(new File(new File(recoverFolder, "blobs"), "orphan.pdf"), "data");
        LibraryStore seed = newStore(recoverFolder, new LibraryDisk());
        LibraryTree base = LibraryTree.empty(sequenceIds("r"), () -> 1000L)
                .addFolder(LibraryTree.ETC_ID, "보존폴더");
        seed.save(base);
        byte[] originalBak = readBytes(recoverList);
        writeBytes(recoverBak, originalBak);
        writeText(recoverList, "{broken");

        RecordingDisk disk = new RecordingDisk();
        LibraryStore recoverStore = newStore(recoverFolder, disk);
        LibraryState recovered = recoverStore.load();

        assertEquals(Phase.READY, recovered.phase());
        assertTrue(recovered.report().listWasBroken());
        assertFalse(disk.touchedTargets.contains(recoverBak));
        assertArrayEquals(originalBak, readBytes(recoverBak));

        // 되돌린 직후 저장에 실패해도 .bak은 그대로 남는다.
        File failRecoverFolder = tempFolder.newFolder("bak-recover-fail");
        writeBytes(new File(failRecoverFolder, "library.json.bak"), originalBak);
        writeText(new File(failRecoverFolder, "library.json"), "{broken");
        RecordingDisk failingDisk = new RecordingDisk();
        failingDisk.failRenameTo = new File(failRecoverFolder, "library.json");

        LibraryState failedState = newStore(failRecoverFolder, failingDisk).load();
        assertEquals(Phase.READ_ERROR, failedState.phase());
        assertFalse(failingDisk.touchedTargets.contains(
                new File(failRecoverFolder, "library.json.bak")));
        assertArrayEquals(originalBak, readBytes(new File(failRecoverFolder, "library.json.bak")));
    }

    @Test
    public void load_clearsTempFolderOnFirstRunNormalAndRecovery() throws Exception {
        File firstFolder = tempFolder.newFolder("tmp-first");
        File firstTemp = new File(new File(firstFolder, "tmp"), "a");
        writeText(firstTemp, "leftover");
        assertEquals(Phase.READY, newStore(firstFolder, new LibraryDisk()).load().phase());
        assertFalse(firstTemp.exists());

        File normalFolder = tempFolder.newFolder("tmp-normal");
        LibraryStore s = newStore(normalFolder, new LibraryDisk());
        s.save(LibraryTree.empty(sequenceIds("n"), () -> 1000L));
        File normalTemp = new File(new File(normalFolder, "tmp"), "b");
        writeText(normalTemp, "leftover");
        assertEquals(Phase.READY, newStore(normalFolder, new LibraryDisk()).load().phase());
        assertFalse(normalTemp.exists());

        File recoverFolder = tempFolder.newFolder("tmp-recover");
        writeText(new File(recoverFolder, "library.json"), "{broken");
        File recoverTemp = new File(new File(recoverFolder, "tmp"), "c");
        writeText(recoverTemp, "leftover");
        assertEquals(Phase.READY, newStore(recoverFolder, new LibraryDisk()).load().phase());
        assertFalse(recoverTemp.exists());
    }

    @Test
    public void load_fileSizeMismatchOrMissingOrNullSize_marksDamaged() throws Exception {
        File folder = tempFolder.newFolder("damaged-lib");
        File blobs = new File(folder, "blobs");
        writeText(new File(blobs, "exact.pdf"), "12345");
        writeText(new File(blobs, "short.pdf"), "1234");
        writeText(new File(blobs, "long.pdf"), "123456");

        String json = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1},"
                + "{\"id\":\"f1\",\"parentId\":\"etc\",\"kind\":\"FILE\",\"name\":\"정상.pdf\","
                + "\"blob\":\"exact.pdf\",\"size\":5,\"addedAt\":2},"
                + "{\"id\":\"f2\",\"parentId\":\"etc\",\"kind\":\"FILE\",\"name\":\"짧음.pdf\","
                + "\"blob\":\"short.pdf\",\"size\":5,\"addedAt\":3},"
                + "{\"id\":\"f3\",\"parentId\":\"etc\",\"kind\":\"FILE\",\"name\":\"김.pdf\","
                + "\"blob\":\"long.pdf\",\"size\":5,\"addedAt\":4},"
                + "{\"id\":\"f4\",\"parentId\":\"etc\",\"kind\":\"FILE\",\"name\":\"없음.pdf\","
                + "\"blob\":\"missing.pdf\",\"size\":5,\"addedAt\":5},"
                + "{\"id\":\"f5\",\"parentId\":\"etc\",\"kind\":\"FILE\",\"name\":\"크기없음.pdf\","
                + "\"blob\":\"exact.pdf\",\"addedAt\":6}"
                + "]}";
        writeText(new File(folder, "library.json"), json);

        LibraryState state = newStore(folder, new LibraryDisk()).load();
        assertEquals(Phase.READY, state.phase());
        assertFalse(state.isDamaged(state.tree().find("f1")));
        assertTrue(state.isDamaged(state.tree().find("f2")));
        assertTrue(state.isDamaged(state.tree().find("f3")));
        assertTrue(state.isDamaged(state.tree().find("f4")));
        assertTrue(state.isDamaged(state.tree().find("f5")));
    }

    @Test
    public void load_cutImportProgress_reportsCountsAndHandlesCompletedOrBrokenRecord()
            throws Exception {
        File cutFolder = tempFolder.newFolder("import-cut");
        File cutFile = new File(cutFolder, "import.json");
        writeText(cutFile, "{\"total\":5,\"done\":2}");
        LibraryState cutState = newStore(cutFolder, new LibraryDisk()).load();
        Report cutReport = cutState.report();
        assertTrue(cutReport.importWasCut());
        assertEquals(5, cutReport.importTotal());
        assertEquals(2, cutReport.importDone());
        assertFalse(cutFile.exists());

        File doneFolder = tempFolder.newFolder("import-done");
        File doneFile = new File(doneFolder, "import.json");
        writeText(doneFile, "{\"total\":5,\"done\":5}");
        LibraryState doneState = newStore(doneFolder, new LibraryDisk()).load();
        assertFalse(doneState.report().importWasCut());
        assertFalse(doneFile.exists());

        File brokenFolder = tempFolder.newFolder("import-broken");
        File brokenFile = new File(brokenFolder, "import.json");
        writeText(brokenFile, "{bad");
        LibraryState brokenState = newStore(brokenFolder, new LibraryDisk()).load();
        assertFalse(brokenState.report().importWasCut());
        assertFalse(brokenFile.exists());
    }

    @Test
    public void load_unusualBlobNames_xPartAndDotNamesHandledOnNormalAndRecovery()
            throws Exception {
        // 정상 읽기에서는 x.part나 점이 겹친 고아 파일을 지우고 정상으로 열린다.
        File normalFolder = tempFolder.newFolder("weird-normal");
        LibraryStore seed = newStore(normalFolder, new LibraryDisk());
        seed.save(LibraryTree.empty(sequenceIds("n"), () -> 1000L));
        File xPartNormal = new File(new File(normalFolder, "blobs"), "x.part");
        File dotsNormal = new File(new File(normalFolder, "blobs"), "a..b");
        writeText(xPartNormal, "part");
        writeText(dotsNormal, "dots");

        LibraryState normalState = newStore(normalFolder, new LibraryDisk()).load();
        assertEquals(Phase.READY, normalState.phase());
        assertFalse(xPartNormal.exists());
        assertFalse(dotsNormal.exists());

        // 복구에서는 x.part와 디스크 이름 규칙에 어긋난 파일을 되찾고, 다시 읽어도 온전하다.
        File recoverFolder = tempFolder.newFolder("weird-recover");
        File blobs = new File(recoverFolder, "blobs");
        writeText(new File(blobs, "x.part"), "part-data");
        writeText(new File(blobs, "a..b"), "dots-data");
        writeText(new File(blobs, "..hidden.txt"), "hidden-data");
        writeText(new File(blobs, "한글 이름!.pdf"), "korean-data");
        writeText(new File(recoverFolder, "library.json"), "{broken");

        LibraryStore store1 = newStore(recoverFolder, new LibraryDisk());
        LibraryState recovered = store1.load();
        assertEquals(Phase.READY, recovered.phase());
        assertEquals(4, recovered.report().recoveredFiles());

        LibraryStore store2 = newStore(recoverFolder, new LibraryDisk());
        LibraryState reloaded = store2.load();
        assertEquals(Phase.READY, reloaded.phase());
        assertFalse(reloaded.report().listWasBroken());

        LibraryNode recoveredDir = reloaded.tree().children(reloaded.tree().etc().id()).get(0);
        List<LibraryNode> files = reloaded.tree().children(recoveredDir.id());
        assertEquals(4, files.size());
        Set<String> contents = new HashSet<>();
        for (LibraryNode file : files) {
            assertFalse(reloaded.isDamaged(file));
            File resolved = store2.fileOf(file);
            assertNotNull(resolved);
            assertEquals(blobs.getCanonicalPath(), resolved.getParentFile().getCanonicalPath());
            contents.add(readText(resolved));
        }
        assertEquals(new HashSet<>(Arrays.asList(
                "part-data", "dots-data", "hidden-data", "korean-data")), contents);
    }

    @Test
    public void fileOfAndDeleteBlobs_pathBlobNames_neverPointOutsideBlobsFolder()
            throws Exception {
        File folder = tempFolder.newFolder("path-lib");
        File outsideSecret = new File(folder, "secret.txt");
        writeText(outsideSecret, "do-not-touch");
        File listFile = new File(folder, "library.json");

        String json = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1},"
                + "{\"id\":\"p1\",\"parentId\":\"etc\",\"kind\":\"FILE\",\"name\":\"a.pdf\","
                + "\"blob\":\"../secret.txt\",\"size\":12,\"addedAt\":2},"
                + "{\"id\":\"p2\",\"parentId\":\"etc\",\"kind\":\"FILE\",\"name\":\"b.pdf\","
                + "\"blob\":\"..\",\"size\":0,\"addedAt\":3},"
                + "{\"id\":\"p3\",\"parentId\":\"etc\",\"kind\":\"FILE\",\"name\":\"c.pdf\","
                + "\"blob\":\"sub/file.pdf\",\"size\":5,\"addedAt\":4},"
                + "{\"id\":\"p4\",\"parentId\":\"etc\",\"kind\":\"FILE\",\"name\":\"d.pdf\","
                + "\"blob\":\"a\\\\b.pdf\",\"size\":5,\"addedAt\":5},"
                + "{\"id\":\"p5\",\"parentId\":\"etc\",\"kind\":\"FILE\",\"name\":\"e.pdf\","
                + "\"blob\":\"/etc/passwd\",\"size\":5,\"addedAt\":6}"
                + "]}";
        writeText(listFile, json);

        LibraryStore store = newStore(folder, new LibraryDisk());
        LibraryState state = store.load();
        assertEquals(Phase.READY, state.phase());

        for (String id : Arrays.asList("p1", "p2", "p3", "p4", "p5")) {
            LibraryNode node = state.tree().find(id);
            assertNotNull(node);
            assertNull(store.fileOf(node));
            assertTrue(state.isDamaged(node));
        }

        store.deleteBlobs(new HashSet<>(Arrays.asList(
                "../secret.txt", "..", "../library.json", "sub/file.pdf", "a\\b.pdf")));
        assertTrue(outsideSecret.exists());
        assertTrue(listFile.exists());
    }

    @Test
    public void save_whenWriteOrRenameFails_keepsOldListAndCleansTemp() throws Exception {
        File folder = tempFolder.newFolder("save-fail");
        LibraryStore setup = newStore(folder, new LibraryDisk());
        LibraryTree initial = LibraryTree.empty(sequenceIds("i"), () -> 1000L)
                .addFolder(LibraryTree.ETC_ID, "옛폴더");
        setup.save(initial);
        byte[] oldListBytes = readBytes(new File(folder, "library.json"));

        RecordingDisk failWriteDisk = new RecordingDisk();
        LibraryStore store1 = newStore(folder, failWriteDisk);
        LibraryTree loaded1 = store1.load().tree();
        failWriteDisk.failWriteTo = new File(folder, "library.json.tmp");
        try {
            store1.save(loaded1.addFolder(loaded1.etc().id(), "새폴더1"));
            fail("저장이 실패해야 합니다");
        } catch (IOException expected) {
            // 기대한 예외
        }
        assertArrayEquals(oldListBytes, readBytes(new File(folder, "library.json")));
        assertFalse(new File(folder, "library.json.tmp").exists());

        RecordingDisk failRenameDisk = new RecordingDisk();
        LibraryStore store2 = newStore(folder, failRenameDisk);
        LibraryTree loaded2 = store2.load().tree();
        failRenameDisk.failRenameTo = new File(folder, "library.json");
        try {
            store2.save(loaded2.addFolder(loaded2.etc().id(), "새폴더2"));
            fail("이름 바꾸기가 실패해야 합니다");
        } catch (IOException expected) {
            // 기대한 예외
        }
        assertArrayEquals(oldListBytes, readBytes(new File(folder, "library.json")));
        assertFalse(new File(folder, "library.json.tmp").exists());

        LibraryTree reloaded = newStore(folder, new LibraryDisk()).load().tree();
        List<LibraryNode> children = reloaded.children(reloaded.etc().id());
        assertEquals(1, children.size());
        assertEquals("옛폴더", children.get(0).name());
    }

    @Test
    public void load_normalWithMissingParentOrLoop_repairsItemsToEtc() throws Exception {
        File folder = tempFolder.newFolder("repair-lib");
        String json = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1},"
                + "{\"id\":\"orphan\",\"parentId\":\"gone\",\"kind\":\"FOLDER\","
                + "\"name\":\"부모없음\",\"addedAt\":2},"
                + "{\"id\":\"loopA\",\"parentId\":\"loopB\",\"kind\":\"FOLDER\","
                + "\"name\":\"고리A\",\"addedAt\":3},"
                + "{\"id\":\"loopB\",\"parentId\":\"loopA\",\"kind\":\"FOLDER\","
                + "\"name\":\"고리B\",\"addedAt\":4}"
                + "]}";
        writeText(new File(folder, "library.json"), json);

        LibraryState state = newStore(folder, new LibraryDisk()).load();

        assertEquals(Phase.READY, state.phase());
        assertFalse(state.report().listWasBroken());
        LibraryTree tree = state.tree();
        assertEquals("etc", tree.find("orphan").parentId());
        assertFalse(tree.pathOf("loopA").isEmpty());
        assertFalse(tree.pathOf("loopB").isEmpty());
        assertEquals("etc", tree.pathOf("loopA").get(0).id());
        assertEquals("etc", tree.pathOf("loopB").get(0).id());
    }

    // ============================ 도우미 ============================

    private static LibraryStore newStore(File folder, LibraryDisk disk) {
        return new LibraryStore(folder, disk, sequenceIds("id"), () -> 1_000L);
    }

    private static Supplier<String> sequenceIds(String prefix) {
        AtomicInteger seq = new AtomicInteger();
        return () -> prefix + "-" + seq.incrementAndGet();
    }

    private static void writeText(File file, String text) throws IOException {
        writeBytes(file, text.getBytes(StandardCharsets.UTF_8));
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

    private static String readText(File file) throws IOException {
        return new String(readBytes(file), StandardCharsets.UTF_8);
    }

    private static byte[] readBytes(File file) throws IOException {
        byte[] result = new byte[(int) file.length()];
        try (FileInputStream in = new FileInputStream(file)) {
            int offset = 0;
            while (offset < result.length) {
                int count = in.read(result, offset, result.length - offset);
                if (count < 0) break;
                offset += count;
            }
        }
        return result;
    }

    private static final class RecordingDisk extends LibraryDisk {
        File failReadOf;
        File failListOf;
        File failWriteTo;
        File failRenameTo;
        int mutations;
        final Set<File> touchedTargets = new HashSet<>();

        @Override
        public byte[] read(File file) throws IOException {
            if (file.equals(failReadOf)) throw new IOException("읽기 실패");
            return super.read(file);
        }

        @Override
        public List<File> list(File folder) throws IOException {
            if (folder.equals(failListOf)) throw new IOException("폴더 읽기 실패");
            return super.list(folder);
        }

        @Override
        public void write(File file, byte[] content) throws IOException {
            mutations++;
            touchedTargets.add(file);
            if (file.equals(failWriteTo)) throw new IOException("쓰기 실패");
            super.write(file, content);
        }

        @Override
        public FileOutputStream create(File file) throws IOException {
            mutations++;
            touchedTargets.add(file);
            return super.create(file);
        }

        @Override
        public boolean rename(File source, File target) throws IOException {
            mutations++;
            touchedTargets.add(target);
            if (target.equals(failRenameTo)) return false;
            return super.rename(source, target);
        }

        @Override
        public boolean delete(File file) {
            mutations++;
            touchedTargets.add(file);
            return super.delete(file);
        }
    }
}
