package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Where the information about the track that is playing came from.
 */
class MetadataSourceTest {

    @Test
    void theTrackOfTheStreamIsNotFromAnOutsideService() {
        assertFalse(MetadataSource.NONE.isExternalService());
        assertFalse(MetadataSource.STREAM.isExternalService());
        assertFalse(MetadataSource.STREAM_ID3.isExternalService());
        assertFalse(MetadataSource.STATION_FALLBACK.isExternalService());
    }

    @Test
    void theTrackOfTheServiceIsFromAnOutsideService() {
        assertTrue(MetadataSource.XMPLAYLIST.isExternalService());
    }

    @Test
    void thePlaceOfTheValueDoesNotChange() {
        // The player writes the source into the saved state by its place in
        // the list, so a value that is already saved keeps its meaning.
        assertEquals(0, MetadataSource.NONE.ordinal());
        assertEquals(1, MetadataSource.STREAM.ordinal());
        assertEquals(2, MetadataSource.STREAM_ID3.ordinal());
        assertEquals(3, MetadataSource.XMPLAYLIST.ordinal());
        assertEquals(4, MetadataSource.STATION_FALLBACK.ordinal());
        assertEquals(5, MetadataSource.STELLARTUNER.ordinal());
        assertEquals(6, MetadataSource.DISCOVERY.ordinal());
        assertEquals(7, MetadataSource.CUSTOM_URL.ordinal());
        assertEquals(8, MetadataSource.SRM.ordinal());
        assertTrue(MetadataSource.SRM.requiresVerificationToPublish());
        assertFalse(MetadataSource.CUSTOM_URL.requiresVerificationToPublish());
    }
}
