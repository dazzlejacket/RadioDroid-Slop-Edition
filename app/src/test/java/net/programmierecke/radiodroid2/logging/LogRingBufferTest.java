package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The buffer that keeps the last lines of the log.
 */
class LogRingBufferTest {

    private LogEntry entry(int number) {
        return new LogEntry(1000 + number, LogLevel.INFO, "Tag", "Message " + number);
    }

    @Test
    void anEmptyBufferHasNoLine() {
        LogRingBuffer buffer = new LogRingBuffer(10);

        assertTrue(buffer.isEmpty());
        assertEquals(0, buffer.size());
        assertTrue(buffer.snapshot().isEmpty());
    }

    @Test
    void theLinesAreKeptInTheOrderTheyCameIn() {
        LogRingBuffer buffer = new LogRingBuffer(10);

        buffer.append(entry(1));
        buffer.append(entry(2));
        buffer.append(entry(3));

        List<LogEntry> lines = buffer.snapshot();
        assertEquals(3, lines.size());
        assertEquals("Message 1", lines.get(0).getMessage());
        assertEquals("Message 2", lines.get(1).getMessage());
        assertEquals("Message 3", lines.get(2).getMessage());
    }

    @Test
    void theOldestLineMakesRoomForTheNewestOne() {
        LogRingBuffer buffer = new LogRingBuffer(3);

        for (int i = 1; i <= 5; i++) {
            buffer.append(entry(i));
        }

        List<LogEntry> lines = buffer.snapshot();
        assertEquals(3, lines.size());
        assertEquals("Message 3", lines.get(0).getMessage());
        assertEquals("Message 4", lines.get(1).getMessage());
        assertEquals("Message 5", lines.get(2).getMessage());
    }

    @Test
    void theBufferNeverGrowsOverItsCapacity() {
        LogRingBuffer buffer = new LogRingBuffer(2);

        for (int i = 0; i < 100; i++) {
            buffer.append(entry(i));
        }

        assertEquals(2, buffer.size());
        assertEquals(2, buffer.capacity());
    }

    @Test
    void clearingRemovesEveryLine() {
        LogRingBuffer buffer = new LogRingBuffer(10);
        buffer.append(entry(1));
        buffer.append(entry(2));

        buffer.clear();

        assertTrue(buffer.isEmpty());
        assertEquals(0, buffer.size());
        assertTrue(buffer.snapshot().isEmpty());
    }

    @Test
    void aBufferNeedsRoomForAtLeastOneLine() {
        try {
            new LogRingBuffer(0);
            org.junit.jupiter.api.Assertions.fail("A buffer without room has to be refused.");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("capacity"));
        }
    }

    @Test
    void aSnapshotIsACopyAndDoesNotChangeWithTheBuffer() {
        LogRingBuffer buffer = new LogRingBuffer(10);
        buffer.append(entry(1));

        List<LogEntry> lines = buffer.snapshot();
        buffer.append(entry(2));

        assertEquals(1, lines.size());
        assertEquals(2, buffer.snapshot().size());
    }

    @Test
    void linesThatAreWrittenAtTheSameTimeAllSurvive() throws InterruptedException {
        final int threads = 4;
        final int linesPerThread = 250;
        final LogRingBuffer buffer = new LogRingBuffer(threads * linesPerThread);
        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(threads);

        for (int t = 0; t < threads; t++) {
            final int number = t;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        start.await();
                        for (int i = 0; i < linesPerThread; i++) {
                            buffer.append(entry(number * linesPerThread + i));
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                }
            }).start();
        }

        start.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(threads * linesPerThread, buffer.size());
        assertFalse(buffer.isEmpty());
    }
}
