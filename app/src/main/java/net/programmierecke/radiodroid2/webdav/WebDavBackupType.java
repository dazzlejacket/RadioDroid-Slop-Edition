/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.webdav;

import androidx.annotation.NonNull;

/**
 * The kinds of data that can be backed up to, and restored from, WebDAV.
 *
 * <p>Each type owns exactly one remote file name. The names are also the
 * allow-list of the WebDAV client, so a compromised preference value cannot
 * make the app read or overwrite an arbitrary file on the server.</p>
 */
public enum WebDavBackupType {

    /** The favourites list in the plain M3U format the app already exports. */
    FAVORITES("favourites.m3u"),

    /** The application settings, in the JSON format of the settings backup. */
    SETTINGS("settings.json"),

    /** The local station database. */
    DATABASE("radio_droid_database.db"),

    /** The per station user notes. */
    NOTES("station_notes.json");

    private final String fileName;

    WebDavBackupType(@NonNull String fileName) {
        this.fileName = fileName;
    }

    @NonNull
    public String getFileName() {
        return fileName;
    }

    /**
     * Resolves a remote file name back to its type.
     *
     * @return the matching type, or {@code null} when the name is not one of
     *         the known backup files.
     */
    public static WebDavBackupType fromFileName(@NonNull String fileName) {
        for (WebDavBackupType type : values()) {
            if (type.fileName.equals(fileName)) {
                return type;
            }
        }
        return null;
    }
}
