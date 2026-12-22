package com.example.timetable.viewmodel;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.timetable.lms.LmsCacheStore;
import com.example.timetable.lms.LmsError;
import com.example.timetable.lms.LmsRepository;
import com.example.timetable.lms.LmsTokenStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LmsViewModelTest {

    private static final Executor DIRECT = Runnable::run;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private MockWebServer server;
    private LmsCacheStore cacheStore;
    private FakeTokenStore tokenStore;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        cacheStore = new LmsCacheStore(tempFolder.newFolder("lms"));
        tokenStore = new FakeTokenStore();
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void init_startsInCheckingThenLoadsInitialStatus() {
        ManualExecutor background = new ManualExecutor();
        LmsViewModel viewModel = new LmsViewModel(createRepository(background));

        assertEquals(LmsRepository.Status.CHECKING, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.NONE, viewModel.getWork().getValue());

        background.runAll();

        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
    }

    @Test
    public void init_readsConnectedStatusWhenAlreadyConnected() {
        tokenStore.seed("fake-existing-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT));

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.NONE, viewModel.getWork().getValue());
    }

    @Test
    public void connect_calledTwiceWhileInProgress_sendsOnlyOneRequest() throws Exception {
        server.enqueue(jsonOk("{\"id\":101}"));
        server.enqueue(jsonOk("{\"id\":202}"));

        ManualExecutor background = new ManualExecutor();
        LmsViewModel viewModel = new LmsViewModel(createRepository(background));
        background.runAll();

        viewModel.connect("fake-first-token");
        assertEquals(LmsViewModel.Work.CONNECTING, viewModel.getWork().getValue());

        viewModel.connect("fake-second-token");

        background.runAll();

        assertEquals(1, server.getRequestCount());
        RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("Bearer fake-first-token", request.getHeader("Authorization"));
        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.NONE, viewModel.getWork().getValue());
    }

    @Test
    public void connect_onSuccess_emitsConnectedEventOnlyOnce() {
        server.enqueue(jsonOk("{\"id\":101}"));
        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT));

        viewModel.connect("fake-good-token");

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.NONE, viewModel.getWork().getValue());
        assertNull(viewModel.getErrorMessage().getValue());

        Event<Boolean> event = viewModel.getConnectedEvent().getValue();
        assertNotNull(event);
        assertEquals(Boolean.TRUE, event.getContentIfNotHandled());
        assertNull(event.getContentIfNotHandled());
    }

    @Test
    public void connect_onFailure_setsErrorMessageWithoutEmittingConnectedEvent() {
        server.enqueue(new MockResponse().setResponseCode(401));
        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT));

        viewModel.connect("fake-wrong-token");

        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.NONE, viewModel.getWork().getValue());
        assertEquals(LmsError.Kind.BAD_TOKEN.message(), viewModel.getErrorMessage().getValue());
        assertNull(viewModel.getConnectedEvent().getValue());
    }

    @Test
    public void disconnect_whenPartiallyFailed_setsDisconnectIncompleteTrueAndAllowsRetry() {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        // 파일은 지워져 상태가 미연결로 읽혀도 열쇠 삭제가 실패한 상황을 흉내 낸다.
        tokenStore.setClearBehavior(false, LmsTokenStore.State.NONE);

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT));
        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());

        viewModel.disconnect();

        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.NONE, viewModel.getWork().getValue());
        assertEquals(Boolean.TRUE, viewModel.getDisconnectIncomplete().getValue());
        assertEquals(LmsViewModel.DISCONNECT_INCOMPLETE, viewModel.getErrorMessage().getValue());
        assertNull(viewModel.getNotice().getValue());

        tokenStore.setClearBehavior(true, LmsTokenStore.State.NONE);
        viewModel.disconnect();

        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.NONE, viewModel.getWork().getValue());
        assertEquals(Boolean.FALSE, viewModel.getDisconnectIncomplete().getValue());
        assertNull(viewModel.getErrorMessage().getValue());
        assertEquals(LmsViewModel.TOKEN_STILL_IN_LMS, viewModel.getNotice().getValue());
        assertEquals(2, tokenStore.clearCalls());
    }

    @Test
    public void startingNewWork_clearsPreviousErrorAndNoticeMessages() {
        server.enqueue(new MockResponse().setResponseCode(500));
        server.enqueue(jsonOk("{\"id\":303}"));

        ManualExecutor background = new ManualExecutor();
        LmsViewModel viewModel = new LmsViewModel(createRepository(background));
        background.runAll();

        viewModel.connect("fake-token-fail");
        background.runAll();
        assertEquals(LmsError.Kind.SERVER.message(), viewModel.getErrorMessage().getValue());

        viewModel.showNotice("이전 안내 문구");
        assertNotNull(viewModel.getNotice().getValue());

        viewModel.connect("fake-token-retry");

        assertNull(viewModel.getErrorMessage().getValue());
        assertNull(viewModel.getNotice().getValue());
        assertEquals(LmsViewModel.Work.CONNECTING, viewModel.getWork().getValue());

        background.runAll();
        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());

        viewModel.disconnect();
        background.runAll();
        assertEquals(LmsViewModel.TOKEN_STILL_IN_LMS, viewModel.getNotice().getValue());

        viewModel.disconnect();
        assertNull(viewModel.getNotice().getValue());
        assertNull(viewModel.getErrorMessage().getValue());
        background.runAll();
    }

    @Test
    public void connect_onSuccess_resetsDisconnectIncompleteFlag() {
        tokenStore.seed("fake-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));
        tokenStore.setClearBehavior(false, LmsTokenStore.State.NONE);

        LmsViewModel viewModel = new LmsViewModel(createRepository(DIRECT));
        viewModel.disconnect();
        assertEquals(Boolean.TRUE, viewModel.getDisconnectIncomplete().getValue());

        server.enqueue(jsonOk("{\"id\":404}"));
        viewModel.connect("fake-new-token");

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertFalse(Boolean.TRUE.equals(viewModel.getDisconnectIncomplete().getValue()));
    }

    @Test
    public void refreshStatus_whenReloading_clearsPreviousErrorAndNoticeMessages() {
        server.enqueue(new MockResponse().setResponseCode(500));

        ManualExecutor background = new ManualExecutor();
        LmsViewModel viewModel = new LmsViewModel(createRepository(background));
        background.runAll();

        viewModel.connect("fake-token-fail");
        background.runAll();
        assertEquals(LmsError.Kind.SERVER.message(), viewModel.getErrorMessage().getValue());

        viewModel.showNotice("이전 안내 문구");
        assertEquals("이전 안내 문구", viewModel.getNotice().getValue());

        tokenStore.seed("fake-existing-token", LmsTokenStore.State.OK);
        assertTrue(cacheStore.saveSettings(new LmsCacheStore.Settings(10L, false)));

        viewModel.refreshStatus();

        assertEquals(LmsRepository.Status.CHECKING, viewModel.getStatus().getValue());
        assertNull(viewModel.getErrorMessage().getValue());
        assertNull(viewModel.getNotice().getValue());

        background.runAll();

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertNull(viewModel.getErrorMessage().getValue());
        assertNull(viewModel.getNotice().getValue());
    }

    @Test
    public void refreshStatus_whileWorking_keepsMessagesAndStatusUnchanged() {
        server.enqueue(jsonOk("{\"id\":505}"));

        ManualExecutor background = new ManualExecutor();
        LmsViewModel viewModel = new LmsViewModel(createRepository(background));
        background.runAll();
        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());

        viewModel.connect("fake-inflight-token");
        assertEquals(LmsViewModel.Work.CONNECTING, viewModel.getWork().getValue());
        viewModel.showNotice("연결 중 안내 문구");

        viewModel.refreshStatus();

        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.CONNECTING, viewModel.getWork().getValue());
        assertEquals("연결 중 안내 문구", viewModel.getNotice().getValue());

        background.runAll();
        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.NONE, viewModel.getWork().getValue());

        viewModel.disconnect();
        assertEquals(LmsViewModel.Work.DISCONNECTING, viewModel.getWork().getValue());
        viewModel.showNotice("해제 중 안내 문구");

        viewModel.refreshStatus();

        assertEquals(LmsRepository.Status.CONNECTED, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.DISCONNECTING, viewModel.getWork().getValue());
        assertEquals("해제 중 안내 문구", viewModel.getNotice().getValue());

        background.runAll();
        assertEquals(LmsRepository.Status.NOT_CONNECTED, viewModel.getStatus().getValue());
        assertEquals(LmsViewModel.Work.NONE, viewModel.getWork().getValue());
    }

    private LmsRepository createRepository(Executor background) {
        return new LmsRepository(server.url("/"), tokenStore, cacheStore, background, DIRECT,
                System::currentTimeMillis);
    }

    private static MockResponse jsonOk(String body) {
        return new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .setBody(body);
    }

    private static final class ManualExecutor implements Executor {
        private final Queue<Runnable> tasks = new ArrayDeque<>();

        @Override
        public void execute(Runnable command) {
            tasks.add(command);
        }

        void runAll() {
            while (!tasks.isEmpty()) {
                tasks.poll().run();
            }
        }
    }

    private static final class FakeTokenStore implements LmsRepository.TokenStore {
        private String savedToken;
        private LmsTokenStore.State currentState = LmsTokenStore.State.NONE;
        private boolean clearReturnValue = true;
        private LmsTokenStore.State stateAfterClear = LmsTokenStore.State.NONE;
        private int clearCalls;

        void seed(String token, LmsTokenStore.State state) {
            this.savedToken = token;
            this.currentState = state;
        }

        void setClearBehavior(boolean returnValue, LmsTokenStore.State stateAfterClear) {
            this.clearReturnValue = returnValue;
            this.stateAfterClear = stateAfterClear;
        }

        int clearCalls() {
            return clearCalls;
        }

        @Override
        public void save(String token) throws IOException {
            this.savedToken = token;
            this.currentState = LmsTokenStore.State.OK;
        }

        // 이 테스트는 연결 상태만 보므로, 연결 뒤에 따라오는 과제 요청은 보내기 전에 막는다.
        @Override
        public String token() throws IOException {
            throw new IOException("과제를 받지 않는 테스트");
        }

        @Override
        public LmsTokenStore.State state() {
            return currentState;
        }

        @Override
        public boolean clear() {
            clearCalls++;
            if (stateAfterClear == LmsTokenStore.State.NONE) {
                savedToken = null;
            }
            currentState = stateAfterClear;
            return clearReturnValue;
        }
    }
}
