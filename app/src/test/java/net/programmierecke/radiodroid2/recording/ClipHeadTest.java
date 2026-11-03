package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The container of a clip that begins in the middle of a frame.
 */
public class ClipHeadTest {

    /**
     * The bytes of the head of a clip that begins in the middle of a frame of
     * the mock stream of the check: 160 bytes of the rest of a frame, and
     * then the header of the next frame.
     */
    private static byte[] headWithTheFrameBehind() {
        final byte[] head = new byte[512];
        for (int i = 160; i < 164; i++) {
            head[i] = (byte) (i == 160 ? 0xFF : i == 161 ? 0xFB : i == 162 ? 0x90 : 0x00);
        }
        return head;
    }

    @Test
    public void theFrameBehindTheBeginningOfTheClipIsFound() {
        final byte[] head = headWithTheFrameBehind();

        assertEquals(160, AudioContainerSniffer.findAudioStart(head, 0, head.length),
                "the frame behind the beginning of the clip must be found");
        assertEquals(AudioContainer.MP3,
                AudioContainerSniffer.sniffFirstFrame(head, 0, head.length),
                "the container of the clip must be read from the frame");
    }

    @Test
    public void theFrameIsFoundWhenTheHeadIsShort() {
        final byte[] head = new byte[200];
        head[160] = (byte) 0xFF;
        head[161] = (byte) 0xFB;
        head[162] = (byte) 0x90;

        assertTrue(AudioContainerSniffer.findAudioStart(head, 0, head.length) >= 0,
                "the frame must be found in a short head");
    }
}
