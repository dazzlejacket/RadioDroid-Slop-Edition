package net.programmierecke.radiodroid2.logging;

/**
 * The sink of the app: every line goes to logcat, like it did before the
 * in-app log was added.
 *
 * <p>This class is the end of the road of a line. It calls
 * {@code android.util.Log} and nothing else, so it can never lead back into
 * the logger.</p>
 */
final class AndroidLogSink implements LogSink {

    /** The one sink of the app. */
    static final AndroidLogSink INSTANCE = new AndroidLogSink();

    /** The tag of a line that has no tag of its own. */
    private static final String FALLBACK_TAG = "RadioDroid";

    private AndroidLogSink() {
    }

    @Override
    public void write(LogLevel level, String tag, String message, Throwable error) {
        LogLevel effectiveLevel = level == null ? LogLevel.INFO : level;
        String effectiveTag = tag == null ? FALLBACK_TAG : tag;
        String effectiveMessage = message == null ? "null" : message;
        switch (effectiveLevel) {
            case VERBOSE:
                if (error == null) {
                    android.util.Log.v(effectiveTag, effectiveMessage);
                } else {
                    android.util.Log.v(effectiveTag, effectiveMessage, error);
                }
                break;
            case DEBUG:
                if (error == null) {
                    android.util.Log.d(effectiveTag, effectiveMessage);
                } else {
                    android.util.Log.d(effectiveTag, effectiveMessage, error);
                }
                break;
            case WARN:
                if (error == null) {
                    android.util.Log.w(effectiveTag, effectiveMessage);
                } else {
                    android.util.Log.w(effectiveTag, effectiveMessage, error);
                }
                break;
            case ERROR:
                if (error == null) {
                    android.util.Log.e(effectiveTag, effectiveMessage);
                } else {
                    android.util.Log.e(effectiveTag, effectiveMessage, error);
                }
                break;
            case INFO:
            default:
                if (error == null) {
                    android.util.Log.i(effectiveTag, effectiveMessage);
                } else {
                    android.util.Log.i(effectiveTag, effectiveMessage, error);
                }
                break;
        }
    }
}
