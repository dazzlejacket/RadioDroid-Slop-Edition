package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The setting of the lookup of the track.
 *
 * <p>The service that the app asks for the name of the track is called
 * xmplaylist, and the app uses that name. The brand of the channels is not
 * used: the app does not belong to it, and the name is not needed to find
 * the service.</p>
 *
 * <p>The setting stands in the group "Metadata" and not in a group of its own,
 * so that the settings of the app are not full of groups that hold a single
 * switch.</p>
 */
class XmPlaylistSettingsResourcesTest {

    /** The key of the setting. It is stored on the device of the user. */
    private static final String KEY = "xmplaylist_enabled";

    /** The group of the settings in which the setting stands. */
    private static final String GROUP = "pref_category_metadata";

    @Test
    @DisplayName("The setting of the lookup stands in the group Metadata")
    void theSettingStandsInTheGroupMetadata() {
        final String content = read(preferencesFile());
        final int group = content.indexOf("android:key=\"" + GROUP + "\"");
        assertTrue(group > 0, "the group Metadata was not found in the settings");

        final int end = content.indexOf("</PreferenceScreen>", group);
        final String inside = content.substring(group, end < 0 ? content.length() : end);

        assertTrue(inside.contains("android:key=\"" + KEY + "\""),
                "The setting of the lookup of the track does not stand in the group "
                        + "Metadata. It is hard to find a setting that has a group of "
                        + "its own with a single switch in it.");
    }

    @Test
    @DisplayName("The settings have no group of their own for the channels")
    void theSettingsHaveNoGroupOfTheirOwnForTheChannels() {
        final String content = read(preferencesFile());

        assertFalse(content.contains("siriusxm"),
                "The settings still have a group for the brand of the channels. The "
                        + "app does not belong to the brand and does not need it.");
    }

    @Test
    @DisplayName("No string of the app names the brand of the channels")
    void noStringOfTheAppNamesTheBrand() {
        final List<File> files = new ArrayList<>();
        collectFiles(new File(resourcesFolder(), "values"), files);

        for (File file : files) {
            final String content = read(file);
            if (!content.contains("<string")) {
                continue;
            }
            final Matcher matcher = Pattern.compile("<string[^>]*>([^<]*)</string>")
                    .matcher(content);
            while (matcher.find()) {
                final String text = matcher.group(1);
                assertFalse(text.toLowerCase().contains("sirius"),
                        "The string '" + text + "' in " + file.getName()
                                + " names the brand of the channels. The app uses the "
                                + "name of the service that it asks.");
            }
        }
    }

    @Test
    @DisplayName("The name of the service is the name of the service")
    void theNameOfTheServiceIsTheNameOfTheService() {
        final String content = read(new File(new File(resourcesFolder(), "values"),
                "strings.xml"));

        assertTrue(content.contains("name=\"settings_xmplaylist_enabled\""),
                "The setting of the lookup of the track has no name of its own.");
        assertFalse(content.contains("name=\"settings_siriusxm"),
                "The name of the old group of the settings is still there.");
    }

    /** The file of the settings of the app. */
    private static File preferencesFile() {
        return new File(new File(resourcesFolder(), "xml"), "preferences.xml");
    }

    /** Puts the xml files of a folder and of its sub folders into the list. */
    private static void collectFiles(File directory, List<File> files) {
        final File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                collectFiles(child, files);
            } else if (child.getName().endsWith(".xml")) {
                files.add(child);
            }
        }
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

    /** The content of a file. */
    private static String read(File file) {
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("The file " + file + " cannot be read", e);
        }
    }
}
