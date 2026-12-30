package com.manichord.mgit.transport;

import java.io.IOException;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedTrustManager;

final class UserCaTrustManager extends X509ExtendedTrustManager {
    private static byte[] cachedUserCasDigest;
    private static SSLSocketFactory cachedSocketFactory;

    private final X509ExtendedTrustManager platformTrust;
    private final X509ExtendedTrustManager userTrust;

    UserCaTrustManager(X509ExtendedTrustManager platformTrust,
                       X509ExtendedTrustManager userTrust) {
        this.platformTrust = platformTrust;
        this.userTrust = userTrust;
    }

    static void configure(HttpsURLConnection connection) throws IOException {
        SSLSocketFactory socketFactory = getSocketFactory();
        if (socketFactory != null) {
            connection.setSSLSocketFactory(socketFactory);
        }
    }

    static synchronized SSLSocketFactory getSocketFactory() throws IOException {
        try {
            KeyStore androidStore = KeyStore.getInstance("AndroidCAStore");
            androidStore.load(null);

            // AndroidCAStore exposes system and user entries with separate alias prefixes.
            List<String> userAliases = new ArrayList<>();
            for (Enumeration<String> aliases = androidStore.aliases(); aliases.hasMoreElements();) {
                String alias = aliases.nextElement();
                if (alias.startsWith("user:")) {
                    userAliases.add(alias);
                }
            }
            if (userAliases.isEmpty()) {
                cachedUserCasDigest = null;
                cachedSocketFactory = null;
                return null;
            }

            Collections.sort(userAliases);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            KeyStore userStore = KeyStore.getInstance(KeyStore.getDefaultType());
            userStore.load(null);
            for (String alias : userAliases) {
                Certificate certificate = androidStore.getCertificate(alias);
                if (certificate instanceof X509Certificate) {
                    userStore.setCertificateEntry(alias, certificate);
                    digest.update(alias.getBytes());
                    digest.update(certificate.getEncoded());
                }
            }
            if (userStore.size() == 0) {
                cachedUserCasDigest = null;
                cachedSocketFactory = null;
                return null;
            }

            byte[] currentDigest = digest.digest();
            if (cachedSocketFactory != null && Arrays.equals(cachedUserCasDigest, currentDigest)) {
                return cachedSocketFactory;
            }

            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[]{
                    new UserCaTrustManager(trustManager(null), trustManager(userStore))
            }, null);
            cachedUserCasDigest = currentDigest;
            cachedSocketFactory = new MGitSSLSocketFactory(context.getSocketFactory());
            return cachedSocketFactory;
        } catch (GeneralSecurityException e) {
            throw new IOException("Unable to configure Android user CA trust", e);
        }
    }

    private static X509ExtendedTrustManager trustManager(KeyStore store)
            throws GeneralSecurityException {
        TrustManagerFactory factory = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm());
        factory.init(store);
        for (TrustManager manager : factory.getTrustManagers()) {
            if (manager instanceof X509ExtendedTrustManager) {
                return (X509ExtendedTrustManager) manager;
            }
        }
        throw new GeneralSecurityException("No Android X.509 trust manager available");
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType)
            throws CertificateException {
        try {
            platformTrust.checkServerTrusted(chain, authType);
        } catch (CertificateException platformException) {
            try {
                userTrust.checkServerTrusted(chain, authType);
            } catch (CertificateException userException) {
                platformException.addSuppressed(userException);
                throw platformException;
            }
        }
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket)
            throws CertificateException {
        try {
            platformTrust.checkServerTrusted(chain, authType, socket);
        } catch (CertificateException platformException) {
            try {
                userTrust.checkServerTrusted(chain, authType, socket);
            } catch (CertificateException userException) {
                platformException.addSuppressed(userException);
                throw platformException;
            }
        }
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine)
            throws CertificateException {
        try {
            platformTrust.checkServerTrusted(chain, authType, engine);
        } catch (CertificateException platformException) {
            try {
                userTrust.checkServerTrusted(chain, authType, engine);
            } catch (CertificateException userException) {
                platformException.addSuppressed(userException);
                throw platformException;
            }
        }
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType)
            throws CertificateException {
        platformTrust.checkClientTrusted(chain, authType);
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket)
            throws CertificateException {
        platformTrust.checkClientTrusted(chain, authType, socket);
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine)
            throws CertificateException {
        platformTrust.checkClientTrusted(chain, authType, engine);
    }

    @Override
    public X509Certificate[] getAcceptedIssuers() {
        return platformTrust.getAcceptedIssuers();
    }
}
