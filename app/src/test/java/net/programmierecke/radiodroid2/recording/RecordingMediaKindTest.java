package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The rule that says in which collection of MediaStore a recording belongs.
 */
public class RecordingMediaKindTest {

    @Test
    void theAudioGoesIntoTheCollectionOfTheAudio() {
        assertEquals(RecordingMediaKind.AUDIO, RecordingMediaKind.of("audio/mpeg"));
        assertEquals(RecordingMediaKind.AUDIO, RecordingMediaKind.of("audio/aac"));
        assertEquals(RecordingMediaKind.AUDIO, RecordingMediaKind.of("audio/ogg"));
        assertEquals(RecordingMediaKind.AUDIO, RecordingMediaKind.of("audio/flac"));
    }

    @Test
    void aTransportStreamGoesIntoTheCollectionOfTheVideo() {
        // MediaStore refuses the type "video/mp2t" in the collection of the
        // audio, so the recording of a transport stream has to go into the
        // collection of the video.
        assertEquals(RecordingMediaKind.VIDEO, RecordingMediaKind.of("video/mp2t"));
        assertEquals(RecordingMediaKind.VIDEO, RecordingMediaKind.of("VIDEO/MP2T"));
        assertEquals(RecordingMediaKind.VIDEO, RecordingMediaKind.of("  video/mp2t  "));
    }

    @Test
    void aTypeThatIsNotKnownGoesIntoTheCollectionOfTheAudio() {
        assertEquals(RecordingMediaKind.AUDIO, RecordingMediaKind.of(null));
        assertEquals(RecordingMediaKind.AUDIO, RecordingMediaKind.of(""));
        assertEquals(RecordingMediaKind.AUDIO, RecordingMediaKind.of("application/octet-stream"));
    }

    @Test
    void theKindOfATransportStreamIsTheKindOfItsType() {
        assertEquals(RecordingMediaKind.VIDEO,
                RecordingMediaKind.of(AudioContainer.MPEG_TS.getMimeType()));
        assertEquals(RecordingMediaKind.AUDIO,
                RecordingMediaKind.of(AudioContainer.MP3.getMimeType()));
    }
}
