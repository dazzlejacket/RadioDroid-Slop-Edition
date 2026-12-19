package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The logo of a station is shown as it is.
 *
 * <p>A logo is a picture of any shape. A logo that is wider than it is high
 * loses its sides when it is cut into a square, and what is left can be empty:
 * the mini player of the app is white in the light theme, so a white logo made
 * the mini player look empty. A logo that is white itself has the same
 * problem, and it stands on a tile of its own now.</p>
 *
 * <p>Only a test can catch this: the compiler does not see it and the linter
 * does not report it.</p>
 */
class StationLogoResourcesTest {

    /**
     * The views that show the logo of a station.
     *
     * <p>The name of the view and the file it stands in. The logo of the
     * mini player and the logo of the lists are the same picture, so they have
     * to be treated in the same way.</p>
     */
    private static final List<String[]> LOGO_VIEWS = Arrays.asList(
            new String[]{"imageViewIcon", "list_item_station.xml"},
            new String[]{"imageViewIcon", "list_item_near_me_station.xml"},
            new String[]{"importStationIcon", "list_item_import_station.xml"},
            new String[]{"playerRadioImage", "layout_player_small.xml"});

    /** The view of the logo has to have a height of its own. */
    private static final Pattern VIEW = Pattern.compile(
            "<(?:ImageView|[\\w.]+ShapeableImageView)[^>]*android:id=\"@\\+id/([A-Za-z0-9_]+)\"[^>]*/?>");

    @Test
    @DisplayName("The logo of a station is not cut into a square")
    void theLogoOfAStationIsNotCut() {
        for (String[] view : LOGO_VIEWS) {
            final String content = read(layoutFile(view[1]));
            final String block = viewBlock(content, view[0]);

            assertFalse(block.contains("centerCrop"),
                    "The logo in " + view[1] + " is cut into a square. A logo that "
                            + "is wider than it is high loses its sides, and a white "
                            + "logo makes the mini player look empty.");
        }
    }

    @Test
    @DisplayName("The logo of a station has a height of its own")
    void theLogoOfAStationHasAHeightOfItsOwn() {
        for (String[] view : LOGO_VIEWS) {
            final String content = read(layoutFile(view[1]));
            final String block = viewBlock(content, view[0]);

            assertFalse(block.contains("android:layout_height=\"wrap_content\""),
                    "The logo in " + view[1] + " has no height of its own. The row "
                            + "grows with the logo, and the logo of a station is a "
                            + "picture of any shape.");
            assertTrue(block.contains("android:layout_height="),
                    "The logo in " + view[1] + " has no height at all.");
        }
    }

    @Test
    @DisplayName("The logo of the mini player stands on a tile of its own")
    void theLogoOfTheMiniPlayerStandsOnATile() {
        final String content = read(layoutFile("layout_player_small.xml"));
        final String block = viewBlock(content, "playerRadioImage");

        assertTrue(block.contains("@drawable/player_icon_background"),
                "The logo of the mini player stands on no tile. The mini player is "
                        + "white in the light theme, so a white logo would make it "
                        + "look empty.");
    }

    @Test
    @DisplayName("The loader of the logo does not cut the picture")
    void theLoaderOfTheLogoDoesNotCutThePicture() {
        final String content = read(sourceFile("utils/ImageLoader.java"));
        final int start = content.indexOf("loadStationIconOfflineFirst");
        assertTrue(start > 0, "the loader of the logo of a station was not found");

        final String method = content.substring(start, Math.min(content.length(), start + 2000));
        assertFalse(method.contains("CenterCrop"),
                "The loader of the logo of a station cuts the picture into a square. "
                        + "A logo that is wider than it is high loses its sides.");
        assertTrue(method.contains("CenterInside"),
                "The loader of the logo of a station does not keep the whole logo.");
    }

    /**
     * The part of a layout that belongs to a view.
     *
     * @param content the content of the layout.
     * @param id      the name of the view.
     */
    private static String viewBlock(String content, String id) {
        final Matcher matcher = VIEW.matcher(content);
        while (matcher.find()) {
            if (!matcher.group(1).equals(id)) {
                continue;
            }
            final int start = matcher.start();
            final int end = content.indexOf("/>", start);
            return content.substring(start, end > 0 ? end + 2 : content.length());
        }
        throw new IllegalStateException("The view " + id + " was not found");
    }

    /** The file of a layout of the app. */
    private static File layoutFile(String name) {
        return new File(new File(resourcesFolder(), "layout"), name);
    }

    /** The file of a source file of the app. */
    private static File sourceFile(String path) {
        File module = new File(System.getProperty("user.dir", ".")).getAbsoluteFile();
        for (int level = 0; level < 4 && module != null; level++) {
            final File candidate = new File(module, "src/main/java/net/programmierecke/radiodroid2/" + path);
            if (candidate.exists()) {
                return candidate;
            }
            final File inApp = new File(module, "app/src/main/java/net/programmierecke/radiodroid2/" + path);
            if (inApp.exists()) {
                return inApp;
            }
            module = module.getParentFile();
        }
        throw new IllegalStateException("The source file " + path + " was not found");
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
