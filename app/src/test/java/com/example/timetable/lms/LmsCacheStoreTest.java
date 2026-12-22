package com.example.timetable.lms;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LmsCacheStoreTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void readSettings_returnsMissingWhenFileDoesNotExist() throws Exception {
        LmsCacheStore store = new LmsCacheStore(tempFolder.newFolder("lms"));

        LmsCacheStore.SettingsResult result = store.readSettings();

        assertEquals(LmsCacheStore.SettingsState.MISSING, result.state());
        assertNull(result.settings());
    }

    @Test
    public void readSettings_returnsBrokenWhenFileIsEmpty() throws Exception {
        File folder = tempFolder.newFolder("lms");
        writeText(new File(folder, "settings.json"), "");
        LmsCacheStore store = new LmsCacheStore(folder);

        LmsCacheStore.SettingsResult result = store.readSettings();

        assertEquals(LmsCacheStore.SettingsState.BROKEN, result.state());
        assertNull(result.settings());
    }

    @Test
    public void readSettings_returnsBrokenWhenJsonIsTruncated() throws Exception {
        File folder = tempFolder.newFolder("lms");
        writeText(new File(folder, "settings.json"), "{\"version\":1,\"userId\":123");
        LmsCacheStore store = new LmsCacheStore(folder);

        LmsCacheStore.SettingsResult result = store.readSettings();

        assertEquals(LmsCacheStore.SettingsState.BROKEN, result.state());
        assertNull(result.settings());
    }

    @Test
    public void readSettings_returnsBrokenWhenRequiredFieldsAreMissing() throws Exception {
        File folder = tempFolder.newFolder("lms");
        File settingsFile = new File(folder, "settings.json");
        LmsCacheStore store = new LmsCacheStore(folder);

        String[] missingFieldPayloads = new String[]{
                "{\"userId\":10,\"tokenRejected\":false}",
                "{\"version\":1,\"tokenRejected\":false}",
                "{\"version\":1,\"userId\":10}",
                "{}"
        };
        for (String payload : missingFieldPayloads) {
            writeText(settingsFile, payload);
            LmsCacheStore.SettingsResult result = store.readSettings();
            assertEquals(LmsCacheStore.SettingsState.BROKEN, result.state());
            assertNull(result.settings());
        }
    }

    @Test
    public void readSettings_returnsBrokenWhenVersionDiffers() throws Exception {
        File folder = tempFolder.newFolder("lms");
        File settingsFile = new File(folder, "settings.json");
        LmsCacheStore store = new LmsCacheStore(folder);

        writeText(settingsFile, "{\"version\":2,\"userId\":10,\"tokenRejected\":false}");
        assertEquals(LmsCacheStore.SettingsState.BROKEN, store.readSettings().state());

        writeText(settingsFile, "{\"version\":0,\"userId\":10,\"tokenRejected\":false}");
        assertEquals(LmsCacheStore.SettingsState.BROKEN, store.readSettings().state());
    }

    @Test
    public void saveAndReadSettings_returnsOkWithSavedValues() throws Exception {
        LmsCacheStore store = new LmsCacheStore(tempFolder.newFolder("lms"));

        assertTrue(store.saveSettings(new LmsCacheStore.Settings(12345L, false)));

        LmsCacheStore.SettingsResult result = store.readSettings();
        assertEquals(LmsCacheStore.SettingsState.OK, result.state());
        assertNotNull(result.settings());
        assertEquals(12345L, result.settings().userId());
        assertFalse(result.settings().tokenRejected());
    }

    @Test
    public void saveSettings_overwritesExistingSettingsWithoutLeavingTempFile() throws Exception {
        File folder = tempFolder.newFolder("lms");
        LmsCacheStore store = new LmsCacheStore(folder);

        assertTrue(store.saveSettings(new LmsCacheStore.Settings(100L, false)));
        assertTrue(store.saveSettings(new LmsCacheStore.Settings(200L, true)));

        LmsCacheStore.SettingsResult result = store.readSettings();
        assertEquals(LmsCacheStore.SettingsState.OK, result.state());
        assertNotNull(result.settings());
        assertEquals(200L, result.settings().userId());
        assertTrue(result.settings().tokenRejected());
        assertFalse(new File(folder, "settings.json.tmp").exists());
    }

    @Test
    public void tokenFiles_areNotCountedAsOtherFilesAndNotDeleted() throws Exception {
        File folder = tempFolder.newFolder("lms");
        File tokenFile = new File(folder, "token.bin");
        File tokenTempFile = new File(folder, "token.bin.tmp");
        writeText(tokenFile, "fake-encrypted");
        writeText(tokenTempFile, "fake-temp");
        LmsCacheStore store = new LmsCacheStore(folder);

        assertFalse(store.hasOtherFiles());
        assertTrue(store.deleteOtherFiles());
        assertTrue(tokenFile.exists());
        assertTrue(tokenTempFile.exists());
    }

    @Test
    public void deleteOtherFiles_deletesFilesAndNestedSubdirectoriesWhileKeepingTokenFiles() throws Exception {
        File folder = tempFolder.newFolder("lms");
        File tokenFile = new File(folder, "token.bin");
        File tokenTempFile = new File(folder, "token.bin.tmp");
        File dataFile = new File(folder, "assignments.json");
        File nestedDir = new File(folder, "courses/2026");
        File nestedFile = new File(nestedDir, "notices.json");

        assertTrue(nestedDir.mkdirs());
        writeText(tokenFile, "fake-encrypted");
        writeText(tokenTempFile, "fake-temp");
        writeText(dataFile, "[]");
        writeText(nestedFile, "[]");

        LmsCacheStore store = new LmsCacheStore(folder);
        assertTrue(store.saveSettings(new LmsCacheStore.Settings(7L, false)));
        assertTrue(store.hasOtherFiles());

        assertTrue(store.deleteOtherFiles());

        assertFalse(store.hasOtherFiles());
        assertFalse(new File(folder, "settings.json").exists());
        assertFalse(dataFile.exists());
        assertFalse(nestedFile.exists());
        assertFalse(new File(folder, "courses").exists());
        assertTrue(tokenFile.exists());
        assertTrue(tokenTempFile.exists());
    }

    @Test
    public void whenFolderDoesNotExist_operationsSucceedSafelyAndSaveCreatesFolder() throws Exception {
        File missingFolder = new File(tempFolder.getRoot(), "not-created-yet/lms");
        assertFalse(missingFolder.exists());
        LmsCacheStore store = new LmsCacheStore(missingFolder);

        assertEquals(LmsCacheStore.SettingsState.MISSING, store.readSettings().state());
        assertFalse(store.hasOtherFiles());
        assertTrue(store.deleteOtherFiles());

        assertTrue(store.saveSettings(new LmsCacheStore.Settings(99L, false)));
        assertTrue(missingFolder.isDirectory());
        LmsCacheStore.SettingsResult result = store.readSettings();
        assertEquals(LmsCacheStore.SettingsState.OK, result.state());
        assertNotNull(result.settings());
        assertEquals(99L, result.settings().userId());
        assertFalse(result.settings().tokenRejected());
    }

    private static void writeText(File file, String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }
}
