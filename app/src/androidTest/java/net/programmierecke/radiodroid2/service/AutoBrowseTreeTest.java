package net.programmierecke.radiodroid2.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaDescriptionCompat;
import android.support.v4.media.MediaMetadataCompat;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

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
 * <p>The test is run without the test orchestrator, so the data of the app on
 * the phone is not cleared.</p>
 */
@RunWith(AndroidJUnit4.class)
public class AutoBrowseTreeTest {

    private static final String TAG = "AutoBrowseTree";
    private static final long TIMEOUT_SECONDS = 30;

    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    /** The children of a node, or null when the node did not answer. */
    private List<MediaBrowserCompat.MediaItem> children(final String parentId) throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<List<MediaBrowserCompat.MediaItem>> result =
                new AtomicReference<>(null);

        android.support.v4.media.MediaBrowser browser =
                new android.support.v4.media.MediaBrowser(context,
                        new ComponentName(context, RadioDroidBrowserService.class), null, null);
        browser.connect();
        try {
            browser.subscribe(parentId, new android.support.v4.media.MediaBrowser.SubscriptionCallback() {
                @Override
                public void onChildrenLoaded(String browserId,
                                            List<MediaBrowserCompat.MediaItem> children) {
                    result.set(children);
                    latch.countDown();
                }

                @Override
                public void onError(String browserId, String message) {
                    Log.e(TAG, "the node " + browserId + " did not answer: " + message);
                    latch.countDown();
                }
            });
            assertTrue("the node " + parentId + " did not answer in time",
                    latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            return result.get();
        } finally {
            browser.disconnect();
        }
    }

    private static String describe(MediaBrowserCompat.MediaItem item) {
        MediaDescriptionCompat description = item.getDescription();
        return (description.getTitle() == null ? "(no title)" : description.getTitle())
                + " | " + description.getMediaId()
                + " | " + (description.getSubtitle() == null ? "" : description.getSubtitle())
                + " | browsable=" + item.isBrowsable()
                + " playable=" + item.isPlayable()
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
        MediaMetadataCompat metadata = description.getMediaMetadata();

        assertNotNull("the station of the car has no name", description.getTitle());
        assertFalse("the name of the station of the car is empty",
                description.getTitle().toString().trim().isEmpty());
        assertNotNull("the station of the car has no image", description.getIconUri());

        if (metadata != null) {
            assertNotNull("the station of the car has no name in the metadata",
                    metadata.getTitle());
        }

        Log.i(TAG, "the station of the car: " + describe(station));
    }
}
