package net.programmierecke.radiodroid2.logging;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A ring buffer that keeps the last lines of the log.
 *
 * <p>When the buffer is full, the oldest line makes room for the newest one.
 * That way the log always shows what happened just now, without growing
 * without bounds.</p>
 *
 * <p>The class is plain Java without any Android dependency, so the rules
 * around it can be checked in a unit test.</p>
 */
public final class LogRingBuffer {

    private final LogEntry[] entries;
    private int nextIndex;
    private int size;

    public LogRingBuffer(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("The capacity of the log buffer must be at least 1.");
        }
        entries = new LogEntry[capacity];
    }

    /**
     * Adds a line to the buffer. The oldest line is dropped when the buffer
     * is full.
     *
     * @param entry the line to add
     */
    public synchronized void append(LogEntry entry) {
        if (entry == null) {
            return;
        }
        entries[nextIndex] = entry;
        nextIndex = (nextIndex + 1) % entries.length;
        if (size < entries.length) {
            size++;
        }
    }

    /**
     * All lines of the buffer, the oldest one first.
     *
     * @return a copy of the lines, safe to walk through
     */
    public synchronized List<LogEntry> snapshot() {
        if (size == 0) {
            return Collections.emptyList();
        }
        List<LogEntry> copy = new ArrayList<>(size);
        int start = (nextIndex - size + entries.length) % entries.length;
        for (int i = 0; i < size; i++) {
            copy.add(entries[(start + i) % entries.length]);
        }
        return copy;
    }

    /**
     * Removes all lines from the buffer.
     */
    public synchronized void clear() {
        for (int i = 0; i < entries.length; i++) {
            entries[i] = null;
        }
        nextIndex = 0;
        size = 0;
    }

    /** The number of lines the buffer holds right now. */
    public synchronized int size() {
        return size;
    }

    /** The number of lines the buffer can hold at most. */
    public int capacity() {
        return entries.length;
    }

    /** Whether the buffer holds no line at all. */
    public synchronized boolean isEmpty() {
        return size == 0;
    }
}
