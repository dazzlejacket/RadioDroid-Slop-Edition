package net.programmierecke.radiodroid2.logging;

/**
 * The setting that says how much of the log is kept.
 *
 * <p>The class is plain Java without any Android dependency, so the rules
 * around it can be checked in a unit test.</p>
 */
public final class LogSetting {

    /** Nothing of the log is kept. */
    public static final String OFF = "off";

    /** The important lines are kept. */
    public static final String NORMAL = "normal";

    /** The lines for the developer are kept as well. */
    public static final String VERBOSE = "verbose";

    /** Every single line is kept. */
    public static final String ALL = "all";

    private LogSetting() {
    }

    /**
     * The level that belongs to the value of the setting.
     *
     * @param setting the value of the setting
     * @return the lowest level that is kept
     */
    public static LogLevel levelFor(String setting) {
        if (VERBOSE.equals(setting)) {
            return LogLevel.DEBUG;
        }
        if (ALL.equals(setting)) {
            return LogLevel.VERBOSE;
        }
        return LogLevel.INFO;
    }

    /**
     * Whether the log is kept at all.
     *
     * @param setting the value of the setting
     * @return false when the log is switched off
     */
    public static boolean isEnabledFor(String setting) {
        return !OFF.equals(setting);
    }

    /**
     * The value of the setting that belongs to a level.
     *
     * @param level the lowest level that is kept
     * @param enabled whether the log is kept at all
     * @return the value of the setting
     */
    public static String settingFor(LogLevel level, boolean enabled) {
        if (!enabled) {
            return OFF;
        }
        if (level == null) {
            return NORMAL;
        }
        if (level == LogLevel.VERBOSE) {
            return ALL;
        }
        if (level == LogLevel.DEBUG) {
            return VERBOSE;
        }
        return NORMAL;
    }
}
