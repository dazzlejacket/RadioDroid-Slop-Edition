package net.programmierecke.radiodroid2.station.add;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rules of the names of the kinds of the answers of the servers.
 */
class StreamTypeTest {

    @Test void aMissingNameOfAKindMeansAStream() {
        // A bare mount of a server of streams names nothing at all.
        assertEquals(StreamType.AUDIO, StreamType.of(null));
        assertEquals(StreamType.AUDIO, StreamType.of(""));
        assertEquals(StreamType.AUDIO, StreamType.of("   "));
    }

    @Test void theSoundOfAStationIsAudio() {
        assertEquals(StreamType.AUDIO, StreamType.of("audio/mpeg"));
        assertEquals(StreamType.AUDIO, StreamType.of("audio/aac"));
        assertEquals(StreamType.AUDIO, StreamType.of("AUDIO/OGG"));
        assertEquals(StreamType.AUDIO, StreamType.of("application/ogg"));
        assertEquals(StreamType.AUDIO, StreamType.of("video/mp2t"));
    }

    @Test void theParametersOfTheNameOfAKindDoNotMatter() {
        assertEquals(StreamType.AUDIO, StreamType.of("audio/mpeg; charset=utf-8"));
        assertEquals(StreamType.OTHER, StreamType.of("text/html; charset=utf-8"));
    }

    @Test void aListOfThePartsOfAStreamIsNoStreamOfItsOwn() {
        assertEquals(StreamType.PLAYLIST, StreamType.of("application/vnd.apple.mpegurl"));
        assertEquals(StreamType.PLAYLIST, StreamType.of("application/x-mpegurl"));
        assertTrue(StreamType.isPlaylist("audio/mpegurl"));
        // A list of the parts of a stream must not be played as the sound of
        // the station.
        assertFalse(StreamType.isPlayable("application/vnd.apple.mpegurl"));
        assertFalse(StreamType.isPlayable("application/x-mpegurl"));
    }

    @Test void aPageAndAPictureAreSomethingElse() {
        assertEquals(StreamType.OTHER, StreamType.of("text/html"));
        assertEquals(StreamType.OTHER, StreamType.of("image/png"));
        assertEquals(StreamType.OTHER, StreamType.of("application/json"));
        assertEquals(StreamType.OTHER, StreamType.of("video/mp4"));
        assertEquals(StreamType.OTHER, StreamType.of("text/javascript"));
    }

    @Test void theThingsThatAreCertainlyNotAStreamAreNamed() {
        assertTrue(StreamType.isCertainlyOther("text/html"));
        assertTrue(StreamType.isCertainlyOther("text/html; charset=utf-8"));
        assertTrue(StreamType.isCertainlyOther("image/jpeg"));
        assertTrue(StreamType.isCertainlyOther("video/mp4"));
        assertTrue(StreamType.isCertainlyOther("video/webm"));
        assertTrue(StreamType.isCertainlyOther("text/css"));
        assertTrue(StreamType.isCertainlyOther("application/javascript"));
    }

    @Test void theThingsThatMayBeAStreamAreNotNamedAsSomethingElse() {
        assertFalse(StreamType.isCertainlyOther(null));
        assertFalse(StreamType.isCertainlyOther(""));
        assertFalse(StreamType.isCertainlyOther("audio/mpeg"));
        assertFalse(StreamType.isCertainlyOther("application/ogg"));
        // The transport stream of a radio station is named video/mp2t and is
        // a stream, not a video.
        assertFalse(StreamType.isCertainlyOther("video/mp2t"));
    }
}
