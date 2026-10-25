package net.programmierecke.radiodroid2.updater;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * The checksum of a downloaded update.
 *
 * <p>The update manifest can carry the SHA-256 of the file. When it does,
 * the download is only used when the checksum fits, so that a file that was
 * changed on the way is not installed.</p>
 *
 * <p>The class is pure, so the rules can be checked in a unit test.</p>
 */
public final class UpdateChecksum {

    private UpdateChecksum() {
    }

    /**
     * The checksum of the bytes as it is written in a manifest.
     *
     * @param content the content of the file.
     * @return the checksum in lower case, or an empty string when it could
     *         not be computed.
     */
    @NonNull
    public static String of(@Nullable byte[] content) {
        if (content == null) {
            return "";
        }

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content);
            return toHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // Every device has SHA-256, so this cannot happen.
            return "";
        }
    }

    /**
     * Whether the content fits the checksum of the manifest.
     *
     * @param content   the content of the downloaded file.
     * @param expected  the checksum of the manifest, may be {@code null}.
     * @return true when the content fits, or when the manifest carries no
     *         checksum at all.
     */
    public static boolean matches(@Nullable byte[] content, @Nullable String expected) {
        if (expected == null || expected.trim().isEmpty()) {
            // The manifest does not say anything about the file, so there is
            // nothing to check against.
            return true;
        }

        String wanted = expected.trim().toLowerCase(Locale.US);
        String actual = of(content);
        if (actual.isEmpty()) {
            return false;
        }

        return wanted.equals(actual);
    }

    /**
     * The bytes as the text that a manifest carries.
     */
    @NonNull
    public static String toHex(@Nullable byte[] content) {
        if (content == null) {
            return "";
        }

        StringBuilder builder = new StringBuilder(content.length * 2);
        for (byte value : content) {
            builder.append(Character.forDigit((value >> 4) & 0xF, 16));
            builder.append(Character.forDigit(value & 0xF, 16));
        }
        return builder.toString();
    }
}
