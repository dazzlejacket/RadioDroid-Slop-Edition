/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.updater;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Downloads an update package and verifies it.
 *
 * <p>The package is written into the app specific download folder, so no
 * storage permission is needed. When the manifest carries a SHA-256, the
 * download is only accepted when the digest matches - a truncated or
 * tampered file never reaches the installer.</p>
 */
public class UpdateDownloader {

    private static final String TAG = "UpdateDownloader";

    /** The largest update package that is accepted. */
    public static final long MAX_DOWNLOAD_BYTES = 256L * 1024L * 1024L;

    private final OkHttpClient httpClient;

    public UpdateDownloader(@NonNull OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /**
     * Downloads an update package into {@code targetDirectory}.
     *
     * @return the downloaded file.
     * @throws IOException when the download fails, the file is too large or
     *                     the checksum does not match.
     */
    @NonNull
    public File download(@NonNull UpdateInfo update, @NonNull File targetDirectory) throws IOException {
        if (!targetDirectory.exists() && !targetDirectory.mkdirs()) {
            throw new IOException("The download directory could not be created");
        }
        File target = new File(targetDirectory, "RadioDroid-update-" + update.versionCode + ".apk");

        Request request = new Request.Builder().url(update.downloadUrl).get().build();
        Response response = null;
        try {
            response = httpClient.newCall(request).execute();
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("Update download failed: HTTP " + response.code());
            }
            long length = response.body().contentLength();
            if (length > MAX_DOWNLOAD_BYTES) {
                throw new IOException("The update package is too large");
            }

            try (InputStream input = response.body().byteStream();
                 OutputStream output = new FileOutputStream(target, false)) {
                byte[] buffer = new byte[8192];
                long total = 0;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_DOWNLOAD_BYTES) {
                        throw new IOException("The update package is too large");
                    }
                    output.write(buffer, 0, read);
                }
                output.flush();
            }
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            throw e;
        } finally {
            if (response != null) {
                response.close();
            }
        }

        if (update.hasChecksum()) {
            String actual = sha256(target);
            if (actual == null || !actual.equalsIgnoreCase(update.sha256.trim())) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                throw new IOException("The update package does not match its checksum");
            }
        }
        return target;
    }

    /**
     * The SHA-256 of a file, in lower case hexadecimal.
     *
     * @return the digest, or {@code null} when it could not be computed.
     */
    @Nullable
    public static String sha256(@NonNull File file) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = new java.io.FileInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                }
            }
            byte[] bytes = digest.digest();
            StringBuilder builder = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                builder.append(String.format(Locale.US, "%02x", b));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException | IOException e) {
            return null;
        }
    }
}
