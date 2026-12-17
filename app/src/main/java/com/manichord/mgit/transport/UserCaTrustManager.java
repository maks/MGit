package com.manichord.mgit.transport;

import android.os.Build;

import androidx.annotation.RequiresApi;

import java.io.IOException;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Enumeration;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedTrustManager;

@RequiresApi(Build.VERSION_CODES.N)
final class UserCaTrustManager extends X509ExtendedTrustManager {
    private final X509ExtendedTrustManager platformTrust;
    private final X509ExtendedTrustManager userTrust;

    private UserCaTrustManager(X509ExtendedTrustManager platformTrust,
                               X509ExtendedTrustManager userTrust) {
        this.platformTrust = platformTrust;
        this.userTrust = userTrust;
    }

    static void configure(HttpsURLConnection connection) throws IOException {
        try {
            KeyStore androidStore = KeyStore.getInstance("AndroidCAStore");
            androidStore.load(null);
            KeyStore userStore = KeyStore.getInstance(KeyStore.getDefaultType());
            userStore.load(null);

            // AndroidCAStore exposes system and user entries with separate alias prefixes.
            for (Enumeration<String> aliases = androidStore.aliases(); aliases.hasMoreElements();) {
                String alias = aliases.nextElement();
                if (alias.startsWith("user:")) {
                    Certificate certificate = androidStore.getCertificate(alias);
                    if (certificate instanceof X509Certificate) {
                        userStore.setCertificateEntry(alias, certificate);
                    }
                }
            }
            if (userStore.size() == 0) {
                return;
            }

            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[]{
                    new UserCaTrustManager(trustManager(null), trustManager(userStore))
            }, null);
            connection.setSSLSocketFactory(context.getSocketFactory());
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
        } catch (CertificateException e) {
            userTrust.checkServerTrusted(chain, authType);
        }
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket)
            throws CertificateException {
        try {
            platformTrust.checkServerTrusted(chain, authType, socket);
        } catch (CertificateException e) {
            userTrust.checkServerTrusted(chain, authType, socket);
        }
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine)
            throws CertificateException {
        try {
            platformTrust.checkServerTrusted(chain, authType, engine);
        } catch (CertificateException e) {
            userTrust.checkServerTrusted(chain, authType, engine);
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
