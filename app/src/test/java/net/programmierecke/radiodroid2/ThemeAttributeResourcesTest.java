package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The attributes of the theme that the layouts of the app use.
 *
 * <p>An attribute that the theme does not know makes the screen that holds
 * it crash when it is opened: Android cannot draw the view, because it
 * cannot read the attribute. The compiler does not see it and the linter
 * does not report it, so only a test can catch it.</p>
 *
 * <p>There are two kinds of attributes. The ones of the app are declared in
 * a file of its own and they have to be set in every theme of the app, in the
 * light one and in the dark one. The ones of the libraries are set by the
 * library and they are listed in {@link #LIBRARY_ATTRIBUTES}.</p>
 */
class ThemeAttributeResourcesTest {

    /**
     * The attributes of the libraries that the layouts of the app use.
     *
     * <p>An attribute of a library is only in the list when it was checked
     * that the theme of the app really knows it. An attribute of a library
     * that is not in the list does not belong into a layout: the library
     * that owns it may not name it in the theme that the app uses, and the
     * screen would crash.</p>
     */
    private static final Set<String> LIBRARY_ATTRIBUTES = new HashSet<>(Arrays.asList(
            // The platform
            "actionBarSize",
            "colorControlHighlight",
            "colorControlNormal",
            "selectableItemBackground",
            // AppCompat
            "borderlessButtonStyle",
            "colorAccent",
            "selectableItemBackgroundBorderless",
            // The material components
            "colorOnPrimary",
            "colorOnPrimaryContainer",
            "colorOnSecondaryContainer",
            "colorOnSurface",
            "colorOnSurfaceVariant",
            "colorOutline",
            "colorOutlineVariant",
            "colorPrimary",
            "colorPrimaryContainer",
            "colorSecondaryContainer",
            "colorSurface",
            "colorSurfaceContainer",
            "colorSurfaceContainerHigh",
            "colorSurfaceContainerHighest",
            "colorSurfaceContainerLow",
            "colorTertiaryContainer",
            "colorOnTertiaryContainer",
            "materialButtonOutlinedStyle",
            "textAppearanceBody1",
            "textAppearanceBody2",
            "textAppearanceBodyLarge",
            "textAppearanceBodyMedium",
            "textAppearanceCaption",
            "textAppearanceHeadline6",
            "textAppearanceSubtitle2",
            "textAppearanceTitleMedium"
    ));

    /** The attribute of the theme that a layout asks for. */
    private static final Pattern ATTRIBUTE = Pattern.compile("\\?attr/([A-Za-z0-9_]+)");

    /** The folders of the resources that are drawn at runtime. */
    private static final List<String> DRAWN_FOLDERS = Arrays.asList(
            "layout", "drawable", "menu", "xml");

    /** The themes of the app. Every one of them has to know the attribute. */
    private static final List<String> THEMES = Arrays.asList(
            "MyMaterialTheme.Base", "MyMaterialTheme.Base.Dark");

    @Test
    @DisplayName("Every attribute that a layout asks for is known to the theme")
    void everyAttributeOfALayoutIsKnownToTheTheme() {
        final Set<String> appAttributes = declaredAppAttributes();
        final Set<String> usedAppAttributes = new HashSet<>();

        for (String folder : DRAWN_FOLDERS) {
            for (File file : filesOf(folder)) {
                for (String attribute : attributesIn(read(file))) {
                    if (LIBRARY_ATTRIBUTES.contains(attribute)) {
                        continue;
                    }
                    if (!appAttributes.contains(attribute)) {
                        fail("The file " + file.getName() + " asks for the attribute '"
                                + attribute + "', which no theme of the app knows. "
                                + "The screen would crash when it is opened.");
                    }
                    usedAppAttributes.add(attribute);
                }
            }
        }

        assertTrue(!usedAppAttributes.isEmpty(),
                "no attribute of the app was found - the test looks in the wrong folder");
    }

    @Test
    @DisplayName("Every attribute of the app is set in the light theme and in the dark theme")
    void everyAttributeOfTheAppIsSetInEveryTheme() {
        final Set<String> usedAppAttributes = new HashSet<>();
        for (String folder : DRAWN_FOLDERS) {
            for (File file : filesOf(folder)) {
                for (String attribute : attributesIn(read(file))) {
                    if (!declaredAppAttributes().contains(attribute)) {
                        continue;
                    }
                    usedAppAttributes.add(attribute);
                }
            }
        }

        for (String theme : THEMES) {
            final Set<String> set = attributesOfTheme(theme);
            for (String attribute : usedAppAttributes) {
                assertTrue(set.contains(attribute),
                        "The theme " + theme + " does not set the attribute '"
                                + attribute + "'. The screen would crash in this theme.");
            }
        }
    }

    @Test
    @DisplayName("The two copies of the theme of the app know the same attributes")
    void theTwoCopiesOfTheThemeKnowTheSameAttributes() {
        for (String theme : THEMES) {
            final Set<String> plain = attributesOfTheme(theme, "values");
            final Set<String> modern = attributesOfTheme(theme, "values-v21");

            assertTrue(plain.equals(modern),
                    "The theme " + theme + " knows other attributes in values than in values-v21: "
                            + "only in values: " + difference(plain, modern)
                            + ", only in values-v21: " + difference(modern, plain));
        }
    }

    /** The attributes that are only in the first list. */
    private static List<String> difference(Set<String> one, Set<String> other) {
        final List<String> result = new ArrayList<>();
        for (String attribute : one) {
            if (!other.contains(attribute)) {
                result.add(attribute);
            }
        }
        return result;
    }

    /**
     * The attributes that the app declares itself.
     */
    private static Set<String> declaredAppAttributes() {
        final Set<String> attributes = new HashSet<>();
        for (File file : filesOf("values")) {
            if (!file.getName().startsWith("attrs")) {
                continue;
            }
            final Matcher matcher = Pattern
                    .compile("<attr[^>]*name=\"([A-Za-z0-9_]+)\"")
                    .matcher(read(file));
            while (matcher.find()) {
                attributes.add(matcher.group(1));
            }
        }
        return attributes;
    }

    /**
     * The attributes that a theme sets.
     *
     * @param theme     the name of the theme.
     * @param qualified the name of the folder, "values" or "values-v21".
     */
    private static Set<String> attributesOfTheme(String theme, String qualified) {
        final Set<String> attributes = new HashSet<>();
        for (File file : filesOf(qualified)) {
            if (!file.getName().equals("styles.xml")) {
                continue;
            }
            final String content = read(file);
            final int start = content.indexOf("<style name=\"" + theme + "\"");
            if (start < 0) {
                continue;
            }
            final int end = content.indexOf("</style>", start);
            if (end < 0) {
                continue;
            }
            final Matcher matcher = Pattern
                    .compile("<item name=\"([A-Za-z0-9_]+)\">")
                    .matcher(content.substring(start, end));
            while (matcher.find()) {
                // The attributes of the platform are not the same in the two
                // copies of the theme - the status bar of the app belongs to
                // the platform and is only set from Android 5 on.
                if (!matcher.group(1).startsWith("android:")) {
                    attributes.add(matcher.group(1));
                }
            }
        }
        return attributes;
    }

    /** The attributes that a theme sets, in every copy of the theme. */
    private static Set<String> attributesOfTheme(String theme) {
        final Set<String> attributes = attributesOfTheme(theme, "values");
        attributes.addAll(attributesOfTheme(theme, "values-v21"));
        return attributes;
    }

    /**
     * The attributes that a file asks for.
     */
    private static List<String> attributesIn(String content) {
        final List<String> attributes = new ArrayList<>();
        final Matcher matcher = ATTRIBUTE.matcher(content);
        while (matcher.find()) {
            attributes.add(matcher.group(1));
        }
        return attributes;
    }

    /**
     * The files of a folder of the resources of the app.
     */
    private static List<File> filesOf(String folder) {
        final List<File> files = new ArrayList<>();
        collectFiles(new File(resourcesFolder(), folder), files);
        return files;
    }

    /**
     * Puts the xml files of a folder and of its sub folders into the list.
     */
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

    /**
     * The content of a file.
     */
    private static String read(File file) {
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("The file " + file + " cannot be read", e);
        }
    }
}
