package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The container of the bytes of a stream.
 */
class AudioContainerSnifferTest {

    private static byte[] bytes(int... values) {
        final byte[] data = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            data[i] = (byte) values[i];
        }
        return data;
    }

    private static byte[] ascii(String text) {
        final byte[] data = new byte[text.length()];
        for (int i = 0; i < text.length(); i++) {
            data[i] = (byte) text.charAt(i);
        }
        return data;
    }

    /** A frame of the audio of MPEG, layer 3, 128 kbit/s, 44100 Hz. */
    private static byte[] mpegFrame() {
        return bytes(0xFF, 0xFB, 0x90, 0x00, 0x00, 0x00);
    }

    /** A frame of AAC in an ADTS stream. */
    private static byte[] adtsFrame() {
        // The length of the frame is 7, which is the smallest one that is
        // allowed. The rate of the samples is 44100 Hz.
        return bytes(0xFF, 0xF1, 0x50, 0x80, 0x00, 0x1F, 0xFC);
    }

    @Test
    void aFrameOfMpegAudioIsMp3() {
        assertEquals(AudioContainer.MP3, AudioContainerSniffer.sniff(mpegFrame()));
    }

    @Test
    void aFrameOfAacIsAac() {
        assertEquals(AudioContainer.AAC, AudioContainerSniffer.sniff(adtsFrame()));
    }

    @Test
    void theLayerBitsTellMpegAudioAndAacApart() {
        // 0xFB is layer 3 of MPEG 1, 0xF1 is the layer 00 of AAC.
        assertEquals(AudioContainer.MP3,
                AudioContainerSniffer.sniff(bytes(0xFF, 0xFB, 0x90, 0x00)));
        assertEquals(AudioContainer.AAC,
                AudioContainerSniffer.sniff(bytes(0xFF, 0xF1, 0x50, 0x80)));
    }

    @Test
    void anOggStreamIsOgg() {
        assertEquals(AudioContainer.OGG, AudioContainerSniffer.sniff(ascii("OggS")));
    }

    @Test
    void aFlacStreamIsFlac() {
        assertEquals(AudioContainer.FLAC, AudioContainerSniffer.sniff(ascii("fLaC")));
    }

    @Test
    void aWaveFileIsWave() {
        final byte[] data = new byte[12];
        System.arraycopy(ascii("RIFF"), 0, data, 0, 4);
        System.arraycopy(ascii("WAVE"), 0, data, 8, 4);
        assertEquals(AudioContainer.WAV, AudioContainerSniffer.sniff(data));
    }

    @Test
    void aTransportStreamIsATransportStream() {
        // The sync byte comes again after 188 bytes.
        final byte[] data = new byte[189];
        data[0] = 0x47;
        data[188] = 0x47;
        assertEquals(AudioContainer.MPEG_TS, AudioContainerSniffer.sniff(data));
    }

    @Test
    void bytesThatAreNotATransportStreamAreNotOne() {
        // The sync byte is there, but the second one is not.
        final byte[] data = new byte[189];
        data[0] = 0x47;
        data[188] = 0x00;
        assertEquals(AudioContainer.UNKNOWN, AudioContainerSniffer.sniff(data));
    }

    /**
     * A transport stream that carries the audio of MPEG inside its packets.
     *
     * <p>The frames of the audio are inside the packets of the stream, so the
     * first frame of the audio is found inside the stream. The stream must
     * still be a transport stream, and not be taken for plain audio: a file
     * that is called ".mp3" and holds a transport stream is a file that no
     * player reads.</p>
     */
    private static byte[] transportStreamWithAudio() {
        final byte[] data = new byte[188 * 3];
        // The first packet carries the table of the program, the second the
        // table of the map, and the third the audio.
        data[0] = 0x47;
        data[188] = 0x47;
        data[376] = 0x47;
        // The third packet holds a packet of PES with a frame of MPEG in it.
        final int startOfPes = 376 + 4;
        data[startOfPes] = 0x00;
        data[startOfPes + 1] = 0x00;
        data[startOfPes + 2] = 0x01;
        data[startOfPes + 3] = (byte) 0xC0;
        System.arraycopy(mpegFrame(), 0, data, startOfPes + 14, 4);
        return data;
    }

    @Test
    void aTransportStreamThatCarriesTheAudioIsATransportStream() {
        final byte[] data = transportStreamWithAudio();
        assertEquals(AudioContainer.MPEG_TS, AudioContainerSniffer.sniff(data));
    }

    @Test
    void theAudioInsideATransportStreamDoesNotMakeItPlainAudio() {
        final byte[] data = transportStreamWithAudio();
        assertEquals(AudioContainer.MPEG_TS,
                AudioContainerSniffer.sniffFirstFrame(data, 0, data.length));
    }

    @Test
    void anIsoMediaFileIsAnIsoMediaFile() {
        final byte[] data = new byte[16];
        System.arraycopy(ascii("ftyp"), 0, data, 4, 4);
        assertEquals(AudioContainer.MP4, AudioContainerSniffer.sniff(data));
    }

    @Test
    void aTagOfTheId3KindStandsInFrontOfTheAudio() {
        // The tag says that it holds 100 bytes, so the audio starts behind
        // it. The audio is a frame of MPEG.
        final byte[] data = new byte[10 + 100 + 4];
        System.arraycopy(ascii("ID3"), 0, data, 0, 3);
        data[3] = 3;
        data[4] = 0;
        data[5] = 0;
        data[6] = 0;
        data[7] = 0;
        data[8] = 0;
        data[9] = 100;
        System.arraycopy(mpegFrame(), 0, data, 110, 4);

        assertEquals(AudioContainer.MP3, AudioContainerSniffer.sniff(data));
    }

    @Test
    void aTagOfTheId3KindAloneIsTheTagOfAnMp3() {
        final byte[] data = new byte[10];
        System.arraycopy(ascii("ID3"), 0, data, 0, 3);
        assertEquals(AudioContainer.MP3, AudioContainerSniffer.sniff(data));
    }

    @Test
    void bytesThatBelongToNoContainerAreUnknown() {
        assertEquals(AudioContainer.UNKNOWN, AudioContainerSniffer.sniff(ascii("hello world")));
    }

    @Test
    void nothingIsUnknown() {
        assertEquals(AudioContainer.UNKNOWN, AudioContainerSniffer.sniff(null));
        assertEquals(AudioContainer.UNKNOWN, AudioContainerSniffer.sniff(new byte[0]));
        assertEquals(AudioContainer.UNKNOWN, AudioContainerSniffer.sniff(bytes(1, 2, 3), 0, 0));
    }

    @Test
    void theContainerCarriesTheExtensionAndTheType() {
        assertEquals("mp3", AudioContainer.MP3.getExtension());
        assertEquals("audio/mpeg", AudioContainer.MP3.getMimeType());
        assertEquals("aac", AudioContainer.AAC.getExtension());
        assertEquals("audio/aac", AudioContainer.AAC.getMimeType());
        assertEquals("ts", AudioContainer.MPEG_TS.getExtension());
        assertEquals("video/mp2ts", AudioContainer.MPEG_TS.getMimeType());
    }

    @Test
    void anUnknownContainerIsNotKnown() {
        assertFalse(AudioContainer.UNKNOWN.isKnown());
        assertTrue(AudioContainer.MP3.isKnown());
    }

    @Test
    void theTypeOfAStreamGivesTheContainer() {
        assertEquals(AudioContainer.MP3, AudioContainer.fromMimeType("audio/mpeg"));
        assertEquals(AudioContainer.AAC, AudioContainer.fromMimeType("audio/mp4a-latm"));
        assertEquals(AudioContainer.OGG, AudioContainer.fromMimeType("audio/ogg"));
        assertEquals(AudioContainer.OGG, AudioContainer.fromMimeType("audio/opus"));
        assertEquals(AudioContainer.FLAC, AudioContainer.fromMimeType("audio/flac"));
        assertEquals(AudioContainer.MPEG_TS, AudioContainer.fromMimeType("video/mp2t"));
        assertEquals(AudioContainer.MP4, AudioContainer.fromMimeType("audio/mp4"));
        assertEquals(AudioContainer.UNKNOWN, AudioContainer.fromMimeType("audio/x-unknown"));
        assertEquals(AudioContainer.UNKNOWN, AudioContainer.fromMimeType(null));
    }

    /**
     * A recording or a part of a stream can begin in the middle of a frame.
     * The bytes of such a piece do not tell the container at their first
     * place, so the first frame is looked for.
     */
    @Test
    void theContainerIsReadBehindTheFirstFrame() {
        final byte[] rest = bytes(0x11, 0x22, 0x33, 0x44, 0x55);
        final byte[] frame = mpegFrame();
        final byte[] data = new byte[rest.length + frame.length];
        System.arraycopy(rest, 0, data, 0, rest.length);
        System.arraycopy(frame, 0, data, rest.length, frame.length);

        assertEquals(AudioContainer.UNKNOWN, AudioContainerSniffer.sniff(data, 0, data.length));
        assertEquals(AudioContainer.MP3, AudioContainerSniffer.sniffFirstFrame(data, 0, data.length));
        assertEquals(rest.length, AudioContainerSniffer.findAudioStart(data, 0, data.length));
    }

    @Test
    void theContainerOfAFrameOfAacIsReadBehindTheFirstFrame() {
        // A frame of AAC in an ADTS stream whose length is 7, which is the
        // smallest one that is allowed.
        final byte[] frame = bytes(0xFF, 0xF1, 0x50, 0x80, 0x00, 0xE0, 0xFC);
        final byte[] data = new byte[3 + frame.length];
        data[0] = 0x00;
        data[1] = 0x01;
        data[2] = 0x02;
        System.arraycopy(frame, 0, data, 3, frame.length);

        assertEquals(AudioContainer.AAC, AudioContainerSniffer.sniffFirstFrame(data, 0, data.length));
        assertEquals(3, AudioContainerSniffer.findAudioStart(data, 0, data.length));
    }

    @Test
    void theContainerBehindATagOfTheId3KindIsMp3() {
        // A tag of the id3 kind: ten bytes of a header, ten bytes of content.
        // Inside the content stands something that looks like a frame.
        final byte[] data = new byte[20 + 6];
        data[0] = 'I';
        data[1] = 'D';
        data[2] = '3';
        data[9] = 10;
        data[10] = (byte) 0xFF;
        data[11] = (byte) 0xFB;
        data[12] = (byte) 0x90;
        data[13] = 0x00;
        data[20] = (byte) 0xFF;
        data[21] = (byte) 0xFB;
        data[22] = (byte) 0x90;
        data[23] = 0x00;

        assertEquals(AudioContainer.MP3, AudioContainerSniffer.sniffFirstFrame(data, 0, data.length));
        assertEquals(20, AudioContainerSniffer.findAudioStart(data, 0, data.length));
    }

    @Test
    void bytesThatAreNoAudioHaveNoContainer() {
        final byte[] data = bytes(0x00, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07);

        assertEquals(AudioContainer.UNKNOWN,
                AudioContainerSniffer.sniffFirstFrame(data, 0, data.length));
        assertEquals(-1, AudioContainerSniffer.findAudioStart(data, 0, data.length));
    }
}
