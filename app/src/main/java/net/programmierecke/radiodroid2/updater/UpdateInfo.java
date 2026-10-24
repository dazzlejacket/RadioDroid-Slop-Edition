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

/**
 * The description of an available update, as it is published in the update
 * manifest of the distribution channel.
 */
public class UpdateInfo {

    @NonNull
    public final int versionCode;
    @NonNull
    public final String versionName;
    @NonNull
    public final String downloadUrl;
    @Nullable
    public final String sha256;
    @Nullable
    public final String releaseNotes;

    public UpdateInfo(int versionCode, @NonNull String versionName, @NonNull String downloadUrl,
                      @Nullable String sha256, @Nullable String releaseNotes) {
        this.versionCode = versionCode;
        this.versionName = versionName;
        this.downloadUrl = downloadUrl;
        this.sha256 = sha256;
        this.releaseNotes = releaseNotes;
    }

    /** True when the manifest carries a SHA-256 that the download is checked against. */
    public boolean hasChecksum() {
        return sha256 != null && sha256.trim().length() == 64;
    }

    @Override
    @NonNull
    public String toString() {
        return "UpdateInfo{" + versionName + " (" + versionCode + ")}";
    }
}
