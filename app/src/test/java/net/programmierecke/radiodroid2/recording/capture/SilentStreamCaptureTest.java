package net.programmierecke.radiodroid2.recording.capture;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The addresses of the stations that cannot be recorded.
 *
 * <p>A station that sends a playlist of HLS does not send audio, and a
 * recording of a playlist is not a recording of a station. The capture has to
 * see this at once and stop, instead of opening the address again and again
 * and writing a file that holds nothing.</p>
 */
class SilentStreamCaptureTest {

    @Test
    void theAddressOfAPlaylistIsSeenAtOnce() {
        assertTrue(SilentStreamCapture.isAPlaylist("http://example.org/live/stream.m3u8"));
        assertTrue(SilentStreamCapture.isAPlaylist("HTTP://EXAMPLE.ORG/LIVE/STREAM.M3U8?token=1"));
    }

    @Test
    void theAddressOfAStreamIsNotAPlaylist() {
        assertFalse(SilentStreamCapture.isAPlaylist("http://example.org/live/stream.mp3"));
        assertFalse(SilentStreamCapture.isAPlaylist("http://example.org/live/stream.aac"));
        assertFalse(SilentStreamCapture.isAPlaylist("http://example.org/live/stream"));
    }
}
