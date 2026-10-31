package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;
import java.net.InetAddress;
import okhttp3.HttpUrl;
import org.junit.jupiter.api.Test;

class DiscoverySecurityTest {
    @Test void publicDestinationsOnly() throws Exception {
        for (String ip : new String[] {"0.0.0.0", "127.0.0.1", "10.0.0.1", "172.16.0.1", "192.168.1.1",
                "169.254.169.254", "100.64.0.1", "224.0.0.1", "::1", "fc00::1", "fe80::1", "2001:db8::1"}) {
            assertFalse(DiscoverySecurity.publicAddress(InetAddress.getByName(ip)), ip);
        }
        assertTrue(DiscoverySecurity.publicAddress(InetAddress.getByName("8.8.8.8")));
        assertTrue(DiscoverySecurity.publicAddress(InetAddress.getByName("2606:4700:4700::1111")));
    }
    @Test void authenticatedAndPrivateStreamNamesAreNotProbed() {
        for (String url : new String[] {"https://user:secret@radio.example.org/live", "http://localhost/live",
                "http://nas.local/live", "http://nas.internal/live", "http://radio.example.org/live?token=secret",
                "http://radio.example.org/live#token"}) {
            assertFalse(DiscoverySecurity.allowedUrl(HttpUrl.get(url)), url);
        }
        assertTrue(DiscoverySecurity.allowedUrl(HttpUrl.get("https://radio.example.org:8443/live")));
        assertFalse(DiscoverySecurity.allowedUrl(null));
    }
    @Test void pollingHasFiniteBackoff() {
        assertEquals(30, MetadataDiscovery.pollDelaySeconds(0));
        assertEquals(120, MetadataDiscovery.pollDelaySeconds(1));
        assertEquals(240, MetadataDiscovery.pollDelaySeconds(2));
        assertEquals(900, MetadataDiscovery.pollDelaySeconds(99));
    }
}
