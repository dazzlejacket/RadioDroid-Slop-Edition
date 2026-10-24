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

import org.json.JSONObject;

import java.io.IOException;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Reads the update manifest of the distribution channel and decides whether
 * an update is available.
 *
 * <p>The manifest is a small JSON document:</p>
 *
 * <pre>
 * { "versionCode": 102, "versionName": "0.90.0",
 *   "url": "https://example.org/RadioDroid.apk",
 *   "sha256": "&lt;64 hex characters&gt;",
 *   "notes": "What changed" }
 * </pre>
 *
 * <p>Only the comparison is pure and unit tested. The network part is kept
 * separate so that the decision can be made without a connection.</p>
 */
public class UpdateChecker {

    private static final String TAG = "UpdateChecker";

    private final OkHttpClient httpClient;
    private final String manifestUrl;

    public UpdateChecker(@NonNull OkHttpClient httpClient, @NonNull String manifestUrl) {
        this.httpClient = httpClient;
        this.manifestUrl = manifestUrl;
    }

    /**
     * Parses a manifest and returns the update it describes.
     *
     * @param currentVersionCode the version code of the running app.
     * @return the update, or {@code null} when the app is up to date or the
     *         manifest is unusable.
     */
    @Nullable
    public static UpdateInfo evaluate(@Nullable String manifest, int currentVersionCode) {
        if (manifest == null || manifest.trim().isEmpty()) {
            return null;
        }
        JSONObject root;
        try {
            root = new JSONObject(manifest);
        } catch (Exception e) {
            return null;
        }

        int versionCode = root.optInt("versionCode", -1);
        String versionName = root.optString("versionName", "");
        String url = root.optString("url", "");
        if (versionCode <= 0 || versionName.isEmpty() || url.isEmpty()) {
            return null;
        }
        if (versionCode <= currentVersionCode) {
            // The app is up to date, or the channel offers an older build.
            return null;
        }

        String sha256 = root.optString("sha256", "");
        String notes = root.optString("notes", "");
        return new UpdateInfo(
                versionCode,
                versionName,
                url,
                sha256.isEmpty() ? null : sha256,
                notes.isEmpty() ? null : notes);
    }

    /**
     * Fetches the manifest and evaluates it.
     *
     * @return the update, or {@code null} when there is none or the check
     *         failed.
     */
    @Nullable
    public UpdateInfo check(int currentVersionCode) {
        String manifest;
        try {
            manifest = fetch();
        } catch (IOException e) {
            return null;
        }
        return evaluate(manifest, currentVersionCode);
    }

    /** Fetches the raw manifest document. */
    @NonNull
    private String fetch() throws IOException {
        Request request = new Request.Builder().url(manifestUrl).get().build();
        Response response = null;
        try {
            response = httpClient.newCall(request).execute();
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("Update manifest request failed: HTTP " + response.code());
            }
            return response.body().string();
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }
}
