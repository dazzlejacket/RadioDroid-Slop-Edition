package net.programmierecke.radiodroid2.logging;

/**
 * The severity of a line of the log.
 *
 * <p>The priorities are the ones of {@code android.util.Log}, so a level can
 * be handed over to the logcat without a translation table.</p>
 *
 * <p>The class is plain Java without any Android dependency, so the rules
 * around it can be checked in a unit test.</p>
 */
public enum LogLevel {

    VERBOSE(2),
    DEBUG(3),
    INFO(4),
    WARN(5),
    ERROR(6);

    private final int priority;

    LogLevel(int priority) {
        this.priority = priority;
    }

    /** The priority of the level, the same number that logcat uses. */
    public int getPriority() {
        return priority;
    }

    /**
     * The level that belongs to a priority of logcat.
     *
     * @param priority the priority of logcat
     * @return the level, or {@link #INFO} when the priority is unknown
     */
    public static LogLevel fromPriority(int priority) {
        for (LogLevel level : values()) {
            if (level.priority == priority) {
                return level;
            }
        }
        return INFO;
    }

    /**
     * Whether a line of this level is important enough for a filter that
     * wants the given level and everything above it.
     *
     * @param minimum the lowest level that is still wanted
     * @return true when a line of this level passes the filter
     */
    public boolean isAtLeast(LogLevel minimum) {
        if (minimum == null) {
            return true;
        }
        return priority >= minimum.priority;
    }

    /**
     * The one letter that stands for the level in the log.
     *
     * @return the letter of the level
     */
    public char getLetter() {
        switch (this) {
            case VERBOSE:
                return 'V';
            case DEBUG:
                return 'D';
            case INFO:
                return 'I';
            case WARN:
                return 'W';
            case ERROR:
            default:
                return 'E';
        }
    }
}
