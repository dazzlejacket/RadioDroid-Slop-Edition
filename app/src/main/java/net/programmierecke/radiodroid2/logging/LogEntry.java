package net.programmierecke.radiodroid2.logging;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * One line of the log.
 *
 * <p>The class is plain Java without any Android dependency, so the format
 * of a line can be checked in a unit test.</p>
 */
public final class LogEntry {

    private static final String TIME_PATTERN = "HH:mm:ss.SSS";
    private static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss.SSS";

    private static final ThreadLocal<SimpleDateFormat> TIME_FORMAT =
            new ThreadLocal<SimpleDateFormat>() {
                @Override
                protected SimpleDateFormat initialValue() {
                    return new SimpleDateFormat(TIME_PATTERN, Locale.getDefault());
                }
            };

    private static final ThreadLocal<SimpleDateFormat> DATE_TIME_FORMAT =
            new ThreadLocal<SimpleDateFormat>() {
                @Override
                protected SimpleDateFormat initialValue() {
                    return new SimpleDateFormat(DATE_TIME_PATTERN, Locale.getDefault());
                }
            };

    private final long timestampMs;
    private final LogLevel level;
    private final String tag;
    private final String message;
    private final String stackTrace;

    public LogEntry(long timestampMs, LogLevel level, String tag, String message, String stackTrace) {
        this.timestampMs = timestampMs;
        this.level = level == null ? LogLevel.INFO : level;
        this.tag = tag == null ? "" : tag;
        this.message = message == null ? "" : message;
        this.stackTrace = stackTrace;
    }

    public LogEntry(long timestampMs, LogLevel level, String tag, String message) {
        this(timestampMs, level, tag, message, null);
    }

    public long getTimestampMs() {
        return timestampMs;
    }

    public LogLevel getLevel() {
        return level;
    }

    public String getTag() {
        return tag;
    }

    public String getMessage() {
        return message;
    }

    /** The stack trace of the error, or null when the line has none. */
    public String getStackTrace() {
        return stackTrace;
    }

    /** Whether the line belongs to the given tag. */
    public boolean hasTag(String tagPart) {
        if (tagPart == null || tagPart.isEmpty()) {
            return true;
        }
        return tag.toLowerCase(Locale.getDefault()).contains(tagPart.toLowerCase(Locale.getDefault()));
    }

    /** Whether the text of the line contains the given text. */
    public boolean hasText(String textPart) {
        if (textPart == null || textPart.isEmpty()) {
            return true;
        }
        String needle = textPart.toLowerCase(Locale.getDefault());
        if (message.toLowerCase(Locale.getDefault()).contains(needle)) {
            return true;
        }
        return tag.toLowerCase(Locale.getDefault()).contains(needle);
    }

    /**
     * The line as it is shown in the log screen.
     *
     * @return the readable line
     */
    public String format() {
        StringBuilder builder = new StringBuilder();
        builder.append(TIME_FORMAT.get().format(new Date(timestampMs)));
        builder.append(' ');
        builder.append(level.getLetter());
        builder.append('/');
        builder.append(tag);
        builder.append(": ");
        builder.append(message);
        if (stackTrace != null && !stackTrace.isEmpty()) {
            builder.append('\n');
            builder.append(stackTrace);
        }
        return builder.toString();
    }

    /**
     * The line as it is written into the shared log file. It carries the
     * date, so the file can be read without knowing when it was made.
     *
     * @return the line for the log file
     */
    public String formatForFile() {
        StringBuilder builder = new StringBuilder();
        builder.append(DATE_TIME_FORMAT.get().format(new Date(timestampMs)));
        builder.append(' ');
        builder.append(level.getLetter());
        builder.append('/');
        builder.append(tag);
        builder.append(": ");
        builder.append(message);
        if (stackTrace != null && !stackTrace.isEmpty()) {
            builder.append('\n');
            builder.append(stackTrace);
        }
        return builder.toString();
    }

    @Override
    public String toString() {
        return format();
    }
}
