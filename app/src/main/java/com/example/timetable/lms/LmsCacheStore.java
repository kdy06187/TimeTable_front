package com.example.timetable.lms;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * LMS 폴더에서 토큰을 뺀 나머지 파일을 다룬다. 토큰 파일은 LmsTokenStore만 읽고 지운다.
 * 스스로 잠그지 않으므로 한 스레드에서만 부른다.
 */
public final class LmsCacheStore {

    public enum SettingsState {
        MISSING,
        /** 파일은 있지만 읽을 수 없음. 누구의 자료인지 알 수 없다. */
        BROKEN,
        OK
    }

    private static final int SETTINGS_VERSION = 1;
    private static final int ASSIGNMENTS_VERSION = 2;
    private static final String TOKEN_FILE = "token.bin";
    private static final String TOKEN_TEMP_FILE = "token.bin.tmp";

    private final File folder;
    private final File settingsFile;
    private final File assignmentsFile;
    private final File noticesFile;
    private final File modulesFile;
    private final Gson gson = new Gson();

    public LmsCacheStore(File folder) {
        this.folder = folder;
        this.settingsFile = new File(folder, "settings.json");
        this.assignmentsFile = new File(folder, "assignments.json");
        this.noticesFile = new File(folder, "notices.json");
        this.modulesFile = new File(folder, "modules.json");
    }

    public SettingsResult readSettings() {
        if (!settingsFile.exists()) return new SettingsResult(SettingsState.MISSING, null);

        try {
            SettingsJson json = gson.fromJson(readText(settingsFile), SettingsJson.class);
            if (json == null || !json.isComplete()) {
                return new SettingsResult(SettingsState.BROKEN, null);
            }
            Settings settings = new Settings(json.userId, json.tokenRejected);
            return new SettingsResult(SettingsState.OK, settings);
        } catch (IOException | JsonParseException e) {
            return new SettingsResult(SettingsState.BROKEN, null);
        }
    }

    /** 저장하지 못하면 false. */
    public boolean saveSettings(Settings settings) {
        SettingsJson json = new SettingsJson();
        json.version = SETTINGS_VERSION;
        json.userId = settings.userId();
        json.tokenRejected = settings.tokenRejected();

        return saveJson(settingsFile, json);
    }

    /** 저장된 것이 없거나 읽을 수 없으면 null. */
    public LmsModels.AssignmentData readAssignments() {
        if (!assignmentsFile.exists()) return null;

        try {
            AssignmentsJson json =
                    gson.fromJson(readText(assignmentsFile), AssignmentsJson.class);
            return json == null || !json.isComplete() ? null : json.toData();
        } catch (IOException | JsonParseException e) {
            return null;
        }
    }

    /** 저장하지 못하면 false. */
    public boolean saveAssignments(LmsModels.AssignmentData data) {
        return saveJson(assignmentsFile, AssignmentsJson.of(data));
    }

    /** 저장된 것이 없거나 읽을 수 없으면 null. */
    public LmsModels.NoticeData readNotices() {
        if (!noticesFile.exists()) return null;

        try {
            NoticesJson json = gson.fromJson(readText(noticesFile), NoticesJson.class);
            return json == null || !json.isComplete() ? null : json.toData();
        } catch (IOException | JsonParseException e) {
            return null;
        }
    }

    /** 저장하지 못하면 false. */
    public boolean saveNotices(LmsModels.NoticeData data) {
        return saveJson(noticesFile, NoticesJson.of(data));
    }

    /** 저장된 것이 없거나 읽을 수 없으면 null. */
    public LmsModels.CourseModules readModules(long courseId) {
        for (LmsModels.CourseModules course : readAllModules()) {
            if (course.courseId() == courseId) return course;
        }
        return null;
    }

    /** 다른 과목의 목록은 그대로 둔다. 저장하지 못하면 false. */
    public boolean saveModules(LmsModels.CourseModules modules) {
        List<LmsModels.CourseModules> courses = new ArrayList<>();
        for (LmsModels.CourseModules course : readAllModules()) {
            if (course.courseId() != modules.courseId()) courses.add(course);
        }
        courses.add(modules);
        return saveJson(modulesFile, ModulesJson.of(courses));
    }

