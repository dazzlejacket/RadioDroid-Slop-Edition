package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The settings of the second service of the name of the track.
 *
 * <p>The settings have to be easy to find, and they have to name the service
 * that is asked and not the brand of the channels.</p>
 */
class StellarTunerSettingsResourcesTest {

    /** The keys of the settings. They are stored on the device of the user. */
    private static final String KEY_ENABLED = "stellartuner_enabled";
    private static final String KEY_API = "stellartuner_api_key";
    private static final String KEY_PRIORITY = "metadata_provider_priority";

    /** The group of the settings in which the settings stand. */
    private static final String GROUP = "pref_category_metadata";

    @Test
    @DisplayName("The settings of the second service stand in the group Metadata")
    void theSettingsStandInTheGroupMetadata() {
        final String content = read(preferencesFile());
        final int group = content.indexOf("android:key=\"" + GROUP + "\"");
        assertTrue(group > 0, "the group Metadata was not found in the settings");

        final int end = content.indexOf("</PreferenceScreen>", group);
        final String inside = content.substring(group, end < 0 ? content.length() : end);

        assertTrue(inside.contains("android:key=\"" + KEY_ENABLED + "\""),
                "The switch of the second service does not stand in the group Metadata.");
        assertTrue(inside.contains("android:key=\"" + KEY_API + "\""),
                "The key of the second service does not stand in the group Metadata.");
        assertTrue(inside.contains("android:key=\"" + KEY_PRIORITY + "\""),
                "The choice of the service does not stand in the group Metadata.");
    }

    @Test
    @DisplayName("Every setting of the second service has a name of its own")
    void everySettingHasAName() {
        final String content = read(new File(new File(resourcesFolder(), "values"), "strings.xml"));

        assertTrue(content.contains("name=\"settings_stellartuner_enabled\""),
                "The switch of the second service has no name of its own.");
        assertTrue(content.contains("name=\"settings_stellartuner_api_key\""),
                "The key of the second service has no name of its own.");
        assertTrue(content.contains("name=\"settings_metadata_provider_priority\""),
                "The choice of the service has no name of its own.");
        assertTrue(content.contains("name=\"settings_metadata_provider_xmplaylist\""),
                "The first service has no name of its own in the list.");
        assertTrue(content.contains("name=\"settings_metadata_provider_stellartuner\""),
                "The second service has no name of its own in the list.");
    }

    @Test
    @DisplayName("The list of the services names the two services")
    void theListNamesTheServices() {
        final String content = read(new File(new File(resourcesFolder(), "values"), "arrays.xml"));

        assertTrue(content.contains("name=\"settings_metadata_provider_entries\""),
                "The list of the services is not there.");
        assertTrue(content.contains("name=\"settings_metadata_provider_values\""),
                "The values of the list of the services are not there.");
        assertTrue(content.contains("@string/settings_metadata_provider_xmplaylist"),
                "The first service is not in the list.");
        assertTrue(content.contains("@string/settings_metadata_provider_stellartuner"),
                "The second service is not in the list.");
    }

    @Test
    @DisplayName("No string of the second service names the brand of the channels")
    void noStringNamesTheBrand() {
        final String content = read(new File(new File(resourcesFolder(), "values"), "strings.xml"));

        assertTrue(!content.contains("sirius"),
                "A string of the app names the brand of the channels. The app uses "
                        + "the name of the service that it asks.");
    }

    /** The file of the settings of the app. */
    private static File preferencesFile() {
        return new File(new File(resourcesFolder(), "xml"), "preferences.xml");
    }

    /** The folder of the resources of the app. */
    private static File resourcesFolder() {
        return new File("src" + File.separator + "main" + File.separator + "res");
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
