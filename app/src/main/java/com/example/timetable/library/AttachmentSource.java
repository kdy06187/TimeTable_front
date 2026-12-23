package com.example.timetable.library;

import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.lms.AttachmentDownload;
import com.example.timetable.lms.LmsError;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** 공지 첨부를 다른 앱에서 온 파일과 똑같이 자료함에 넣을 수 있게 감싼다. */
public final class AttachmentSource implements FileSource {

    private final AttachmentDownload download;

    public AttachmentSource(AttachmentDownload download) {
        this.download = download;
    }

    @Override
    public String name() {
        return download.attachment().name();
    }

    @Override
    public InputStream open() {
        Long size = download.attachment().size();
        // 다 받은 뒤에 거절하면 데이터만 쓴다.
        if (size != null && size > FileImporter.MAX_FILE_BYTES) {
            throw new LibraryException(Reason.TOO_BIG);
        }
        try {
            return new Content(download.open());
        } catch (IOException e) {
            throw failure(e);
        }
    }

    @Override
    public void cancel() {
        download.cancel();
    }

    @Override
    public boolean isStillAllowed() {
        return download.isConnectionSame();
    }

    private LibraryException failure(IOException error) {
        // 취소하거나 연결을 해제하면서 끊긴 요청도 통신 오류로 보이므로 먼저 확인한다.
        if (download.isStopped()) return new LibraryException(Reason.CANCELLED);
        boolean offline = LmsError.ofException(error) == LmsError.Kind.OFFLINE;
        return new LibraryException(offline ? Reason.OFFLINE : Reason.DOWNLOAD_FAILED);
    }

    // 그대로 두면 받다가 난 오류가 휴대폰에 쓰다가 난 오류와 섞여 까닭을 알 수 없다.
    private final class Content extends FilterInputStream {
        Content(InputStream in) {
            super(in);
        }

        @Override
        public int read() {
            try {
                return in.read();
            } catch (IOException e) {
                throw failure(e);
            }
        }

        @Override
        public int read(byte[] buffer, int offset, int length) {
            try {
                return in.read(buffer, offset, length);
            } catch (IOException e) {
                throw failure(e);
            }
        }
    }
}
