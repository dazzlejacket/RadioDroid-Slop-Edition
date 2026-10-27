package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The identity of the channel of a station.
 */
class ChannelIdentityTest {

    @Test
    void anEmptyIdentityKnowsNothing() {
        ChannelIdentity identity = ChannelIdentity.empty();

        assertTrue(identity.isEmpty());
        assertEquals("", identity.getChannelId());
        assertEquals("", identity.getChannelNumber());
    }

    @Test
    void theStableNumberIsTakenWhenTheStationHasNone() {
        ChannelIdentity known = ChannelIdentity.empty();
        ChannelIdentity found = new ChannelIdentity("abc", "2");

        ChannelIdentity merged = ChannelIdentity.decide(known, found);

        assertEquals("abc", merged.getChannelId());
        assertEquals("2", merged.getChannelNumber());
    }

    @Test
    void theStableNumberOfTheStationIsKept() {
        ChannelIdentity known = new ChannelIdentity("abc", "2");
        ChannelIdentity found = new ChannelIdentity("other", "5");

        ChannelIdentity merged = ChannelIdentity.decide(known, found);

        assertEquals("abc", merged.getChannelId());
    }

    @Test
    void theNumberOfTheChannelIsTheRightOne() {
        ChannelIdentity known = new ChannelIdentity("", "99");
        ChannelIdentity found = new ChannelIdentity("abc", "2");

        ChannelIdentity merged = ChannelIdentity.decide(known, found);

        assertEquals("2", merged.getChannelNumber());
    }

    @Test
    void theNumberOfTheStationIsKeptWhenTheChannelHasNone() {
        ChannelIdentity known = new ChannelIdentity("", "99");
        ChannelIdentity found = new ChannelIdentity("abc", "");

        ChannelIdentity merged = ChannelIdentity.decide(known, found);

        assertEquals("99", merged.getChannelNumber());
    }

    @Test
    void nothingIsNewWhenTheStationKnowsTheChannel() {
        ChannelIdentity known = new ChannelIdentity("abc", "2");
        ChannelIdentity found = new ChannelIdentity("abc", "2");

        ChannelIdentity merged = ChannelIdentity.decide(known, found);

        assertFalse(merged.differsFrom(known));
    }

    @Test
    void theNewNumberOfTheChannelIsANewThing() {
        ChannelIdentity known = new ChannelIdentity("abc", "2");
        ChannelIdentity found = new ChannelIdentity("abc", "5");

        ChannelIdentity merged = ChannelIdentity.decide(known, found);

        assertTrue(merged.differsFrom(known));
        assertEquals("5", merged.getChannelNumber());
    }

    @Test
    void theSpacesAreRemoved() {
        ChannelIdentity identity = new ChannelIdentity("  abc  ", "  2 ");

        assertEquals("abc", identity.getChannelId());
        assertEquals("2", identity.getChannelNumber());
    }
}
