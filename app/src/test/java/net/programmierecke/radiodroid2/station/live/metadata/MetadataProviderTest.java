package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/**
 * The services that can name the track of a channel.
 */
class MetadataProviderTest {

    @Test
    void theNameOfTheServiceIsRead() {
        assertSame(MetadataProvider.XMPLAYLIST, MetadataProvider.fromKey("xmplaylist"));
        assertSame(MetadataProvider.STELLARTUNER, MetadataProvider.fromKey("stellartuner"));
    }

    @Test
    void theNameIsReadWithSpacesAndWithAnyCase() {
        assertSame(MetadataProvider.STELLARTUNER, MetadataProvider.fromKey("  StellarTuner "));
        assertSame(MetadataProvider.XMPLAYLIST, MetadataProvider.fromKey("XMPLAYLIST"));
    }

    @Test
    void aNameThatIsNotKnownFallsBackToTheServiceWithoutAKey() {
        // A name that is not known is not a reason to stop the playback.
        assertSame(MetadataProvider.XMPLAYLIST, MetadataProvider.fromKey("something-else"));
        assertSame(MetadataProvider.XMPLAYLIST, MetadataProvider.fromKey(null));
        assertSame(MetadataProvider.XMPLAYLIST, MetadataProvider.fromKey(""));
    }

    @Test
    void theNameOfTheServiceIsUsedInTheLog() {
        assertEquals("xmplaylist", MetadataProvider.nameOf(MetadataSource.XMPLAYLIST));
        assertEquals("stellartuner", MetadataProvider.nameOf(MetadataSource.STELLARTUNER));
    }

    @Test
    void theKeyOfTheServiceIsTheNameOfTheSetting() {
        assertEquals("xmplaylist", MetadataProvider.XMPLAYLIST.getKey());
        assertEquals("stellartuner", MetadataProvider.STELLARTUNER.getKey());
    }
}
