package com.example.timetable.lms;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 공지 첨부 하나를 토큰 없이 받는다. 취소는 어느 스레드에서나, 나머지는 받는 스레드에서 부른다.
 * 첨부 주소에는 임시 열쇠가 들어 있을 수 있어 예외 문구에 주소나 이름을 넣지 않는다.
 */
public final class AttachmentDownload {

    static final int MAX_MOVES = 5;

    private final LmsModels.Attachment attachment;
    private final LmsUrls urls;
    private final Supplier<LmsClient> client;
    private final LmsCallGuard guard;
    private final long startNumber;
    private final Set<AttachmentDownload> active;
    private volatile boolean cancelled;
    private volatile Call pendingCall;

    /**
     * @param client 만드는 데 시간이 걸려 받는 스레드에서 꺼낸다
     * @param active 받는 동안만 자신을 넣어 둘 곳. 연결을 해제할 때 여기 든 것을 취소한다
     */
    AttachmentDownload(LmsModels.Attachment attachment, LmsUrls urls,
                       Supplier<LmsClient> client, LmsCallGuard guard,
                       Set<AttachmentDownload> active) {
        this.attachment = attachment;
        this.urls = urls;
        this.client = client;
        this.guard = guard;
        this.startNumber = guard.currentNumber();
        this.active = active;
    }

    public LmsModels.Attachment attachment() {
        return attachment;
    }

    /** 받기로 한 뒤에 LMS 연결을 해제하거나 바꾸지 않았는지. */
    public boolean isConnectionSame() {
        return guard.isCurrent(startNumber);
    }

    /** 사용자가 취소했거나 연결이 바뀌어 그만둔 것인지. 이때 난 통신 오류는 진짜 오류가 아니다. */
    public boolean isStopped() {
        return cancelled || !isConnectionSame();
    }

    public void cancel() {
        cancelled = true;
        Call call = pendingCall;
        if (call != null) call.cancel();
    }

    /** 파일 내용. 크기가 공지에 적힌 것과 다르면 읽다가 예외가 난다. 다 쓰면 꼭 닫아야 한다. */
    public InputStream open() throws IOException {
        // 먼저 넣고 나서 연결을 확인하므로, 그 사이에 해제되어도 둘 중 하나에는 걸린다.
        active.add(this);
        try {
            return openFollowingMoves();
        } catch (IOException | RuntimeException e) {
            active.remove(this);
            requireWanted();
            throw e;
        }
    }

    private InputStream openFollowingMoves() throws IOException {
        HttpUrl address = urls.downloadStart(attachment.url());
        for (int moves = 0; moves <= MAX_MOVES; moves++) {
            Response response = request(address);
            if (!isMove(response.code())) return contentOf(response);
            String location = response.header("Location");
            response.close();
            address = urls.downloadMove(address, location);
        }
        throw rejected();
    }

    private Response request(HttpUrl address) throws IOException {
        Call call = client.get().upload()
                .newCall(new Request.Builder().url(address).build());
        // 취소할 수 있게 먼저 내놓고 확인한다. 순서가 바뀌면 그 틈의 취소를 놓친다.
        pendingCall = call;
        requireWanted();
        Response response = call.execute();
        if (isStopped()) {
            response.close();
            throw new LmsCallGuard.CancelledException();
        }
        return response;
    }

    private void requireWanted() throws IOException {
        if (isStopped()) throw new LmsCallGuard.CancelledException();
    }

    private InputStream contentOf(Response response) throws IOException {
        if (!isFile(response.code(), response.header("Content-Type"))) {
            response.close();
            throw rejected();
        }
        return new Content(response.body().byteStream());
    }

    static boolean isMove(int code) {
        return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
    }

    /** 로그인 페이지는 성공 코드로 온다. 원래 HTML인 첨부와 구별할 수 없어 HTML은 모두 거절한다. */
    static boolean isFile(int code, String contentType) {
        boolean xhtml = contentType != null && contentType.trim().toLowerCase(Locale.ROOT)
                .startsWith("application/xhtml+xml");
        return code == 200 && !xhtml && !LmsError.isHtml(contentType);
    }

    /** @param expected 공지에 적힌 크기. 모르면 null이고 비교하지 않는다 */
    static boolean isSizeRight(Long expected, long received) {
        return expected == null || expected == received;
    }

    /** 끝까지 받지 않아도 적힌 크기와 다르다는 것을 알 수 있는지. */
    static boolean isTooLong(Long expected, long received) {
        return expected != null && received > expected;
    }

    private static IOException rejected() {
        return new LmsResponses.RejectedException(LmsError.Kind.BAD_RESPONSE);
    }

    private final class Content extends FilterInputStream {
        private final Thread reader = Thread.currentThread();
        private long received;

        Content(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) == -1 ? -1 : one[0] & 0xFF;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            requireWanted();
            int count = readOrStop(buffer, offset, length);
            if (count == -1) {
                if (!isSizeRight(attachment.size(), received)) throw rejected();
            } else {
                received += count;
                if (isTooLong(attachment.size(), received)) throw rejected();
            }
            return count;
        }

        // 취소로 끊긴 것도 통신 오류로 나오므로 취소인지부터 확인한다.
        private int readOrStop(byte[] buffer, int offset, int length) throws IOException {
            try {
                return in.read(buffer, offset, length);
            } catch (IOException e) {
                requireWanted();
                throw e;
            }
        }

        // 응답은 읽던 스레드에서만 닫을 수 있다. 화면 스레드에서 닫으면 남은 내용을 마저 읽으려 한다.
        @Override
        public void close() throws IOException {
            if (Thread.currentThread() == reader) {
                active.remove(AttachmentDownload.this);
                super.close();
            } else {
                cancel();
            }
        }
    }
}