    private List<LmsModels.CourseModules> readAllModules() {
        if (!modulesFile.exists()) return Collections.emptyList();

        try {
            ModulesJson json = gson.fromJson(readText(modulesFile), ModulesJson.class);
            return json == null || !json.isComplete()
                    ? Collections.emptyList() : json.toCourses();
        } catch (IOException | JsonParseException e) {
            return Collections.emptyList();
        }
    }

    private boolean saveJson(File target, Object json) {
        File tempFile = new File(target.getPath() + ".tmp");
        try {
            writeText(tempFile, gson.toJson(json));
        } catch (IOException e) {
            tempFile.delete();
            return false;
        }
        boolean replaced = replaceFile(tempFile, target);
        if (!replaced) tempFile.delete();
        return replaced;
    }

    /** 토큰 파일 말고 남은 것이 있는지. 폴더를 읽지 못하면 있다고 본다. */
    public boolean hasOtherFiles() {
        if (!folder.exists()) return false;
        File[] files = folder.listFiles();
        if (files == null) return true;

        for (File file : files) {
            if (!isTokenFile(file)) return true;
        }
        return false;
    }

    /** 토큰 파일만 빼고 모두 지운다. 하나라도 남으면 false이고, 중간에 실패해도 끝까지 지운다. */
    public boolean deleteOtherFiles() {
        if (!folder.exists()) return true;
        File[] files = folder.listFiles();
        if (files == null) return false;

        boolean allGone = true;
        for (File file : files) {
            if (!isTokenFile(file) && !deleteTree(file)) allGone = false;
        }
        return allGone;
    }

    private static boolean isTokenFile(File file) {
        String name = file.getName();
        return name.equals(TOKEN_FILE) || name.equals(TOKEN_TEMP_FILE);
    }

    private static boolean deleteTree(File target) {
        File[] children = target.listFiles(); // 폴더가 아니면 null
        if (children != null) {
            for (File child : children) {
                deleteTree(child);
            }
        }
        // 안에 남은 것이 있으면 폴더도 지워지지 않으므로 이 결과만 보면 된다.
        return target.delete() || !target.exists();
    }

    // 덮어쓰기가 안 되는 곳에서는 원본을 지우고 다시 한다.
    // 그 사이에 꺼지면 파일이 없는 것이 되고, 다시 연결하거나 다시 받으면 된다.
    private static boolean replaceFile(File source, File target) {
        if (source.renameTo(target)) return true;
        return target.delete() && source.renameTo(target);
    }

