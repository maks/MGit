package com.manichord.mgit.transport;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.net.Socket;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;

import javax.net.ssl.SSLEngine;
import javax.net.ssl.X509ExtendedTrustManager;

public class UserCaTrustManagerTest {

    private static final X509Certificate[] EMPTY_CHAIN = new X509Certificate[0];
    private static final String AUTH_TYPE = "ECDHE_RSA";

    @Test
    public void checkServerTrustedAcceptsPlatformWithoutCallingUser() throws Exception {
        RecordingTrustManager platform = new RecordingTrustManager(null);
        RecordingTrustManager user = new RecordingTrustManager(null);
        UserCaTrustManager manager = new UserCaTrustManager(platform, user);

        manager.checkServerTrusted(EMPTY_CHAIN, AUTH_TYPE);
        manager.checkServerTrusted(EMPTY_CHAIN, AUTH_TYPE, (Socket) null);
        manager.checkServerTrusted(EMPTY_CHAIN, AUTH_TYPE, (SSLEngine) null);

        assertEquals(3, platform.serverCalls);
        assertEquals(0, user.serverCalls);
    }

    @Test
    public void checkServerTrustedFallsBackToUserTrust() throws Exception {
        RecordingTrustManager platform = new RecordingTrustManager(
                new CertificateException("platform rejected"));
        RecordingTrustManager user = new RecordingTrustManager(null);
        UserCaTrustManager manager = new UserCaTrustManager(platform, user);

        manager.checkServerTrusted(EMPTY_CHAIN, AUTH_TYPE);
        manager.checkServerTrusted(EMPTY_CHAIN, AUTH_TYPE, (Socket) null);
        manager.checkServerTrusted(EMPTY_CHAIN, AUTH_TYPE, (SSLEngine) null);

        assertEquals(3, platform.serverCalls);
        assertEquals(3, user.serverCalls);
    }

    @Test
    public void checkServerTrustedPreservesPlatformExceptionAndSuppressesUserException() {
        CertificateException platformError = new CertificateException("Certificate expired");
        CertificateException userError = new CertificateException("Trust anchor not found");
        RecordingTrustManager platform = new RecordingTrustManager(platformError);
        RecordingTrustManager user = new RecordingTrustManager(userError);
        UserCaTrustManager manager = new UserCaTrustManager(platform, user);

        assertThrowsWithSuppressed(platformError, userError,
                () -> manager.checkServerTrusted(EMPTY_CHAIN, AUTH_TYPE));
        assertThrowsWithSuppressed(platformError, userError,
                () -> manager.checkServerTrusted(EMPTY_CHAIN, AUTH_TYPE, (Socket) null));
        assertThrowsWithSuppressed(platformError, userError,
                () -> manager.checkServerTrusted(EMPTY_CHAIN, AUTH_TYPE, (SSLEngine) null));
    }

    @Test
    public void checkClientTrustedNeverFallsBackToUserTrust() {
        CertificateException platformError = new CertificateException("Client cert rejected");
        RecordingTrustManager platform = new RecordingTrustManager(platformError);
        RecordingTrustManager user = new RecordingTrustManager(null);
        UserCaTrustManager manager = new UserCaTrustManager(platform, user);

        try {
            manager.checkClientTrusted(EMPTY_CHAIN, AUTH_TYPE);
            fail("Expected CertificateException");
        } catch (CertificateException e) {
            assertSame(platformError, e);
        }

        try {
            manager.checkClientTrusted(EMPTY_CHAIN, AUTH_TYPE, (Socket) null);
            fail("Expected CertificateException");
        } catch (CertificateException e) {
            assertSame(platformError, e);
        }

        try {
            manager.checkClientTrusted(EMPTY_CHAIN, AUTH_TYPE, (SSLEngine) null);
            fail("Expected CertificateException");
        } catch (CertificateException e) {
            assertSame(platformError, e);
        }

        assertEquals(3, platform.clientCalls);
        assertEquals(0, user.clientCalls);
        assertFalse(user.serverCalls > 0);
    }

    private interface ThrowingRunnable {
        void run() throws CertificateException;
    }

    private static void assertThrowsWithSuppressed(CertificateException expectedPrimary,
                                                   CertificateException expectedSuppressed,
                                                   ThrowingRunnable action) {
        try {
            action.run();
            fail("Expected CertificateException");
        } catch (CertificateException e) {
            assertSame(expectedPrimary, e);
            Throwable[] suppressed = e.getSuppressed();
            assertTrue("Expected suppressed user exception", suppressed.length >= 1);
            assertSame(expectedSuppressed, suppressed[suppressed.length - 1]);
        }
    }

    private static final class RecordingTrustManager extends X509ExtendedTrustManager {
        private final CertificateException toThrow;
        int serverCalls;
        int clientCalls;

        RecordingTrustManager(CertificateException toThrow) {
            this.toThrow = toThrow;
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType)
                throws CertificateException {
            serverCalls++;
            if (toThrow != null) {
                throw toThrow;
            }
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket)
                throws CertificateException {
            serverCalls++;
            if (toThrow != null) {
                throw toThrow;
            }
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine)
                throws CertificateException {
            serverCalls++;
            if (toThrow != null) {
                throw toThrow;
            }
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType)
                throws CertificateException {
            clientCalls++;
            if (toThrow != null) {
                throw toThrow;
            }
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket)
                throws CertificateException {
            clientCalls++;
            if (toThrow != null) {
                throw toThrow;
            }
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine)
                throws CertificateException {
            clientCalls++;
            if (toThrow != null) {
                throw toThrow;
            }
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return EMPTY_CHAIN;
        }
    }
}
