package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.ImportResult;
import com.example.timetable.library.LibraryDisk;
import com.example.timetable.library.LibraryException;
import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryState;
import com.example.timetable.library.LibraryStore;
import com.example.timetable.lms.CurrentTermFilter;
import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.CourseModules;
import com.example.timetable.lms.LmsModels.Module;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.lms.LmsTime;
import com.example.timetable.utils.AssignmentText;
import com.example.timetable.utils.LibraryText;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LmsLinkScreensTest {

    private static final Executor DIRECT = Runnable::run;
    private static final LibraryRepository.SavedCourses NO_COURSES = cb -> cb.accept(null);
    private static final List<String> UPLOAD = Collections.singletonList("online_upload");
    private static final long NOW = 1_760_000_000_000L;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    // ============================ LinkedFilesScreen ============================

    @Test
    public void linkedFilesScreen_loadingReadErrorAndNewerVersion_showStatusWithoutFiles()
            throws Exception {
        LinkedFilesScreen loading = LinkedFilesScreen.of(LibraryState.LOADING, 101L, 500L);
        assertEquals("자료함을 읽는 중입니다", loading.message());
        assertTrue(loading.rows().isEmpty());
        assertNull(loading.courseFolderId());

        File readErrorFolder = tempFolder.newFolder("linked-read-error");
        seedLibraryWithLinks(readErrorFolder);
        ControllableDisk disk = new ControllableDisk();
        disk.failRead = true;
        LibraryState readError = loadState(readErrorFolder, disk);

        LinkedFilesScreen errorScreen = LinkedFilesScreen.of(readError, 101L, 500L);
        assertEquals("자료함을 읽지 못했습니다", errorScreen.message());
        assertTrue(errorScreen.rows().isEmpty());
        assertNull(errorScreen.courseFolderId());

        File newerFolder = tempFolder.newFolder("linked-newer");
        writeText(new File(newerFolder, "library.json"), "{\"version\":2,\"nodes\":[]}");
        LibraryState newer = loadState(newerFolder, new LibraryDisk());

        LinkedFilesScreen newerScreen = LinkedFilesScreen.of(newer, 101L, 500L);
        assertEquals("자료함을 읽지 못했습니다", newerScreen.message());
        assertTrue(newerScreen.rows().isEmpty());
        assertNull(newerScreen.courseFolderId());
    }

    @Test
    public void linkedFilesScreen_readyWithoutLinkedFiles_showsEmptyMessageAndCourseFolderId()
            throws Exception {
        File folder = tempFolder.newFolder("linked-empty");
        seedLibraryWithLinks(folder);
        LibraryState ready = loadState(folder, new LibraryDisk());

        LinkedFilesScreen withCourse = LinkedFilesScreen.of(ready, 101L, 777L);
        assertEquals("연결한 파일이 없습니다", withCourse.message());
        assertTrue(withCourse.rows().isEmpty());
        assertEquals("course1", withCourse.courseFolderId());

        LinkedFilesScreen withoutCourse = LinkedFilesScreen.of(ready, 999L, 777L);
        assertEquals("연결한 파일이 없습니다", withoutCourse.message());
        assertTrue(withoutCourse.rows().isEmpty());
        assertNull(withoutCourse.courseFolderId());
    }

    @Test
    public void linkedFilesScreen_readyWithLinkedFiles_showsNaturalOrderPlaceAndDamagedInfo()
            throws Exception {
        File folder = tempFolder.newFolder("linked-files");
        seedLibraryWithLinks(folder);
        LibraryState ready = loadState(folder, new LibraryDisk());

        LinkedFilesScreen screen = LinkedFilesScreen.of(ready, 101L, 500L);
        assertNull(screen.message());
        assertEquals("course1", screen.courseFolderId());
        assertEquals(3, screen.rows().size());

        assertEquals("2주차.pdf", screen.rows().get(0).file().name());
        assertEquals("2026년 2학기 › 자료구조 › 강의자료", screen.rows().get(0).info());

        assertEquals("10주차.pdf", screen.rows().get(1).file().name());
        assertEquals("2026년 2학기 › 자료구조", screen.rows().get(1).info());

        assertEquals("깨진파일.pdf", screen.rows().get(2).file().name());
        assertEquals(LibraryText.DAMAGED, screen.rows().get(2).info());
    }

    // ============================ ModulesScreen ============================

    @Test
    public void modulesScreen_notConnected_showsConnectGuideEvenIfStateHadData() {
        CourseModules cached = new CourseModules(101L, NOW - 1000L,
                Collections.singletonList(new Module(1L, "1주차")));

        for (ModulesState state : Arrays.asList(
                ModulesState.NOT_OPENED,
                ModulesState.notLoaded(101L).startRefresh(),
                ModulesState.notLoaded(101L).withCached(cached))) {
            ModulesScreen screen = ModulesScreen.of(Status.NOT_CONNECTED, state, NOW);
            assertEquals("LMS를 연결하면 학습 목록이 보입니다", screen.centerMessage());
            assertFalse(screen.progressVisible());
            assertFalse(screen.listVisible());
            assertFalse(screen.emptyVisible());
            assertFalse(screen.retryVisible());
            assertNull(screen.noticeMessage());
            assertNull(screen.receivedText());
            assertTrue(screen.modules().isEmpty());
        }
    }

    @Test
    public void modulesScreen_loadingAndRefreshing_showsProgressOnlyWithoutCachedData() {
        ModulesScreen checking = ModulesScreen.of(Status.CHECKING, ModulesState.NOT_OPENED, NOW);
        assertTrue(checking.progressVisible());
        assertFalse(checking.listVisible());
        assertNull(checking.centerMessage());
        assertFalse(checking.retryVisible());

        ModulesScreen notLoaded = ModulesScreen.of(
                Status.CONNECTED, ModulesState.notLoaded(101L), NOW);
        assertTrue(notLoaded.progressVisible());
        assertFalse(notLoaded.listVisible());

        ModulesScreen refreshingEmpty = ModulesScreen.of(
                Status.CONNECTED,
                ModulesState.notLoaded(101L).withCached(null).startRefresh(),
                NOW);
        assertTrue(refreshingEmpty.progressVisible());
        assertNull(refreshingEmpty.centerMessage());
        assertFalse(refreshingEmpty.retryVisible());

        CourseModules cached = new CourseModules(101L, NOW - 60_000L,
                Arrays.asList(new Module(1L, "1주차"), new Module(2L, "2주차")));
        ModulesScreen refreshingWithData = ModulesScreen.of(
                Status.CONNECTED,
                ModulesState.notLoaded(101L).withCached(cached).startRefresh(),
                NOW);
        assertFalse(refreshingWithData.progressVisible());
        assertTrue(refreshingWithData.listVisible());
        assertFalse(refreshingWithData.emptyVisible());
        assertNull(refreshingWithData.noticeMessage());
        assertFalse(refreshingWithData.retryVisible());
        assertEquals(2, refreshingWithData.modules().size());
    }

    @Test
    public void modulesScreen_loadedNormalEmptyAndUnfetched_distinguishesEmptyFromUnfetched()
            throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        long fetchedAt = LmsTime.parse("2026-12-22T00:00:00Z");

        CourseModules nonEmpty = new CourseModules(101L, fetchedAt,
                Arrays.asList(new Module(1L, "1주차 오리엔테이션"), new Module(2L, "2주차 배열")));
        ModulesScreen normal = ModulesScreen.of(
                Status.CONNECTED, ModulesState.notLoaded(101L).finished(nonEmpty, null), now);
        assertTrue(normal.listVisible());
        assertFalse(normal.emptyVisible());
        assertFalse(normal.progressVisible());
        assertNull(normal.centerMessage());
        assertNull(normal.noticeMessage());
        assertFalse(normal.retryVisible());
        assertEquals(2, normal.modules().size());
        assertEquals("1주차 오리엔테이션", normal.modules().get(0).name());
        assertEquals(AssignmentText.received(fetchedAt, now), normal.receivedText());

        CourseModules emptyData = new CourseModules(101L, fetchedAt, Collections.emptyList());
        ModulesScreen empty = ModulesScreen.of(
                Status.CONNECTED, ModulesState.notLoaded(101L).finished(emptyData, null), now);
        assertTrue(empty.listVisible());
        assertTrue(empty.emptyVisible());
        assertTrue(empty.modules().isEmpty());
        assertNull(empty.centerMessage());
        assertFalse(empty.retryVisible());
        assertEquals(AssignmentText.received(fetchedAt, now), empty.receivedText());

        ModulesScreen unfetched = ModulesScreen.of(
                Status.CONNECTED, ModulesState.notLoaded(101L).withCached(null), now);
        assertFalse(unfetched.listVisible());
        assertFalse(unfetched.emptyVisible());
        assertEquals("학습 목록을 아직 받지 못했습니다.", unfetched.centerMessage());
        assertTrue(unfetched.retryVisible());
        assertNull(unfetched.receivedText());
    }

    @Test
    public void modulesScreen_noPermissionAndOffline_showErrorWithRetryWhetherCachedOrNot() {
        CourseModules cached = new CourseModules(101L, NOW - 1000L,
                Collections.singletonList(new Module(1L, "1주차")));

        for (LmsError.Kind kind : Arrays.asList(LmsError.Kind.NO_PERMISSION, LmsError.Kind.OFFLINE)) {
            ModulesScreen withoutData = ModulesScreen.of(
                    Status.CONNECTED,
                    ModulesState.notLoaded(101L).finished(null, kind.message()),
                    NOW);
            assertFalse(withoutData.listVisible());
            assertFalse(withoutData.progressVisible());
            assertEquals(kind.message(), withoutData.centerMessage());
            assertNull(withoutData.noticeMessage());
            assertTrue(withoutData.retryVisible());

            ModulesScreen withData = ModulesScreen.of(
                    Status.CONNECTED,
                    ModulesState.notLoaded(101L).finished(cached, kind.message()),
                    NOW);
            assertTrue(withData.listVisible());
            assertNull(withData.centerMessage());
            assertEquals(kind.message(), withData.noticeMessage());
            assertTrue(withData.retryVisible());
            assertEquals(1, withData.modules().size());
            assertNotNull(withData.receivedText());
        }
    }

    @Test
    public void modulesScreen_needsReconnectAndStorageError_hideRetryAndUseStatusMessage() {
        CourseModules cached = new CourseModules(101L, NOW - 1000L,
                Collections.singletonList(new Module(1L, "1주차")));

        ModulesScreen reconnectNoData = ModulesScreen.of(
                Status.NEEDS_RECONNECT, ModulesState.notLoaded(101L).withCached(null), NOW);
        assertEquals(LmsError.Kind.TOKEN_EXPIRED.message(), reconnectNoData.centerMessage());
        assertFalse(reconnectNoData.retryVisible());
        assertFalse(reconnectNoData.listVisible());

        ModulesScreen reconnectWithData = ModulesScreen.of(
                Status.NEEDS_RECONNECT, ModulesState.notLoaded(101L).withCached(cached), NOW);
        assertTrue(reconnectWithData.listVisible());
        assertEquals(LmsError.Kind.TOKEN_EXPIRED.message(), reconnectWithData.noticeMessage());
        assertFalse(reconnectWithData.retryVisible());

        ModulesScreen storageNoData = ModulesScreen.of(
                Status.STORAGE_ERROR, ModulesState.notLoaded(101L).withCached(null), NOW);
        assertEquals(LmsError.Kind.STORAGE.message(), storageNoData.centerMessage());
        assertFalse(storageNoData.retryVisible());

        ModulesScreen storageWithData = ModulesScreen.of(
                Status.STORAGE_ERROR, ModulesState.notLoaded(101L).withCached(cached), NOW);
        assertTrue(storageWithData.listVisible());
        assertEquals(LmsError.Kind.STORAGE.message(), storageWithData.noticeMessage());
        assertFalse(storageWithData.retryVisible());
    }

    // ============================ LmsLinks & LibraryScreen(4개 인자) ============================

    @Test
    public void lmsLinks_hasModulesTaskNameAndTasksOf_handlesVisibleMissingAndNone()
            throws Exception {
        assertFalse(LmsLinks.NONE.hasModules(101L));
        assertNull(LmsLinks.NONE.taskName(500L));
        assertTrue(LmsLinks.NONE.tasksOf(101L).isEmpty());

        AssignmentData all = sampleAssignmentData();
        AssignmentData visible = CurrentTermFilter.visible(all, NOW);
        LmsLinks connected = linksOf(all, visible, NOW);

        assertTrue(connected.hasModules(101L));
        assertTrue(connected.hasModules(103L));
        assertFalse(connected.hasModules(102L));
        assertFalse(connected.hasModules(999L));

        assertEquals("연결 리스트 구현", connected.taskName(500L));
        assertEquals("지난 학기 과제", connected.taskName(600L));
        assertNull(connected.taskName(999L));

        List<CourseAssignment> tasks = connected.tasksOf(101L);
        assertEquals(Arrays.asList(500L, 501L, 502L, 503L), assignmentIds(tasks));
        assertTrue(connected.tasksOf(999L).isEmpty());

        LmsLinks disconnectedWithCache = linksOf(all, null, NOW);
        assertFalse(disconnectedWithCache.hasModules(101L));
        assertEquals("연결 리스트 구현", disconnectedWithCache.taskName(500L));
    }

    @Test
    public void libraryScreen_modulesLine_shownOnlyInVisibleConnectedCourseFolder()
            throws Exception {
        File folder = tempFolder.newFolder("screen-modules");
        seedLibraryWithLinks(folder);
        LibraryState ready = loadState(folder, new LibraryDisk());
        AssignmentData all = sampleAssignmentData();
        LmsLinks connected = linksOf(all, CurrentTermFilter.visible(all, NOW), NOW);

        // 비어 있지 않은 현재 학기 과목 폴더: COUNT 다음, NODE 앞에 MODULES 줄이 나온다.
        LibraryScreen visibleCourse = LibraryScreen.of(ready, "course1", NOW, connected);
        assertEquals(LibraryLine.Type.COUNT, visibleCourse.lines().get(0).type());
        assertEquals(LibraryLine.Type.MODULES, visibleCourse.lines().get(1).type());
        assertEquals("바로가기 · LMS에서 엽니다", visibleCourse.lines().get(1).text());
        assertNull(visibleCourse.lines().get(1).node());
        assertEquals(LibraryLine.Type.NODE, visibleCourse.lines().get(2).type());

        // 비어 있는 현재 학기 과목 폴더에도 MODULES 줄은 EMPTY 위에 나온다.
        LibraryScreen emptyVisibleCourse = LibraryScreen.of(ready, "courseEmpty", NOW, connected);
        assertEquals(2, emptyVisibleCourse.lines().size());
        assertEquals(LibraryLine.Type.MODULES, emptyVisibleCourse.lines().get(0).type());
        assertEquals(LibraryLine.Type.EMPTY, emptyVisibleCourse.lines().get(1).type());

        // 지난 학기 과목 폴더, 연결 안 한 상태, 하위 폴더·학기·기타·첫 화면에는 MODULES 줄이 없다.
        assertFalse(hasModulesLine(LibraryScreen.of(ready, "courseOld", NOW, connected)));
        assertFalse(hasModulesLine(LibraryScreen.of(ready, "course1", NOW, LmsLinks.NONE)));
        assertFalse(hasModulesLine(LibraryScreen.of(ready, "folder1", NOW, connected)));
        assertFalse(hasModulesLine(LibraryScreen.of(ready, "term1", NOW, connected)));
        assertFalse(hasModulesLine(LibraryScreen.of(ready, "etc", NOW, connected)));
        assertFalse(hasModulesLine(LibraryScreen.of(ready, null, NOW, connected)));
    }

    @Test
    public void libraryScreen_linkedTaskName_showsKnownTaskAndHidesDisappearedOrUnlinkedTask()
            throws Exception {
        File folder = tempFolder.newFolder("screen-task-names");
        seedLibraryWithLinks(folder);
        LibraryState ready = loadState(folder, new LibraryDisk());
        AssignmentData all = sampleAssignmentData();
        LmsLinks connected = linksOf(all, CurrentTermFilter.visible(all, NOW), NOW);

        LibraryScreen inSubfolder = LibraryScreen.of(ready, "folder1", NOW, connected);
        LibraryLine linkedKnown = findNodeLine(inSubfolder, "fileSubLinked");
        LibraryLine linkedGone = findNodeLine(inSubfolder, "fileGoneTask");
        LibraryLine unlinked = findNodeLine(inSubfolder, "fileUnlinked");
        assertNotNull(linkedKnown);
        assertNotNull(linkedGone);
        assertNotNull(unlinked);

        assertEquals("연결 리스트 구현", linkedKnown.taskName());
        assertNull(linkedGone.taskName());
        assertEquals(Long.valueOf(999L), linkedGone.node().taskId());
        assertNull(unlinked.taskName());

        LibraryScreen withoutLinks = LibraryScreen.of(ready, "folder1", NOW, LmsLinks.NONE);
        assertNull(findNodeLine(withoutLinks, "fileSubLinked").taskName());
    }

    @Test
    public void attachmentState_scopesProgressResultAndLmsFlagToMatchingNotice() throws Exception {
        assertFalse(AttachmentState.IDLE.isReceiving());
        assertFalse(AttachmentState.IDLE.isCancelling());
        assertNull(AttachmentState.IDLE.progressText(10L));
        assertNull(AttachmentState.IDLE.resultText(10L));
        assertFalse(AttachmentState.IDLE.isLmsNeeded(10L));

        AttachmentState receiving = AttachmentState.receiving(10L);
        assertTrue(receiving.isReceiving());
        assertFalse(receiving.isCancelling());
        assertEquals("첨부 파일을 받는 중", receiving.progressText(10L));
        assertEquals("다른 공지의 첨부 파일을 받는 중", receiving.progressText(20L));
        assertNull(receiving.resultText(10L));

        AttachmentState cancelling = receiving.toCancelling();
        assertTrue(cancelling.isReceiving());
        assertTrue(cancelling.isCancelling());
        assertEquals("그만두는 중", cancelling.progressText(10L));
        assertEquals("그만두는 중", cancelling.progressText(20L));

        ImportResult failed = failedImportResult(Reason.DOWNLOAD_FAILED);
        AttachmentState finished = receiving.toFinished(failed);
        assertFalse(finished.isReceiving());
        assertNull(finished.progressText(10L));
        assertEquals(LibraryText.received(failed), finished.resultText(10L));
        assertTrue(finished.isLmsNeeded(10L));
        assertNull(finished.resultText(20L));
        assertFalse(finished.isLmsNeeded(20L));
    }

    // ============================ 도우미 ============================

    private static AssignmentData sampleAssignmentData() {
        Term currentTerm = new Term(20L, "2026년 2학기", NOW - 10_000L, NOW + 10_000L);
        Term pastTerm = new Term(10L, "2026년 1학기", NOW - 100_000L, NOW - 50_000L);

        Assignment upcomingSubmitted = new Assignment(
                500L, "연결 리스트 구현", NOW + 10_000L, null, UPLOAD,
                new Submission("submitted", NOW - 1000L, false, false));
        Assignment upcomingMissing = new Assignment(
                501L, "트리 과제", NOW + 50_000L, null, UPLOAD, Submission.NONE);
        Assignment overdueGraded = new Assignment(
                502L, "배열 실습", NOW - 10_000L, null, UPLOAD,
                new Submission("graded", NOW - 20_000L, false, false));
        Assignment noDue = new Assignment(
                503L, "상시 과제", null, null, UPLOAD, Submission.NONE);
        Assignment pastOverdueSubmitted = new Assignment(
                600L, "지난 학기 과제", NOW - 60_000L, null, UPLOAD,
                new Submission("submitted", NOW - 70_000L, false, false));

        Course current = new Course(101L, "자료구조", NOW,
                Arrays.asList(noDue, overdueGraded, upcomingMissing, upcomingSubmitted))
                .withTerm(currentTerm);
        Course emptyCurrent = new Course(103L, "빈과목", NOW, Collections.emptyList())
                .withTerm(currentTerm);
        Course past = new Course(102L, "옛과목", NOW,
                Collections.singletonList(pastOverdueSubmitted))
                .withTerm(pastTerm);
        return new AssignmentData(NOW, Arrays.asList(current, emptyCurrent, past));
    }

    // AssignmentsState가 제공 범위에 없어 private 생성자로 연결·가시 과목 조합을 구성한다.
    private static LmsLinks linksOf(AssignmentData all, AssignmentData withModules, long now)
            throws Exception {
        Constructor<LmsLinks> ctor = LmsLinks.class.getDeclaredConstructor(
                AssignmentData.class, AssignmentData.class, long.class);
        ctor.setAccessible(true);
        return ctor.newInstance(all, withModules, now);
    }

    private static void seedLibraryWithLinks(File folder) throws IOException {
        writeText(new File(new File(folder, "blobs"), "b1.pdf"), "123456");
        writeText(new File(new File(folder, "blobs"), "b2.pdf"), "123456");
        writeText(new File(new File(folder, "blobs"), "b3.pdf"), "12");
        writeText(new File(new File(folder, "blobs"), "b4.pdf"), "123456");
        writeText(new File(new File(folder, "blobs"), "b5.pdf"), "123456");
        writeText(new File(new File(folder, "blobs"), "b6.pdf"), "123456");
        String json = "{\"version\":1,\"nodes\":["
                + "{\"id\":\"etc\",\"kind\":\"ETC\",\"name\":\"기타\",\"addedAt\":1000},"
                + "{\"id\":\"term1\",\"kind\":\"TERM\",\"name\":\"2026년 2학기\",\"termId\":20,"
                + "\"addedAt\":1001},"
                + "{\"id\":\"course1\",\"parentId\":\"term1\",\"kind\":\"COURSE\","
                + "\"name\":\"자료구조\",\"lmsId\":101,\"addedAt\":1002},"
                + "{\"id\":\"courseOld\",\"parentId\":\"term1\",\"kind\":\"COURSE\","
                + "\"name\":\"옛과목\",\"lmsId\":102,\"addedAt\":1003},"
                + "{\"id\":\"courseEmpty\",\"parentId\":\"term1\",\"kind\":\"COURSE\","
                + "\"name\":\"빈과목\",\"lmsId\":103,\"addedAt\":1004},"
                + "{\"id\":\"folder1\",\"parentId\":\"course1\",\"kind\":\"FOLDER\","
                + "\"name\":\"강의자료\",\"addedAt\":1005},"
                + "{\"id\":\"fileCourseLinked\",\"parentId\":\"course1\",\"kind\":\"FILE\","
                + "\"name\":\"10주차.pdf\",\"blob\":\"b1.pdf\",\"size\":6,\"addedAt\":1006,"
                + "\"taskId\":500},"
                + "{\"id\":\"fileSubLinked\",\"parentId\":\"folder1\",\"kind\":\"FILE\","
                + "\"name\":\"2주차.pdf\",\"blob\":\"b2.pdf\",\"size\":6,\"addedAt\":1007,"
                + "\"taskId\":500},"
                + "{\"id\":\"fileDamaged\",\"parentId\":\"folder1\",\"kind\":\"FILE\","
                + "\"name\":\"깨진파일.pdf\",\"blob\":\"b3.pdf\",\"size\":99,\"addedAt\":1008,"
                + "\"taskId\":500},"
                + "{\"id\":\"fileOtherTask\",\"parentId\":\"folder1\",\"kind\":\"FILE\","
                + "\"name\":\"다른과제.pdf\",\"blob\":\"b4.pdf\",\"size\":6,\"addedAt\":1009,"
                + "\"taskId\":501},"
                + "{\"id\":\"fileGoneTask\",\"parentId\":\"folder1\",\"kind\":\"FILE\","
                + "\"name\":\"사라진과제파일.pdf\",\"blob\":\"b5.pdf\",\"size\":6,\"addedAt\":1010,"
                + "\"taskId\":999},"
                + "{\"id\":\"fileUnlinked\",\"parentId\":\"folder1\",\"kind\":\"FILE\","
                + "\"name\":\"미연결.pdf\",\"blob\":\"b6.pdf\",\"size\":6,\"addedAt\":1011}"
                + "]}";
        writeText(new File(folder, "library.json"), json);
    }

    private static LibraryState loadState(File folder, LibraryDisk disk) {
        Supplier<String> ids = sequenceIds("id");
        LibraryStore store = new LibraryStore(folder, disk, ids, () -> NOW);
        FileImporter importer = new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES);
        LibraryRepository repo = new LibraryRepository(
                store, importer, NO_COURSES, DIRECT, DIRECT, DIRECT, () -> NOW);
        repo.load();
        return repo.state().getValue();
    }

    private ImportResult failedImportResult(Reason reason) throws IOException {
        File folder = tempFolder.newFolder("att-state-" + reason.name());
        Supplier<String> ids = sequenceIds("id");
        LibraryDisk disk = new LibraryDisk();
        LibraryRepository repo = new LibraryRepository(
                new LibraryStore(folder, disk, ids, () -> NOW),
                new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES),
                NO_COURSES, DIRECT, DIRECT, DIRECT, () -> NOW);
        repo.load();
        AtomicReference<ImportResult> result = new AtomicReference<>();
        FileSource failing = new FileSource() {
            @Override
            public String name() {
                return "첨부.pdf";
            }

            @Override
            public InputStream open() {
                throw new LibraryException(reason);
            }
        };
        repo.importToCourse(failing, 101L, new LibraryRepository.ImportListener() {
            @Override
            public void onProgress(int number, int total) {
            }

            @Override
            public void onFinished(ImportResult finished) {
                result.set(finished);
            }
        });
        return result.get();
    }

    private static Supplier<String> sequenceIds(String prefix) {
        AtomicInteger seq = new AtomicInteger();
        return () -> prefix + "-" + seq.incrementAndGet();
    }

    private static boolean hasModulesLine(LibraryScreen screen) {
        for (LibraryLine line : screen.lines()) {
            if (line.type() == LibraryLine.Type.MODULES) return true;
        }
        return false;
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

    private static List<Long> assignmentIds(List<CourseAssignment> items) {
        List<Long> ids = new ArrayList<>();
        for (CourseAssignment item : items) ids.add(item.assignment().id());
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

    private static final class ControllableDisk extends LibraryDisk {
        boolean failRead;

        @Override
        public byte[] read(File file) throws IOException {
            if (failRead) throw new IOException("읽기 실패");
            return super.read(file);
        }
    }
}
