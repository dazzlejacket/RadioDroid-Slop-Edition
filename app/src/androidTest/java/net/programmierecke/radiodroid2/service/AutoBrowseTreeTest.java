package net.programmierecke.radiodroid2.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaDescriptionCompat;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import net.programmierecke.radiodroid2.tests.utils.CheckFixtures;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The browse tree that the car of the user sees.
 *
 * <p>The tree is the way the Android Auto client gets to the stations of the
 * user. The test walks the tree the way the car walks it and writes what it
 * found into the log of the app, so that the findings can be read after the
 * run.</p>
 *
 * <p>The client of the test is the {@code MediaBrowserCompat} of the AndroidX
 * media library. It talks to the framework of the system, so the test walks
 * the tree on the same way that a car does it - through the action
 * {@code android.media.browse.MediaBrowserService} of the manifest.</p>
 *
 * <p>The test is run without the test orchestrator, so the data of the app on
 * the phone is not cleared.</p>
 */
@RunWith(AndroidJUnit4.class)
public class AutoBrowseTreeTest {

    private static final String TAG = "AutoBrowseTree";

    private static final long TIMEOUT_SECONDS = 30;

    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    /**
     * The thread of the screen of the app.
     *
     * <p>The client of the media library makes its handler on the thread that
     * builds it, so it has to be built on the thread of the screen - the same
     * way that the car builds it.</p>
     */
    private final Handler main = new Handler(Looper.getMainLooper());

    /**
     * The data of the check.
     *
     * <p>The checks of the workspace work in the database and in the
     * preferences of the checks, so they begin with nothing. The tree of the
     * car needs favourites, imported stations, folders and genres, so the
     * check puts them there itself. The data is put in place once, before
     * the first node of the tree is asked for, because the service of the car
     * keeps the answers of the tree in its memory.</p>
     */
    static {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        CheckFixtures.seedTheStationsOfTheCar(context);
        CheckFixtures.seedTheHistoryOfTheCheck(context);
    }

    /**
     * The children of a node, or null when the node did not answer.
     */
    private List<MediaBrowserCompat.MediaItem> children(final String parentId) throws Exception {
        final CountDownLatch connected = new CountDownLatch(1);
        final CountDownLatch answered = new CountDownLatch(1);
        final AtomicReference<List<MediaBrowserCompat.MediaItem>> result =
                new AtomicReference<>(null);
        final AtomicReference<String> failure = new AtomicReference<>(null);
        final AtomicReference<MediaBrowserCompat> browserRef = new AtomicReference<>(null);

        main.post(new Runnable() {
            @Override
            public void run() {
                MediaBrowserCompat browser = new MediaBrowserCompat(context,
                        new ComponentName(context, RadioDroidBrowserService.class),
                        new MediaBrowserCompat.ConnectionCallback() {
                            @Override
                            public void onConnected() {
                                connected.countDown();
                            }

                            @Override
                            public void onConnectionFailed() {
                                failure.set("the service of the car did not connect");
                                connected.countDown();
                            }
                        },
                        null);
                browserRef.set(browser);
                browser.connect();
            }
        });

        assertTrue("the service of the car did not answer in time",
                connected.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }

        main.post(new Runnable() {
            @Override
            public void run() {
                browserRef.get().subscribe(parentId,
                        new MediaBrowserCompat.SubscriptionCallback() {
                            @Override
                            public void onChildrenLoaded(String browserId,
                                                        List<MediaBrowserCompat.MediaItem> children) {
                                result.set(children);
                                answered.countDown();
                            }

                            @Override
                            public void onError(String browserId) {
                                failure.set("the node " + browserId + " did not answer");
                                answered.countDown();
                            }
                        });
            }
        });

        assertTrue("the node " + parentId + " did not answer in time",
                answered.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));

