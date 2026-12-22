package com.example.timetable.lms;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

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
    private static final String TOKEN_FILE = "token.bin";
    private static final String TOKEN_TEMP_FILE = "token.bin.tmp";

    private final File folder;
    private final File settingsFile;
    private final File settingsTempFile;
    private final Gson gson = new Gson();

    public LmsCacheStore(File folder) {
        this.folder = folder;
        this.settingsFile = new File(folder, "settings.json");
        this.settingsTempFile = new File(folder, "settings.json.tmp");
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

        try {
            writeText(settingsTempFile, gson.toJson(json));
        } catch (IOException e) {
            settingsTempFile.delete();
            return false;
        }
        boolean replaced = replaceFile(settingsTempFile, settingsFile);
        if (!replaced) settingsTempFile.delete();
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
    // 그 사이에 꺼지면 "설정 없음"이 되고, 사용자가 다시 연결하면 된다.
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
}
