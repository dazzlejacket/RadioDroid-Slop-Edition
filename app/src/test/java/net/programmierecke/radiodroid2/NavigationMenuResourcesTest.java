package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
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
 * The destinations of the drawer and of the bottom navigation.
 *
 * <p>The drawer holds the destinations that the bottom navigation has no room
 * for - the import of the stations, the nearby stations, the folders and the
 * search. They are only reachable with the button of the drawer, so the
 * button must be on every screen and it must not be taken away by a screen.
 * There is only one button for the import, so it is not repeated in the
 * bottom navigation.</p>
 */
class NavigationMenuResourcesTest {

    /**
     * The destinations that the bottom navigation has no room for.
     */
    private static final List<String> DRAWER_ONLY_ITEMS =
            Arrays.asList("nav_item_import", "nav_item_near_me", "nav_item_folders", "nav_item_search");

    /**
     * The destinations that the bottom navigation and the drawer share.
     */
    private static final List<String> SHARED_ITEMS =
            Arrays.asList("nav_item_stations", "nav_item_starred", "nav_item_history",
                    "nav_item_alarm", "nav_item_settings");

    private static final Pattern ITEM_ID = Pattern.compile("@\\+id/(nav_item_[a-z_]+)");

    @Test
    @DisplayName("The import is only in the drawer - there is no second import button")
    void theImportIsOnlyInTheDrawer() {
        final List<String> bottomNavigation = itemIdsOf("menu_bottom_navigation.xml");

        for (String item : DRAWER_ONLY_ITEMS) {
            assertFalse(bottomNavigation.contains(item),
                    "The item " + item + " must not be in the bottom navigation");
        }
    }

    @Test
    @DisplayName("The drawer keeps the destinations that the bottom navigation has no room for")
    void theDrawerKeepsTheDestinationsOfTheBottomNavigation() {
        final List<String> drawer = itemIdsOf("menu_drawer.xml");

        for (String item : DRAWER_ONLY_ITEMS) {
            assertTrue(drawer.contains(item), "The item " + item + " must be in the drawer");
        }

        for (String item : SHARED_ITEMS) {
            assertTrue(drawer.contains(item), "The item " + item + " must be in the drawer");
        }
    }

    @Test
    @DisplayName("The bottom navigation uses the colours of the theme")
    void theBottomNavigationUsesTheColoursOfTheTheme() {
        final String menu = readMenu("menu_bottom_navigation.xml");

        assertFalse(menu.contains("itemIconTint"), "The menu must not set the colour of the icons");
        assertFalse(menu.contains("itemTextColor"), "The menu must not set the colour of the texts");
        assertFalse(menu.contains("backgroundTint"), "The menu must not set the colour of the background");

        // The colours come from the layout of the activity.
        final String layout = readResource("layout", "layout_main.xml");
        assertTrue(layout.contains("app:itemIconTint"), "The layout must set the colour of the icons");
        assertTrue(layout.contains("app:itemTextColor"), "The layout must set the colour of the texts");
    }

    @Test
    @DisplayName("Favorites is always first ahead of Stations in bottom navigation and drawer")
    void favoritesIsAlwaysFirst() {
        final List<String> bottomNavigation = itemIdsOf("menu_bottom_navigation.xml");
        assertTrue(bottomNavigation.size() >= 2);
        assertTrue("nav_item_starred".equals(bottomNavigation.get(0)),
                "Favorites must be first in bottom navigation");
        assertTrue("nav_item_stations".equals(bottomNavigation.get(1)),
                "Stations must be second in bottom navigation");

        final List<String> drawer = itemIdsOf("menu_drawer.xml");
        assertTrue(drawer.size() >= 2);
        assertTrue("nav_item_starred".equals(drawer.get(0)),
                "Favorites must be first in drawer");
        assertTrue("nav_item_stations".equals(drawer.get(1)),
                "Stations must be second in drawer");
    }

    @Test
    @DisplayName("The screens can ask for the button of the drawer")
    void theScreensCanAskForTheButtonOfTheDrawer() throws NoSuchMethodException {
        final Method showDrawerButton = ActivityMain.class.getMethod("showDrawerButton");

        assertNotNull(showDrawerButton);
    }

    /**
     * The ids of the items of a menu of the app.
     */
    private static List<String> itemIdsOf(String menuName) {
        final List<String> ids = new ArrayList<>();
        final Matcher matcher = ITEM_ID.matcher(readMenu(menuName));

        while (matcher.find()) {
            ids.add(matcher.group(1));
        }

        return ids;
    }

    private static String readMenu(String menuName) {
        return readResource("menu", menuName);
    }

    /**
     * The content of a resource of the app.
     *
     * <p>The unit tests run in the folder of the module, so the resources are
     * found there. The parent folders are searched as well, so that the test
     * also works when it is run from the root of the project.</p>
     */
    private static String readResource(String folder, String name) {
        File directory = new File(System.getProperty("user.dir", ".")).getAbsoluteFile();

        for (int level = 0; level < 4 && directory != null; level++) {
            final File[] candidates = {
                    new File(directory, "src/main/res/" + folder + "/" + name),
                    new File(directory, "app/src/main/res/" + folder + "/" + name)
            };

            for (File candidate : candidates) {
                if (candidate.isFile()) {
                    try {
                        return new String(Files.readAllBytes(candidate.toPath()), StandardCharsets.UTF_8);
                    } catch (IOException e) {
                        throw new IllegalStateException("The resource " + name + " cannot be read", e);
                    }
                }
            }

            directory = directory.getParentFile();
        }

        throw new IllegalStateException("The resource " + name + " was not found");
    }
}
