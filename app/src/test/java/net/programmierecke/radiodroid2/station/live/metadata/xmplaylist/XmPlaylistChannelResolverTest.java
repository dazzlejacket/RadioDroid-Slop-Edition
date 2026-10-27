package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The rules that find the channel of xmplaylist that belongs to a station.
 */
class XmPlaylistChannelResolverTest {

    private static final String ID_HITS_1 = "194adbca-34d6-cb94-b153-3488ee563308";
    private static final String ID_HITS_2 = "1a2b3c4d-0000-1111-2222-333344445555";
    private static final String ID_GROOVE = "9f8e7d6c-5555-4444-3333-222211110000";

    private static XmPlaylistChannel channel(String id, String name, String number, String deeplink) {
        return new XmPlaylistChannel(id, name, number, deeplink, Collections.emptyList(), "", "");
    }

    private static List<XmPlaylistChannel> channels() {
        return new ArrayList<>(Arrays.asList(
                channel(ID_HITS_1, "SiriusXM Hits 1", "2", "siriusxmhits1"),
                channel(ID_HITS_2, "SiriusXM Hits 2", "3", "siriusxmhits2"),
                channel(ID_GROOVE, "SiriusXM The Groove", "4", "siriusxmgroove")));
    }

    @Test
    void theStableNumberFindsTheChannel() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), ID_HITS_1, "", "");

        assertTrue(result.isResolved());
        assertEquals(XmPlaylistChannelResolver.RULE_STABLE_ID, result.rule);
        assertEquals(ID_HITS_1, result.channel.id);
    }

    @Test
    void theStableNumberWinsOverTheName() {
        // The name of the station belongs to another channel, but the stable
        // number of the station is the one that counts.
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), ID_HITS_1, "", "SiriusXM Hits 2");

        assertTrue(result.isResolved());
        assertEquals(XmPlaylistChannelResolver.RULE_STABLE_ID, result.rule);
        assertEquals("SiriusXM Hits 1", result.channel.name);
    }

    @Test
    void theShortNameOfTheChannelIsAStableNumberToo() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), "siriusxmhits2", "", "SiriusXM Hits 1");

        assertTrue(result.isResolved());
        assertEquals(XmPlaylistChannelResolver.RULE_STABLE_ID, result.rule);
        assertEquals("SiriusXM Hits 2", result.channel.name);
    }

    @Test
    void theNumberOfTheChannelFindsTheChannel() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), "", "3", "");

        assertTrue(result.isResolved());
        assertEquals(XmPlaylistChannelResolver.RULE_CHANNEL_NUMBER, result.rule);
        assertEquals("SiriusXM Hits 2", result.channel.name);
    }

    @Test
    void theNumberOfTheChannelIsComparedAsANumber() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), "", "02", "");

        assertTrue(result.isResolved());
        assertEquals(XmPlaylistChannelResolver.RULE_CHANNEL_NUMBER, result.rule);
        assertEquals("SiriusXM Hits 1", result.channel.name);
    }

    @Test
    void theNameIsTheLastWayOut() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), "", "", "SXM Hits 2");

        assertTrue(result.isResolved());
        assertEquals(XmPlaylistChannelResolver.RULE_NORMALIZED_NAME, result.rule);
        assertEquals("SiriusXM Hits 2", result.channel.name);
    }

    @Test
    void aStationThatIsNotAChannelFindsNothing() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), "", "", "BBC Radio 4");

        assertFalse(result.isResolved());
        assertNull(result.channel);
        assertEquals(XmPlaylistChannelResolver.RULE_NONE, result.rule);
    }

    @Test
    void aNumberThatTheServiceDoesNotKnowFindsNothing() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), "", "99", "BBC Radio 4");

        assertFalse(result.isResolved());
        assertEquals(XmPlaylistChannelResolver.RULE_NONE, result.rule);
    }

    @Test
    void anEmptyListFindsNothing() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                new ArrayList<>(), ID_HITS_1, "2", "SiriusXM Hits 1");

        assertFalse(result.isResolved());
        assertEquals(XmPlaylistChannelResolver.RULE_NONE, result.rule);
    }

    @Test
    void aNullListFindsNothing() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                null, ID_HITS_1, "2", "SiriusXM Hits 1");

        assertFalse(result.isResolved());
        assertEquals(XmPlaylistChannelResolver.RULE_NONE, result.rule);
    }

    @Test
    void theChannelOfTheAnswerIsTheOneOfTheList() {
        List<XmPlaylistChannel> list = channels();
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                list, ID_GROOVE, "", "");

        assertNotNull(result.channel);
        assertSame(list.get(2), result.channel);
    }

    @Test
    void theStableNumberIsACertainAnswer() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), ID_HITS_1, "", "");

        assertTrue(result.isCertain());
    }

    @Test
    void theNumberOfTheChannelIsACertainAnswer() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), "", "3", "");

        assertTrue(result.isCertain());
    }

    @Test
    void aNameThatIsTheSameIsACertainAnswer() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), "", "", "SXM Hits 2");

        assertEquals(XmPlaylistChannelResolver.RULE_NORMALIZED_NAME, result.rule);
        assertTrue(result.isCertain());
    }

    @Test
    void aNameThatIsOnlyNearIsNoCertainAnswer() {
        // The name of the station carries something extra, so the channel is a
        // guess. A guess must not be kept at the station.
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), "", "", "SiriusXM Hits 2 HD");

        assertEquals(XmPlaylistChannelResolver.RULE_NORMALIZED_NAME, result.rule);
        assertFalse(result.isCertain());
    }

    @Test
    void nothingIsCertainWhenNoChannelWasFound() {
        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels(), "", "", "BBC Radio 4");

        assertFalse(result.isCertain());
    }
    @Test void theActualXtreamMediaTypePrefixDoesNotHideTheChannel() {
        List<XmPlaylistChannel> catalogue = Arrays.asList(
                channel("dead", "Grateful Dead", "23", "gratefuldead"),
                channel("pearl", "Pearl Jam Radio", "22", "pearljam"),
                channel(ID_HITS_1, "SiriusXM Hits 1", "2", "siriusxmhits1"));
        assertEquals("dead", XmPlaylistChannelResolver.resolve(catalogue, "", "", "Radio: Grateful Dead").channel.id);
        assertEquals("pearl", XmPlaylistChannelResolver.resolve(catalogue, "", "", "Radio: Pearl Jam Radio").channel.id);
        assertEquals(ID_HITS_1, XmPlaylistChannelResolver.resolve(catalogue, "", "", "Radio: SiriusXM Hits 1").channel.id);
        assertTrue(XmPlaylistChannelResolver.resolve(catalogue, "", "", "Radio: Grateful Dead").isCertain());
    }

}
