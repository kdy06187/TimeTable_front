package com.example.timetable.lms;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * LMS 토큰을 암호화해 백업되지 않는 파일에 둔다. 파일 모양은 버전 1바이트 + IV 12바이트 + 암호문.
 * 잠금이 객체마다 따로라서 앱에서는 하나만 만들어 함께 쓴다.
 */
public final class LmsTokenStore implements LmsRepository.TokenStore {

    /** 암호 열쇠를 보관하는 곳. 안드로이드 밖에서도 시험할 수 있게 분리했다. */
    interface KeySource {
        /** 열쇠가 없으면 null. */
        SecretKey find() throws Exception;

        /** 이미 있으면 새 열쇠로 바꾼다. */
        SecretKey create() throws Exception;

        void delete() throws Exception;
    }

    public enum State {
        OK,
        /** 저장한 적이 없음 */
        NONE,
        /** 다시는 읽을 수 없어 지웠음 */
        LOST,
        /** 지금만 못 읽었을 수 있어 지우지 않음 */
        TEMPORARY
    }

    private static final String KEY_ALIAS = "lms_token_key";
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final byte FILE_VERSION = 1;
    private static final int IV_BYTES = 12;
    private static final int TAG_BYTES = 16; // GCM이 암호문 끝에 붙이는 위조 확인 값
    private static final int HEADER_BYTES = 1 + IV_BYTES;
    private static final int MAX_FILE_BYTES = 8 * 1024;

    private final File file;
    private final File tempFile;
    private final KeySource keys;

    public LmsTokenStore(Context context) {
        this(new File(context.getNoBackupFilesDir(), "lms/token.bin"),
                new AndroidKeySource(KEY_ALIAS));
    }

    LmsTokenStore(File file, KeySource keys) {
        this.file = file;
        this.tempFile = new File(file.getPath() + ".tmp");
        this.keys = keys;
    }

    /** 실패하면 예외를 던지고, 예전에 저장한 토큰 파일은 그대로 둔다. */
    @Override
    public synchronized void save(String token) throws IOException {
        String cleaned = LmsAuthInterceptor.cleanToken(token);
        if (cleaned == null) throw new SaveException(null);

        try {
            byte[] content = encrypt(cleaned);
            // 읽을 때 깨진 파일로 볼 크기라면 예전 토큰을 덮어쓰기 전에 멈춘다.
            if (content.length > MAX_FILE_BYTES) throw new IOException("토큰이 너무 깁니다");
            writeTempFile(content);
            // 다 쓴 파일의 이름만 바꾸므로, 도중에 꺼져도 반쯤 쓴 토큰 파일이 남지 않는다.
            if (!tempFile.renameTo(file)) {
                throw new IOException("임시 파일의 이름을 바꾸지 못했습니다");
            }
        } catch (Exception e) {
            tempFile.delete();
            throw new SaveException(e);
        }
    }

    /** 화면에는 토큰 없이 상태만 알려 준다. */
    @Override
    public State state() {
        return read().state();
    }

    synchronized ReadResult read() {
        if (!file.exists()) return new ReadResult(State.NONE, null);

        try {
            return new ReadResult(State.OK, decryptFile());
        } catch (Exception firstFailure) {
            return readAgain();
        }
    }

    // 키스토어는 잠깐 실패했다가 바로 되기도 해서, 두 번째 실패만 보고 지울지 정한다.
    private ReadResult readAgain() {
        try {
            return new ReadResult(State.OK, decryptFile());
        } catch (Exception secondFailure) {
            if (!isPermanent(secondFailure)) {
                return new ReadResult(State.TEMPORARY, null);
            }
            clear();
            return new ReadResult(State.LOST, null);
        }
    }

    @Override
    public String token() throws IOException {
        ReadResult result = read();
        switch (result.state()) {
            case OK:
                return result.token();
            case TEMPORARY:
                throw new StorageException(null);
            default:
                throw new LmsAuthInterceptor.MissingTokenException();
        }
    }

    /** 하나라도 남으면 false. 앞에서 실패해도 나머지는 끝까지 지운다. */
    @Override
    public synchronized boolean clear() {
        boolean fileGone = deleteFile(file);
        boolean tempGone = deleteFile(tempFile);
        boolean keyGone = deleteKey();
        return fileGone && tempGone && keyGone;
    }

    private byte[] encrypt(String token) throws Exception {
        Cipher cipher = newEncryptCipher();
        byte[] encrypted = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
        // 같은 열쇠에 같은 IV를 두 번 쓰면 암호가 약해진다. 매번 새로 만들어진 값을 쓴다.
        byte[] iv = cipher.getIV();
        if (iv.length != IV_BYTES) {
            throw new GeneralSecurityException("IV 길이가 다릅니다");
        }

        byte[] content = new byte[HEADER_BYTES + encrypted.length];
        content[0] = FILE_VERSION;
        System.arraycopy(iv, 0, content, 1, IV_BYTES);
        System.arraycopy(encrypted, 0, content, HEADER_BYTES, encrypted.length);
        return content;
    }

