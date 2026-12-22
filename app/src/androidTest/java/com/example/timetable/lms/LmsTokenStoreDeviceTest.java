package com.example.timetable.lms;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestName;
import org.junit.runner.RunWith;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

import javax.crypto.SecretKey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class LmsTokenStoreDeviceTest {

    private static final String TEST_TOKEN_PATH = "lms-test/token.bin";
    private static final String TEST_KEY_ALIAS = "lms_token_key_test";
    private static final String RESTART_TOKEN = "fake-restart-token-123";

    @Rule
    public TestName testName = new TestName();

    @Before
    public void setUp() {
        if (!"step2_readAfterRestart".equals(testName.getMethodName())) {
            newTestStore().clear();
        }
    }

    @After
    public void tearDown() {
        if (!"step1_saveForRestart".equals(testName.getMethodName())) {
            newTestStore().clear();
        }
    }

    @Test
    public void saveAndReadWithNewInstance_returnsSavedToken() throws Exception {
        LmsTokenStore writer = newTestStore();
        writer.save("fake-device-token-123");

        LmsTokenStore reader = newTestStore();
        LmsTokenStore.ReadResult result = reader.read();

        assertEquals(LmsTokenStore.State.OK, result.state());
        assertEquals("fake-device-token-123", result.token());
    }

    @Test
    public void saveOverExistingFile_replacesWithNewToken() throws Exception {
        LmsTokenStore store = newTestStore();
        store.save("fake-old-token-111");
        store.save("fake-new-token-222");

        LmsTokenStore.ReadResult result = newTestStore().read();

        assertEquals(LmsTokenStore.State.OK, result.state());
        assertEquals("fake-new-token-222", result.token());
    }

    @Test
    public void deleteKeyOnly_readReturnsLostDeletesFileAndCanSaveAgain() throws Exception {
        LmsTokenStore store = newTestStore();
        store.save("fake-device-token-123");

        newTestKeySource().delete();

        LmsTokenStore.ReadResult lost = store.read();
        assertEquals(LmsTokenStore.State.LOST, lost.state());
        assertNull(lost.token());
        assertFalse(testTokenFile().exists());

        store.save("fake-recovered-token-456");
        LmsTokenStore.ReadResult ok = newTestStore().read();
        assertEquals(LmsTokenStore.State.OK, ok.state());
        assertEquals("fake-recovered-token-456", ok.token());
    }

    @Test
    public void tamperedCiphertext_readReturnsLostAndDeletesFileAndKey() throws Exception {
        LmsTokenStore store = newTestStore();
        store.save("fake-device-token-123");

        File file = testTokenFile();
        byte[] raw = readBytes(file);
        raw[raw.length - 1] ^= 0x01;
        writeBytes(file, raw);

        LmsTokenStore.ReadResult result = store.read();
        assertEquals(LmsTokenStore.State.LOST, result.state());
        assertNull(result.token());
        assertFalse(file.exists());
        assertNull(newTestKeySource().find());
    }

    @Test
    public void clear_removesFileAndKeyAndReadReturnsNone() throws Exception {
        LmsTokenStore store = newTestStore();
        store.save("fake-device-token-123");

        assertTrue(store.clear());
        assertFalse(testTokenFile().exists());
        assertNull(newTestKeySource().find());

        LmsTokenStore.ReadResult result = store.read();
        assertEquals(LmsTokenStore.State.NONE, result.state());
        assertNull(result.token());
    }

    @Test
    public void androidKeySource_keyEncodedBytesAreNull() throws Exception {
        LmsTokenStore store = newTestStore();
        store.save("fake-device-token-123");

        SecretKey key = newTestKeySource().find();
        assertNotNull(key);
        assertNull(key.getEncoded());
    }

    @Test
    public void step1_saveForRestart() throws Exception {
        LmsTokenStore store = newTestStore();
        store.save(RESTART_TOKEN);
        assertTrue(testTokenFile().exists());
    }

    @Test
    public void step2_readAfterRestart() {
        Assume.assumeTrue("재시작 전 저장 파일이 없습니다", testTokenFile().exists());

        LmsTokenStore store = newTestStore();
        LmsTokenStore.ReadResult result = store.read();

        assertEquals(LmsTokenStore.State.OK, result.state());
        assertEquals(RESTART_TOKEN, result.token());
        assertTrue(store.clear());
    }

    private File testTokenFile() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        return new File(context.getNoBackupFilesDir(), TEST_TOKEN_PATH);
    }

    private LmsTokenStore.AndroidKeySource newTestKeySource() {
        return new LmsTokenStore.AndroidKeySource(TEST_KEY_ALIAS);
    }

    private LmsTokenStore newTestStore() {
        return new LmsTokenStore(testTokenFile(), newTestKeySource());
    }

    private static byte[] readBytes(File file) throws IOException {
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            byte[] bytes = new byte[(int) file.length()];
            in.readFully(bytes);
            return bytes;
        }
    }

    private static void writeBytes(File file, byte[] bytes) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
    }
}
