package net.programmierecke.radiodroid2.station.add;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rule that says which hosts of a private network the search may ask.
 */
class PrivateAddressTest {

    @Test void aPlaceOfTheInternetIsAllowed() {
        assertTrue(PrivateAddress.isAllowed("https://ice1.somafm.com/groovesalad", "ice1.somafm.com"));
        assertTrue(PrivateAddress.isAllowed("http://example.org:8000/stream", "example.org"));
    }

    @Test void aHostOfTheNetworkOfTheUserIsRefused() {
        assertFalse(PrivateAddress.isAllowed("http://192.168.1.20/stream", "example.org"));
        assertFalse(PrivateAddress.isAllowed("http://10.0.0.5/stream", "example.org"));
        assertFalse(PrivateAddress.isAllowed("http://172.16.4.4/stream", "example.org"));
        assertFalse(PrivateAddress.isAllowed("http://169.254.169.254/latest/meta-data", "example.org"));
        assertFalse(PrivateAddress.isAllowed("http://127.0.0.1:8000/stream", "example.org"));
        assertFalse(PrivateAddress.isAllowed("http://localhost:8000/stream", "example.org"));
        assertFalse(PrivateAddress.isAllowed("http://[::1]:8000/stream", "example.org"));
        assertFalse(PrivateAddress.isAllowed("http://printer.local/stream", "example.org"));
    }

    @Test void theDoorOfTheUserStaysOpen() {
        // The station of the user may be in the network of the user.
        assertTrue(PrivateAddress.isAllowed("http://192.168.1.20:8000/stream", "http://192.168.1.20:8000/station"));
        assertTrue(PrivateAddress.isAllowed("http://127.0.0.1:8099/stream", "http://127.0.0.1:8099/station"));
    }

    @Test void anotherDoorOfTheHouseStaysClosed() {
        // The door of the user is the one door that stays open.
        assertFalse(PrivateAddress.isAllowed("http://192.168.1.21/stream", "http://192.168.1.20:8000/station"));
        assertFalse(PrivateAddress.isAllowed("http://127.0.0.1:9999/stream", "http://127.0.0.1:8099/station"));
    }

    @Test void anAddressWithoutAHostIsRefused() {
        assertFalse(PrivateAddress.isAllowed("", "example.org"));
        assertFalse(PrivateAddress.isAllowed(null, "example.org"));
        assertFalse(PrivateAddress.isAllowed("not an address", "example.org"));
    }

    @Test void theNameOfTheHostIsTakenOutOfTheAddress() {
        assertEquals("example.org", PrivateAddress.hostOf("https://example.org/stream?a=b"));
        assertEquals("example.org", PrivateAddress.hostOf("example.org:8000"));
        assertEquals("example.org", PrivateAddress.hostOf("https://name:secret@example.org/x"));
        assertEquals("127.0.0.1", PrivateAddress.hostOf("http://127.0.0.1:8099/station"));
        assertEquals("[::1]", PrivateAddress.hostOf("http://[::1]:8099/station"));
    }

    @Test void theDoorKeepsThePort() {
        assertEquals("127.0.0.1:8099", PrivateAddress.authorityOf("http://127.0.0.1:8099/station"));
        assertEquals("example.org", PrivateAddress.authorityOf("https://example.org/stream"));
        // The rule may be given a door that is already a door.
        assertEquals("127.0.0.1:8099", PrivateAddress.authorityOf("127.0.0.1:8099"));
    }

    @Test void thePrivateHostsAreRecognized() {
        assertTrue(PrivateAddress.isPrivate("10.1.2.3"));
        assertTrue(PrivateAddress.isPrivate("172.31.255.1"));
        assertFalse(PrivateAddress.isPrivate("172.32.0.1"));
        assertTrue(PrivateAddress.isPrivate("100.64.0.1"));
        assertTrue(PrivateAddress.isPrivate("fe80::1"));
        assertTrue(PrivateAddress.isPrivate("fd00::1"));
        assertFalse(PrivateAddress.isPrivate("example.org"));
        assertFalse(PrivateAddress.isPrivate("8.8.8.8"));
        assertFalse(PrivateAddress.isPrivate("172.15.0.1"));
    }
}
