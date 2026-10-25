package net.programmierecke.radiodroid2.logging;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The place where every line of the log goes.
 *
 * <p>The class works like {@code android.util.Log}, so it can take its place
 * without changing the look of the call. Every line is handed over to logcat
 * as before. On top of that the line is kept in a ring buffer and written
 * into a log file, so the log can be read inside the app, in the settings,
 * without a computer with a cable attached.</p>
 *
 * <p>The settings decide how much is kept. The default keeps the important
 * lines, so a problem with the playback can be looked at on the phone
 * itself.</p>
 *
 * <p>A line leaves the logger exactly once, through the sink. The logger
 * never calls its own methods for a line again - a logger that calls itself
 * runs out of stack and takes the app down with it.</p>
 */
public final class AppLog {

    /** The number of lines the buffer holds. */
    private static final int BUFFER_CAPACITY = 2000;

    /** The tag of the lines that come from the last run of the app. */
    private static final String TAG_OF_PREVIOUS_RUN = "last run";

    /** The key of the setting that says how much of the log is kept. */
    public static final String PREF_KEY_LOG_LEVEL = "settings_log_level";

    /** The value of the setting that keeps nothing at all. */
    public static final String LEVEL_OFF = LogSetting.OFF;

    /** The value of the setting that keeps the important lines. */
    public static final String LEVEL_NORMAL = LogSetting.NORMAL;

    /** The value of the setting that keeps the lines for the developer. */
    public static final String LEVEL_VERBOSE = LogSetting.VERBOSE;

    /** The value of the setting that keeps every single line. */
    public static final String LEVEL_ALL = LogSetting.ALL;

    private static final LogRingBuffer BUFFER = new LogRingBuffer(BUFFER_CAPACITY);

    /**
     * How often the logger may be entered inside itself before the cycle is
     * broken. The sink of the app never does that, so the number is only
     * reached when a sink logs while it logs.
     */
    private static final int MAX_REENTRANCY = 8;

    /**
     * The sink the lines go to. It is the end of the road of a line.
     */
    private static volatile LogSink sink = AndroidLogSink.INSTANCE;

    /**
     * How many lines had to be written straight to logcat, because the sink
     * called back into the logger.
     */
    private static final AtomicInteger REENTRANCY_COUNT = new AtomicInteger();

    /**
     * How many times the sink threw an exception. The line was written to
     * logcat anyway.
     */
    private static final AtomicInteger SINK_FAILURE_COUNT = new AtomicInteger();

