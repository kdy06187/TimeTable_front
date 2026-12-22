package com.example.timetable.library;

import com.example.timetable.library.LibraryException.Reason;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class FileImporterTest {

    private static final long PLENTY_SPACE = FileImporter.KEEP_FREE_BYTES + 100L * 1024 * 1024;

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void copy_normalFile_writesContentSyncsAndLeavesTempEmpty() throws Exception {
        File folder = tempFolder.newFolder("imp-ok");
        ControlledDisk disk = new ControlledDisk(PLENTY_SPACE);
        FileImporter importer = newImporter(folder, disk, 1024 * 1024);
        byte[] content = "hello timetable library".getBytes(StandardCharsets.UTF_8);

        NewFile result = importer.copy(sourceOf("강의자료.pdf", content), new ImportJob());

        assertEquals("강의자료.pdf", result.name());
        assertEquals("id-1.pdf", result.blob());
        assertEquals(content.length, result.size());
        assertEquals(1, disk.syncCount);
        assertArrayEquals(content, readBytes(new File(new File(folder, "blobs"), result.blob())));
        assertFolderEmpty(new File(folder, "tmp"));
    }

    @Test
    public void copy_emptyFile_succeedsWithZeroBytes() throws Exception {
        File folder = tempFolder.newFolder("imp-empty");
        ControlledDisk disk = new ControlledDisk(PLENTY_SPACE);
        FileImporter importer = newImporter(folder, disk, 1024);

        NewFile result = importer.copy(sourceOf("빈파일.txt", new byte[0]), new ImportJob());

        assertEquals("빈파일.txt", result.name());
        assertEquals(0L, result.size());
        File blob = new File(new File(folder, "blobs"), result.blob());
        assertTrue(blob.exists());
        assertEquals(0L, blob.length());
        assertFolderEmpty(new File(folder, "tmp"));
    }

    @Test
    public void copy_unsafeOrNullIncomingName_cleansNameAndUsesSafeDiskName() throws Exception {
        File folder = tempFolder.newFolder("imp-names");
        ControlledDisk disk = new ControlledDisk(PLENTY_SPACE);
        FileImporter importer = newImporter(folder, disk, 1024);

        NewFile traversed = importer.copy(
                sourceOf("../../evil\\name\u202E.pdf", new byte[]{1, 2}), new ImportJob());
        assertFalse(traversed.name().contains("/"));
        assertFalse(traversed.name().contains("\\"));
        assertFalse(traversed.name().contains("\u202E"));
        assertTrue(LibraryNames.isDiskName(traversed.blob()));
        assertEquals(new File(folder, "blobs").getCanonicalPath(),
                new File(new File(folder, "blobs"), traversed.blob())
                        .getParentFile().getCanonicalPath());

        NewFile nameless = importer.copy(sourceOf(null, new byte[]{3}), new ImportJob());
        assertEquals(LibraryNames.NAMELESS_FILE, nameless.name());
        assertTrue(LibraryNames.isDiskName(nameless.blob()));
    }

    @Test
    public void limits_matchDesignValues() {
        assertEquals(500L * 1024 * 1024, FileImporter.MAX_FILE_BYTES);
        assertEquals(200L * 1024 * 1024, FileImporter.KEEP_FREE_BYTES);
    }

    @Test
    public void copy_exactSizeLimit_succeeds() throws Exception {
        long limit = 128L * 1024;
        File folder = tempFolder.newFolder("imp-exact");
        ControlledDisk disk = new ControlledDisk(PLENTY_SPACE);
        FileImporter importer = newImporter(folder, disk, limit);

        NewFile result = importer.copy(
                repeatingSource("딱맞음.bin", limit, (byte) 7), new ImportJob());

        assertEquals(limit, result.size());
        File blob = new File(new File(folder, "blobs"), result.blob());
        assertTrue(blob.exists());
        assertEquals(limit, blob.length());
        assertFolderEmpty(new File(folder, "tmp"));
    }

    @Test
    public void copy_oneByteOverSizeLimit_throwsTooBigAndLeavesNothing() throws Exception {
        long limit = 128L * 1024;
        File folder = tempFolder.newFolder("imp-over");
        ControlledDisk disk = new ControlledDisk(PLENTY_SPACE);
        FileImporter importer = newImporter(folder, disk, limit);

        LibraryException error = expectFailure(() -> importer.copy(
                repeatingSource("초과.bin", limit + 1, (byte) 9), new ImportJob()));

        assertEquals(Reason.TOO_BIG, error.reason());
        assertFolderEmpty(new File(folder, "tmp"));
        assertFolderEmpty(new File(folder, "blobs"));
    }

    @Test
    public void copy_freeSpaceBoundary_succeedsAtExactRoomAndFailsOneByteOver() throws Exception {
        long extraRoom = 1024L;
        File okFolder = tempFolder.newFolder("space-exact");
        ControlledDisk okDisk = new ControlledDisk(FileImporter.KEEP_FREE_BYTES + extraRoom);
        FileImporter okImporter = newImporter(okFolder, okDisk, 1024 * 1024);

        NewFile ok = okImporter.copy(
                repeatingSource("공간딱맞음.bin", extraRoom, (byte) 1), new ImportJob());
        assertEquals(extraRoom, ok.size());
        assertFolderEmpty(new File(okFolder, "tmp"));

        File failFolder = tempFolder.newFolder("space-over");
        ControlledDisk failDisk = new ControlledDisk(FileImporter.KEEP_FREE_BYTES + extraRoom);
        FileImporter failImporter = newImporter(failFolder, failDisk, 1024 * 1024);

        LibraryException error = expectFailure(() -> failImporter.copy(
                repeatingSource("공간초과.bin", extraRoom + 1, (byte) 1), new ImportJob()));
        assertEquals(Reason.NO_SPACE, error.reason());
        assertFolderEmpty(new File(failFolder, "tmp"));
        assertFolderEmpty(new File(failFolder, "blobs"));
    }

    @Test
    public void copy_freeSpaceAlreadyBelowKeepLimit_throwsNoSpaceAndLeavesNothing()
            throws Exception {
        File folder = tempFolder.newFolder("space-below");
        ControlledDisk disk = new ControlledDisk(FileImporter.KEEP_FREE_BYTES - 1);
        FileImporter importer = newImporter(folder, disk, 1024 * 1024);

        LibraryException error = expectFailure(() -> importer.copy(
                sourceOf("작은파일.txt", new byte[]{1}), new ImportJob()));

        assertEquals(Reason.NO_SPACE, error.reason());
        assertFolderEmpty(new File(folder, "tmp"));
        assertFolderEmpty(new File(folder, "blobs"));
    }

    @Test
    public void copy_emptyFileWhenFreeSpaceBelowKeepLimit_throwsNoSpaceWithoutOpeningOrCreatingTemp()
            throws Exception {
        File folder = tempFolder.newFolder("space-below-empty");
        ControlledDisk disk = new ControlledDisk(FileImporter.KEEP_FREE_BYTES - 1);
        FileImporter importer = newImporter(folder, disk, 1024 * 1024);
        AtomicBoolean opened = new AtomicBoolean();

        FileSource emptySource = new FileSource() {
            @Override
            public String name() {
                return "빈파일.txt";
            }

            @Override
            public InputStream open() {
                opened.set(true);
                return new ByteArrayInputStream(new byte[0]);
            }
        };

        LibraryException error = expectFailure(() -> importer.copy(emptySource, new ImportJob()));

        assertEquals(Reason.NO_SPACE, error.reason());
        assertFalse(opened.get());
        assertEquals(0, disk.createCount);
        assertFolderEmpty(new File(folder, "tmp"));
        assertFolderEmpty(new File(folder, "blobs"));
    }

    @Test
    public void copy_emptyFileAtExactKeepLimit_succeeds() throws Exception {
        File folder = tempFolder.newFolder("space-exact-empty");
        ControlledDisk disk = new ControlledDisk(FileImporter.KEEP_FREE_BYTES);
        FileImporter importer = newImporter(folder, disk, 1024 * 1024);

        NewFile result = importer.copy(sourceOf("빈파일.txt", new byte[0]), new ImportJob());

        assertEquals("빈파일.txt", result.name());
        assertEquals(0L, result.size());
        assertFolderEmpty(new File(folder, "tmp"));
    }

    @Test
    public void copy_freeSpaceDropsMidCopy_throwsNoSpaceAndLeavesNothing() throws Exception {
        File folder = tempFolder.newFolder("space-drop");
        AtomicLong freeSpace = new AtomicLong(PLENTY_SPACE);
        ControlledDisk disk = new ControlledDisk(freeSpace);
        FileImporter importer = newImporter(folder, disk, 1024 * 1024);

        FileSource droppingSource = new FileSource() {
            @Override
            public String name() {
                return "중간부족.bin";
            }

            @Override
            public InputStream open() {
                return new InputStream() {
                    private int chunks;

                    @Override
                    public int read() {
                        return -1;
                    }

                    @Override
                    public int read(byte[] b, int off, int len) {
                        chunks++;
                        if (chunks == 1) {
                            Arrays.fill(b, off, off + Math.min(len, 1024), (byte) 5);
                            return Math.min(len, 1024);
                        }
                        if (chunks == 2) {
                            freeSpace.set(FileImporter.KEEP_FREE_BYTES - 1);
                            return Math.min(len, 1024);
                        }
                        return -1;
                    }
                };
            }
        };

        LibraryException error = expectFailure(() -> importer.copy(droppingSource, new ImportJob()));

        assertEquals(Reason.NO_SPACE, error.reason());
        assertFolderEmpty(new File(folder, "tmp"));
        assertFolderEmpty(new File(folder, "blobs"));
    }

    @Test
    public void copy_ioExceptionWhileReading_throwsReadFailedAndLeavesNothing() throws Exception {
        File folder = tempFolder.newFolder("imp-io");
        ControlledDisk disk = new ControlledDisk(PLENTY_SPACE);
        FileImporter importer = newImporter(folder, disk, 1024 * 1024);

        FileSource brokenStream = new FileSource() {
            @Override
            public String name() {
                return "끊긴파일.pdf";
            }

            @Override
            public InputStream open() {
                return new InputStream() {
                    private boolean first = true;

                    @Override
                    public int read() throws IOException {
                        throw new IOException("읽기 중단");
                    }

                    @Override
                    public int read(byte[] b, int off, int len) throws IOException {
                        if (first) {
                            first = false;
                            b[off] = 1;
                            return 1;
                        }
                        throw new IOException("읽기 중단");
                    }
                };
            }
        };

        LibraryException error = expectFailure(() -> importer.copy(brokenStream, new ImportJob()));

        assertEquals(Reason.READ_FAILED, error.reason());
        assertFolderEmpty(new File(folder, "tmp"));
        assertFolderEmpty(new File(folder, "blobs"));
    }

    @Test
    public void copy_runtimeExceptionWhileReadingOrGettingName_throwsReadFailedAndLeavesNothing()
            throws Exception {
        File folder1 = tempFolder.newFolder("imp-rt-read");
        FileImporter importer1 = newImporter(folder1, new ControlledDisk(PLENTY_SPACE), 1024);
        FileSource rtOnRead = new FileSource() {
            @Override
            public String name() {
                return "권한오류.pdf";
            }

            @Override
            public InputStream open() {
                return new InputStream() {
                    @Override
                    public int read() {
                        throw new SecurityException("접근 거부");
                    }

                    @Override
                    public int read(byte[] b, int off, int len) {
                        throw new SecurityException("접근 거부");
                    }
                };
            }
        };

        LibraryException err1 = expectFailure(() -> importer1.copy(rtOnRead, new ImportJob()));
        assertEquals(Reason.READ_FAILED, err1.reason());
        assertFolderEmpty(new File(folder1, "tmp"));
        assertFolderEmpty(new File(folder1, "blobs"));

        File folder2 = tempFolder.newFolder("imp-rt-name");
        FileImporter importer2 = newImporter(folder2, new ControlledDisk(PLENTY_SPACE), 1024);
        FileSource rtOnName = new FileSource() {
            @Override
            public String name() {
                throw new IllegalStateException("이름 조회 실패");
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream(new byte[]{1});
            }
        };

        LibraryException err2 = expectFailure(() -> importer2.copy(rtOnName, new ImportJob()));
        assertEquals(Reason.READ_FAILED, err2.reason());
        assertFolderEmpty(new File(folder2, "tmp"));
        assertFolderEmpty(new File(folder2, "blobs"));
    }

    @Test
    public void copy_nullInputStreamOrRenameFailure_throwsAndLeavesNothing() throws Exception {
        File folder1 = tempFolder.newFolder("imp-null-stream");
        FileImporter importer1 = newImporter(folder1, new ControlledDisk(PLENTY_SPACE), 1024);
        FileSource nullSource = new FileSource() {
            @Override
            public String name() {
                return "없음.pdf";
            }

            @Override
            public InputStream open() {
                return null;
            }
        };

        LibraryException err1 = expectFailure(() -> importer1.copy(nullSource, new ImportJob()));
        assertEquals(Reason.READ_FAILED, err1.reason());
        assertFolderEmpty(new File(folder1, "tmp"));
        assertFolderEmpty(new File(folder1, "blobs"));

        File folder2 = tempFolder.newFolder("imp-rename-fail");
        ControlledDisk failRenameDisk = new ControlledDisk(PLENTY_SPACE);
        failRenameDisk.failRename = true;
        FileImporter importer2 = newImporter(folder2, failRenameDisk, 1024);

        LibraryException err2 = expectFailure(() -> importer2.copy(
                sourceOf("저장실패.pdf", new byte[]{1, 2, 3}), new ImportJob()));
        assertEquals(Reason.SAVE_FAILED, err2.reason());
        assertFolderEmpty(new File(folder2, "tmp"));
        assertFolderEmpty(new File(folder2, "blobs"));
    }

    @Test
    public void copy_cancelledBeforeStart_throwsCancelledAndLeavesNothing() throws Exception {
        File folder = tempFolder.newFolder("imp-cancel-pre");
        FileImporter importer = newImporter(folder, new ControlledDisk(PLENTY_SPACE), 1024);
        ImportJob job = new ImportJob();
        job.cancel();

        LibraryException error = expectFailure(() -> importer.copy(
                sourceOf("취소.pdf", new byte[]{1, 2, 3}), job));

        assertEquals(Reason.CANCELLED, error.reason());
        assertFolderEmpty(new File(folder, "tmp"));
        assertFolderEmpty(new File(folder, "blobs"));
    }

    @Test
    public void copy_cancelledDuringBlockingRead_unblocksAndLeavesNothing() throws Exception {
        File folder = tempFolder.newFolder("imp-cancel-block");
        FileImporter importer = newImporter(folder, new ControlledDisk(PLENTY_SPACE), 1024 * 1024);
        ImportJob job = new ImportJob();
        CountDownLatch enteredRead = new CountDownLatch(1);
        CountDownLatch closed = new CountDownLatch(1);
        AtomicBoolean sourceCancelled = new AtomicBoolean();

        FileSource blockingSource = new FileSource() {
            @Override
            public String name() {
                return "멈춘앱.pdf";
            }

            @Override
            public InputStream open() {
                return new InputStream() {
                    @Override
                    public int read() throws IOException {
                        return read(new byte[1], 0, 1);
                    }

                    @Override
                    public int read(byte[] b, int off, int len) throws IOException {
                        enteredRead.countDown();
                        try {
                            if (!closed.await(5, TimeUnit.SECONDS)) {
                                throw new IOException("시간 초과");
                            }
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        throw new IOException("취소로 닫힘");
                    }

                    @Override
                    public void close() {
                        closed.countDown();
                    }
                };
            }

            @Override
            public void cancel() {
                sourceCancelled.set(true);
            }
        };

        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            Future<LibraryException> future = worker.submit(
                    () -> expectFailure(() -> importer.copy(blockingSource, job)));
            assertTrue(enteredRead.await(5, TimeUnit.SECONDS));

            job.cancel();

            LibraryException error = future.get(5, TimeUnit.SECONDS);
            assertEquals(Reason.CANCELLED, error.reason());
            assertTrue(sourceCancelled.get());
            assertFolderEmpty(new File(folder, "tmp"));
            assertFolderEmpty(new File(folder, "blobs"));
        } finally {
            closed.countDown();
            worker.shutdownNow();
        }
    }

    @Test
    public void importJob_cancelWhenSourceCancelThrowsRuntimeException_stillClosesStream() {
        ImportJob job = new ImportJob();
        AtomicBoolean streamClosed = new AtomicBoolean();

        FileSource throwingSource = new FileSource() {
            @Override
            public String name() {
                return "오류소스.pdf";
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream(new byte[0]);
            }

            @Override
            public void cancel() {
                throw new RuntimeException("원본 취소 실패");
            }
        };

        InputStream stream = new InputStream() {
            @Override
            public int read() {
                return -1;
            }

            @Override
            public void close() {
                streamClosed.set(true);
            }
        };

        job.waitingFor(throwingSource);
        job.reading(stream);

        job.cancel();

        assertTrue(job.isCancelled());
        assertTrue(streamClosed.get());
    }

    @Test
    public void copy_cancelledDuringBlockingReadWhenSourceCancelThrows_stillClosesStreamAndUnblocks()
            throws Exception {
        File folder = tempFolder.newFolder("imp-cancel-source-throws");
        FileImporter importer = newImporter(folder, new ControlledDisk(PLENTY_SPACE), 1024 * 1024);
        ImportJob job = new ImportJob();
        CountDownLatch enteredRead = new CountDownLatch(1);
        CountDownLatch closed = new CountDownLatch(1);
        AtomicBoolean sourceCancelCalled = new AtomicBoolean();

        FileSource blockingSource = new FileSource() {
            @Override
            public String name() {
                return "취소예외앱.pdf";
            }

            @Override
            public InputStream open() {
                return new InputStream() {
                    @Override
                    public int read() throws IOException {
                        return read(new byte[1], 0, 1);
                    }

                    @Override
                    public int read(byte[] b, int off, int len) throws IOException {
                        enteredRead.countDown();
                        try {
                            if (!closed.await(5, TimeUnit.SECONDS)) {
                                throw new IOException("시간 초과");
                            }
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        throw new IOException("취소로 닫힘");
                    }

                    @Override
                    public void close() {
                        closed.countDown();
                    }
                };
            }

            @Override
            public void cancel() {
                sourceCancelCalled.set(true);
                throw new RuntimeException("원본 취소 실패");
            }
        };

        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            Future<LibraryException> future = worker.submit(
                    () -> expectFailure(() -> importer.copy(blockingSource, job)));
            assertTrue(enteredRead.await(5, TimeUnit.SECONDS));

            job.cancel();

            LibraryException error = future.get(5, TimeUnit.SECONDS);
            assertEquals(Reason.CANCELLED, error.reason());
            assertTrue(sourceCancelCalled.get());
            assertEquals(0L, closed.getCount());
            assertFolderEmpty(new File(folder, "tmp"));
            assertFolderEmpty(new File(folder, "blobs"));
        } finally {
            closed.countDown();
            worker.shutdownNow();
        }
    }

    @Test
    public void copy_cancelledWhenStreamReturnsEof_throwsCancelledAndLeavesNothing()
            throws Exception {
        File folder = tempFolder.newFolder("imp-cancel-eof");
        FileImporter importer = newImporter(folder, new ControlledDisk(PLENTY_SPACE), 1024);
        ImportJob job = new ImportJob();

        FileSource eofOnCancel = new FileSource() {
            @Override
            public String name() {
                return "끝으로응답.pdf";
            }

            @Override
            public InputStream open() {
                return new InputStream() {
                    @Override
                    public int read() {
                        job.cancel();
                        return -1;
                    }

                    @Override
                    public int read(byte[] b, int off, int len) {
                        job.cancel();
                        return -1;
                    }
                };
            }
        };

        LibraryException error = expectFailure(() -> importer.copy(eofOnCancel, job));

        assertEquals(Reason.CANCELLED, error.reason());
        assertFolderEmpty(new File(folder, "tmp"));
        assertFolderEmpty(new File(folder, "blobs"));
    }

    @Test
    public void copy_lyingStreamSize_usesActualCountedBytesAndEnforcesLimit() throws Exception {
        long limit = 100L * 1024;
        File folder = tempFolder.newFolder("imp-lying");
        FileImporter importer = newImporter(folder, new ControlledDisk(PLENTY_SPACE), limit);

        // 크기를 5바이트라고 속이지만 실제로는 70,000바이트를 보낸다.
        NewFile understated = importer.copy(
                lyingSource("속임1.bin", 70_000L, 5), new ImportJob());
        assertEquals(70_000L, understated.size());
        assertEquals(70_000L, new File(new File(folder, "blobs"), understated.blob()).length());

        // 크기를 999MB라고 속이지만 실제로는 42바이트만 보낸다.
        NewFile overstated = importer.copy(
                lyingSource("속임2.bin", 42L, Integer.MAX_VALUE), new ImportJob());
        assertEquals(42L, overstated.size());
        assertEquals(42L, new File(new File(folder, "blobs"), overstated.blob()).length());

        // 크기를 1바이트라고 속이지만 실제로는 제한을 1바이트 넘긴다.
        File overFolder = tempFolder.newFolder("imp-lying-over");
        FileImporter overImporter = newImporter(
                overFolder, new ControlledDisk(PLENTY_SPACE), limit);
        LibraryException error = expectFailure(() -> overImporter.copy(
                lyingSource("속임초과.bin", limit + 1, 1), new ImportJob()));
        assertEquals(Reason.TOO_BIG, error.reason());
        assertFolderEmpty(new File(overFolder, "tmp"));
        assertFolderEmpty(new File(overFolder, "blobs"));
    }

    @Test
    public void isAllowedAddress_allowsExternalContentAndRejectsOursAndNonContent() {
        assertTrue(FileImporter.isAllowedAddress(
                "content", "com.other.provider", "com.example.timetable.fileprovider"::equals));
        assertTrue(FileImporter.isAllowedAddress(
                "CONTENT", "com.other.provider", "com.example.timetable.fileprovider"::equals));
        assertFalse(FileImporter.isAllowedAddress(
                "content", "com.example.timetable.fileprovider",
                "com.example.timetable.fileprovider"::equals));
        assertFalse(FileImporter.isAllowedAddress(
                "content", "0@com.example.timetable.fileprovider",
                "com.example.timetable.fileprovider"::equals));
        assertFalse(FileImporter.isAllowedAddress("file", "com.other.provider", auth -> false));
        assertFalse(FileImporter.isAllowedAddress("http", "example.com", auth -> false));
        assertFalse(FileImporter.isAllowedAddress(null, "com.other.provider", auth -> false));
        assertFalse(FileImporter.isAllowedAddress("content", null, auth -> false));
    }

    // ============================ 도우미 ============================

    private static FileImporter newImporter(File folder, LibraryDisk disk, long maxBytes) {
        AtomicInteger seq = new AtomicInteger();
        Supplier<String> ids = () -> "id-" + seq.incrementAndGet();
        return new FileImporter(folder, disk, ids, maxBytes);
    }

    private static LibraryException expectFailure(Runnable action) {
        try {
            action.run();
            fail("LibraryException이 발생해야 합니다");
            return null;
        } catch (LibraryException e) {
            return e;
        }
    }

    private static void assertFolderEmpty(File folder) {
        if (!folder.exists()) return;
        File[] files = folder.listFiles();
        assertTrue("폴더가 비어 있어야 합니다: " + folder.getName(),
                files == null || files.length == 0);
    }

    private static FileSource sourceOf(String name, byte[] content) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                return new ByteArrayInputStream(content);
            }
        };
    }

    private static FileSource repeatingSource(String name, long totalBytes, byte fill) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                return new RepeatingInputStream(totalBytes, fill, -1);
            }
        };
    }

    private static FileSource lyingSource(String name, long actualBytes, int fakeAvailable) {
        return new FileSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public InputStream open() {
                return new RepeatingInputStream(actualBytes, (byte) 3, fakeAvailable);
            }
        };
    }

    private static byte[] readBytes(File file) throws IOException {
        byte[] result = new byte[(int) file.length()];
        try (FileInputStream in = new FileInputStream(file)) {
            int offset = 0;
            while (offset < result.length) {
                int count = in.read(result, offset, result.length - offset);
                if (count < 0) break;
                offset += count;
            }
        }
        return result;
    }

    private static final class RepeatingInputStream extends InputStream {
        private long remaining;
        private final byte fill;
        private final int fakeAvailable;

        RepeatingInputStream(long totalBytes, byte fill, int fakeAvailable) {
            this.remaining = totalBytes;
            this.fill = fill;
            this.fakeAvailable = fakeAvailable;
        }

        @Override
        public int available() {
            return fakeAvailable >= 0 ? fakeAvailable
                    : (int) Math.min(Integer.MAX_VALUE, remaining);
        }

        @Override
        public int read() {
            if (remaining <= 0) return -1;
            remaining--;
            return fill & 0xFF;
        }

        @Override
        public int read(byte[] b, int off, int len) {
            if (remaining <= 0) return -1;
            int count = (int) Math.min(len, remaining);
            Arrays.fill(b, off, off + count, fill);
            remaining -= count;
            return count;
        }
    }

    private static final class ControlledDisk extends LibraryDisk {
        private final AtomicLong freeSpaceBytes;
        boolean failRename;
        int createCount;
        int syncCount;

        ControlledDisk(long freeSpaceBytes) {
            this(new AtomicLong(freeSpaceBytes));
        }

        ControlledDisk(AtomicLong freeSpaceBytes) {
            this.freeSpaceBytes = freeSpaceBytes;
        }

        @Override
        public long freeSpace(File folder) throws IOException {
            super.freeSpace(folder);
            return freeSpaceBytes.get();
        }

        @Override
        public FileOutputStream create(File file) throws IOException {
            createCount++;
            return super.create(file);
        }

        @Override
        public void sync(FileOutputStream out) throws IOException {
            syncCount++;
            super.sync(out);
        }

        @Override
        public boolean rename(File source, File target) throws IOException {
            if (failRename) return false;
            return super.rename(source, target);
        }
    }
}
