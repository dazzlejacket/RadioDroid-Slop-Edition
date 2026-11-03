package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The container of a stream, read out of the bytes of the stream.
 */
class AudioContainerTest {

    @Test
    void theExtensionGivesTheContainer() {
        assertEquals(AudioContainer.MP3, AudioContainer.fromExtension("mp3"));
        assertEquals(AudioContainer.MP3, AudioContainer.fromExtension("MP3"));
        assertEquals(AudioContainer.AAC, AudioContainer.fromExtension("aac"));
        assertEquals(AudioContainer.OGG, AudioContainer.fromExtension("ogg"));
        assertEquals(AudioContainer.OGG, AudioContainer.fromExtension("opus"));
        assertEquals(AudioContainer.FLAC, AudioContainer.fromExtension("flac"));
        assertEquals(AudioContainer.MPEG_TS, AudioContainer.fromExtension("ts"));
        assertEquals(AudioContainer.MPEG_TS, AudioContainer.fromExtension("m2ts"));
        assertEquals(AudioContainer.MP4, AudioContainer.fromExtension("m4a"));
        assertEquals(AudioContainer.WAV, AudioContainer.fromExtension("wav"));
    }

    @Test
    void anExtensionThatIsNotKnownGivesNoContainer() {
        assertEquals(AudioContainer.UNKNOWN, AudioContainer.fromExtension("xyz"));
        assertEquals(AudioContainer.UNKNOWN, AudioContainer.fromExtension(""));
        assertEquals(AudioContainer.UNKNOWN, AudioContainer.fromExtension(null));
    }

    @Test
    void theContainerOfAStreamIsNotTheSameAsTheOneOfAPlayer() {
        // The player of the app says "ts" for a stream of HLS and "mp3" for
        // every other stream. The bytes of the stream have the last word.
        assertEquals(AudioContainer.MPEG_TS, AudioContainer.fromExtension("ts"));
        assertEquals(AudioContainer.MP3, AudioContainer.fromExtension("mp3"));
    }
}
