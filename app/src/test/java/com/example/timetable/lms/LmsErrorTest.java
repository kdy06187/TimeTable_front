package com.example.timetable.lms;

import com.google.gson.JsonSyntaxException;
import com.google.gson.stream.MalformedJsonException;

import org.junit.Test;

import java.io.EOFException;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.text.ParseException;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLProtocolException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class LmsErrorTest {

    @Test
    public void ofResponse_classifiesSuccessAndHtmlResponses() {
        assertNull(LmsError.ofResponse(200, null, "application/json; charset=utf-8", "{}", false));
        assertNull(LmsError.ofResponse(204, null, null, null, false));
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofResponse(200, null, "text/html; charset=utf-8", "<html>점검 중</html>", false));
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofResponse(200, null, " TEXT/HTML ", "<html></html>", false));
    }

    @Test
    public void ofResponse_classifiesRedirectAndBadRequest() {
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofResponse(301, null, null, null, false));
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofResponse(302, null, null, null, false));
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofResponse(400, null, "application/json", "{\"error\":\"bad\"}", false));
    }

    @Test
    public void ofResponse_classifiesAllFour401Cases() {
        assertEquals(LmsError.Kind.BAD_TOKEN,
                LmsError.ofResponse(401, null, null, null, true));
        assertEquals(LmsError.Kind.TOKEN_EXPIRED,
                LmsError.ofResponse(401, "Bearer realm=\"canvas\"", "application/json", "{}", false));
        assertEquals(LmsError.Kind.TOKEN_EXPIRED,
                LmsError.ofResponse(401, null, "application/json",
                        "{\"errors\":[{\"message\":\"INVALID ACCESS TOKEN.\"}]}", false));
        assertEquals(LmsError.Kind.NO_PERMISSION,
                LmsError.ofResponse(401, null, "application/json",
                        "{\"errors\":[{\"message\":\"user not authorized\"}]}", false));
    }

    @Test
    public void ofResponse_classifies403RateLimit429404And5xx() {
        assertEquals(LmsError.Kind.NO_PERMISSION,
                LmsError.ofResponse(403, null, "application/json", "{\"message\":\"forbidden\"}", false));
        assertEquals(LmsError.Kind.TOO_MANY,
                LmsError.ofResponse(403, null, "text/plain", "403 Forbidden (Rate Limit Exceeded)", false));
        assertEquals(LmsError.Kind.TOO_MANY,
                LmsError.ofResponse(429, null, null, null, false));
        assertEquals(LmsError.Kind.NOT_FOUND,
                LmsError.ofResponse(404, null, "application/json", "{\"message\":\"not found\"}", false));
        assertEquals(LmsError.Kind.SERVER,
                LmsError.ofResponse(500, null, null, null, false));
        assertEquals(LmsError.Kind.SERVER,
                LmsError.ofResponse(503, null, null, null, false));
    }

    @Test
    public void ofResponse_classifies403ByConnectingAndRateLimit() {
        assertEquals(LmsError.Kind.BAD_TOKEN,
                LmsError.ofResponse(403, null, "application/json", "{\"message\":\"forbidden\"}", true));
        assertEquals(LmsError.Kind.BAD_TOKEN,
                LmsError.ofResponse(403, null, null, null, true));
        assertEquals(LmsError.Kind.TOO_MANY,
                LmsError.ofResponse(403, null, "text/plain", "403 Forbidden (Rate Limit Exceeded)", true));
        assertEquals(LmsError.Kind.NO_PERMISSION,
                LmsError.ofResponse(403, null, "application/json", "{\"message\":\"forbidden\"}", false));
    }

    @Test
    public void ofResponse_handlesAllNullInputsSafely() {
        assertNull(LmsError.ofResponse(200, null, null, null, false));
        assertEquals(LmsError.Kind.NO_PERMISSION, LmsError.ofResponse(401, null, null, null, false));
        assertEquals(LmsError.Kind.NO_PERMISSION, LmsError.ofResponse(403, null, null, null, false));
        assertEquals(LmsError.Kind.BAD_RESPONSE, LmsError.ofResponse(418, null, null, null, false));
    }

    @Test
    public void ofException_classifiesNetworkDataAuthBlockedStorageAndNull() {
        assertEquals(LmsError.Kind.OFFLINE,
                LmsError.ofException(new UnknownHostException("lms.suwon.ac.kr")));
        assertEquals(LmsError.Kind.OFFLINE,
                LmsError.ofException(new SocketTimeoutException("timeout")));
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofException(new JsonSyntaxException("syntax")));
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofException(new MalformedJsonException("malformed")));
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofException(new EOFException("unexpected eof")));
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofException(new ParseException("bad time", 0)));
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofException(new LmsUrls.BlockedAddressException()));
        assertEquals(LmsError.Kind.TOKEN_EXPIRED,
                LmsError.ofException(new LmsAuthInterceptor.MissingTokenException()));
        assertEquals(LmsError.Kind.STORAGE,
                LmsError.ofException(new LmsTokenStore.StorageException(new IOException("keystore"))));
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofException(null));
    }

    @Test
    public void ofException_classifiesUnexpectedTokenAsBadResponse() {
        assertEquals(LmsError.Kind.BAD_RESPONSE,
                LmsError.ofException(new LmsClient.UnexpectedTokenException()));
    }

    @Test
    public void ofException_distinguishesSaveExceptionFromStorageException() {
        assertEquals(LmsError.Kind.SAVE_FAILED,
                LmsError.ofException(new LmsTokenStore.SaveException(new IOException("disk full"))));
        assertEquals(LmsError.Kind.STORAGE,
                LmsError.ofException(new LmsTokenStore.StorageException(new IOException("keystore busy"))));
    }

    @Test
    public void ofException_classifiesSslVerificationErrorsAsUnsafeConnectionAndOtherSslAsOffline() {
        assertEquals(LmsError.Kind.UNSAFE_CONNECTION,
                LmsError.ofException(new SSLHandshakeException("certificate check failed")));
        assertEquals(LmsError.Kind.UNSAFE_CONNECTION,
                LmsError.ofException(new SSLPeerUnverifiedException("hostname mismatch")));
        assertEquals(LmsError.Kind.OFFLINE,
                LmsError.ofException(new SSLException("connection reset")));
        assertEquals(LmsError.Kind.OFFLINE,
                LmsError.ofException(new SSLProtocolException("protocol error")));
    }

    @Test
    public void kindMessages_areNonBlankForAllKinds() {
        for (LmsError.Kind kind : LmsError.Kind.values()) {
            assertNotNull(kind.message());
            assertFalse(kind.message().trim().isEmpty());
        }
    }
}
