package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

/**
 * The rolling buffer of the audio of a live stream.
 */
class TimeshiftSpoolTest {

    /**
     * A clock that only moves when the test says so.
     */
    private static final class TestClock implements TimeshiftSpool.TimeSource {
        private long now = 1_000_000L;

        @Override
        public long currentTimeMillis() {
            return now;
        }

        void advance(long millis) {
            now += millis;
        }
    }

    private TimeshiftSpool spool;

    @org.junit.jupiter.api.AfterEach
    void closeTheBuffer() {
        if (spool != null) {
            spool.close();
        }
    }

    private static byte[] bytes(int count, int value) {
        final byte[] data = new byte[count];
        java.util.Arrays.fill(data, (byte) value);
        return data;
    }

    @Test
    void aBufferThatGotNothingHoldsNothing(@TempDir Path directory) throws IOException {
        spool = new TimeshiftSpool(directory.toFile(), 60_000L, new TestClock());

        assertTrue(spool.isEmpty());
        assertEquals(0L, spool.getBufferedBytes());
        assertEquals(0L, spool.getBufferedMillis());
        assertTrue(spool.snapshot(30_000L).isEmpty());
    }

    @Test
    void theBytesComeBackInTheOrderTheyWentIn(@TempDir Path directory) throws IOException {
        final TestClock clock = new TestClock();
        spool = new TimeshiftSpool(directory.toFile(), 60_000L, clock);

        spool.append(bytes(100, 1), 0, 100);
        clock.advance(20_000L);
        spool.append(bytes(100, 2), 0, 100);

        final TimeshiftSnapshot snapshot = spool.snapshot(60_000L);
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        snapshot.copyTo(out);
        spool.release(snapshot);

        assertEquals(200L, snapshot.getTotalBytes());
        assertEquals(200L, out.size());
        assertEquals(1, out.toByteArray()[0]);
        assertEquals(1, out.toByteArray()[99]);
        assertEquals(2, out.toByteArray()[100]);
        assertEquals(2, out.toByteArray()[199]);
    }

    @Test
    void aClipNeverLongerThanTheBufferHolds(@TempDir Path directory) throws IOException {
        final TestClock clock = new TestClock();
        spool = new TimeshiftSpool(directory.toFile(), 60_000L, clock);

        // Two parts: the first one holds twenty seconds, the second one the
        // bytes that came in afterwards.
        spool.append(bytes(1000, 1), 0, 1000);
        clock.advance(20_000L);
        spool.append(bytes(1000, 2), 0, 1000);

        // A clip of fifteen seconds must not reach into the older part for
        // more than the fifteen seconds allow.
        final TimeshiftSnapshot snapshot = spool.snapshot(15_000L);
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        snapshot.copyTo(out);
        spool.release(snapshot);

        // The first part holds 1000 bytes for 20000 ms, so fifteen seconds
        // are 750 bytes of it.
        assertEquals(1750L, snapshot.getTotalBytes());
        assertEquals(1750L, out.size());
    }

    @Test
    void aClipThatAsksForMoreThanTheBufferHoldsTakesWhatIsThere(@TempDir Path directory)
            throws IOException {
        final TestClock clock = new TestClock();
        spool = new TimeshiftSpool(directory.toFile(), 60_000L, clock);

        spool.append(bytes(1000, 1), 0, 1000);
        clock.advance(20_000L);
        spool.append(bytes(1000, 2), 0, 1000);

        // The buffer only holds a little. A clip of an hour must not invent
        // the bytes that are not there.
        final TimeshiftSnapshot snapshot = spool.snapshot(3_600_000L);
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        snapshot.copyTo(out);
        spool.release(snapshot);

        assertEquals(2000L, snapshot.getTotalBytes());
        assertEquals(2000L, out.size());
    }

    @Test
    void aPartThatFellOutOfTheWindowIsThrownAway(@TempDir Path directory) throws IOException {
        final TestClock clock = new TestClock();
        spool = new TimeshiftSpool(directory.toFile(), 30_000L, clock);

        spool.append(bytes(100, 1), 0, 100);
        clock.advance(20_000L);
        spool.append(bytes(100, 2), 0, 100);
        clock.advance(20_000L);
        spool.append(bytes(100, 3), 0, 100);
        clock.advance(20_000L);
        spool.append(bytes(100, 4), 0, 100);

        // The window is thirty seconds, so the oldest parts are gone.
        final TimeshiftSnapshot snapshot = spool.snapshot(30_000L);
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        snapshot.copyTo(out);
        spool.release(snapshot);

        // The bytes of the first two parts must not be in the clip.
        assertTrue(snapshot.getTotalBytes() < 400L);
        assertTrue(snapshot.getTotalBytes() > 0L);
        assertFalse(out.toByteArray().length >= 400);
    }

