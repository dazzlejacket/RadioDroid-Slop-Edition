package net.programmierecke.radiodroid2.logging;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Map;
import java.util.TreeMap;

/**
 * Writes a short, structured line about an event into the log.
 *
 * <p>The line of the log is the only thing the user can hand over when
 * something went wrong, so it has to carry the numbers of the event and
 * nothing that belongs to the account of the user. A line of the diagnostics
 * looks like this:</p>
 *
 * <pre>
 * DIAG what=import added=0 parsed=177 selected=177
 * </pre>
 *
 * <p>Every value is redacted before it is written, the keys are sorted, so
 * the line is the same every time and can be found with a search, and the
 * line never carries a line break, so one event is always one line.</p>
 *
 * <p>The class is plain Java without any Android dependency, so the shape of
 * the line can be checked in a unit test.</p>
 */
public final class Diagnostics {

    /** The word that every line of the diagnostics starts with. */
    public static final String PREFIX = "DIAG";

    /** What is written when a name is not known. */
    private static final String UNKNOWN = "-";

    private Diagnostics() {
    }

    /**
     * Writes one line about an event into the log.
     *
     * <p>The line is written with the level INFO, so it is part of the log
     * that the user can see and share.</p>
     *
     * @param tag the tag of the line, normally the name of the class that
     *            writes the line
     * @param what the name of the event, e.g. {@code import}
     * @param values the numbers of the event, the keys are sorted
     */
    public static void summary(@Nullable String tag, @Nullable String what, @Nullable Map<String, ?> values) {
        AppLog.i(tag, format(what, values));
    }

    /**
     * Builds the line of an event without writing it into the log.
     *
     * @param what the name of the event, e.g. {@code import}
     * @param values the numbers of the event, the keys are sorted
     * @return the line of the event
     */
    @NonNull
    public static String format(@Nullable String what, @Nullable Map<String, ?> values) {
        StringBuilder builder = new StringBuilder(PREFIX);
        builder.append(" what=");
        builder.append(oneWord(what));
        if (values != null && !values.isEmpty()) {
            for (Map.Entry<String, Object> entry : sorted(values).entrySet()) {
                builder.append(' ');
                builder.append(oneWord(entry.getKey()));
                builder.append('=');
                builder.append(oneLine(LogRedactor.redact(textOf(entry.getValue()))));
            }
        }
        return builder.toString();
    }

    /**
     * The values of an event, sorted by their keys.
     *
     * @param values the numbers of the event
     * @return the numbers, sorted by their keys
     */
    @NonNull
    private static Map<String, Object> sorted(@NonNull Map<String, ?> values) {
        Map<String, Object> sorted = new TreeMap<>();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            if (entry == null || entry.getKey() == null) {
                continue;
            }
            sorted.put(entry.getKey(), entry.getValue());
        }
        return sorted;
    }

    /**
     * The text of a value.
     *
     * @param value the value of the event
     * @return the text of the value
     */
    @NonNull
    private static String textOf(@Nullable Object value) {
        return value == null ? "null" : String.valueOf(value);
    }

    /**
     * A name without a space in it, so the line stays readable.
     *
     * @param name the name of the event or the key of a value
     * @return the name, ready to be written
     */
    @NonNull
    private static String oneWord(@Nullable String name) {
        if (name == null) {
            return UNKNOWN;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return UNKNOWN;
        }
        StringBuilder builder = new StringBuilder(trimmed.length());
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (Character.isWhitespace(c)) {
                builder.append('_');
            } else {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    /**
     * A text without a line break in it, so one event stays one line.
     *
     * @param text the text of a value
     * @return the text, ready to be written
     */
    @NonNull
    private static String oneLine(@Nullable String text) {
        if (text == null) {
            return "null";
        }
        StringBuilder builder = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029') {
                builder.append(' ');
            } else {
                builder.append(c);
            }
        }
        return builder.toString();
    }
}
