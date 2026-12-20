package net.programmierecke.radiodroid2.backup.portable;

/**
 * The preference keys of the portable backup.
 *
 * <p>The keys live in one place, so the settings screen, the manager and the
 * worker cannot drift apart.</p>
 */
public final class PortableBackupSettings {

    public static final String PREF_AUTO_BACKUP = "settings_portable_backup_auto";
    public static final String PREF_RETENTION = "settings_portable_backup_retention";
    public static final String PREF_INCLUDE_CREDENTIALS = "settings_portable_backup_include_credentials";
    public static final String PREF_INCLUDE_SONG_HISTORY = "settings_portable_backup_include_song_history";

    public static final String DEFAULT_RETENTION = "5";

    private PortableBackupSettings() {
    }

    /** Parses the retention setting, with a safe default for a broken value. */
    public static int retentionOf(String value) {
        if (value != null) {
            try {
                return PortableBackupStore.clampKeep(Integer.parseInt(value.trim()));
            } catch (NumberFormatException ignored) {
                // The default below is used.
            }
        }
        return PortableBackupStore.DEFAULT_KEEP;
    }
}
