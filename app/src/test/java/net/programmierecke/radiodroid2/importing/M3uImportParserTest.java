package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/**
 * The rules of the playlist reader.
 *
 * <p>The reader has to cope with the many shapes that playlists are written
 * in, so the rules are pinned down here.</p>
 */
class M3uImportParserTest {

    @Test
    void anExtendedEntryIsRead() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"sxm.siriusone\" tvg-name=\"Sirius One\" tvg-logo=\"http://example.com/logo.png\" group-title=\"SiriusXM\",Sirius One\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        ImportStation station = stations.get(0);
        assertEquals("Sirius One", station.name);
        assertEquals("http://example.com/stream", station.streamUrl);
        assertEquals("SiriusXM", station.group);
        assertEquals("http://example.com/logo.png", station.logoUrl);
    }

    @Test
    void aPlainEntryIsRead() {
        String playlist = "#EXTM3U\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        assertEquals("http://example.com/stream", stations.get(0).streamUrl);
        // Without a name the file name of the address is used.
        assertEquals("stream", stations.get(0).name);
    }

    @Test
    void theVariantsOfAnHlsPlaylistAreNotStations() {
        String playlist = "#EXTM3U\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360\n"
                + "http://example.com/low/index.m3u8\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=2400000,RESOLUTION=1280x720\n"
                + "http://example.com/high/index.m3u8\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertTrue(stations.isEmpty());
    }

    @Test
    void theVariantsOfAMasterPlaylistAreSkippedButTheMasterIsKept() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1,Master\n"
                + "http://example.com/master.m3u8\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=800000\n"
                + "http://example.com/low/index.m3u8\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        assertEquals("http://example.com/master.m3u8", stations.get(0).streamUrl);
        assertTrue(stations.get(0).hls);
    }

    @Test
    void aRelativeAddressIsResolvedAgainstTheAddressOfThePlaylist() {
        String playlist = "#EXTM3U\n"
                + "streams/one\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, "https://example.com/lists/main.m3u");

        assertEquals(1, stations.size());
        assertEquals("https://example.com/lists/streams/one", stations.get(0).streamUrl);
    }

    @Test
    void anAbsoluteAddressIsNotChanged() {
        String playlist = "#EXTM3U\n"
                + "http://other.example.com/one\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, "https://example.com/lists/main.m3u");

        assertEquals("http://other.example.com/one", stations.get(0).streamUrl);
    }

    @Test
    void theGroupIsReadFromTheGroupAttribute() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1 group-title=\"Jazz\",Some Jazz\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals("Jazz", stations.get(0).group);
    }

    @Test
    void theGroupIsReadFromTheGroupComment() {
        String playlist = "#EXTM3U\n"
                + "#EXTGRP:Jazz\n"
                + "#EXTINF:-1,Some Jazz\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals("Jazz", stations.get(0).group);
    }

    @Test
    void theUserAgentIsRead() {
        String playlist = "#EXTM3U\n"
                + "#EXTVLCOPT:http-user-agent=MyPlayer/1.0\n"
                + "#EXTINF:-1,Some Station\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals("MyPlayer/1.0", stations.get(0).userAgent);
    }

    @Test
    void theRadioBrowserUuidIsRead() {
        // This is the order in which RadioDroid writes its own playlists.
        String playlist = "#EXTM3U\n"
                + "#RADIOBROWSERUUID:abc-123\n"
                + "#EXTINF:-1,Some Station\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        assertEquals("abc-123", stations.get(0).radioBrowserUuid);
    }

    @Test
    void theRadioBrowserUuidIsReadWhenItComesAfterTheAddress() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1,Some Station\n"
                + "http://example.com/stream\n"
                + "#RADIOBROWSERUUID:abc-123\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        assertEquals("abc-123", stations.get(0).radioBrowserUuid);
    }

    @Test
    void theAttributesAreRead() {
        Map<String, String> attributes = M3uImportParser.parseAttributes(
                "-1 tvg-id=\"abc\" tvg-name=\"Name\" group-title=\"Group\"");

        assertEquals("abc", attributes.get("tvg-id"));
        assertEquals("Name", attributes.get("tvg-name"));
        assertEquals("Group", attributes.get("group-title"));
    }

    @Test
    void anAttributeWithoutAValueIsRead() {
        Map<String, String> attributes = M3uImportParser.parseAttributes("-1 tvg-id=abc tvg-name=\"Name\"");

        assertEquals("abc", attributes.get("tvg-id"));
        assertEquals("Name", attributes.get("tvg-name"));
    }

    @Test
    void theSameStationIsOnlyImportedOnce() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1,One\n"
                + "http://example.com/stream\n"
                + "#EXTINF:-1,One again\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        // The uuid is built from the address, so both entries have the same
        // one and the import can recognise them as the same station.
        assertEquals(2, stations.size());
        assertEquals(stations.get(0).stationUuid, stations.get(1).stationUuid);
    }

    @Test
    void aPlaylistWithoutAnyStationIsRead() {
        List<ImportStation> stations = M3uImportParser.parse("", null);

        assertTrue(stations.isEmpty());
    }

    @Test
    void aPlaylistWithCommentsOnlyIsRead() {
        List<ImportStation> stations = M3uImportParser.parse("#EXTM3U\n#just a comment\n\n", null);

        assertTrue(stations.isEmpty());
    }

    @Test
    void theHlsStreamsAreMarked() {
        String playlist = "#EXTM3U\n"
                + "http://example.com/stream.m3u8\n"
                + "http://example.com/stream.mp3\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertTrue(stations.get(0).hls);
        assertFalse(stations.get(1).hls);
    }

    @Test
    void theChannelIdIsReadFromTheTvgId() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"sxm.siriusone\",Sirius One\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        assertEquals("sxm.siriusone", stations.get(0).xmPlaylistChannelId);
    }

    @Test
    void theChannelIdIsReadFromTheSiriusxmId() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1 x-siriusxm-id=\"sxm.siriusone\",Sirius One\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals("sxm.siriusone", stations.get(0).xmPlaylistChannelId);
    }

    @Test
    void theChannelIdIsReadFromTheXmPlaylistId() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1 xmplaylist-id=\"sxm.siriusone\",Sirius One\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals("sxm.siriusone", stations.get(0).xmPlaylistChannelId);
    }

    @Test
    void aPlaylistWithoutAChannelIdHasNoChannelId() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1,Sirius One\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals("", stations.get(0).xmPlaylistChannelId);
        assertEquals("", stations.get(0).xtreamStreamId);
    }

    @Test
    void theIdentifierOfTheProviderIsNotTheChannelId() {
        // The identifier of a stream at an Xtream Codes server only means
        // something at that server. It must never be used as the identifier of
        // a channel at the xmplaylist service.
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"sxm.siriusone\" x-stream-id=\"4711\",Sirius One\n"
                + "http://example.com/stream\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals("sxm.siriusone", stations.get(0).xmPlaylistChannelId);
        assertEquals("", stations.get(0).xtreamStreamId);
    }

    @Test
    void everyEntryHasItsOwnChannelId() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"sxm.one\",One\n"
                + "http://example.com/one\n"
                + "#EXTINF:-1 tvg-id=\"sxm.two\",Two\n"
                + "http://example.com/two\n";

        List<ImportStation> stations = M3uImportParser.parse(playlist, null);

        assertEquals("sxm.one", stations.get(0).xmPlaylistChannelId);
        assertEquals("sxm.two", stations.get(1).xmPlaylistChannelId);
    }
}
