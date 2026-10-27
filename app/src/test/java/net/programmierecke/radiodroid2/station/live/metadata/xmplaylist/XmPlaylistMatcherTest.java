package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The rules that find the channel of xmplaylist that belongs to a station.
 */
class XmPlaylistMatcherTest {

    private static XmPlaylistChannel channel(String name, String number, String deeplink) {
        return new XmPlaylistChannel(name, number, deeplink, Collections.emptyList(), "", "");
    }

    private static List<XmPlaylistChannel> channels() {
        return new ArrayList<>(Arrays.asList(
                channel("SiriusXM Hits 1", "2", "siriusxmhits1"),
                channel("SiriusXM Hits 2", "3", "siriusxmhits2"),
                channel("Unwell Music", "3", "unwellmusic"),
                channel("SiriusXM The Groove", "4", "siriusxmgroove")));
    }

    @Test
    void theSameNameFindsTheChannel() {
        int index = XmPlaylistMatcher.findChannelIndex(channels(), "SiriusXM Hits 1");

        assertEquals(0, index);
    }

    @Test
    void theBrandMayBeMissingInTheName() {
        int index = XmPlaylistMatcher.findChannelIndex(channels(), "Hits 1");

        assertEquals(0, index);
    }

    @Test
    void theShortBrandMayBeUsed() {
        int index = XmPlaylistMatcher.findChannelIndex(channels(), "SXM Hits 2");

        assertEquals(1, index);
    }

    @Test
    void theShortNameFindsTheChannel() {
        int index = XmPlaylistMatcher.findChannelIndex(channels(), "siriusxmhits1");

        assertEquals(0, index);
    }

    @Test
    void theDecorationOfTheNameDoesNotMatter() {
        int index = XmPlaylistMatcher.findChannelIndex(channels(), "SiriusXM: Hits 1");

        assertEquals(0, index);
    }

    @Test
    void aNameWithSomethingExtraStillFindsTheChannel() {
        int index = XmPlaylistMatcher.findChannelIndex(channels(), "SiriusXM Hits 1 (HD)");

        assertEquals(0, index);
    }

    @Test
    void anUnknownNameFindsNothing() {
        int index = XmPlaylistMatcher.findChannelIndex(channels(), "BBC Radio 4");

        assertEquals(XmPlaylistMatcher.NO_MATCH, index);
    }

    @Test
    void anEmptyListFindsNothing() {
        int index = XmPlaylistMatcher.findChannelIndex(new ArrayList<>(), "SiriusXM Hits 1");

        assertEquals(XmPlaylistMatcher.NO_MATCH, index);
    }

    @Test
    void aNullListFindsNothing() {
        assertEquals(XmPlaylistMatcher.NO_MATCH, XmPlaylistMatcher.findChannelIndex(null, "Hits 1"));
    }

    @Test
    void anEmptyNameFindsNothing() {
        assertEquals(XmPlaylistMatcher.NO_MATCH, XmPlaylistMatcher.findChannelIndex(channels(), ""));
        assertEquals(XmPlaylistMatcher.NO_MATCH, XmPlaylistMatcher.findChannelIndex(channels(), null));
    }

    @Test
    void theNameIsBroughtIntoOneShape() {
        assertEquals("hits1", XmPlaylistChannel.normalize("SiriusXM Hits 1"));
        assertEquals("hits1", XmPlaylistChannel.normalize("SXM Hits 1"));
        assertEquals("hits1", XmPlaylistChannel.normalize("sirius hits1"));
        assertEquals("hits1", XmPlaylistChannel.normalize("Hits #1"));
    }

    @Test
    void theBrandIsRemovedWhereverItIsWritten() {
        assertEquals("hits1", XmPlaylistChannel.normalize("Sirius XM Hits 1"));
        assertEquals("hits1", XmPlaylistChannel.normalize("SiriusXM Hits 1"));
        assertEquals("hits1", XmPlaylistChannel.normalize("Hits 1"));
    }

    @Test
    void aNameThatOnlyLooksLikeTheBrandIsStillUsable() {
        // "Sirius One" is a channel of its own, so the brand word is cut off
        // and the rest is still enough to recognise it.
        assertEquals("one", XmPlaylistChannel.normalize("Sirius One"));
        // A name that is only the brand keeps its meaning.
        assertEquals("sirius", XmPlaylistChannel.normalize("Sirius"));
    }

    @Test
    void aStationOfTheServiceIsRecognised() {
        assertTrue(XmPlaylistMatcher.looksLikeXmChannel("SiriusXM Hits 1"));
        assertTrue(XmPlaylistMatcher.looksLikeXmChannel("SXM Hits 2"));
        assertTrue(XmPlaylistMatcher.looksLikeXmChannel("Hits 1"));
    }

    @Test
    void anotherStationIsNotRecognised() {
        assertFalse(XmPlaylistMatcher.looksLikeXmChannel("BBC Radio 4"));
        assertFalse(XmPlaylistMatcher.looksLikeXmChannel(""));
        assertFalse(XmPlaylistMatcher.looksLikeXmChannel(null));
    }

    @Test
    void theSameNameIsAnExactMatch() {
        XmPlaylistMatcher.Match match = XmPlaylistMatcher.findBestMatch(channels(), "SiriusXM Hits 1");

        assertNotNull(match);
        assertTrue(match.isExact());
        assertEquals(0, match.getIndex());
    }

    @Test
    void aNameThatOnlyLooksLikeTheNameIsNoExactMatch() {
        // The name of the station carries something extra, so the channel is a
        // guess and not a sure answer.
        XmPlaylistMatcher.Match match = XmPlaylistMatcher.findBestMatch(channels(), "SiriusXM Hits 1 (HD)");

        assertNotNull(match);
        assertFalse(match.isExact());
        assertEquals(0, match.getIndex());
    }

    @Test
    void noChannelAtAllIsNoMatch() {
        assertNull(XmPlaylistMatcher.findBestMatch(channels(), "BBC Radio 4"));
        assertNull(XmPlaylistMatcher.findBestMatch(null, "Hits 1"));
        assertNull(XmPlaylistMatcher.findBestMatch(channels(), ""));
        assertNull(XmPlaylistMatcher.findBestMatch(channels(), null));
    }
}
