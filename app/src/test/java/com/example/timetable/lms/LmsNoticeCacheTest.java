package com.example.timetable.lms;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.HttpUrl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LmsNoticeCacheTest {

    private static final Executor DIRECT = Runnable::run;

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private File cacheFolder;
    private LmsCacheStore cacheStore;

    @Before
    public void setUp() throws Exception {
        cacheFolder = tempFolder.newFolder("lms");
        cacheStore = new LmsCacheStore(cacheFolder);
    }

    @Test
    public void saveAndReadNotices_roundTripsCoursesNoticesTermsAndNullableFields() {
        LmsModels.Term fall2026 = new LmsModels.Term(
                20262L, "2026-2", 1788220800000L, 1797897600000L);
        LmsModels.Notice full = new LmsModels.Notice(
                101L,
                "중간고사 안내",
                1797858600000L,
                "<p>시험 범위입니다.</p>",
                true,
                "https://fake.lms.example/courses/10/discussion_topics/101");
        LmsModels.Notice minimal = new LmsModels.Notice(
                102L,
                "제목 없는 공지",
                null,
                "",
                false,
                null);
        LmsModels.NoticeCourse received = new LmsModels.NoticeCourse(
                10L, "자료구조", fall2026, 1798000100000L, Arrays.asList(full, minimal));
        LmsModels.NoticeCourse unreceived = new LmsModels.NoticeCourse(
                20L, "미수신 과목", LmsModels.Term.UNKNOWN, LmsModels.NEVER,
                Collections.emptyList());
        LmsModels.NoticeData original = new LmsModels.NoticeData(
                1798000200000L, Arrays.asList(received, unreceived));

        assertTrue(cacheStore.saveNotices(original));
        assertFalse(new File(cacheFolder, "notices.json.tmp").exists());

        LmsModels.NoticeData loaded = cacheStore.readNotices();
        assertNotNull(loaded);
        assertEquals(1798000200000L, loaded.fetchedAt());
        assertEquals(2, loaded.courses().size());
        assertTrue(loaded.hasReceived());
        assertEquals(1798000100000L, loaded.oldestFetchedAt());
        assertEquals(Collections.singletonList("미수신 과목"), loaded.neverReceivedNames());

        LmsModels.NoticeCourse loaded10 = loaded.findCourse(10L);
        assertNotNull(loaded10);
        assertEquals("자료구조", loaded10.name());
        assertEquals(Long.valueOf(20262L), loaded10.term().id());
        assertEquals("2026-2", loaded10.term().name());
        assertEquals(Long.valueOf(1788220800000L), loaded10.term().startAt());
        assertEquals(Long.valueOf(1797897600000L), loaded10.term().endAt());
        assertEquals(1798000100000L, loaded10.fetchedAt());
        assertTrue(loaded10.isReceived());
        assertEquals(2, loaded10.notices().size());

        LmsModels.Notice loadedFull = loaded10.notices().get(0);
        assertEquals(101L, loadedFull.id());
        assertEquals("중간고사 안내", loadedFull.title());
        assertEquals(Long.valueOf(1797858600000L), loadedFull.postedAt());
        assertEquals("<p>시험 범위입니다.</p>", loadedFull.messageHtml());
        assertTrue(loadedFull.hasAttachment());
        assertEquals("https://fake.lms.example/courses/10/discussion_topics/101",
                loadedFull.htmlUrl());

        LmsModels.Notice loadedMinimal = loaded10.notices().get(1);
        assertEquals(102L, loadedMinimal.id());
        assertEquals("제목 없는 공지", loadedMinimal.title());
        assertNull(loadedMinimal.postedAt());
        assertEquals("", loadedMinimal.messageHtml());
        assertFalse(loadedMinimal.hasAttachment());
        assertNull(loadedMinimal.htmlUrl());

        LmsModels.NoticeCourse loaded20 = loaded.findCourse(20L);
        assertNotNull(loaded20);
        assertEquals("미수신 과목", loaded20.name());
        assertEquals(LmsModels.NEVER, loaded20.fetchedAt());
        assertFalse(loaded20.isReceived());
        assertNull(loaded20.term().startAt());
        assertTrue(loaded20.notices().isEmpty());

        assertNotNull(loaded.find(10L, 101L));
        assertNull(loaded.find(10L, 999L));
    }

    @Test
    public void saveAndReadNotices_roundTripsEmptyCourseListAndOverwritesPreviousFile() {
        LmsModels.NoticeData first = new LmsModels.NoticeData(
                1000L, Collections.singletonList(new LmsModels.NoticeCourse(
                        10L, "과목", LmsModels.Term.UNKNOWN, LmsModels.NEVER,
                        Collections.emptyList())));
        assertTrue(cacheStore.saveNotices(first));

        LmsModels.NoticeData empty = new LmsModels.NoticeData(2000L, Collections.emptyList());
        assertTrue(cacheStore.saveNotices(empty));
        assertFalse(new File(cacheFolder, "notices.json.tmp").exists());

        LmsModels.NoticeData loaded = cacheStore.readNotices();
        assertNotNull(loaded);
        assertEquals(2000L, loaded.fetchedAt());
        assertTrue(loaded.courses().isEmpty());
        assertTrue(loaded.hasReceived());
        assertEquals(2000L, loaded.oldestFetchedAt());
    }

    @Test
    public void readNotices_whenFileMissingOrBrokenJson_returnsNull() throws Exception {
        assertNull(cacheStore.readNotices());

        String[] brokenContents = new String[]{"", "   ", "{broken", "null", "[]", "123"};
        File file = new File(cacheFolder, "notices.json");
        for (String content : brokenContents) {
            writeText(file, content);
            assertNull(cacheStore.readNotices());
        }
    }

    @Test
    public void readNotices_whenVersionDiffersOrIsMissing_returnsNull() throws Exception {
        String[] wrongVersions = new String[]{
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[]}",
                "{\"version\":0,\"fetchedAt\":1000,\"courses\":[]}",
                "{\"version\":-1,\"fetchedAt\":1000,\"courses\":[]}",
                "{\"fetchedAt\":1000,\"courses\":[]}"
        };
        File file = new File(cacheFolder, "notices.json");

        for (String json : wrongVersions) {
            writeText(file, json);
            assertNull(cacheStore.readNotices());
        }
    }

    @Test
    public void readNotices_whenRequiredFieldsMissingOrContainNull_returnsNull() throws Exception {
        String[] incompleteCases = new String[]{
                "{\"version\":1,\"courses\":[]}",
                "{\"version\":1,\"fetchedAt\":1000}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[null]}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{\"name\":\"과목\",\"fetchedAt\":1000,\"notices\":[]}]}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"fetchedAt\":1000,\"notices\":[]}]}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"notices\":[]}]}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000}]}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"notices\":[null]}]}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"notices\":[{\"title\":\"공지\",\"messageHtml\":\"\",\"hasAttachment\":false}]}]}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"notices\":[{\"id\":1,\"messageHtml\":\"\",\"hasAttachment\":false}]}]}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"notices\":[{\"id\":1,\"title\":\"공지\",\"hasAttachment\":false}]}]}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"notices\":[{\"id\":1,\"title\":\"공지\",\"messageHtml\":\"\"}]}]}"
        };
        File file = new File(cacheFolder, "notices.json");

        for (String json : incompleteCases) {
            writeText(file, json);
            assertNull(cacheStore.readNotices());
        }
    }

    @Test
    public void readNotices_whenOptionalFieldsOmitted_readsSuccessfully() throws Exception {
        String json = "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{"
                + "\"id\":10,\"name\":\"과목\",\"fetchedAt\":1000,\"notices\":[{"
                + "\"id\":101,\"title\":\"공지\",\"messageHtml\":\"본문\",\"hasAttachment\":false"
                + "}]}]}";
        writeText(new File(cacheFolder, "notices.json"), json);

        LmsModels.NoticeData loaded = cacheStore.readNotices();
        assertNotNull(loaded);
        LmsModels.NoticeCourse course = loaded.findCourse(10L);
        assertNull(course.term().id());
        assertNull(course.term().startAt());
        LmsModels.Notice notice = course.notices().get(0);
        assertNull(notice.postedAt());
        assertNull(notice.htmlUrl());
    }

    @Test
    public void saveNotices_whenTargetCannotBeReplaced_returnsFalseAndDeletesTempFile()
            throws Exception {
        File blockingDir = new File(cacheFolder, "notices.json");
        assertTrue(blockingDir.mkdirs());
        writeText(new File(blockingDir, "keep"), "x");

        LmsModels.NoticeData data = new LmsModels.NoticeData(1000L, Collections.emptyList());

        assertFalse(cacheStore.saveNotices(data));
        assertFalse(new File(cacheFolder, "notices.json.tmp").exists());
    }

    @Test
    public void deleteOtherFiles_removesNoticesAndPreservesTokenFiles() throws Exception {
        File tokenFile = new File(cacheFolder, "token.bin");
        File tokenTemp = new File(cacheFolder, "token.bin.tmp");
        writeText(tokenFile, "encrypted");
        writeText(tokenTemp, "encrypted-tmp");
        assertTrue(cacheStore.saveNotices(new LmsModels.NoticeData(1000L, Collections.emptyList())));

        assertTrue(cacheStore.hasOtherFiles());
        assertTrue(cacheStore.deleteOtherFiles());

        assertNull(cacheStore.readNotices());
        assertFalse(cacheStore.hasOtherFiles());
        assertTrue(tokenFile.exists());
        assertTrue(tokenTemp.exists());
    }

    @Test
    public void loadCachedNotices_returnsSavedDataRegardlessOfConnectionStatus() {
        LmsModels.NoticeCourse unreceived = new LmsModels.NoticeCourse(
                10L, "보관 과목", LmsModels.Term.UNKNOWN, LmsModels.NEVER,
                Collections.emptyList());
        LmsModels.NoticeData saved = new LmsModels.NoticeData(
                5000L, Collections.singletonList(unreceived));
        assertTrue(cacheStore.saveNotices(saved));

        FakeTokenStore tokenStore = new FakeTokenStore();
        LmsRepository repository = new LmsRepository(
                HttpUrl.parse("http://localhost/"), tokenStore, cacheStore, DIRECT, DIRECT,
                () -> 6000L);

        tokenStore.setState(LmsTokenStore.State.NONE);
        assertEquals(5000L, loadCachedSync(repository).fetchedAt());

        tokenStore.setState(LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(1001L, true)));
        assertEquals(5000L, loadCachedSync(repository).fetchedAt());

        tokenStore.setState(LmsTokenStore.State.TEMPORARY);
        assertEquals(5000L, loadCachedSync(repository).fetchedAt());
    }

    @Test
    public void visibleNotices_hidesReceivedPastTermAndKeepsCurrentUnknownFutureAndNeverReceived()
            throws Exception {
        long springStart = LmsTime.parse("2026-03-01T00:00:00Z");
        long fallStart = LmsTime.parse("2026-09-01T00:00:00Z");
        long nextStart = LmsTime.parse("2027-03-01T00:00:00Z");
        long now = LmsTime.parse("2026-10-15T00:00:00Z");

        LmsModels.Term pastTerm = new LmsModels.Term(1L, "2026-1", springStart, null);
        LmsModels.Term currentTerm = new LmsModels.Term(2L, "2026-2", fallStart, null);
        LmsModels.Term futureTerm = new LmsModels.Term(3L, "2027-1", nextStart, null);

        LmsModels.Notice sampleNotice = new LmsModels.Notice(1L, "공지", now, "", false, null);
        LmsModels.NoticeCourse pastReceived = new LmsModels.NoticeCourse(
                10L, "지난학기 받은 과목", pastTerm, now, Collections.singletonList(sampleNotice));
        LmsModels.NoticeCourse pastNeverReceived = new LmsModels.NoticeCourse(
                11L, "지난학기 못 받은 과목", pastTerm, LmsModels.NEVER, Collections.emptyList());
        LmsModels.NoticeCourse currentReceived = new LmsModels.NoticeCourse(
                20L, "이번학기 과목", currentTerm, now, Collections.singletonList(sampleNotice));
        LmsModels.NoticeCourse unknownTerm = new LmsModels.NoticeCourse(
                30L, "학기 모름 과목", LmsModels.Term.UNKNOWN, now,
                Collections.singletonList(sampleNotice));
        LmsModels.NoticeCourse futureCourse = new LmsModels.NoticeCourse(
                40L, "다음학기 과목", futureTerm, now, Collections.singletonList(sampleNotice));

        LmsModels.NoticeData data = new LmsModels.NoticeData(now, Arrays.asList(
                pastReceived, pastNeverReceived, currentReceived, unknownTerm, futureCourse));

        LmsModels.NoticeData visible = CurrentTermFilter.visibleNotices(data, now);

        assertEquals(now, visible.fetchedAt());
        assertNull(visible.findCourse(10L));
        assertNotNull(visible.findCourse(11L));
        assertNotNull(visible.findCourse(20L));
        assertNotNull(visible.findCourse(30L));
        assertNotNull(visible.findCourse(40L));
    }

    @Test
    public void visibleNotices_duringVacationOrWhenNoTermStarted_keepsLatestOrAllCourses()
            throws Exception {
        long springStart = LmsTime.parse("2026-03-01T00:00:00Z");
        long fallStart = LmsTime.parse("2026-09-01T00:00:00Z");
        long fallEnd = LmsTime.parse("2026-12-20T00:00:00Z");
        long vacation = LmsTime.parse("2027-01-15T00:00:00Z");

        LmsModels.Term pastTerm = new LmsModels.Term(1L, "2026-1", springStart, null);
        LmsModels.Term latestEndedTerm = new LmsModels.Term(2L, "2026-2", fallStart, fallEnd);

        LmsModels.NoticeCourse springCourse = new LmsModels.NoticeCourse(
                10L, "봄학기", pastTerm, vacation, Collections.emptyList());
        LmsModels.NoticeCourse fallCourse = new LmsModels.NoticeCourse(
                20L, "가을학기", latestEndedTerm, vacation, Collections.emptyList());

        LmsModels.NoticeData vacationVisible = CurrentTermFilter.visibleNotices(
                new LmsModels.NoticeData(vacation, Arrays.asList(springCourse, fallCourse)),
                vacation);
        assertNull(vacationVisible.findCourse(10L));
        assertNotNull(vacationVisible.findCourse(20L));

        long beforeAll = LmsTime.parse("2026-02-01T00:00:00Z");
        LmsModels.NoticeData noneStarted = CurrentTermFilter.visibleNotices(
                new LmsModels.NoticeData(beforeAll, Arrays.asList(springCourse, fallCourse)),
                beforeAll);
        assertEquals(2, noneStarted.courses().size());
    }

    private static LmsModels.NoticeData loadCachedSync(LmsRepository repository) {
        AtomicReference<LmsModels.NoticeData> result = new AtomicReference<>();
        repository.loadCachedNotices(result::set);
        return result.get();
    }

    private static void writeText(File file, String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static final class FakeTokenStore implements LmsRepository.TokenStore {
        private LmsTokenStore.State state = LmsTokenStore.State.NONE;

        void setState(LmsTokenStore.State state) {
            this.state = state;
        }

        @Override
        public void save(String token) {
            state = LmsTokenStore.State.OK;
        }

        @Override
        public String token() throws IOException {
            throw new IOException("unused");
        }

        @Override
        public LmsTokenStore.State state() {
            return state;
        }

        @Override
        public boolean clear() {
            state = LmsTokenStore.State.NONE;
            return true;
        }
    }
}
