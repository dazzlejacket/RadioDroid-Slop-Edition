package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/**
 * The choice of the service that names the track.
 */
class MetadataProviderChoiceTest {

    private static ProviderTrack track(MetadataSource source, String title) {
        return new ProviderTrack(source, "An Artist", title, 1_000L, "a-channel", "2");
    }

    @Test
    void theServiceThatTheUserPutFirstWins() {
        ProviderTrack xmPlaylist = track(MetadataSource.XMPLAYLIST, "From xmplaylist");
        ProviderTrack stellarTuner = track(MetadataSource.STELLARTUNER, "From StellarTunerLog");

        ProviderTrack chosen = MetadataProviderChoice.choose(MetadataProvider.XMPLAYLIST,
                xmPlaylist, stellarTuner);

        assertNotNull(chosen);
        assertSame(xmPlaylist, chosen);
    }

    @Test
    void theOtherServiceWinsWhenTheUserPutItFirst() {
        ProviderTrack xmPlaylist = track(MetadataSource.XMPLAYLIST, "From xmplaylist");
        ProviderTrack stellarTuner = track(MetadataSource.STELLARTUNER, "From StellarTunerLog");

        ProviderTrack chosen = MetadataProviderChoice.choose(MetadataProvider.STELLARTUNER,
                stellarTuner, xmPlaylist);

        assertNotNull(chosen);
        assertSame(stellarTuner, chosen);
    }

    @Test
    void theOtherServiceIsTheWayOutWhenTheFirstOneHasNothingToSay() {
        ProviderTrack xmPlaylist = track(MetadataSource.XMPLAYLIST, "From xmplaylist");
        ProviderTrack stellarTuner = track(MetadataSource.STELLARTUNER, "From StellarTunerLog");

        ProviderTrack chosen = MetadataProviderChoice.choose(MetadataProvider.STELLARTUNER,
                null, xmPlaylist);

        assertNotNull(chosen);
        assertSame(xmPlaylist, chosen);
    }

    @Test
    void aTrackWithoutANameIsNotShown() {
        ProviderTrack empty = new ProviderTrack(MetadataSource.STELLARTUNER, "", "", 0L, "", "");
        ProviderTrack xmPlaylist = track(MetadataSource.XMPLAYLIST, "From xmplaylist");

        ProviderTrack chosen = MetadataProviderChoice.choose(MetadataProvider.STELLARTUNER,
                empty, xmPlaylist);

        assertNotNull(chosen);
        assertSame(xmPlaylist, chosen);
    }

    @Test
    void nothingIsShownWhenNoServiceKnowsTheTrack() {
        ProviderTrack empty = new ProviderTrack(MetadataSource.STELLARTUNER, "", "", 0L, "", "");

        assertNull(MetadataProviderChoice.choose(MetadataProvider.XMPLAYLIST, empty, null));
        assertNull(MetadataProviderChoice.choose(MetadataProvider.XMPLAYLIST, null, null));
    }

    @Test
    void theTracksAreSortedByTheChoiceOfTheUser() {
        ProviderTrack xmPlaylist = track(MetadataSource.XMPLAYLIST, "From xmplaylist");
        ProviderTrack stellarTuner = track(MetadataSource.STELLARTUNER, "From StellarTunerLog");

        assertSame(stellarTuner,
                MetadataProviderChoice.preferredTrack(MetadataProvider.STELLARTUNER,
                        xmPlaylist, stellarTuner));
        assertSame(xmPlaylist,
                MetadataProviderChoice.otherTrack(MetadataProvider.STELLARTUNER,
                        xmPlaylist, stellarTuner));

        assertSame(xmPlaylist,
                MetadataProviderChoice.preferredTrack(MetadataProvider.XMPLAYLIST,
                        xmPlaylist, stellarTuner));
        assertSame(stellarTuner,
                MetadataProviderChoice.otherTrack(MetadataProvider.XMPLAYLIST,
                        xmPlaylist, stellarTuner));
    }
}
