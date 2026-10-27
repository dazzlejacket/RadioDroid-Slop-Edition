package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The contrast of the colours of the two themes of the app.
 *
 * <p>The app has no "values-night" folder: it has a theme of its own for the
 * dark background, and every colour that stands on that background has to be
 * readable. The web asks 4.5:1 for the text and 3:1 for a line or an icon.</p>
 *
 * <p>The test reads the colours of the file of the resources and measures
 * them against the background of the window. A grey that is too dark for the
 * background of the dark theme is caught here and not on the screen of the
 * user.</p>
 */
class ThemeContrastTest {

    /** The contrast that the text has to reach. */
    private static final double MINIMUM_TEXT_CONTRAST = 4.5;

    /** The contrast that a line has to reach. */
    private static final double MINIMUM_LINE_CONTRAST = 3.0;

    /** The white of the platform: the title of a station of the dark theme. */
    private static final String WHITE = "#ffffffff";

    /** The black of the platform: the title of a station of the light theme. */
    private static final String BLACK = "#ff000000";

    /** The colour of the app and the colour that stands on it. */
    private static final Pattern COLOUR = Pattern.compile("<color name=\"([^\"]+)\">([^<]+)</color>");

    @Test
    @DisplayName("The text of the dark theme is readable on the dark background")
    void theTextOfTheDarkThemeIsReadable() {
        final Map<String, String> colours = colours();
        final String background = colours.get("windowBackgroundDark");

        assertAtLeast(MINIMUM_TEXT_CONTRAST,
                contrast(colours.get("secondaryTextColorDark"), background),
                "the second line of a row of the dark theme");
        assertAtLeast(MINIMUM_TEXT_CONTRAST,
                contrast(colours.get("colorPrimaryOnDark"), background),
                "the accent and the titles of the groups of the settings of the dark theme");
        assertAtLeast(MINIMUM_TEXT_CONTRAST,
                contrast(colours.get("iconsInItemBackgroundColorDark"), background),
                "the title of a station of the dark theme");
    }

    @Test
    @DisplayName("The lines of the dark theme are visible on the dark background")
    void theLinesOfTheDarkThemeAreVisible() {
        final Map<String, String> colours = colours();

        assertAtLeast(MINIMUM_LINE_CONTRAST,
                contrast(colours.get("separatorColorDark"), colours.get("windowBackgroundDark")),
                "the lines that separate the parts of the details of a station");
    }

    @Test
    @DisplayName("The text of a station that is marked is readable on the colour of the mark")
    void theTextOfAMarkedStationIsReadable() {
        final Map<String, String> colours = colours();
        final String deleted = colours.get("stationStatusDeletedBackgroundColorDark");
        final String broken = colours.get("stationStatusBrokenBackgroundColorDark");
        final String second = colours.get("secondaryTextColorDark");

        assertAtLeast(MINIMUM_TEXT_CONTRAST, contrast(WHITE, deleted),
                "the title of a station that was deleted on the server");
        assertAtLeast(MINIMUM_TEXT_CONTRAST, contrast(second, deleted),
                "the second line of a station that was deleted on the server");
        assertAtLeast(MINIMUM_TEXT_CONTRAST, contrast(WHITE, broken),
                "the title of a station that does not work");
        assertAtLeast(MINIMUM_TEXT_CONTRAST, contrast(second, broken),
                "the second line of a station that does not work");
    }

    @Test
    @DisplayName("The text of the light theme is readable on the light background")
    void theTextOfTheLightThemeIsReadable() {
        final Map<String, String> colours = colours();
        final String background = colours.get("windowBackground");

        assertAtLeast(MINIMUM_TEXT_CONTRAST,
                contrast(colours.get("secondaryTextColor"), background),
                "the second line of a row of the light theme");
        assertAtLeast(MINIMUM_TEXT_CONTRAST,
                contrast(BLACK, colours.get("stationStatusDeletedBackgroundColor")),
                "the title of a station that was deleted on the server");
        assertAtLeast(MINIMUM_TEXT_CONTRAST,
                contrast(BLACK, colours.get("stationStatusBrokenBackgroundColor")),
                "the title of a station that does not work");
    }

