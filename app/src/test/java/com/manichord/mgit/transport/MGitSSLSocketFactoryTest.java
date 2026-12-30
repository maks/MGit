package com.manichord.mgit.transport;

import static org.junit.Assert.assertArrayEquals;

import org.junit.Test;

public class MGitSSLSocketFactoryTest {

    @Test
    public void selectsTls13AndTls12InOrderAndDropsOlderProtocols() {
        String[] supported = new String[]{"SSLv3", "TLSv1", "TLSv1.1", "TLSv1.2", "TLSv1.3"};
        assertArrayEquals(
                new String[]{"TLSv1.3", "TLSv1.2"},
                MGitSSLSocketFactory.selectEnabledProtocols(supported));
    }

    @Test
    public void intersectsWhenOnlyTls12IsSupported() {
        String[] supported = new String[]{"TLSv1", "TLSv1.1", "TLSv1.2"};
        assertArrayEquals(
                new String[]{"TLSv1.2"},
                MGitSSLSocketFactory.selectEnabledProtocols(supported));
    }

    @Test(expected = IllegalStateException.class)
    public void failsClosedWhenNoTls12OrNewerProtocolIsSupported() {
        MGitSSLSocketFactory.selectEnabledProtocols(new String[]{"SSLv3", "TLSv1", "TLSv1.1"});
    }
}
