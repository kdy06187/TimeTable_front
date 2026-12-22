package com.example.timetable.library;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** 자료함이 디스크에 하는 일. 저장 도중 실패하거나 멈춘 상황은 이 클래스를 상속해 흉내 낸다. */
public class LibraryDisk {

    public byte[] read(File file) throws IOException {
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            byte[] content = new byte[(int) file.length()];
            in.readFully(content);
            return content;
        }
    }

    /** 디스크까지 내려 쓴 뒤에 돌아온다. */
    public void write(File file, byte[] content) throws IOException {
        try (FileOutputStream out = create(file)) {
            out.write(content);
            sync(out);
        }
    }

    public FileOutputStream create(File file) throws IOException {
        makeFolder(file.getParentFile());
        return new FileOutputStream(file);
    }

    public void sync(FileOutputStream out) throws IOException {
        out.getFD().sync();
    }

    /** 옮길 자리에 파일이 있으면 바꿔 놓는다. 못 하면 false이고 두 파일은 그대로다. */
    public boolean rename(File source, File target) throws IOException {
        makeFolder(target.getParentFile());
        if (source.renameTo(target)) return true;
        if (!target.exists()) return false;

        // 휴대폰에서는 위에서 바로 바뀐다. 덮어쓰지 못하는 윈도우에서 테스트할 때만 여기까지 온다.
        File aside = new File(target.getPath() + ".old");
        aside.delete();
        if (!target.renameTo(aside)) return false;
        if (source.renameTo(target)) {
            aside.delete();
            return true;
        }
        aside.renameTo(target);
        return false;
    }

    public boolean delete(File file) {
        return file.delete() || !file.exists();
    }

    public boolean exists(File file) {
        return file.exists();
    }

    public long length(File file) {
        return file.length();
    }

    /** 폴더가 없으면 비어 있다. */
    public List<File> list(File folder) throws IOException {
        if (!folder.exists()) return Collections.emptyList();
        File[] files = folder.listFiles();
        if (files == null) throw new IOException("폴더를 읽지 못했습니다");
        return Arrays.asList(files);
    }

    public long freeSpace(File folder) throws IOException {
        // 없는 폴더의 남은 공간은 0으로 나온다.
        makeFolder(folder);
        return folder.getUsableSpace();
    }

    private static void makeFolder(File folder) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("폴더를 만들지 못했습니다");
        }
    }
}