    @Test
    void aPartThatIsBeingReadIsNotThrownAway(@TempDir Path directory) throws IOException {
        final TestClock clock = new TestClock();
        spool = new TimeshiftSpool(directory.toFile(), 30_000L, clock);

        spool.append(bytes(1000, 1), 0, 1000);
        clock.advance(20_000L);
        spool.append(bytes(1000, 2), 0, 1000);

        final TimeshiftSnapshot snapshot = spool.snapshot(30_000L);

        // While the clip is being written, the buffer moves on.
        clock.advance(20_000L);
        spool.append(bytes(1000, 3), 0, 1000);
        clock.advance(20_000L);
        spool.append(bytes(1000, 4), 0, 1000);

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        snapshot.copyTo(out);
        spool.release(snapshot);

        // The clip must still hold the bytes it had when it was taken.
        assertEquals(2000L, out.size());
        assertEquals(1, out.toByteArray()[0]);
        assertEquals(2, out.toByteArray()[1999]);
    }

    @Test
    void aNewStationStartsWithAnEmptyBuffer(@TempDir Path directory) throws IOException {
        final TestClock clock = new TestClock();
        spool = new TimeshiftSpool(directory.toFile(), 60_000L, clock);

        spool.append(bytes(1000, 1), 0, 1000);
        assertFalse(spool.isEmpty());

        spool.reset();

        assertTrue(spool.isEmpty());
        assertEquals(0L, spool.getBufferedBytes());

        final TimeshiftSnapshot snapshot = spool.snapshot(30_000L);
        assertTrue(snapshot.isEmpty());
        spool.release(snapshot);
    }

    @Test
    void theBufferSaysHowMuchOfTheStreamItHolds(@TempDir Path directory) throws IOException {
        final TestClock clock = new TestClock();
        spool = new TimeshiftSpool(directory.toFile(), 300_000L, clock);

        spool.append(bytes(1000, 1), 0, 1000);
        clock.advance(30_000L);
        spool.append(bytes(1000, 2), 0, 1000);

        assertEquals(30_000L, spool.getBufferedMillis());
        assertEquals(2000L, spool.getBufferedBytes());
    }

    @Test
    void theTimeOfTheClipIsTheTimeOfTheStream(@TempDir Path directory) throws IOException {
        final TestClock clock = new TestClock();
        spool = new TimeshiftSpool(directory.toFile(), 300_000L, clock);

        spool.append(bytes(1000, 1), 0, 1000);
        clock.advance(20_000L);
        spool.append(bytes(1000, 2), 0, 1000);

        final TimeshiftSnapshot snapshot = spool.snapshot(15_000L);
        spool.release(snapshot);

        assertEquals(1_000_000L + 5_000L, snapshot.getStartTimeMillis());
        assertEquals(1_020_000L, snapshot.getEndTimeMillis());
        assertEquals(15_000L, snapshot.getDurationMillis());
    }

    @Test
    void theBytesBeforeTheBeginningOfAFrameAreLeftOut(@TempDir Path directory) throws IOException {
        final TestClock clock = new TestClock();
        spool = new TimeshiftSpool(directory.toFile(), 300_000L, clock);

        spool.append(bytes(100, 7), 0, 100);
        clock.advance(20_000L);
        spool.append(bytes(100, 8), 0, 100);

        final TimeshiftSnapshot snapshot = spool.snapshot(15_000L);

        // The clip starts in the middle of the first part, at the byte 25.
        // Another 25 bytes are left out, so that the clip begins at the
        // beginning of a frame.
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        snapshot.copyTo(out, 25);
        spool.release(snapshot);

        assertEquals(150L, out.size());
        assertEquals(7, out.toByteArray()[0]);
        assertEquals(8, out.toByteArray()[149]);
    }

    @Test
    void aClipThatIsWrittenWithoutALeavingOutGetsEveryByte(@TempDir Path directory)
            throws IOException {
        final TestClock clock = new TestClock();
        spool = new TimeshiftSpool(directory.toFile(), 300_000L, clock);

        spool.append(bytes(100, 7), 0, 100);
        clock.advance(20_000L);
        spool.append(bytes(100, 8), 0, 100);

        final TimeshiftSnapshot snapshot = spool.snapshot(15_000L);
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        snapshot.copyTo(out);
        spool.release(snapshot);

        assertEquals(175L, out.size());
    }
}