    private static String readText(File file) throws IOException {
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            byte[] content = new byte[(int) file.length()];
            in.readFully(content);
            return new String(content, StandardCharsets.UTF_8);
        }
    }

    private void writeText(File file, String text) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("폴더를 만들지 못했습니다");
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            // 디스크까지 내린 뒤에 이름을 바꿔야 도중에 꺼져도 반쪽 파일이 남지 않는다.
            out.getFD().sync();
        }
    }

    public static final class Settings {
        private final long userId;
        private final boolean tokenRejected;

        public Settings(long userId, boolean tokenRejected) {
            this.userId = userId;
            this.tokenRejected = tokenRejected;
        }

        public long userId() {
            return userId;
        }

        /** true이면 저장된 토큰을 믿지 않고 다시 연결해야 한다. */
        public boolean tokenRejected() {
            return tokenRejected;
        }
    }

    public static final class SettingsResult {
        private final SettingsState state;
        private final Settings settings;

        private SettingsResult(SettingsState state, Settings settings) {
            this.state = state;
            this.settings = settings;
        }

        public SettingsState state() {
            return state;
        }

        /** OK가 아니면 null. */
        public Settings settings() {
            return settings;
        }
    }

    // 빠진 값을 0이나 false로 착각하지 않도록 null이 될 수 있는 타입으로 읽는다.
    private static final class SettingsJson {
        Integer version;
        Long userId;
        Boolean tokenRejected;

        boolean isComplete() {
            return version != null && version == SETTINGS_VERSION
                    && userId != null && tokenRejected != null;
        }
    }

    private static final class AssignmentsJson {
        Integer version;
        Long fetchedAt;
        List<CourseJson> courses;

        static AssignmentsJson of(LmsModels.AssignmentData data) {
            AssignmentsJson json = new AssignmentsJson();
            json.version = ASSIGNMENTS_VERSION;
            json.fetchedAt = data.fetchedAt();
            json.courses = new ArrayList<>();
            for (LmsModels.Course course : data.courses()) {
                json.courses.add(CourseJson.of(course));
            }
            return json;
        }

        boolean isComplete() {
            if (version == null || version != ASSIGNMENTS_VERSION
                    || fetchedAt == null || courses == null) {
                return false;
            }
            for (CourseJson course : courses) {
                if (course == null || !course.isComplete()) return false;
            }
            return true;
        }

        LmsModels.AssignmentData toData() {
            List<LmsModels.Course> result = new ArrayList<>();
            for (CourseJson course : courses) {
                result.add(course.toCourse());
            }
            return new LmsModels.AssignmentData(fetchedAt, result);
        }
    }

    private static final class CourseJson {
        Long id;
        String name;
        // 학기는 모를 수 있는 값이라 빠져도 깨진 파일로 보지 않는다.
        TermJson term;
        Long fetchedAt;
        List<AssignmentJson> assignments;

        static CourseJson of(LmsModels.Course course) {
            CourseJson json = new CourseJson();
            json.id = course.id();
            json.name = course.name();
            json.term = TermJson.of(course.term());
            json.fetchedAt = course.fetchedAt();
            json.assignments = new ArrayList<>();
            for (LmsModels.Assignment assignment : course.assignments()) {
                json.assignments.add(AssignmentJson.of(assignment));
            }
            return json;
        }

        boolean isComplete() {
            if (id == null || name == null || fetchedAt == null || assignments == null) {
                return false;
            }
            for (AssignmentJson assignment : assignments) {
                if (assignment == null || !assignment.isComplete()) return false;
            }
            return true;
        }

        LmsModels.Course toCourse() {
            List<LmsModels.Assignment> result = new ArrayList<>();
            for (AssignmentJson assignment : assignments) {
                result.add(assignment.toAssignment());
            }
            LmsModels.Term knownTerm = term == null ? LmsModels.Term.UNKNOWN : term.toTerm();
            return new LmsModels.Course(id, name, fetchedAt, result).withTerm(knownTerm);
        }
    }

    static final class TermJson {
        Long id;
        String name;
        Long startAt;
        Long endAt;

        static TermJson of(LmsModels.Term term) {
            TermJson json = new TermJson();
            json.id = term.id();
            json.name = term.name();
            json.startAt = term.startAt();
            json.endAt = term.endAt();
            return json;
        }

        LmsModels.Term toTerm() {
            return new LmsModels.Term(id, name, startAt, endAt);
        }
    }

    private static final class AssignmentJson {
        Long id;
        String name;
        List<String> submissionTypes;
        Boolean late;
        Boolean excused;
        // 아래 다섯은 원래 없을 수 있는 값이라 빠져도 깨진 파일로 보지 않는다.
        Long dueAt;
        String htmlUrl;
        String workflowState;
        Long submittedAt;
        /** 예전 앱이 저장한 파일에는 없다. */
        String descriptionHtml;

        static AssignmentJson of(LmsModels.Assignment assignment) {
            AssignmentJson json = new AssignmentJson();
            json.id = assignment.id();
            json.name = assignment.name();
            json.submissionTypes = assignment.submissionTypes();
            json.dueAt = assignment.dueAt();
            json.htmlUrl = assignment.htmlUrl();
            LmsModels.Submission submission = assignment.submission();
            json.workflowState = submission.workflowState();
            json.submittedAt = submission.submittedAt();
            json.late = submission.late();
            json.excused = submission.excused();
            json.descriptionHtml = assignment.descriptionHtml();
            return json;
        }

        boolean isComplete() {
            return id != null && name != null && late != null && excused != null
                    && submissionTypes != null && !submissionTypes.contains(null);
        }

        LmsModels.Assignment toAssignment() {
            LmsModels.Submission submission =
                    new LmsModels.Submission(workflowState, submittedAt, late, excused);
            return new LmsModels.Assignment(id, name, dueAt, htmlUrl, submissionTypes, submission,
                    descriptionHtml);
        }
    }
}
