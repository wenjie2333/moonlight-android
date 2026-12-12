package com.limelight.nvstream;

import org.junit.Test;
import java.net.SocketTimeoutException;
import javax.net.ssl.SSLHandshakeException;
import static com.limelight.nvstream.NvConnection.*;
import static com.limelight.nvstream.NvConnection.LaunchMode.*;
import static org.junit.Assert.*;

public class LaunchRetryTest {
    @Test public void lostReplyAfterLaunchOnlyAllowsResume() {
        var timeout = new SocketTimeoutException();
        assertEquals(QUERY_NETWORK_ERROR, networkFailure(timeout, INITIAL, false));
        assertEquals(RESUME_NETWORK_ERROR, networkFailure(timeout, INITIAL, true));
        assertEquals(RESUME_NETWORK_ERROR, networkFailure(timeout, RESUME, false));
        assertEquals(0, networkFailure(new SSLHandshakeException("certificate"), INITIAL, false));
    }

    @Test public void retriesNeverReplaceAnotherGame() {
        assertFalse(rejectSession(RETRY_QUERY, 0, 2));
        assertTrue(rejectSession(RETRY_QUERY, 1, 2));
        assertFalse(rejectSession(RETRY_QUERY, 2, 2));
        assertTrue(rejectSession(RESUME, 0, 2));
        assertTrue(rejectSession(RESUME, 1, 2));
        assertFalse(rejectSession(RESUME, 2, 2));
    }
}