    private Cipher newEncryptCipher() throws Exception {
        SecretKey key = keys.find();
        if (key == null) key = keys.create();

        Cipher cipher = Cipher.getInstance(CIPHER);
        try {
            cipher.init(Cipher.ENCRYPT_MODE, key);
        } catch (KeyPermanentlyInvalidatedException e) {
            // 영구히 무효가 된 열쇠를 남겨 두면 다시 연결해도 계속 저장에 실패한다.
            cipher.init(Cipher.ENCRYPT_MODE, keys.create());
        }
        return cipher;
    }

    private String decryptFile() throws Exception {
        byte[] content = readFile();
        if (content.length < HEADER_BYTES + TAG_BYTES || content[0] != FILE_VERSION) {
            throw new UnreadableTokenException();
        }
        SecretKey key = keys.find();
        if (key == null) throw new UnreadableTokenException();

        Cipher cipher = Cipher.getInstance(CIPHER);
        GCMParameterSpec iv = new GCMParameterSpec(TAG_BYTES * 8, content, 1, IV_BYTES);
        cipher.init(Cipher.DECRYPT_MODE, key, iv);
        byte[] plain = cipher.doFinal(content, HEADER_BYTES, content.length - HEADER_BYTES);
        return new String(plain, StandardCharsets.UTF_8);
    }

    // 여기에 없는 예외는 잠깐의 오류일 수 있으므로 토큰을 지우지 않는다.
    private static boolean isPermanent(Exception error) {
        return error instanceof UnreadableTokenException
                || error instanceof KeyPermanentlyInvalidatedException
                || error instanceof AEADBadTagException;
    }

    private byte[] readFile() throws Exception {
        if (file.length() > MAX_FILE_BYTES) throw new UnreadableTokenException();

        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            byte[] content = new byte[(int) file.length()];
            in.readFully(content);
            return content;
        }
    }

    private void writeTempFile(byte[] content) throws IOException {
        File folder = tempFile.getParentFile();
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("폴더를 만들지 못했습니다");
        }
        try (FileOutputStream out = new FileOutputStream(tempFile)) {
            out.write(content);
            // 메모리에만 있는 내용을 디스크까지 내린 뒤에 이름을 바꿔야 안전하다.
            out.getFD().sync();
        }
    }

    private static boolean deleteFile(File target) {
        return target.delete() || !target.exists();
    }

    private boolean deleteKey() {
        try {
            keys.delete();
            return keys.find() == null;
        } catch (Exception e) {
            return false;
        }
    }

    static final class ReadResult {
        private final State state;
        private final String token;

        private ReadResult(State state, String token) {
            this.state = state;
            this.token = token;
        }

        State state() {
            return state;
        }

        /** OK가 아니면 null. */
        String token() {
            return token;
        }

        // 실수로 로그에 찍혀도 토큰이 보이지 않게 상태만 쓴다.
        @Override
        public String toString() {
            return "ReadResult{" + state + "}";
        }
    }

    /** 지금만 못 읽었을 수 있다. 저장된 토큰은 그대로 있다. */
    public static final class StorageException extends IOException {
        StorageException(Throwable cause) {
            super("보안 저장소를 읽지 못했습니다", cause);
        }
    }

    public static final class SaveException extends IOException {
        SaveException(Throwable cause) {
            super("토큰을 안전하게 저장하지 못했습니다", cause);
        }
    }

    /** 열쇠가 없거나 파일 모양이 깨져 다시 시도해도 읽을 수 없다. */
    private static final class UnreadableTokenException extends Exception {
    }

    /** 열쇠를 앱 밖으로 꺼낼 수 없는 안드로이드 키스토어에 둔다. */
    static final class AndroidKeySource implements KeySource {
        private static final String PROVIDER = "AndroidKeyStore";

        private final String alias;

        AndroidKeySource(String alias) {
            this.alias = alias;
        }

        @Override
        public SecretKey find() throws Exception {
            return (SecretKey) openKeyStore().getKey(alias, null);
        }

        // 사용자 인증은 요구하지 않는다. 화면이 꺼진 채로도 토큰을 읽어야 한다.
        @Override
        public SecretKey create() throws Exception {
            int purposes = KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT;
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(alias, purposes)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build();
            KeyGenerator generator =
                    KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER);
            generator.init(spec);
            return generator.generateKey();
        }

        @Override
        public void delete() throws Exception {
            openKeyStore().deleteEntry(alias);
        }

        private static KeyStore openKeyStore() throws Exception {
            KeyStore keyStore = KeyStore.getInstance(PROVIDER);
            keyStore.load(null);
            return keyStore;
        }
    }
}
