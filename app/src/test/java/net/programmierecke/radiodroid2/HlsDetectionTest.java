package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rules that decide whether a stream is an HLS playlist.
 *
 * <p>The address decides it, because the player has to know before the
 * stream is opened. The panels of the IPTV services do not always end the
 * address with the name of the playlist, so the format in the address is
 * looked at as well.</p>
 */
class HlsDetectionTest {

    @Test
    void anAddressThatEndsWithTheNameIsHls() {
        assertTrue(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u8"));
        assertTrue(Utils.urlIndicatesHlsStream("https://stream.example.org/hls.m3u8?streamid=5260"));
    }

    @Test
    void aPlaylistBehindAFragmentIsStillHls() {
        assertTrue(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u8#0100"));
        assertTrue(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u8 # cool"));
    }

    @Test
    void aPlaylistBehindWhitespaceIsStillHls() {
        assertTrue(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u8\n"));
    }

    @Test
    void aNameThatOnlyLooksLikeThePlaylistIsNotHls() {
        assertFalse(Utils.urlIndicatesHlsStream("http://www.example.org/no.m3u8.m3u"));
        assertFalse(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u85"));
        assertFalse(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3united"));
    }

    @Test
    void theFormatInTheAddressIsRecognised() {
        assertTrue(Utils.urlIndicatesHlsStream(
                "http://panel.example.com/player_api.php?username=u&password=p&output=m3u8"));
        assertTrue(Utils.urlIndicatesHlsStream(
                "http://panel.example.com/player_api.php?username=u&format=m3u8"));
        assertTrue(Utils.urlIndicatesHlsStream(
                "http://panel.example.com/player_api.php?username=u&type=m3u8"));
    }

    @Test
    void anotherFormatInTheAddressIsNotHls() {
        assertFalse(Utils.urlIndicatesHlsStream(
                "http://panel.example.com/player_api.php?username=u&output=ts"));
        assertFalse(Utils.urlIndicatesHlsStream(
                "http://panel.example.com/player_api.php?username=u&output=mp4"));
    }

    @Test
    void aNameThatOnlyLooksLikeTheFormatIsNotHls() {
        assertFalse(Utils.urlIndicatesHlsStream("http://example.com/stream?m3u8=1"));
        assertFalse(Utils.urlIndicatesHlsStream("http://example.com/stream?output=m3u8x"));
    }

    @Test
    void nothingAtAllIsNotHls() {
        assertFalse(Utils.urlIndicatesHlsStream(null));
        assertFalse(Utils.urlIndicatesHlsStream(""));
    }
    @org.junit.jupiter.api.Test
    void letioMasterInQuerySelectsExistingHlsPlayer() {
        assertTrue(Utils.urlIndicatesHlsStream("https://r90.letio.com/io/?gs=7000&type=master.m3u8"));
        assertTrue(Utils.urlIndicatesHlsStream("https://r90.letio.com/io/?gs=7000&type=segments.m3u8"));
        assertFalse(Utils.urlIndicatesHlsStream("https://r90.letio.com/io/?gs=7000&type=master.m3u8.html"));
    }
}
