package net.programmierecke.radiodroid2.updater;

import android.content.Context;
import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Downloads the file of an update.
 *
 * <p>The file is put into the cache of the app, so that it can be handed to
 * the system for the installation without exposing any other file of the
 * device.</p>
 */
public class UpdateDownloader {

    private static final String TAG = "UpdateDownloader";

    /** The name of the folder in the cache that holds the downloaded files. */
    public static final String FOLDER_NAME = "updates";

    private final OkHttpClient httpClient;

    public UpdateDownloader(@NonNull OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /**
     * Downloads the file of an update.
     *
     * @param context the context of the app.
     * @param update  the description of the update.
     * @return the downloaded file, or {@code null} when the download failed
     *         or the checksum did not fit.
     */
    @Nullable
    public File download(@NonNull Context context, @NonNull UpdateInfo update) {
        File folder = new File(context.getCacheDir(), FOLDER_NAME);
        if (!folder.exists() && !folder.mkdirs()) {
            AppLog.w(TAG, "The folder for the update could not be created.");
            return null;
        }

        File target = new File(folder, "radioDroid-update-" + update.versionCode + ".apk");

        Request request = new Request.Builder().url(update.downloadUrl).build();

        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                AppLog.w(TAG, "The update could not be downloaded: " + response.code());
                return null;
            }

            byte[] content = body.bytes();

            if (!UpdateChecksum.matches(content, update.sha256)) {
                AppLog.w(TAG, "The checksum of the update does not fit, so it is not used.");
                return null;
            }

            try (OutputStream output = new FileOutputStream(target)) {
                output.write(content);
            }

            return target;
        } catch (IOException e) {
            AppLog.w(TAG, "The update could not be downloaded: " + e.getMessage());
            return null;
        }
    }

    /**
     * The file of a download that is already there.
     *
     * @param context the context of the app.
     * @param update  the description of the update.
     * @return the file, or {@code null} when there is none.
     */
    @Nullable
    public File getDownloadedFile(@NonNull Context context, @NonNull UpdateInfo update) {
        File file = new File(new File(context.getCacheDir(), FOLDER_NAME),
                "radioDroid-update-" + update.versionCode + ".apk");
        return file.exists() ? file : null;
    }

    /**
     * Reads a stream completely.
     *
     * @param input the stream to read.
     * @return the bytes of the stream.
     * @throws IOException when the stream cannot be read.
     */
    @NonNull
    static byte[] readFully(@NonNull InputStream input) throws IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }
}
