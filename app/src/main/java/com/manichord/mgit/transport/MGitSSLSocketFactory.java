package com.manichord.mgit.transport;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;


public class MGitSSLSocketFactory extends SSLSocketFactory {

    private final SSLSocketFactory wrappedSSLSocketFactory;
    private static final String[] enabledProtocols = new String[] {"TLSv1.3", "TLSv1.2"};

    public MGitSSLSocketFactory(SSLSocketFactory wrapped) {
        wrappedSSLSocketFactory = wrapped;
    }

    @Override
    public String[] getDefaultCipherSuites() {
        return wrappedSSLSocketFactory.getDefaultCipherSuites();
    }

    @Override
    public String[] getSupportedCipherSuites() {
        return wrappedSSLSocketFactory.getSupportedCipherSuites();
    }

    @Override
    public Socket createSocket() throws IOException {
        return modifySocket(wrappedSSLSocketFactory.createSocket());
    }

    @Override
    public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
        return modifySocket(wrappedSSLSocketFactory.createSocket(s, host, port, autoClose));
    }

    @Override
    public Socket createSocket(String host, int port) throws IOException, UnknownHostException {
        return modifySocket(wrappedSSLSocketFactory.createSocket(host, port));
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException, UnknownHostException {
        return modifySocket(wrappedSSLSocketFactory.createSocket(host, port, localHost, localPort));
    }

    @Override
    public Socket createSocket(InetAddress host, int port) throws IOException {
        return modifySocket(wrappedSSLSocketFactory.createSocket(host, port));
    }

    @Override
    public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
        return modifySocket(wrappedSSLSocketFactory.createSocket(address, port, localAddress, localPort));
    }


    private Socket modifySocket(Socket socket) {
        if (socket instanceof SSLSocket) {
            SSLSocket sslSocket = (SSLSocket) socket;
            sslSocket.setEnabledProtocols(selectEnabledProtocols(sslSocket.getSupportedProtocols()));
        }
        return socket;
    }

    static String[] selectEnabledProtocols(String[] supportedProtocols) {
        List<String> selected = new ArrayList<>();
        for (String protocol : enabledProtocols) {
            for (String supported : supportedProtocols) {
                if (protocol.equals(supported)) {
                    selected.add(protocol);
                    break;
                }
            }
        }
        if (selected.isEmpty()) {
            throw new IllegalStateException("No supported TLS 1.2+ protocols available");
        }
        return selected.toArray(new String[0]);
    }
}
