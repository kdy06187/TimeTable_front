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

public class LmsAssignmentCacheTest {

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
    public void saveAndReadAssignments_roundTripsCoursesAssignmentsAndNullableFields() {
        LmsModels.Assignment full = new LmsModels.Assignment(
                101L,
                "과제 1",
                1798124399000L,
                "https://fake.lms.example/courses/10/assignments/101",
                Arrays.asList("online_upload", "online_text_entry"),
                new LmsModels.Submission("graded", 1798038000000L, true, false));
        LmsModels.Assignment minimal = new LmsModels.Assignment(
                102L,
                "과제 2",
                null,
                null,
                Collections.emptyList(),
                LmsModels.Submission.NONE);
        LmsModels.Course received = new LmsModels.Course(
                10L, "자료구조", 1798000100000L, Arrays.asList(full, minimal));
        LmsModels.Course unreceived = LmsModels.Course.neverReceived(20L, "미수신 과목");
        LmsModels.AssignmentData original = new LmsModels.AssignmentData(
                1798000200000L, Arrays.asList(received, unreceived));

        assertTrue(cacheStore.saveAssignments(original));
        assertFalse(new File(cacheFolder, "assignments.json.tmp").exists());

        LmsModels.AssignmentData loaded = cacheStore.readAssignments();
        assertNotNull(loaded);
        assertEquals(1798000200000L, loaded.fetchedAt());
        assertEquals(2, loaded.courses().size());
        assertTrue(loaded.hasReceived());
        assertEquals(1798000100000L, loaded.oldestFetchedAt());
        assertEquals(Collections.singletonList("미수신 과목"), loaded.neverReceivedNames());

        LmsModels.Course loadedCourse10 = loaded.findCourse(10L);
        assertNotNull(loadedCourse10);
        assertEquals("자료구조", loadedCourse10.name());
        assertEquals(1798000100000L, loadedCourse10.fetchedAt());
        assertTrue(loadedCourse10.isReceived());
        assertEquals(2, loadedCourse10.assignments().size());

        LmsModels.Assignment loadedFull = loadedCourse10.assignments().get(0);
        assertEquals(101L, loadedFull.id());
        assertEquals("과제 1", loadedFull.name());
        assertEquals(Long.valueOf(1798124399000L), loadedFull.dueAt());
        assertEquals("https://fake.lms.example/courses/10/assignments/101", loadedFull.htmlUrl());
        assertEquals(Arrays.asList("online_upload", "online_text_entry"), loadedFull.submissionTypes());
        assertEquals("graded", loadedFull.submission().workflowState());
        assertEquals(Long.valueOf(1798038000000L), loadedFull.submission().submittedAt());
        assertTrue(loadedFull.submission().late());
        assertFalse(loadedFull.submission().excused());

        LmsModels.Assignment loadedMinimal = loadedCourse10.assignments().get(1);
        assertEquals(102L, loadedMinimal.id());
        assertEquals("과제 2", loadedMinimal.name());
        assertNull(loadedMinimal.dueAt());
        assertNull(loadedMinimal.htmlUrl());
        assertTrue(loadedMinimal.submissionTypes().isEmpty());
        assertNull(loadedMinimal.submission().workflowState());
        assertNull(loadedMinimal.submission().submittedAt());
        assertFalse(loadedMinimal.submission().late());
        assertFalse(loadedMinimal.submission().excused());

        LmsModels.Course loadedCourse20 = loaded.findCourse(20L);
        assertNotNull(loadedCourse20);
        assertEquals("미수신 과목", loadedCourse20.name());
        assertEquals(LmsModels.NEVER, loadedCourse20.fetchedAt());
        assertFalse(loadedCourse20.isReceived());
        assertTrue(loadedCourse20.assignments().isEmpty());
    }

    @Test
    public void saveAndReadAssignments_roundTripsEmptyCourseListAndOverwritesPreviousFile() {
        LmsModels.AssignmentData first = new LmsModels.AssignmentData(
                1000L, Collections.singletonList(LmsModels.Course.neverReceived(10L, "과목")));
        assertTrue(cacheStore.saveAssignments(first));

        LmsModels.AssignmentData empty = new LmsModels.AssignmentData(2000L, Collections.emptyList());
        assertTrue(cacheStore.saveAssignments(empty));
        assertFalse(new File(cacheFolder, "assignments.json.tmp").exists());

        LmsModels.AssignmentData loaded = cacheStore.readAssignments();
        assertNotNull(loaded);
        assertEquals(2000L, loaded.fetchedAt());
        assertTrue(loaded.courses().isEmpty());
        assertTrue(loaded.hasReceived());
        assertEquals(2000L, loaded.oldestFetchedAt());
    }

    @Test
    public void readAssignments_whenFileMissing_returnsNull() {
        assertNull(cacheStore.readAssignments());
    }

    @Test
    public void readAssignments_whenFileIsBrokenJsonOrEmpty_returnsNull() throws Exception {
        String[] brokenContents = new String[]{"", "   ", "{broken", "null", "[]", "123"};
        File file = new File(cacheFolder, "assignments.json");

        for (String content : brokenContents) {
            writeText(file, content);
            assertNull(cacheStore.readAssignments());
        }
    }

