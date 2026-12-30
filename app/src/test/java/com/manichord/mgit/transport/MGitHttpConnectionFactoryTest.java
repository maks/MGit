package com.manichord.mgit.transport;

import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.URL;
import java.security.Principal;
import java.security.cert.Certificate;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSocketFactory;

public class MGitHttpConnectionFactoryTest {

    @Test
    public void wrapsDefaultSocketFactoryWhenUserCasDisabled() throws Exception {
        StubHttpsURLConnection connection = new StubHttpsURLConnection(new URL("https://example.com"));

        MGitHttpConnectionFactory.configureConnection(connection, false);

        assertTrue(connection.getSSLSocketFactory() instanceof MGitSSLSocketFactory);
    }

    @Test
    public void doesNotDoubleWrapMGitSSLSocketFactory() throws Exception {
        StubHttpsURLConnection connection = new StubHttpsURLConnection(new URL("https://example.com"));
        MGitSSLSocketFactory existing = new MGitSSLSocketFactory(
                (SSLSocketFactory) SSLSocketFactory.getDefault());
        connection.setSSLSocketFactory(existing);

        MGitHttpConnectionFactory.configureConnection(connection, false);

        assertSame(existing, connection.getSSLSocketFactory());
    }

    @Test
    public void reusesCachedMGitSSLSocketFactoryAcrossConnections() throws Exception {
        StubHttpsURLConnection first = new StubHttpsURLConnection(new URL("https://example.com"));
        StubHttpsURLConnection second = new StubHttpsURLConnection(new URL("https://example.com"));

        MGitHttpConnectionFactory.configureConnection(first, false);
        MGitHttpConnectionFactory.configureConnection(second, false);

        assertSame(first.getSSLSocketFactory(), second.getSSLSocketFactory());
    }

    private static final class StubHttpsURLConnection extends HttpsURLConnection {
        StubHttpsURLConnection(URL url) {
            super(url);
        }

        @Override
        public String getCipherSuite() {
            return null;
        }

        @Override
        public Certificate[] getLocalCertificates() {
            return new Certificate[0];
        }

        @Override
        public Certificate[] getServerCertificates() throws SSLPeerUnverifiedException {
            return new Certificate[0];
        }

        @Override
        public Principal getPeerPrincipal() throws SSLPeerUnverifiedException {
            return null;
        }

        @Override
        public void disconnect() {
        }

        @Override
        public boolean usingProxy() {
            return false;
        }

        @Override
        public void connect() {
        }
    }
}
