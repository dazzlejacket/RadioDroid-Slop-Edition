package net.programmierecke.radiodroid2.logging;

import java.util.ArrayList;
import java.util.List;

/**
 * The filter of the log screen.
 *
 * <p>A query keeps the lines that are important enough, that belong to a
 * wanted tag and that mention a wanted text. Every part of the filter can be
 * left out, then it does not narrow the log down.</p>
 *
 * <p>The class is plain Java without any Android dependency, so the rules
 * around it can be checked in a unit test.</p>
 */
public final class LogQuery {

    private final LogLevel minimumLevel;
    private final String tagPart;
    private final String textPart;

    public LogQuery(LogLevel minimumLevel, String tagPart, String textPart) {
        this.minimumLevel = minimumLevel;
        this.tagPart = tagPart;
        this.textPart = textPart;
    }

    /** A filter that lets every line through. */
    public static LogQuery all() {
        return new LogQuery(null, null, null);
    }

    /**
     * The copy of the query that only keeps lines from the given level up.
     *
     * @param level the lowest level that is still wanted
     * @return the new query
     */
    public LogQuery withMinimumLevel(LogLevel level) {
        return new LogQuery(level, tagPart, textPart);
    }

    /**
     * The copy of the query that only keeps lines of the given tag.
     *
     * @param tag the wanted part of the tag, may be null
     * @return the new query
     */
    public LogQuery withTag(String tag) {
        return new LogQuery(minimumLevel, tag, textPart);
    }

    /**
     * The copy of the query that only keeps lines that mention the given text.
     *
     * @param text the wanted text, may be null
     * @return the new query
     */
    public LogQuery withText(String text) {
        return new LogQuery(minimumLevel, tagPart, text);
    }

    public LogLevel getMinimumLevel() {
        return minimumLevel;
    }

    public String getTagPart() {
        return tagPart;
    }

    public String getTextPart() {
        return textPart;
    }

    /** Whether the query narrows the log down at all. */
    public boolean isEmpty() {
        return minimumLevel == null
                && (tagPart == null || tagPart.isEmpty())
                && (textPart == null || textPart.isEmpty());
    }

    /**
     * Whether a line passes the filter.
     *
     * @param entry the line to check
     * @return true when the line is wanted
     */
    public boolean matches(LogEntry entry) {
        if (entry == null) {
            return false;
        }
        if (minimumLevel != null && !entry.getLevel().isAtLeast(minimumLevel)) {
            return false;
        }
        if (!entry.hasTag(tagPart)) {
            return false;
        }
        return entry.hasText(textPart);
    }

    /**
     * All lines that pass the filter.
     *
     * @param entries the lines to filter
     * @return the wanted lines, the order of the given list is kept
     */
    public List<LogEntry> apply(List<LogEntry> entries) {
        List<LogEntry> result = new ArrayList<>();
        if (entries == null) {
            return result;
        }
        for (LogEntry entry : entries) {
            if (matches(entry)) {
                result.add(entry);
            }
        }
        return result;
    }
}