    @Test
    public void readAssignments_whenVersionDiffersOrIsMissing_returnsNull() throws Exception {
        String[] wrongVersions = new String[]{
                "{\"version\":3,\"fetchedAt\":1000,\"courses\":[]}",
                "{\"version\":1,\"fetchedAt\":1000,\"courses\":[]}",
                "{\"version\":0,\"fetchedAt\":1000,\"courses\":[]}",
                "{\"version\":-1,\"fetchedAt\":1000,\"courses\":[]}",
                "{\"fetchedAt\":1000,\"courses\":[]}"
        };
        File file = new File(cacheFolder, "assignments.json");

        for (String json : wrongVersions) {
            writeText(file, json);
            assertNull(cacheStore.readAssignments());
        }
    }

    @Test
    public void readAssignments_whenRequiredFieldsMissingOrContainNull_returnsNull() throws Exception {
        String[] incompleteCases = new String[]{
                "{\"version\":2,\"courses\":[]}",
                "{\"version\":2,\"fetchedAt\":1000}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[null]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"name\":\"과목\",\"fetchedAt\":1000,\"assignments\":[]}]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"fetchedAt\":1000,\"assignments\":[]}]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"assignments\":[]}]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000}]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"assignments\":[null]}]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"assignments\":[{\"name\":\"과제\",\"submissionTypes\":[],\"late\":false,\"excused\":false}]}]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"assignments\":[{\"id\":1,\"submissionTypes\":[],\"late\":false,\"excused\":false}]}]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"assignments\":[{\"id\":1,\"name\":\"과제\",\"late\":false,\"excused\":false}]}]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"assignments\":[{\"id\":1,\"name\":\"과제\",\"submissionTypes\":[null],\"late\":false,\"excused\":false}]}]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"assignments\":[{\"id\":1,\"name\":\"과제\",\"submissionTypes\":[],\"excused\":false}]}]}",
                "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{\"id\":1,\"name\":\"과목\",\"fetchedAt\":1000,\"assignments\":[{\"id\":1,\"name\":\"과제\",\"submissionTypes\":[],\"late\":false}]}]}"
        };
        File file = new File(cacheFolder, "assignments.json");

        for (String json : incompleteCases) {
            writeText(file, json);
            assertNull(cacheStore.readAssignments());
        }
    }

    @Test
    public void readAssignments_whenOptionalFieldsOmitted_readsSuccessfully() throws Exception {
        String json = "{\"version\":2,\"fetchedAt\":1000,\"courses\":[{"
                + "\"id\":10,\"name\":\"과목\",\"fetchedAt\":1000,\"assignments\":[{"
                + "\"id\":101,\"name\":\"과제\",\"submissionTypes\":[],\"late\":false,\"excused\":false"
                + "}]}]}";
        writeText(new File(cacheFolder, "assignments.json"), json);

        LmsModels.AssignmentData loaded = cacheStore.readAssignments();
        assertNotNull(loaded);
        LmsModels.Assignment assignment = loaded.findCourse(10L).assignments().get(0);
        assertNull(assignment.dueAt());
        assertNull(assignment.htmlUrl());
        assertNull(assignment.submission().workflowState());
        assertNull(assignment.submission().submittedAt());
    }

    @Test
    public void saveAssignments_whenTargetCannotBeReplaced_returnsFalseAndDeletesTempFile() throws Exception {
        File blockingDir = new File(cacheFolder, "assignments.json");
        assertTrue(blockingDir.mkdirs());
        writeText(new File(blockingDir, "keep"), "x");

        LmsModels.AssignmentData data = new LmsModels.AssignmentData(1000L, Collections.emptyList());

        assertFalse(cacheStore.saveAssignments(data));
        assertFalse(new File(cacheFolder, "assignments.json.tmp").exists());
    }

    @Test
    public void deleteOtherFiles_removesAssignmentsAndPreservesTokenFiles() throws Exception {
        File tokenFile = new File(cacheFolder, "token.bin");
        File tokenTemp = new File(cacheFolder, "token.bin.tmp");
        writeText(tokenFile, "encrypted");
        writeText(tokenTemp, "encrypted-tmp");
        assertTrue(cacheStore.saveAssignments(new LmsModels.AssignmentData(1000L, Collections.emptyList())));

        assertTrue(cacheStore.hasOtherFiles());
        assertTrue(cacheStore.deleteOtherFiles());

        assertNull(cacheStore.readAssignments());
        assertFalse(cacheStore.hasOtherFiles());
        assertTrue(tokenFile.exists());
        assertTrue(tokenTemp.exists());
    }

    @Test
    public void loadCachedAssignments_returnsSavedDataRegardlessOfConnectionStatus() {
        LmsModels.AssignmentData saved = new LmsModels.AssignmentData(
                5000L, Collections.singletonList(LmsModels.Course.neverReceived(10L, "보관 과목")));
        assertTrue(cacheStore.saveAssignments(saved));

        FakeTokenStore tokenStore = new FakeTokenStore();
        LmsRepository repository = new LmsRepository(
                HttpUrl.parse("http://localhost/"), tokenStore, cacheStore, DIRECT, DIRECT, () -> 6000L);

        tokenStore.setState(LmsTokenStore.State.NONE);
        assertEquals(5000L, loadCachedSync(repository).fetchedAt());

        tokenStore.setState(LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(1001L, true)));
        assertEquals(5000L, loadCachedSync(repository).fetchedAt());

        tokenStore.setState(LmsTokenStore.State.TEMPORARY);
        assertEquals(5000L, loadCachedSync(repository).fetchedAt());
    }

    private static LmsModels.AssignmentData loadCachedSync(LmsRepository repository) {
        AtomicReference<LmsModels.AssignmentData> result = new AtomicReference<>();
        repository.loadCachedAssignments(result::set);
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
