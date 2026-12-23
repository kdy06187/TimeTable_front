package com.example.timetable.utils;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.library.FileImporter;
import com.example.timetable.library.FileSource;
import com.example.timetable.library.ImportJob;
import com.example.timetable.library.ImportResult;
import com.example.timetable.library.LibraryDisk;
import com.example.timetable.library.LibraryException;
import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryRepository;
import com.example.timetable.library.LibraryStore;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.AssignmentData;
import com.example.timetable.lms.LmsModels.Course;
import com.example.timetable.lms.LmsModels.Submission;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.lms.LmsTime;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LinkTextTest {

    private static final Executor DIRECT = Runnable::run;
    private static final List<String> UPLOAD = Collections.singletonList("online_upload");
    private static final long NOW = 1_760_000_000_000L;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    // ============================ AssignmentText.descriptionGuide ============================

    @Test
    public void descriptionGuide_nullDescription_showsNotFetchedGuideRegardlessOfNeedsLms() {
        Assignment legacy = new Assignment(1L, "옛 과제", null, null, UPLOAD, Submission.NONE);

        assertEquals("과제 설명을 아직 받지 않았습니다. LMS에서 확인해 주세요.",
                AssignmentText.descriptionGuide(legacy, false));
        assertEquals("과제 설명을 아직 받지 않았습니다. LMS에서 확인해 주세요.",
                AssignmentText.descriptionGuide(legacy, true));
    }

    @Test
    public void descriptionGuide_emptyOrPlainDescription_returnsNullWhenRenderable() {
        Assignment empty = new Assignment(1L, "빈 설명", null, null, UPLOAD, Submission.NONE, "");
        Assignment plain = new Assignment(
                2L, "일반 설명", null, null, UPLOAD, Submission.NONE, "<p>보고서를 내세요</p>");

        assertNull(AssignmentText.descriptionGuide(empty, false));
        assertNull(AssignmentText.descriptionGuide(plain, false));
    }

    @Test
    public void descriptionGuide_unrenderableContent_showsLmsGuide() {
        Assignment withTable = new Assignment(
                1L, "표 과제", null, null, UPLOAD, Submission.NONE, "<table><tr><td>1</td></tr></table>");
        Assignment emptyNeedingLms = new Assignment(
                2L, "빈 내용", null, null, UPLOAD, Submission.NONE, "");

        assertEquals("일부 내용은 LMS에서 볼 수 있습니다",
                AssignmentText.descriptionGuide(withTable, true));
        assertEquals("일부 내용은 LMS에서 볼 수 있습니다",
                AssignmentText.descriptionGuide(emptyNeedingLms, true));
    }

    // ============================ AssignmentText.choice ============================

    @Test
    public void choice_formatsNameStatusAndDueAcrossStatusesAndBoundaries() throws Exception {
        long now = LmsTime.parse("2026-12-22T00:30:00Z");
        long sameYearDue = LmsTime.parse("2026-12-24T14:59:00Z");
        long nextYearDue = LmsTime.parse("2027-03-17T14:59:00Z");

        Assignment upcoming = new Assignment(
                1L, "연결 리스트 구현", sameYearDue, null, UPLOAD, Submission.NONE);
        Assignment exactOverdue = new Assignment(
                2L, "마감 경계 과제", now, null, UPLOAD, Submission.NONE);
        Assignment submitted = new Assignment(
                3L, "제출한 과제", sameYearDue, null, UPLOAD,
                new Submission("submitted", now - 1000L, false, false));
        Assignment late = new Assignment(
                4L, "지각 과제", sameYearDue, null, UPLOAD,
                new Submission("submitted", now - 1000L, true, false));
        Assignment graded = new Assignment(
                5L, "채점 과제", sameYearDue, null, UPLOAD,
                new Submission("graded", now - 1000L, false, false));
        Assignment excused = new Assignment(
                6L, "면제 과제", sameYearDue, null, UPLOAD,
                new Submission(null, null, false, true));
        Assignment noSubmission = new Assignment(
                7L, "안내 과제", sameYearDue, null, Collections.singletonList("none"),
                Submission.NONE);
        Assignment noDue = new Assignment(
                8L, "상시 과제", null, null, UPLOAD, Submission.NONE);
        Assignment nextYear = new Assignment(
                9L, "최종 보고서", nextYearDue, null, UPLOAD,
                new Submission("submitted", now - 1000L, false, false));

        assertEquals("연결 리스트 구현\n미제출 · 12월 24일(목) 23:59 마감",
                AssignmentText.choice(upcoming, now));
        assertEquals("마감 경계 과제\n미제출(마감 지남) · 12월 22일(화) 09:30 마감",
                AssignmentText.choice(exactOverdue, now));
        assertEquals("제출한 과제\n제출 · 12월 24일(목) 23:59 마감",
                AssignmentText.choice(submitted, now));
        assertEquals("지각 과제\n지각 · 12월 24일(목) 23:59 마감",
                AssignmentText.choice(late, now));
        assertEquals("채점 과제\n채점됨 · 12월 24일(목) 23:59 마감",
                AssignmentText.choice(graded, now));
        assertEquals("면제 과제\n채점됨(면제) · 12월 24일(목) 23:59 마감",
                AssignmentText.choice(excused, now));
        assertEquals("안내 과제\n제출 없는 과제 · 12월 24일(목) 23:59 마감",
                AssignmentText.choice(noSubmission, now));
        assertEquals("상시 과제\n미제출 · 마감일 없음",
                AssignmentText.choice(noDue, now));
        assertEquals("최종 보고서\n제출 · 2027년 3월 17일(수) 23:59 마감",
                AssignmentText.choice(nextYear, now));
    }

    // ============================ LibraryText.received & isLmsNeeded ============================

    @Test
    public void received_successInCourseOrEtcFallback_formatsFolderMessage() throws Exception {
        ImportResult inCourse = importSuccessResult(101L);
        ImportResult inEtc = importSuccessResult(999L);

        assertEquals("자료함의 자료구조 폴더에 넣었습니다.", LibraryText.received(inCourse));
        assertEquals("과목 폴더가 없어 자료함의 기타에 넣었습니다.", LibraryText.received(inEtc));
        assertFalse(LibraryText.isLmsNeeded(inCourse));
        assertFalse(LibraryText.isLmsNeeded(inEtc));
    }

    @Test
    public void received_cancelledOrStoppedByDisconnect_returnsStoppedMessageWithoutLmsFlag()
            throws Exception {
        ImportResult cancelled = cancelledResult();
        ImportResult stopped = notAllowedResult();

        assertEquals("받기를 그만두었습니다.", LibraryText.received(cancelled));
        assertEquals("받기를 그만두었습니다.", LibraryText.received(stopped));
        assertFalse(LibraryText.isLmsNeeded(cancelled));
        assertFalse(LibraryText.isLmsNeeded(stopped));
    }

    @Test
    public void received_localFailures_omitLmsGuideAndReturnFalseForIsLmsNeeded() throws Exception {
        ImportResult notReady = failedResult(Reason.NOT_READY);
        ImportResult saveFailed = failedResult(Reason.SAVE_FAILED);
        ImportResult noSpace = failedResult(Reason.NO_SPACE);

        assertEquals("자료함을 읽지 못해 첨부 파일을 받지 않았습니다.",
                LibraryText.received(notReady));
        assertEquals("저장하지 못했습니다.", LibraryText.received(saveFailed));
        assertEquals("휴대폰에 남은 공간이 부족합니다.", LibraryText.received(noSpace));

        assertFalse(LibraryText.isLmsNeeded(notReady));
        assertFalse(LibraryText.isLmsNeeded(saveFailed));
        assertFalse(LibraryText.isLmsNeeded(noSpace));
    }

    @Test
    public void received_downloadOrFileFailures_appendLmsGuideAndReturnTrueForIsLmsNeeded()
            throws Exception {
        ImportResult downloadFailed = failedResult(Reason.DOWNLOAD_FAILED);
        ImportResult offline = failedResult(Reason.OFFLINE);
        ImportResult tooBig = failedResult(Reason.TOO_BIG);
        ImportResult readFailed = failedResult(Reason.READ_FAILED);

        assertEquals("LMS에서 파일을 받지 못했습니다. LMS에서 열어 받아 주세요.",
                LibraryText.received(downloadFailed));
        assertEquals("인터넷에 연결할 수 없습니다. LMS에서 열어 받아 주세요.",
                LibraryText.received(offline));
        assertEquals("파일 하나는 500MB까지 넣을 수 있습니다. LMS에서 열어 받아 주세요.",
                LibraryText.received(tooBig));
        assertEquals("파일을 읽지 못했습니다. LMS에서 열어 받아 주세요.",
                LibraryText.received(readFailed));

        assertTrue(LibraryText.isLmsNeeded(downloadFailed));
        assertTrue(LibraryText.isLmsNeeded(offline));
        assertTrue(LibraryText.isLmsNeeded(tooBig));
        assertTrue(LibraryText.isLmsNeeded(readFailed));
    }

    // ============================ 도우미 ============================

    private ImportResult importSuccessResult(long courseId) throws IOException {
        LibraryRepository repo = newLoadedRepository("ok-" + courseId, DIRECT);
        return runImport(repo, courseId, new FileSource() {
            @Override
            public String name() {
                return "공지.pdf";
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream("body".getBytes(StandardCharsets.UTF_8));
            }
        });
    }

    private ImportResult failedResult(Reason reason) throws IOException {
        LibraryRepository repo = newLoadedRepository("fail-" + reason.name(), DIRECT);
        return runImport(repo, 101L, new FileSource() {
            @Override
            public String name() {
                return "공지.pdf";
            }

            @Override
            public InputStream open() {
                throw new LibraryException(reason);
            }
        });
    }

    private ImportResult notAllowedResult() throws IOException {
        LibraryRepository repo = newLoadedRepository("not-allowed", DIRECT);
        return runImport(repo, 101L, new FileSource() {
            @Override
            public String name() {
                return "공지.pdf";
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream("body".getBytes(StandardCharsets.UTF_8));
            }

            @Override
            public boolean isStillAllowed() {
                return false;
            }
        });
    }

    private ImportResult cancelledResult() throws IOException {
        ManualExecutor copyThread = new ManualExecutor();
        LibraryRepository repo = newLoadedRepository("cancelled", copyThread);
        AtomicReference<ImportResult> ref = new AtomicReference<>();
        ImportJob job = repo.importToCourse(new FileSource() {
            @Override
            public String name() {
                return "공지.pdf";
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream("body".getBytes(StandardCharsets.UTF_8));
            }
        }, 101L, new LibraryRepository.ImportListener() {
            @Override
            public void onProgress(int number, int total) {
            }

            @Override
            public void onFinished(ImportResult result) {
                ref.set(result);
            }
        });
        job.cancel();
        copyThread.runAll();
        return ref.get();
    }

    private LibraryRepository newLoadedRepository(String name, Executor copyThread)
            throws IOException {
        File folder = tempFolder.newFolder(name);
        AtomicInteger seq = new AtomicInteger();
        Supplier<String> ids = () -> "id-" + seq.incrementAndGet();
        LibraryDisk disk = new LibraryDisk();
        Term term = new Term(20L, "2026년 2학기", NOW - 10_000L, NOW + 10_000L);
        Course course = new Course(101L, "자료구조", NOW, Collections.emptyList()).withTerm(term);
        AssignmentData saved = new AssignmentData(NOW, Collections.singletonList(course));
        LibraryRepository repo = new LibraryRepository(
                new LibraryStore(folder, disk, ids, () -> NOW),
                new FileImporter(folder, disk, ids, FileImporter.MAX_FILE_BYTES),
                cb -> cb.accept(saved), DIRECT, copyThread, DIRECT, () -> NOW);
        repo.load();
        return repo;
    }

    private static ImportResult runImport(LibraryRepository repo, long courseId,
                                          FileSource source) {
        AtomicReference<ImportResult> ref = new AtomicReference<>();
        repo.importToCourse(source, courseId, new LibraryRepository.ImportListener() {
            @Override
            public void onProgress(int number, int total) {
            }

            @Override
            public void onFinished(ImportResult result) {
                ref.set(result);
            }
        });
        return ref.get();
    }

    private static final class ManualExecutor implements Executor {
        private final ArrayDeque<Runnable> queue = new ArrayDeque<>();

        @Override
        public void execute(Runnable command) {
            queue.addLast(command);
        }

        void runAll() {
            while (!queue.isEmpty()) queue.pollFirst().run();
        }
    }
}