        final MediaBrowserCompat browser = browserRef.get();
        main.post(new Runnable() {
            @Override
            public void run() {
                browser.disconnect();
            }
        });

        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
        return result.get();
    }

    private static String describe(MediaBrowserCompat.MediaItem item) {
        MediaDescriptionCompat description = item.getDescription();
        return (description.getTitle() == null ? "(no title)" : description.getTitle())
                + " | " + description.getMediaId()
                + " | " + (description.getSubtitle() == null ? "" : description.getSubtitle())
                + " | browsable=" + item.isBrowsable()
                + " | playable=" + item.isPlayable()
                + " | icon=" + description.getIconUri();
    }

    @Test
    public void theTreeOfTheCarHasTheListsOfTheUser() throws Exception {
        List<MediaBrowserCompat.MediaItem> root = children(AutoBrowseIds.ROOT);
        assertNotNull("the root of the tree did not answer", root);
        assertFalse("the root of the tree is empty", root.isEmpty());

        Log.i(TAG, "=== the root of the tree ===");
        List<String> rootIds = new ArrayList<>();
        for (MediaBrowserCompat.MediaItem item : root) {
            Log.i(TAG, "    " + describe(item));
            rootIds.add(item.getDescription().getMediaId());
        }

        assertTrue("the tree of the car does not hold the favourites: " + rootIds,
                rootIds.contains(AutoBrowseIds.FAVORITES));
        assertTrue("the tree of the car does not hold the history: " + rootIds,
                rootIds.contains(AutoBrowseIds.HISTORY));
        assertTrue("the tree of the car does not hold the recent stations: " + rootIds,
                rootIds.contains(AutoBrowseIds.RECENT));
        assertTrue("the tree of the car does not hold the genres: " + rootIds,
                rootIds.contains(AutoBrowseIds.GENRES));
        assertTrue("the tree of the car does not hold the folders: " + rootIds,
                rootIds.contains(AutoBrowseIds.FOLDERS));
        assertTrue("the tree of the car does not hold the imported stations: " + rootIds,
                rootIds.contains(BrowserItemFactory.IMPORTED_STATIONS));

        // The favourites of the user.
        List<MediaBrowserCompat.MediaItem> favourites = children(AutoBrowseIds.FAVORITES);
        assertNotNull("the list of the favourites did not answer", favourites);
        Log.i(TAG, "=== the favourites (" + favourites.size() + ") ===");
        int stations = 0;
        int withArtwork = 0;
        for (MediaBrowserCompat.MediaItem item : favourites) {
            Log.i(TAG, "    " + describe(item));
            MediaDescriptionCompat description = item.getDescription();
            if (AutoBrowseIds.isStation(description.getMediaId())) {
                stations++;
                assertTrue("a station of the favourites cannot be played", item.isPlayable());
                assertFalse("a station of the favourites is a node", item.isBrowsable());
                assertNotNull("a station of the favourites has no name",
                        description.getTitle());
                if (description.getIconUri() != null) {
                    withArtwork++;
                }
            }
        }
        assertTrue("the favourites of the user hold no station", stations > 0);
        Log.i(TAG, "the favourites hold " + stations + " stations, "
                + withArtwork + " of them with an image");

        // The stations that the user imported.
        List<MediaBrowserCompat.MediaItem> imported =
                children(BrowserItemFactory.IMPORTED_STATIONS);
        assertNotNull("the list of the imported stations did not answer", imported);
        Log.i(TAG, "=== the imported stations (" + imported.size() + ") ===");
        int importedStations = 0;
        for (MediaBrowserCompat.MediaItem item : imported) {
            Log.i(TAG, "    " + describe(item));
            if (AutoBrowseIds.isStation(item.getDescription().getMediaId())) {
                importedStations++;
            }
        }
        assertTrue("the list of the imported stations holds no station",
                importedStations > 0);

        // The genres of the radio browser.
        List<MediaBrowserCompat.MediaItem> genres = children(AutoBrowseIds.GENRES);
        assertNotNull("the list of the genres did not answer", genres);
        Log.i(TAG, "=== the genres (" + genres.size() + ") ===");
        for (MediaBrowserCompat.MediaItem item : genres) {
            Log.i(TAG, "    " + describe(item));
            assertTrue("a genre of the radio browser cannot be opened", item.isBrowsable());
        }
        assertFalse("the list of the genres is empty", genres.isEmpty());

        // The stations that were played the last time.
        List<MediaBrowserCompat.MediaItem> recent = children(AutoBrowseIds.RECENT);
        assertNotNull("the list of the recent stations did not answer", recent);
        Log.i(TAG, "=== the recent stations (" + recent.size() + ") ===");
        for (MediaBrowserCompat.MediaItem item : recent) {
            Log.i(TAG, "    " + describe(item));
        }
    }

    @Test
    public void aStationOfTheCarCarriesTheNameAndTheImage() throws Exception {
        List<MediaBrowserCompat.MediaItem> favourites = children(AutoBrowseIds.FAVORITES);
        assertNotNull(favourites);
        assertFalse(favourites.isEmpty());

        MediaBrowserCompat.MediaItem station = null;
        for (MediaBrowserCompat.MediaItem item : favourites) {
            if (AutoBrowseIds.isStation(item.getDescription().getMediaId())) {
                station = item;
                break;
            }
        }
        assertNotNull("the favourites hold no station that can be played", station);

        MediaDescriptionCompat description = station.getDescription();

        assertNotNull("the station of the car has no name", description.getTitle());
        assertFalse("the name of the station of the car is empty",
                description.getTitle().toString().trim().isEmpty());
        assertNotNull("the station of the car has no image", description.getIconUri());

        Log.i(TAG, "the station of the car: " + describe(station));
    }

    /**
     * The folders of the user are nodes of their own.
     *
     * <p>The car shows the folders as a path of nodes. Every folder has to be
     * a node that can be opened, and the node has to hold the folders and the
     * stations inside of it - a folder that only holds folders used to look
     * empty in the car, and the user could never walk deeper into the tree
     * of the playlists.</p>
     */
    @Test
    public void theFoldersOfTheUserAreNodesOfTheirOwn() throws Exception {
        List<MediaBrowserCompat.MediaItem> folders = children(AutoBrowseIds.FOLDERS);
        assertNotNull("the list of the folders did not answer", folders);
        Log.i(TAG, "=== the folders (" + folders.size() + ") ===");

        int nodes = 0;
        int stations = 0;
        int childFolders = 0;

        for (MediaBrowserCompat.MediaItem item : folders) {
            Log.i(TAG, "    " + describe(item));
            String mediaId = item.getDescription().getMediaId();
            assertTrue("the folder " + mediaId + " is no node of its own",
                    mediaId.startsWith(AutoBrowseIds.FOLDER + "|"));
            assertTrue("the folder " + mediaId + " cannot be opened", item.isBrowsable());
            nodes++;

            List<MediaBrowserCompat.MediaItem> inside = children(mediaId);
            assertNotNull("the folder " + mediaId + " did not answer", inside);
            assertFalse("the folder " + mediaId + " is empty in the car", inside.isEmpty());

            for (MediaBrowserCompat.MediaItem row : inside) {
                String rowId = row.getDescription().getMediaId();
                if (row.isBrowsable()) {
                    // A folder inside of the folder.
                    assertTrue("the child folder " + rowId + " is no node of its own",
                            rowId.startsWith(AutoBrowseIds.FOLDER + "|"));
                    childFolders++;
                } else {
                    // A station that can be played.
                    assertTrue("the station " + rowId + " cannot be played", row.isPlayable());
                    assertTrue("the station " + rowId + " is no station of the tree",
                            AutoBrowseIds.isStation(rowId));
                    stations++;
                }
            }
        }

        assertTrue("the folders of the user hold no node", nodes > 0);
        Log.i(TAG, "the folders hold " + nodes + " nodes with " + childFolders
                + " child folders and " + stations + " stations");
    }

    /**
     * The stations of the user can be reached through the folders.
     *
     * <p>The folders of the user are a tree: "Imported Playlists" holds the
     * playlists, a playlist holds its categories and a category holds the
     * stations. The car has to be able to walk down that tree, otherwise the
     * stations of the imported playlists are out of reach in the car.</p>
     */
    @Test
    public void theStationsOfTheUserAreReachableThroughTheFolders() throws Exception {
        List<MediaBrowserCompat.MediaItem> folders = children(AutoBrowseIds.FOLDERS);
        assertNotNull(folders);

        List<String> queue = new ArrayList<>();
        for (MediaBrowserCompat.MediaItem item : folders) {
            queue.add(item.getDescription().getMediaId());
        }

        int depth = 0;
        int stations = 0;
        int nodes = 0;

        // The tree of the folders is not endless: four levels are enough for
        // the playlists, their categories and the stations.
        while (!queue.isEmpty() && depth < 4) {
            List<String> next = new ArrayList<>();
            for (String mediaId : queue) {
                List<MediaBrowserCompat.MediaItem> inside = children(mediaId);
                assertNotNull("the folder " + mediaId + " did not answer", inside);
                for (MediaBrowserCompat.MediaItem row : inside) {
                    if (row.isBrowsable()) {
                        nodes++;
                        next.add(row.getDescription().getMediaId());
                    } else {
                        assertTrue("the station " + row.getDescription().getMediaId()
                                + " cannot be played", row.isPlayable());
                        stations++;
                    }
                }
            }
            queue = next;
            depth++;
        }

        Log.i(TAG, "the walk through the folders found " + nodes + " nodes and "
                + stations + " stations");
        assertTrue("the stations of the user are out of reach in the car", stations > 0);
    }

    /**
     * Every list of the tree answers with its own name.
     *
     * <p>The car shows the name of the list at the top of the page. A list
     * without a name would show an empty header in the car.</p>
     */
    @Test
    public void theListsOfTheCarHaveAName() throws Exception {
        String[] lists = {
                AutoBrowseIds.ROOT,
                AutoBrowseIds.FAVORITES,
                AutoBrowseIds.HISTORY,
                AutoBrowseIds.RECENT,
                AutoBrowseIds.GENRES,
                AutoBrowseIds.FOLDERS,
                BrowserItemFactory.IMPORTED_STATIONS,
        };

        for (String list : lists) {
            List<MediaBrowserCompat.MediaItem> items = children(list);
            assertNotNull("the list " + list + " did not answer", items);
            assertFalse("the list " + list + " is empty", items.isEmpty());

            int named = 0;
            for (MediaBrowserCompat.MediaItem item : items) {
                if (item.getDescription().getTitle() != null
                        && !item.getDescription().getTitle().toString().trim().isEmpty()) {
                    named++;
                }
            }
            assertEquals("some items of the list " + list + " have no name", items.size(), named);
            Log.i(TAG, "the list " + list + " holds " + items.size() + " named items");
        }
    }
}
