/*
 * Copyright (C) 2013 Christian Halstrick <christian.halstrick@sap.com>
 * and other copyright owners as documented in the project's IP log.
 *
 * This program and the accompanying materials are made available
 * under the terms of the Eclipse Distribution License v1.0 which
 * accompanies this distribution, is reproduced below, and is
 * available at http://www.eclipse.org/org/documents/edl-v10.php
 *
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or
 * without modification, are permitted provided that the following
 * conditions are met:
 *
 * - Redistributions of source code must retain the above copyright
 *   notice, this list of conditions and the following disclaimer.
 *
 * - Redistributions in binary form must reproduce the above
 *   copyright notice, this list of conditions and the following
 *   disclaimer in the documentation and/or other materials provided
 *   with the distribution.
 *
 * - Neither the name of the Eclipse Foundation, Inc. nor the
 *   names of its contributors may be used to endorse or promote
 *   products derived from this software without specific prior
 *   written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND
 * CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES,
 * INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES
 * OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR
 * CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT
 * NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT,
 * STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF
 * ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

// This file was copied from JGit and modified to work inside the MGit package and to include an {@code install} function.

package com.manichord.mgit.transport;

import java.io.IOException;
import java.net.Proxy;
import java.net.URL;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;

import me.sheimi.sgit.preference.PreferenceHelper;

import org.eclipse.jgit.transport.HttpTransport;
import org.eclipse.jgit.transport.http.HttpConnection;
import org.eclipse.jgit.transport.http.HttpConnectionFactory;

/**
 * A factory returning instances of {@link MGitHttpConnection}
 *
 * @since 3.3
 */
public class MGitHttpConnectionFactory implements HttpConnectionFactory {
    private static SSLSocketFactory cachedRawSocketFactory;
    private static MGitSSLSocketFactory cachedWrappedSocketFactory;

    private final PreferenceHelper preferences;

    private MGitHttpConnectionFactory(PreferenceHelper preferences) {
        this.preferences = preferences;
    }

    @Override
    public HttpConnection create(URL url) throws IOException {
        return configureTrust(new MGitHttpConnection(url));
    }

    @Override
    public HttpConnection create(URL url, Proxy proxy) throws IOException {
        return configureTrust(new MGitHttpConnection(url, proxy));
    }

    private HttpConnection configureTrust(MGitHttpConnection connection) throws IOException {
        if (connection.wrappedUrlConnection instanceof HttpsURLConnection) {
            configureConnection((HttpsURLConnection) connection.wrappedUrlConnection,
                    preferences.trustUserCasForGit());
        }
        return connection;
    }

    static void configureConnection(HttpsURLConnection connection, boolean trustUserCas)
            throws IOException {
        if (trustUserCas) {
            UserCaTrustManager.configure(connection);
        }
        SSLSocketFactory socketFactory = connection.getSSLSocketFactory();
        if (!(socketFactory instanceof MGitSSLSocketFactory)) {
            connection.setSSLSocketFactory(wrapSocketFactory(socketFactory));
        }
    }

    private static synchronized MGitSSLSocketFactory wrapSocketFactory(SSLSocketFactory socketFactory) {
        if (cachedWrappedSocketFactory == null || cachedRawSocketFactory != socketFactory) {
            cachedRawSocketFactory = socketFactory;
            cachedWrappedSocketFactory = new MGitSSLSocketFactory(socketFactory);
        }
        return cachedWrappedSocketFactory;
    }

    public static void install(PreferenceHelper preferences) {
        HttpTransport.setConnectionFactory(new MGitHttpConnectionFactory(preferences));
    }
}
