package com.example.timetable.lms;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.ProviderException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Queue;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class LmsTokenStoreTest {

    private static final String FAKE_TOKEN = "fake-token-123";

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void saveAndRead_roundTripsTokenWithoutPlaintextAndStartsWithVersion1() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/token.bin");
        FakeKeySource keys = new FakeKeySource();
        LmsTokenStore store = new LmsTokenStore(file, keys);

        store.save(FAKE_TOKEN);

        byte[] raw = readBytes(file);
        assertEquals((byte) 1, raw[0]);
        String asText = new String(raw, StandardCharsets.UTF_8);
        assertFalse(asText.contains(FAKE_TOKEN));
        assertFalse(asText.contains("fake-token"));

        LmsTokenStore.ReadResult result = store.read();
        assertEquals(LmsTokenStore.State.OK, result.state());
        assertEquals(FAKE_TOKEN, result.token());
        assertEquals(FAKE_TOKEN, store.token());
    }

    @Test
    public void save_producesDifferentCiphertextEachTime() throws Exception {
        FakeKeySource sharedKeys = new FakeKeySource();
        File file1 = new File(tempFolder.getRoot(), "lms/token1.bin");
        File file2 = new File(tempFolder.getRoot(), "lms/token2.bin");
        LmsTokenStore store1 = new LmsTokenStore(file1, sharedKeys);
        LmsTokenStore store2 = new LmsTokenStore(file2, sharedKeys);

        store1.save(FAKE_TOKEN);
        store2.save(FAKE_TOKEN);

        assertFalse(Arrays.equals(readBytes(file1), readBytes(file2)));
        assertEquals(FAKE_TOKEN, store1.read().token());
        assertEquals(FAKE_TOKEN, store2.read().token());
    }

    @Test
    public void read_returnsNoneWhenFileDoesNotExist() {
        File file = new File(tempFolder.getRoot(), "lms/missing.bin");
        LmsTokenStore store = new LmsTokenStore(file, new FakeKeySource());

        LmsTokenStore.ReadResult result = store.read();

        assertEquals(LmsTokenStore.State.NONE, result.state());
        assertNull(result.token());
    }

    @Test
    public void read_returnsLostAndDeletesFileAndKeyWhenKeyIsMissing() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/token.bin");
        FakeKeySource keys = new FakeKeySource();
        LmsTokenStore store = new LmsTokenStore(file, keys);
        store.save(FAKE_TOKEN);

        keys.dropKey();
        LmsTokenStore.ReadResult result = store.read();

        assertEquals(LmsTokenStore.State.LOST, result.state());
        assertNull(result.token());
        assertFalse(file.exists());
        assertFalse(keys.hasKey());
    }

    @Test
    public void read_returnsLostAndDeletesFileAndKeyWhenFileIsTooShort() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/token.bin");
        FakeKeySource keys = new FakeKeySource();
        LmsTokenStore store = new LmsTokenStore(file, keys);
        store.save(FAKE_TOKEN);

        writeBytes(file, new byte[]{1, 2, 3});
        LmsTokenStore.ReadResult result = store.read();

        assertEquals(LmsTokenStore.State.LOST, result.state());
        assertNull(result.token());
        assertFalse(file.exists());
        assertFalse(keys.hasKey());
    }

    @Test
    public void read_returnsLostAndDeletesFileAndKeyWhenVersionDiffers() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/token.bin");
        FakeKeySource keys = new FakeKeySource();
        LmsTokenStore store = new LmsTokenStore(file, keys);
        store.save(FAKE_TOKEN);

        byte[] raw = readBytes(file);
        raw[0] = 2;
        writeBytes(file, raw);
        LmsTokenStore.ReadResult result = store.read();

        assertEquals(LmsTokenStore.State.LOST, result.state());
        assertNull(result.token());
        assertFalse(file.exists());
        assertFalse(keys.hasKey());
    }

    @Test
    public void read_returnsLostAndDeletesFileAndKeyWhenCiphertextIsTampered() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/token.bin");
        FakeKeySource keys = new FakeKeySource();
        LmsTokenStore store = new LmsTokenStore(file, keys);
        store.save(FAKE_TOKEN);

        byte[] raw = readBytes(file);
        raw[raw.length - 1] ^= 0x01;
        writeBytes(file, raw);
        LmsTokenStore.ReadResult result = store.read();

        assertEquals(LmsTokenStore.State.LOST, result.state());
        assertNull(result.token());
        assertFalse(file.exists());
        assertFalse(keys.hasKey());
    }

    @Test
    public void read_recoversOnRetryAfterSingleTransientFailure() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/token.bin");
        FakeKeySource keys = new FakeKeySource();
        LmsTokenStore store = new LmsTokenStore(file, keys);
        store.save(FAKE_TOKEN);

        keys.failFindOnce(new ProviderException("transient keystore failure"));
        LmsTokenStore.ReadResult result = store.read();

        assertEquals(LmsTokenStore.State.OK, result.state());
        assertEquals(FAKE_TOKEN, result.token());
        assertTrue(file.exists());
    }

    @Test
    public void read_returnsTemporaryAndKeepsFileOnRepeatedProviderOrIoFailures() throws Exception {
        for (Exception failure : new Exception[]{
                new ProviderException("keystore unavailable"),
                new IOException("temporary io failure")
        }) {
            File file = new File(tempFolder.newFolder(), "lms/token.bin");
            FakeKeySource keys = new FakeKeySource();
            LmsTokenStore store = new LmsTokenStore(file, keys);
            store.save(FAKE_TOKEN);

            keys.failFindAlways(failure);
            LmsTokenStore.ReadResult result = store.read();

            assertEquals(LmsTokenStore.State.TEMPORARY, result.state());
            assertNull(result.token());
            assertTrue(file.exists());
            assertTrue(keys.hasKey());

            keys.failFindAlways(null);
            assertEquals(FAKE_TOKEN, store.read().token());
        }
    }

    @Test
    public void save_throwsSaveExceptionAndLeavesNoFilesWhenKeyCreationFails() {
        File file = new File(tempFolder.getRoot(), "lms/token.bin");
        File tempFile = new File(file.getPath() + ".tmp");
        FakeKeySource keys = new FakeKeySource();
        keys.failCreateAlways(new ProviderException("cannot create key"));
        LmsTokenStore store = new LmsTokenStore(file, keys);

        try {
            store.save(FAKE_TOKEN);
            fail("SaveException should be thrown when key creation fails");
        } catch (LmsTokenStore.SaveException expected) {
            assertNotNull(expected.getMessage());
            assertFalse(expected.getMessage().contains(FAKE_TOKEN));
        } catch (IOException unexpected) {
            fail("Expected SaveException, got: " + unexpected);
        }

        assertFalse(file.exists());
        assertFalse(tempFile.exists());
    }

    @Test
    public void save_keepsPreviousTokenFileWhenLaterSaveFailsBeforeRename() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/keep-old.bin");
        File tempFile = new File(file.getPath() + ".tmp");
        FakeKeySource keys = new FakeKeySource();
        LmsTokenStore store = new LmsTokenStore(file, keys);
        store.save("fake-old-token-111");

        keys.failFindOnce(new ProviderException("keystore busy during save"));
        try {
            store.save("fake-new-token-222");
            fail("SaveException should be thrown when save fails");
        } catch (LmsTokenStore.SaveException expected) {
            assertNotNull(expected.getMessage());
        }

        assertFalse(tempFile.exists());
        assertEquals("fake-old-token-111", store.read().token());
    }

    @Test
    public void save_trimsSurroundingWhitespace() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/trimmed.bin");
        LmsTokenStore store = new LmsTokenStore(file, new FakeKeySource());

        store.save("  \t" + FAKE_TOKEN + "\r\n  ");

        LmsTokenStore.ReadResult result = store.read();
        assertEquals(LmsTokenStore.State.OK, result.state());
        assertEquals(FAKE_TOKEN, result.token());
        assertEquals(FAKE_TOKEN, store.token());
    }

    @Test
    public void save_rejectsInvalidTokensWithoutCreatingFilesOrKeyAndKeepsPreviousToken() throws Exception {
        String[] badTokens = {"가짜토큰-123", "fake-토큰-123", "", "   ", null};

        for (String badToken : badTokens) {
            File file = new File(tempFolder.newFolder(), "lms/token.bin");
            File tempFile = new File(file.getPath() + ".tmp");
            FakeKeySource keys = new FakeKeySource();
            LmsTokenStore store = new LmsTokenStore(file, keys);

            try {
                store.save(badToken);
                fail("SaveException should be thrown for invalid token");
            } catch (LmsTokenStore.SaveException expected) {
                assertNotNull(expected.getMessage());
                if (badToken != null && !badToken.trim().isEmpty()) {
                    assertFalse(expected.getMessage().contains(badToken.trim()));
                }
            } catch (IOException unexpected) {
                fail("Expected SaveException, got: " + unexpected);
            }

            assertFalse(file.exists());
            assertFalse(tempFile.exists());
            assertFalse(keys.hasKey());
        }

        File existingFile = new File(tempFolder.newFolder(), "lms/existing.bin");
        File existingTempFile = new File(existingFile.getPath() + ".tmp");
        FakeKeySource existingKeys = new FakeKeySource();
        LmsTokenStore existingStore = new LmsTokenStore(existingFile, existingKeys);
        existingStore.save("fake-old-token-111");

        for (String badToken : badTokens) {
            try {
                existingStore.save(badToken);
                fail("SaveException should be thrown for invalid token");
            } catch (LmsTokenStore.SaveException expected) {
                assertNotNull(expected.getMessage());
            } catch (IOException unexpected) {
                fail("Expected SaveException, got: " + unexpected);
            }

            assertFalse(existingTempFile.exists());
            assertEquals(LmsTokenStore.State.OK, existingStore.read().state());
            assertEquals("fake-old-token-111", existingStore.read().token());
        }
    }

    @Test
    public void read_returnsLostAndDeletesFileAndKeyWhenFileExceeds8Kb() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/oversized.bin");
        FakeKeySource keys = new FakeKeySource();
        LmsTokenStore store = new LmsTokenStore(file, keys);
        store.save(FAKE_TOKEN);

        byte[] oversized = new byte[8 * 1024 + 1];
        oversized[0] = 1;
        writeBytes(file, oversized);

        LmsTokenStore.ReadResult result = store.read();

        assertEquals(LmsTokenStore.State.LOST, result.state());
        assertNull(result.token());
        assertFalse(file.exists());
        assertFalse(keys.hasKey());
    }

    @Test
    public void state_returnsNoneBeforeSaveAndOkAfterSave() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/state.bin");
        LmsTokenStore store = new LmsTokenStore(file, new FakeKeySource());

        assertEquals(LmsTokenStore.State.NONE, store.state());

        store.save(FAKE_TOKEN);

        assertEquals(LmsTokenStore.State.OK, store.state());
    }

    @Test
    public void token_throwsMatchingExceptionForNoneLostAndTemporary() throws Exception {
        File noneFile = new File(tempFolder.getRoot(), "lms/none.bin");
        LmsTokenStore noneStore = new LmsTokenStore(noneFile, new FakeKeySource());
        try {
            noneStore.token();
            fail("MissingTokenException expected for NONE");
        } catch (LmsAuthInterceptor.MissingTokenException expected) {
            assertNotNull(expected.getMessage());
        }

        File lostFile = new File(tempFolder.getRoot(), "lms/lost.bin");
        FakeKeySource lostKeys = new FakeKeySource();
        LmsTokenStore lostStore = new LmsTokenStore(lostFile, lostKeys);
        lostStore.save(FAKE_TOKEN);
        lostKeys.dropKey();
        try {
            lostStore.token();
            fail("MissingTokenException expected for LOST");
        } catch (LmsAuthInterceptor.MissingTokenException expected) {
            assertNotNull(expected.getMessage());
        }

        File tempFailureFile = new File(tempFolder.getRoot(), "lms/temp.bin");
        FakeKeySource tempKeys = new FakeKeySource();
        LmsTokenStore tempStore = new LmsTokenStore(tempFailureFile, tempKeys);
        tempStore.save(FAKE_TOKEN);
        tempKeys.failFindAlways(new ProviderException("busy"));
        try {
            tempStore.token();
            fail("StorageException expected for TEMPORARY");
        } catch (LmsTokenStore.StorageException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    @Test
    public void clear_returnsTrueWhenAllDeletedAndFalseWhenKeyDeletionFails() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/clear-ok.bin");
        File tempFile = new File(file.getPath() + ".tmp");
        FakeKeySource keys = new FakeKeySource();
        LmsTokenStore store = new LmsTokenStore(file, keys);
        store.save(FAKE_TOKEN);
        writeBytes(tempFile, new byte[]{1});

        assertTrue(store.clear());
        assertFalse(file.exists());
        assertFalse(tempFile.exists());
        assertFalse(keys.hasKey());
        assertEquals(LmsTokenStore.State.NONE, store.read().state());

        File failFile = new File(tempFolder.getRoot(), "lms/clear-fail.bin");
        FakeKeySource failingKeys = new FakeKeySource();
        LmsTokenStore failStore = new LmsTokenStore(failFile, failingKeys);
        failStore.save(FAKE_TOKEN);
        failingKeys.failDeleteAlways(new ProviderException("cannot delete key"));

        assertFalse(failStore.clear());
        assertFalse(failFile.exists());
    }

    @Test
    public void readResultToString_neverContainsToken() throws Exception {
        File file = new File(tempFolder.getRoot(), "lms/tostring.bin");
        LmsTokenStore store = new LmsTokenStore(file, new FakeKeySource());
        store.save(FAKE_TOKEN);

        LmsTokenStore.ReadResult result = store.read();

        assertEquals(LmsTokenStore.State.OK, result.state());
        assertFalse(result.toString().contains(FAKE_TOKEN));
        assertFalse(result.toString().contains("fake"));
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

    private static final class FakeKeySource implements LmsTokenStore.KeySource {

        private final Queue<Exception> findOnceFailures = new ArrayDeque<>();
        private Exception findAlwaysFailure;
        private Exception createAlwaysFailure;
        private Exception deleteAlwaysFailure;
        private SecretKey key;

        void failFindOnce(Exception error) {
            findOnceFailures.add(error);
        }

        void failFindAlways(Exception error) {
            this.findAlwaysFailure = error;
        }

        void failCreateAlways(Exception error) {
            this.createAlwaysFailure = error;
        }

        void failDeleteAlways(Exception error) {
            this.deleteAlwaysFailure = error;
        }

        void dropKey() {
            this.key = null;
        }

        boolean hasKey() {
            return key != null;
        }

        @Override
        public SecretKey find() throws Exception {
            if (!findOnceFailures.isEmpty()) {
                throw findOnceFailures.remove();
            }
            if (findAlwaysFailure != null) {
                throw findAlwaysFailure;
            }
            return key;
        }

        @Override
        public SecretKey create() throws Exception {
            if (createAlwaysFailure != null) {
                throw createAlwaysFailure;
            }
            KeyGenerator generator = KeyGenerator.getInstance("AES");
            generator.init(256);
            this.key = generator.generateKey();
            return this.key;
        }

        @Override
        public void delete() throws Exception {
            if (deleteAlwaysFailure != null) {
                throw deleteAlwaysFailure;
            }
            this.key = null;
        }
    }
}
