package com.example.timetable.library;

import com.example.timetable.library.LibraryException.Reason;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** 밖에서 온 파일 하나를 자료함 폴더에 복사한다. 목록에 넣는 일은 하지 않는다. */
public final class FileImporter {

    public static final long MAX_FILE_BYTES = 500L * 1024 * 1024;
    /** 다른 앱과 휴대폰이 쓸 수 있게 남겨 둘 공간. */
    static final long KEEP_FREE_BYTES = 200L * 1024 * 1024;

    private static final int BUFFER_BYTES = 64 * 1024;

    private final File tempFolder;
    private final File blobFolder;
    private final LibraryDisk disk;
    private final Supplier<String> ids;
    private final long maxFileBytes;

    public FileImporter(File folder, LibraryDisk disk, Supplier<String> ids, long maxFileBytes) {
        this.tempFolder = new File(folder, LibraryStore.TEMP_FOLDER);
        this.blobFolder = new File(folder, LibraryStore.BLOB_FOLDER);
        this.disk = disk;
        this.ids = ids;
        this.maxFileBytes = maxFileBytes;
    }

    /**
     * 다른 앱이 우리 앱의 비공개 파일 주소를 건네, 우리가 대신 읽게 하는 일을 막는다.
     *
     * @param isOurs 그 이름의 제공자가 우리 앱인지
     */
    public static boolean isAllowedAddress(String scheme, String authority,
                                           Predicate<String> isOurs) {
        if (!"content".equalsIgnoreCase(scheme) || authority == null) return false;
        // "0@이름"은 사용자 번호를 붙인 같은 주소라 @ 뒤만 본다.
        return !isOurs.test(authority.substring(authority.lastIndexOf('@') + 1));
    }

    /** 실패하거나 취소되면 만든 파일을 지우고 LibraryException을 던진다. */
    NewFile copy(FileSource source, ImportJob job) {
        String id = ids.get();
        File temp = new File(tempFolder, id);
        try {
            job.waitingFor(source);
            String name = LibraryNames.cleanIncoming(source.name());
            long size = copyContent(source, temp, job);
            String blob = LibraryNames.diskName(id, name);
            if (!disk.rename(temp, new File(blobFolder, blob))) {
                throw new LibraryException(Reason.SAVE_FAILED);
            }
            return new NewFile(name, blob, size);
        } catch (IOException | RuntimeException e) {
            disk.delete(temp);
            throw new LibraryException(reasonOf(e, job));
        } finally {
            job.finished();
        }
    }

    private long copyContent(FileSource source, File temp, ImportJob job) throws IOException {
        // 보내는 앱이 알려 준 크기는 믿을 수 없어 복사하면서 직접 센다.
        long room = disk.freeSpace(tempFolder) - KEEP_FREE_BYTES;
        if (room < 0) throw new LibraryException(Reason.NO_SPACE);
        long total = 0;
        try (InputStream in = source.open(); FileOutputStream out = disk.create(temp)) {
            if (in == null) throw new IOException("내용이 없습니다");
            job.reading(in);
            byte[] buffer = new byte[BUFFER_BYTES];
            int count;
            while ((count = in.read(buffer)) != -1) {
                requireNotCancelled(job);
                total += count;
                if (total > maxFileBytes) throw new LibraryException(Reason.TOO_BIG);
                if (total > room || !hasRoom()) throw new LibraryException(Reason.NO_SPACE);
                out.write(buffer, 0, count);
            }
            // 취소로 닫힌 스트림이 오류 대신 "끝"을 알릴 수도 있다.
            requireNotCancelled(job);
            disk.sync(out);
        }
        return total;
    }

    private static void requireNotCancelled(ImportJob job) {
        if (job.isCancelled()) throw new LibraryException(Reason.CANCELLED);
    }

    // 복사하는 동안 다른 앱이 공간을 써 버릴 수도 있다.
    private boolean hasRoom() throws IOException {
        return disk.freeSpace(tempFolder) >= KEEP_FREE_BYTES;
    }

    private Reason reasonOf(Exception error, ImportJob job) {
        if (job.isCancelled()) return Reason.CANCELLED;
        if (error instanceof LibraryException) return ((LibraryException) error).reason();
        try {
            return hasRoom() ? Reason.READ_FAILED : Reason.NO_SPACE;
        } catch (IOException e) {
            return Reason.SAVE_FAILED;
        }
    }
}
