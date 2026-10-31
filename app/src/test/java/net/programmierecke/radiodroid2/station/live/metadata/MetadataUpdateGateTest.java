package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class MetadataUpdateGateTest {
    @Test void repeatedTagsAndHlsHeadersDoNotRepublish() {
        MetadataUpdateGate gate = new MetadataUpdateGate();
        assertTrue(gate.changed(true, new Object[] {null}));
        for (int i=0;i<100;i++) assertFalse(gate.changed(true, new Object[] {null}));
        assertTrue(gate.changed(false, new Object[] {16000,128,"Station"}));
        assertFalse(gate.changed(false, new Object[] {16000,128,"Station"}));
    }
    @Test void sessionSongArtistStationAndArtworkChangesArePublished() {
        MetadataUpdateGate gate = new MetadataUpdateGate();
        Object artwork = new Object();
        assertTrue(gate.changed("Song", "Artist", "Station", artwork));
        assertFalse(gate.changed("Song", "Artist", "Station", artwork));
        assertTrue(gate.changed("Song", "Other", "Station", artwork));
        assertTrue(gate.changed("Song", "Other", "Another station", artwork));
        assertTrue(gate.changed("Song", "Other", "Another station", new Object()));
    }
    @Test void stationChangeResetsHeaderSnapshot() {
        MetadataUpdateGate gate = new MetadataUpdateGate();
        assertTrue(gate.changed("same"));
        assertFalse(gate.changed("same"));
        gate.reset();
        assertTrue(gate.changed("same"));
    }
}
