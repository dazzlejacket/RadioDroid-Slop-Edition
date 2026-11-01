package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The seven sections of the settings.
 *
 * <p>The settings are grouped in seven sections, so that the user finds the
 * setting that he looks for in the place where he expects it. The keys of the
 * settings are the keys that were used before the grouping changed: a key that
 * changed would reset the setting of the user, because the value is stored
 * under the key.</p>
 */
class SettingsSectionsResourcesTest {

    /** The sections of the settings, with the key and the name of the section. */
    private static final String[][] SECTIONS = {
            {"pref_category_playback", "settings_playback"},
            {"pref_category_metadata", "settings_metadata"},
            {"pref_category_imports", "settings_imports_stations"},
            {"pref_category_recording_rewind", "settings_recording_rewind"},
            {"pref_category_android_auto", "settings_android_auto"},
            {"pref_category_ui", "settings_appearance"},
            {"pref_category_advanced", "settings_advanced"},
    };

    /**
     * The keys of the settings of the app.
     *
     * <p>Every one of them has to stand in the settings exactly once. A key
     * that is missing would reset a setting of the user, and a key that
     * stands twice would make one of the two settings unreachable.</p>
     */
    private static final String[] SETTINGS = {
            "play_external", "warn_no_wifi", "pause_when_noisy",
            "auto_resume_on_wired_headset_connection", "auto_resume_on_bluetooth_a2dp_connection",
            "equalizer", "equalizer_system", "startup_action", "auto_play_on_startup",
            "auto_off_on_startup", "auto_off_timeout", "alarm_external", "shareapp_package",
            "alarm_timeout",
            "settings_lyrics_enabled", "settings_lyrics_provider", "settings_metadata_separators",
            "lastfm_enabled", "lastfm_username", "lastfm_login", "lastfm_logout",
            "lastfm_minimum_listening_seconds", "last_fm_api_key", "lastfm_api_key_help",
            "lastfm_api_secret", "xmplaylist_enabled", "stellartuner_enabled",
            "stellartuner_api_key", "stellartuner_api_key_help", "metadata_discovery_mode",
            "metadata_discovery_manual_id", "metadata_provider_priority",
            "load_icons", "icon_click_toggles_favorite", "show_broken", "click_trend_icon_visible",
            "single_use_tags", "mpd_servers_viewer", "settings_webdav_enabled",
            "settings_webdav_auto_backup", "settings_webdav_url", "settings_webdav_directory",
            "settings_webdav_username", "settings_webdav_password", "settings_webdav_test",
            "settings_webdav_backup_now", "settings_webdav_restore_now",
            "record_name_formatting", "settings_prerecord_seconds", "enable_rewind",
            "show_rewind_in_mini_player",
            "settings_check_radio_browser_server", "settings_proxy", "auto_favourite_station",
            "theme_name", "circular_icons", "compact_style", "bottom_navigation",
            "stream_connect_timeout", "stream_read_timeout", "settings_retry_timeout",
            "settings_retry_delay", "settings_retry_max_delay", "settings_resume_within",
            "@string/key_ignore_battery_optimization", "show_statistics", "settings_check_update",
            "settings_update_manifest_url", "show_about", "show_log", "settings_log_level",
            "clear_log", "share_log", "log_privacy_note",
    };

    @Test
    @DisplayName("The settings have the seven sections")
    void theSettingsHaveTheSevenSections() {
        final String content = read(preferencesFile());

        for (String[] section : SECTIONS) {
            assertTrue(content.contains("android:key=\"" + section[0] + "\""),
                    "The section " + section[0] + " was not found in the settings.");
            assertTrue(content.contains("@string/" + section[1]),
                    "The section " + section[0] + " has no name of its own.");
        }
    }

    @Test
    @DisplayName("Every setting of the user stands in the settings exactly once")
    void everySettingStandsExactlyOnce() {
        final String content = read(preferencesFile());

        for (String key : SETTINGS) {
            final int count = countOf(content, "android:key=\"" + key + "\"");
            assertEquals(1, count, "The setting " + key + " stands " + count
                    + " times in the settings. A key that stands twice makes one of "
                    + "the settings unreachable.");
        }
    }

    @Test
    @DisplayName("The settings of the user were not lost")
    void theSettingsOfTheUserWereNotLost() {
        final Map<String, Integer> keys = keysOfTheSettings();

        final List<String> missing = new ArrayList<>();
        for (String key : SETTINGS) {
            if (!keys.containsKey(key)) {
                missing.add(key);
            }
        }
        assertTrue(missing.isEmpty(), "These settings of the user were lost: " + missing);
    }

    @Test
    @DisplayName("The names of the sections are names of their own")
    void theNamesOfTheSectionsAreNamesOfTheirOwn() {
        // The name of the section of the appearance was already there, so the
        // names are looked for in every file of the strings.
        final File folder = new File(resourcesFolder(), "values");
        final File[] files = folder.listFiles();
        assertTrue(files != null, "the strings of the app were not found");

        final StringBuilder names = new StringBuilder();
        for (File file : files) {
            if (file.getName().startsWith("strings") && file.getName().endsWith(".xml")) {
                names.append(read(file));
            }
        }

        for (String[] section : SECTIONS) {
            assertTrue(names.toString().contains("name=\"" + section[1] + "\""),
                    "The section " + section[0] + " has no name of its own.");
        }
    }

    /** Counts how often a text stands in a text. */
    private static int countOf(String content, String needle) {
        int count = 0;
        int at = content.indexOf(needle);
        while (at >= 0) {
            count++;
            at = content.indexOf(needle, at + needle.length());
        }
        return count;
    }

    /** Every key of the settings with the number of times that it stands there. */
    private static Map<String, Integer> keysOfTheSettings() {
        final String content = read(preferencesFile());
        final Map<String, Integer> keys = new LinkedHashMap<>();

        int at = content.indexOf("android:key=\"");
        while (at >= 0) {
            final int start = at + "android:key=\"".length();
            final int end = content.indexOf('"', start);
            if (end < 0) {
                break;
            }
            final String key = content.substring(start, end);
            final Integer count = keys.get(key);
            keys.put(key, count == null ? 1 : count + 1);
            at = content.indexOf("android:key=\"", end);
        }
        return keys;
    }

    /** The file of the settings of the app. */
    private static File preferencesFile() {
        return new File(new File(resourcesFolder(), "xml"), "preferences.xml");
    }

    /**
     * The folder of the resources of the app.
     *
     * <p>The unit tests run in the folder of the module, so the resources are
     * found there. The parent folders are searched as well, so that the test
     * also works when it is run from the root of the project.</p>
     */
    private static File resourcesFolder() {
        File directory = new File(System.getProperty("user.dir", ".")).getAbsoluteFile();

        for (int level = 0; level < 4 && directory != null; level++) {
            final File[] candidates = {
                    new File(directory, "src/main/res"),
                    new File(directory, "app/src/main/res")
            };
            for (File candidate : candidates) {
                if (candidate.isDirectory()) {
                    return candidate;
                }
            }
            directory = directory.getParentFile();
        }

        throw new IllegalStateException("The resources of the app were not found");
    }

    /** Reads a file of the resources of the app. */
    private static String read(File file) {
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("the file " + file + " could not be read", e);
        }
    }
}
