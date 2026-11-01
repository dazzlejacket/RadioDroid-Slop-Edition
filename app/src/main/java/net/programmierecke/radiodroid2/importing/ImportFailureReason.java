package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.logging.LogRedactor;

/**
 * The reason why a station could not be imported.
 *
 * <p>The user wants to know why a station was left out, so the reason is
 * shown next to the name of the station. The message of an error can carry
 * the address of a stream or the account of the user, so it goes through the
 * {@link LogRedactor} before it is shown - the same rule that holds for every
 * line of the log of the app.</p>
 *
 * <p>The class has no Android dependency, so every rule can be checked in a
 * unit test.</p>
 */
public final class ImportFailureReason {

    /** The longest reason that is shown to the user. */
    private static final int MAX_LENGTH = 160;

    private ImportFailureReason() {
    }

    /**
     * The reason why a station could not be imported.
     *
     * <p>The reason is the kind of the error and its message, without any
     * secret in it.</p>
     *
     * @param error the error that the station raised, may be null.
     * @return the reason, or an empty text when there is no error.
     */
    @NonNull
    public static String of(@Nullable Throwable error) {
        if (error == null) {
            return "";
        }
        String type = error.getClass().getSimpleName();
        String message = LogRedactor.redact(error.getMessage());
        if (message == null || message.trim().isEmpty()) {
            return type;
        }
        return type + ": " + shorten(message.trim());
    }

    /**
     * The reason without the message of the error.
     *
     * <p>It is used for the errors whose message can carry something that
     * must not be shown, so that only the kind of the error is named.</p>
     *
     * @param error the error that the station raised, may be null.
     * @return the kind of the error, or an empty text when there is no error.
     */
    @NonNull
    public static String ofTypeOnly(@Nullable Throwable error) {
        if (error == null) {
            return "";
        }
        return error.getClass().getSimpleName();
    }

    /**
     * Cuts a long message off, so that the reason stays readable.
     */
    @NonNull
    private static String shorten(@NonNull String message) {
        if (message.length() <= MAX_LENGTH) {
            return message;
        }
        return message.substring(0, MAX_LENGTH) + "...";
    }
}