    /** Fails when the contrast of a pair of colours is too low. */
    private static void assertAtLeast(final double minimum, final double measured, final String what) {
        assertTrue(measured >= minimum,
                "The " + what + " has a contrast of " + measured + ":1 on its background, "
                        + "but it needs " + minimum + ":1 to be readable.");
    }

    /**
     * The contrast of two colours, as the web counts it.
     *
     * @param foreground the colour of the text, with or without an alpha.
     * @param background the colour behind it, without an alpha.
     * @return the ratio, from 1 to 21.
     */
    private static double contrast(final String foreground, final String background) {
        final int[] front = parse(foreground);
        final int[] back = parse(background);

        final double alpha = front[3] / 255.0;
        final int red = (int) Math.round(front[0] * alpha + back[0] * (1 - alpha));
        final int green = (int) Math.round(front[1] * alpha + back[1] * (1 - alpha));
        final int blue = (int) Math.round(front[2] * alpha + back[2] * (1 - alpha));

        final double first = luminance(red, green, blue);
        final double second = luminance(back[0], back[1], back[2]);
        final double high = Math.max(first, second);
        final double low = Math.min(first, second);
        return (high + 0.05) / (low + 0.05);
    }

    /** The brightness of a colour, as the web counts it. */
    private static double luminance(final int red, final int green, final int blue) {
        return 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue);
    }

    /** One part of a colour, from the eight bits to the number of the web. */
    private static double linear(final int part) {
        final double value = part / 255.0;
        if (value <= 0.03928) {
            return value / 12.92;
        }
        return Math.pow((value + 0.055) / 1.055, 2.4);
    }

    /**
     * The parts of a colour: red, green, blue and alpha.
     */
    private static int[] parse(final String colour) {
        final String value = colour.trim();
        final String hex = value.startsWith("#") ? value.substring(1) : value;
        if (hex.length() == 6) {
            return new int[]{
                    Integer.parseInt(hex.substring(0, 2), 16),
                    Integer.parseInt(hex.substring(2, 4), 16),
                    Integer.parseInt(hex.substring(4, 6), 16),
                    255};
        }
        if (hex.length() == 8) {
            return new int[]{
                    Integer.parseInt(hex.substring(2, 4), 16),
                    Integer.parseInt(hex.substring(4, 6), 16),
                    Integer.parseInt(hex.substring(6, 8), 16),
                    Integer.parseInt(hex.substring(0, 2), 16)};
        }
        throw new IllegalStateException("The colour '" + colour + "' cannot be read");
    }

    /**
     * The colours of the app, with the names that they have.
     */
    private static Map<String, String> colours() {
        final Map<String, String> colours = new HashMap<>();
        final Matcher matcher = COLOUR.matcher(read(new File(resourcesFolder(), "values/colors.xml")));
        while (matcher.find()) {
            colours.put(matcher.group(1), matcher.group(2).trim());
        }
        for (String name : new String[]{
                "windowBackground", "windowBackgroundDark", "secondaryTextColor", "secondaryTextColorDark",
                "colorPrimaryOnDark", "iconsInItemBackgroundColorDark", "separatorColorDark",
                "stationStatusDeletedBackgroundColor", "stationStatusDeletedBackgroundColorDark",
                "stationStatusBrokenBackgroundColor", "stationStatusBrokenBackgroundColorDark"}) {
            colours.put(name, resolve(name, colours));
        }
        return colours;
    }

    /**
     * The colour of a name: a colour of the app can point at another one.
     */
    private static String resolve(final String name, final Map<String, String> colours) {
        final String value = colours.get(name);
        if (value == null) {
            throw new IllegalStateException("The colour '" + name + "' is not in the file of the colours");
        }
        if (value.startsWith("@color/")) {
            return resolve(value.substring("@color/".length()), colours);
        }
        if ("@android:color/white".equals(value)) {
            return WHITE;
        }
        if ("@android:color/black".equals(value)) {
            return BLACK;
        }
        if (value.startsWith("#")) {
            return value;
        }
        throw new IllegalStateException("The colour '" + name + "' cannot be read: " + value);
    }

    /** The folder of the resources of the app. */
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
    private static String read(final File file) {
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("The file " + file + " cannot be read", e);
        }
    }
}
