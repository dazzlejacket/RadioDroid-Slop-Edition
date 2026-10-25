package net.programmierecke.radiodroid2.logging;

import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * The stack trace of an error, as a text.
 *
 * <p>The text is the same that {@code android.util.Log.getStackTraceString}
 * produces, so the log file and the log screen show the stack trace the
 * developer expects. The class is plain Java without any Android dependency,
 * so the format can be checked in a unit test.</p>
 */
final class LogStackTrace {

    private LogStackTrace() {
    }

    /**
     * The stack trace of the given error.
     *
     * @param error the error, may be null
     * @return the stack trace, an empty text when there is no error
     */
    static String of(Throwable error) {
        if (error == null) {
            return "";
        }
        StringWriter writer = new StringWriter();
        PrintWriter printer = new PrintWriter(writer);
        error.printStackTrace(printer);
        printer.flush();
        return writer.toString();
    }
}