    /**
     * How deep the logger stands in itself on the running thread. It is a
     * counter and not a flag, so the logger stays usable from a thread that
     * logs while it logs.
     */
    private static final ThreadLocal<int[]> DEPTH = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            return new int[]{0};
        }
    };

    private static volatile boolean captureEnabled = true;
    private static volatile LogLevel minimumLevel = LogLevel.INFO;
    private static volatile LogFileStore fileStore;
    private static volatile SharedPreferences preferences;

    private AppLog() {
    }

    /**
     * Prepares the log. It has to be called once, when the app starts.
     *
     * @param context the context of the app
     */
    public static void init(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        if (appContext == null) {
            appContext = context;
        }
        if (fileStore == null) {
            File cacheDir = appContext.getCacheDir();
            if (cacheDir != null) {
                File logFile = new File(new File(cacheDir, "logs"), "radiodroid.log");
                fileStore = new LogFileStore(logFile);
            }
        }
        if (preferences == null) {
            preferences = readPreferences(appContext);
        }
        SharedPreferences prefs = preferences;
        String setting = prefs == null
                ? LEVEL_NORMAL
                : prefs.getString(PREF_KEY_LOG_LEVEL, LEVEL_NORMAL);
        applySetting(setting);
        restorePreviousRun();
    }

    /**
     * The preferences of the app, or null when they cannot be read.
     *
     * @param context the context of the app
     * @return the preferences, may be null
     */
    private static SharedPreferences readPreferences(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context);
        } catch (RuntimeException e) {
            // Without the preferences the default setting is used.
            return null;
        }
    }

    /**
     * Puts the log of the last run of the app back into the buffer.
     *
     * <p>When the app was killed while the playback was running, the log of
     * that run is still in the log file. It is read back, so the reason for
     * the crash can be seen.</p>
     */
    private static void restorePreviousRun() {
        LogFileStore store = fileStore;
        if (store == null || !captureEnabled) {
            return;
        }
        List<String> lines = store.readTail(BUFFER_CAPACITY);
        if (lines.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (String line : lines) {
            if (line == null || line.isEmpty()) {
                continue;
            }
            BUFFER.append(new LogEntry(now, LogLevel.INFO, TAG_OF_PREVIOUS_RUN, LogRedactor.redact(line)));
        }
    }

    /**
     * Takes the level of the setting and keeps the log accordingly.
     *
     * @param setting the value of the setting
     */
    public static void applySetting(String setting) {
        captureEnabled = LogSetting.isEnabledFor(setting);
        minimumLevel = LogSetting.levelFor(setting);
    }

    /** The value the setting currently has. */
    public static String getSetting() {
        return LogSetting.settingFor(minimumLevel, captureEnabled);
    }

    /** The lowest level that is kept right now. */
    public static LogLevel getMinimumLevel() {
        return minimumLevel;
    }

    /** Whether lines are kept at all. */
    public static boolean isCaptureEnabled() {
        return captureEnabled;
    }

    /**
     * Keeps the lines from the given level up.
     *
     * @param level the lowest level that is kept
     */
    public static void setMinimumLevel(LogLevel level) {
        minimumLevel = level == null ? LogLevel.INFO : level;
        captureEnabled = true;
    }

    /**
     * The lines of the log, the oldest one first.
     *
     * @return the lines of the log
     */
    public static List<LogEntry> getEntries() {
        return BUFFER.snapshot();
    }

    /**
     * The lines of the log that pass the filter.
     *
     * @param query the filter to use
     * @return the wanted lines of the log
     */
    public static List<LogEntry> getEntries(LogQuery query) {
        if (query == null) {
            return BUFFER.snapshot();
        }
        return query.apply(BUFFER.snapshot());
    }

    /** Removes all lines from the log and from the log file. */
    public static void clear() {
        BUFFER.clear();
        LogFileStore store = fileStore;
        if (store != null) {
            store.delete();
        }
    }

    /**
     * The file the log is written into.
     *
     * @return the log file, or null when there is none
     */
    public static File getLogFile() {
        LogFileStore store = fileStore;
        return store == null ? null : store.getFile();
    }

    /**
     * Writes the given lines into a text that can be handed over to somebody
     * else.
     *
     * <p>The lines are taken through the redactor again, so a line that was
     * written before the redactor existed cannot carry a secret into the
     * text that leaves the app.</p>
     *
     * @param entries the lines to write
     * @return the text of the log
     */
    public static String exportAsText(List<LogEntry> entries) {
        StringBuilder builder = new StringBuilder();
        builder.append("RadioDroid log\n");
        if (entries != null) {
            for (LogEntry entry : entries) {
                builder.append(safeEntry(entry).formatForFile());
                builder.append('\n');
            }
        }
        return builder.toString();
    }

    public static int v(String tag, String msg) {
        return log(LogLevel.VERBOSE, tag, msg, null);
    }

    public static int v(String tag, String msg, Throwable tr) {
        return log(LogLevel.VERBOSE, tag, msg, tr);
    }

    public static int d(String tag, String msg) {
        return log(LogLevel.DEBUG, tag, msg, null);
    }

    public static int d(String tag, String msg, Throwable tr) {
        return log(LogLevel.DEBUG, tag, msg, tr);
    }

    public static int i(String tag, String msg) {
        return log(LogLevel.INFO, tag, msg, null);
    }

    public static int i(String tag, String msg, Throwable tr) {
        return log(LogLevel.INFO, tag, msg, tr);
    }

    public static int w(String tag, String msg) {
        return log(LogLevel.WARN, tag, msg, null);
    }

    public static int w(String tag, String msg, Throwable tr) {
        return log(LogLevel.WARN, tag, msg, tr);
    }

    public static int e(String tag, String msg) {
        return log(LogLevel.ERROR, tag, msg, null);
    }

    public static int e(String tag, String msg, Throwable tr) {
        return log(LogLevel.ERROR, tag, msg, tr);
    }

    public static boolean isLoggable(String tag, int level) {
        return android.util.Log.isLoggable(tag, level);
    }

    public static String getStackTraceString(Throwable tr) {
        return LogStackTrace.of(tr);
    }

    /**
     * The sink the lines go to.
     *
     * @return the sink of the app
     */
    public static LogSink getSink() {
        return sink;
    }

    /**
     * Sets the sink the lines go to.
     *
     * <p>The tests use it to see what the logger does. A sink must not call
     * the logger itself, that would make the app run out of stack. The logger
     * watches for that and breaks the cycle, but the line is then written
     * straight to logcat.</p>
     *
     * @param newSink the new sink, null puts the plain logcat back
     */
    public static void setSink(LogSink newSink) {
        sink = newSink == null ? AndroidLogSink.INSTANCE : newSink;
    }

    /**
     * How many lines had to be written straight to logcat, because the sink
     * called back into the logger.
     *
     * @return the number of such lines
     */
    public static int getReentrancyCount() {
        return REENTRANCY_COUNT.get();
    }

    /**
     * How many times the sink threw an exception. The line was written to
     * logcat anyway.
     *
     * @return the number of such lines
     */
    public static int getSinkFailureCount() {
        return SINK_FAILURE_COUNT.get();
    }

    /**
     * The one place where a line of the log is made.
     *
     * <p>The line goes to the sink first and is kept afterwards. The sink is
     * the end of the road: the logger never calls its own methods again for
     * the same line. A logger that calls itself runs out of stack, which is
     * what happened to the app before this method was the only way into the
     * logger.</p>
     *
     * @param level the severity of the line
     * @param tag the tag of the line
     * @param msg the text of the line
     * @param tr the error of the line, may be null
     * @return the size of the line in logcat, as {@code android.util.Log} does
     */
    private static int log(LogLevel level, String tag, String msg, Throwable tr) {
        LogLevel effectiveLevel = level == null ? LogLevel.INFO : level;
        dispatch(effectiveLevel, tag, msg, tr);
        capture(effectiveLevel, tag, msg, tr);
        return 0;
    }

    /**
     * Hands the line over to the sink.
     *
     * @param level the severity of the line
     * @param tag the tag of the line
     * @param msg the text of the line
     * @param tr the error of the line, may be null
     */
    private static void dispatch(LogLevel level, String tag, String msg, Throwable tr) {
        int[] depth = DEPTH.get();
        if (depth[0] >= MAX_REENTRANCY) {
            // The sink logs while it logs. Calling it again would repeat the
            // cycle until the stack is gone, so the line goes straight to
            // logcat, which never calls back into the app. The line is not
            // lost, and the logger stays usable.
            REENTRANCY_COUNT.incrementAndGet();
            writeToLogcat(level, tag, msg, tr);
            return;
        }
        depth[0]++;
        try {
            sink.write(level, tag, msg, tr);
        } catch (RuntimeException e) {
            // A broken sink must not take the app down with it.
            SINK_FAILURE_COUNT.incrementAndGet();
            writeToLogcat(level, tag, msg, tr);
        } finally {
            depth[0]--;
        }
    }

    /**
     * Writes the line straight to logcat, without the sink in between.
     *
     * @param level the severity of the line
     * @param tag the tag of the line
     * @param msg the text of the line
     * @param tr the error of the line, may be null
     */
    private static void writeToLogcat(LogLevel level, String tag, String msg, Throwable tr) {
        try {
            AndroidLogSink.INSTANCE.write(level, tag, msg, tr);
        } catch (RuntimeException e) {
            // Nothing that can be done about it.
        }
    }

    /**
     * Keeps the line in the log of the app and writes it into the log file.
     *
     * <p>This is the one place where a line of the log is made, so this is
     * the one place where the secrets are taken out. Every line that reaches
     * the file, the screen of the app and the text that is shared goes
     * through {@link LogRedactor} first, so no caller can leak a secret by
     * forgetting to take it out. The text of the error is taken out as
     * well, because it can carry the address of the server of the user.</p>
     *
     * @param level the severity of the line
     * @param tag the tag of the line
     * @param msg the text of the line
     * @param tr the error of the line, may be null
     */
    private static void capture(LogLevel level, String tag, String msg, Throwable tr) {
        if (!captureEnabled || !level.isAtLeast(minimumLevel)) {
            return;
        }
        String safeTag = LogRedactor.redactTag(tag);
        String text = msg == null ? "null" : LogRedactor.redact(msg, tag);
        String stackTrace = tr == null ? null : LogRedactor.redact(LogStackTrace.of(tr), tag);
        LogEntry entry = new LogEntry(System.currentTimeMillis(), level, safeTag, text, stackTrace);
        BUFFER.append(entry);
        LogFileStore store = fileStore;
        if (store != null) {
            store.write(entry.formatForFile());
        }
    }

    /**
     * A line of the log without the secrets in it.
     *
     * @param entry the line of the log
     * @return the line without the secrets
     */
    private static LogEntry safeEntry(LogEntry entry) {
        if (entry == null) {
            return new LogEntry(0, LogLevel.INFO, "", "");
        }
        return new LogEntry(entry.getTimestampMs(), entry.getLevel(),
                LogRedactor.redactTag(entry.getTag()),
                LogRedactor.redact(entry.getMessage(), entry.getTag()),
                LogRedactor.redact(entry.getStackTrace(), entry.getTag()));
    }
}
