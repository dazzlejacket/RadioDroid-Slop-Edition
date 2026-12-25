package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.logging.LogRedactor;

import java.util.Locale;

/**
 * The listener-facing reason why a station could not be imported.
 *
 * <p>The exact exception belongs in the diagnostic log, not in the import
 * list: exception class names, HTTP details and server diagnostics are
 * implementation details. This class keeps only the kind of problem that a
 * listener can act on. Secrets are removed before the message is inspected.</p>
 */
public final class ImportFailureReason {

    private ImportFailureReason() {
    }

    /** A concise reason that can be shown beside the station that was left out. */
    @NonNull
    public static String of(@Nullable Throwable error) {
        if (error == null) {
            return "";
        }
        String type = error.getClass().getSimpleName().toLowerCase(Locale.US);
        String message = LogRedactor.redact(error.getMessage()).toLowerCase(Locale.US);
        String combined = type + " " + message;
        if (combined.contains("timeout") || combined.contains("timed out")) {
            return "The server took too long to answer.";
        }
        if (combined.contains("unknownhost") || combined.contains("unreachable")
                || combined.contains("connection refused") || combined.contains("connectexception")
                || combined.contains("no route")) {
            return "The server could not be reached.";
        }
        if (combined.contains("certificate") || combined.contains("ssl")
                || combined.contains("handshake")) {
            return "The secure connection could not be established.";
        }
        if (combined.contains("401") || combined.contains("403")
                || combined.contains("unauthorized") || combined.contains("forbidden")) {
            return "The server did not accept the address or account.";
        }
        if (combined.contains("404") || combined.contains("not found")) {
            return "The station was not found.";
        }
        if (combined.contains("malformed") || combined.contains("parse")
                || combined.contains("json") || combined.contains("unsupported")
                || combined.contains("illegalargument")) {
            return "This station entry is not supported.";
        }
        return "This station could not be imported.";
    }

    /** A short generic reason without any diagnostic detail. */
    @NonNull
    public static String ofTypeOnly(@Nullable Throwable error) {
        return error == null ? "" : "This station could not be imported.";
    }
}
