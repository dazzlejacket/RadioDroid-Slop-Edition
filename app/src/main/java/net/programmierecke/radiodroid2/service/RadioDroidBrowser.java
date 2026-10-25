package net.programmierecke.radiodroid2.service;

import android.content.ContentResolver;
import static androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE;
import static androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE;
import static androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM;
import static androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaDescriptionCompat;
import android.support.v4.media.MediaMetadataCompat;
import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media.MediaBrowserServiceCompat;
import androidx.preference.PreferenceManager;

import com.bumptech.glide.request.target.CustomTarget;
import net.programmierecke.radiodroid2.utils.ImageLoader;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.HttpClient;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.station.FolderManager;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;


import static net.programmierecke.radiodroid2.Utils.resourceToUri;


public class RadioDroidBrowser {
    private static final String TAG = "RadioDroidBrowser";
    private static final String MEDIA_ID_ROOT = "__ROOT__";
    private static final String MEDIA_ID_MUSICS_FAVORITE = "__FAVORITE__";
    private static final String MEDIA_ID_MUSICS_HISTORY = "__HISTORY__";
    private static final String MEDIA_ID_MUSICS_TOP = "__TOP__";
    private static final String MEDIA_ID_MUSICS_GENRES = "__GENRES__";
    private static final String MEDIA_ID_MUSICS_GENRE = "__GENRE__";
    private static final String MEDIA_ID_MUSICS_FOLDERS = "__FOLDERS__";
    private static final String MEDIA_ID_MUSICS_FOLDER = "__FOLDER__";
    private static final String MEDIA_ID_MUSICS_RECENT = "__RECENT__";

    /** The id of the group that holds the favourites that have no folder. */
    private static final String FOLDER_ID_ROOT = "";

    private static final char LEAF_SEPARATOR = '|';

    private static final int IMAGE_LOAD_TIMEOUT_MS = 2000;

    /**
     * The number of stations that are shown for a genre and for the top list.
     */
    private static final int STATION_LIST_SIZE = 50;

    /**
     * The number of genres that are shown in the genre list.
     */
    private static final int GENRE_LIST_SIZE = 50;

    /**
     * The number of recently played stations that are shown.
     */
    private static final int RECENT_LIST_SIZE = 50;

    private final RadioDroidApp radioDroidApp;

    private final Map<String, DataRadioStation> stationIdToStation = new HashMap<>();

    /**
     * The network requests of the browser are done here, so that the browse
     * tree is never built on the main thread.
     */
    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "RadioDroidBrowser");
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public RadioDroidBrowser(RadioDroidApp radioDroidApp) {
        this.radioDroidApp = radioDroidApp;
    }

   @Nullable
    public MediaBrowserServiceCompat.BrowserRoot onGetRoot(@NonNull String clientPackageName, int clientUid, @Nullable Bundle rootHints) {
       SharedPreferences sharedPref = PreferenceManager.getDefaultSharedPreferences(radioDroidApp.getApplicationContext().getApplicationContext());
       Bundle extras = new Bundle();
       extras.putInt(DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM);
       if (sharedPref.getBoolean("load_icons", false) && sharedPref.getBoolean("icons_only_favorites_style", false)) {
           AppLog.d(TAG, "Setting grid style for playables");
           extras.putInt(
                   DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                   DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM);
       } else {
           AppLog.d(TAG, "Setting list style for playables");
           extras.putInt(
                   DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                   DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM);
       }
       return new MediaBrowserServiceCompat.BrowserRoot(MEDIA_ID_ROOT, extras);
    }

    public void onLoadChildren(@NonNull String parentId, @NonNull MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        Resources resources = radioDroidApp.getResources();

        if (MEDIA_ID_ROOT.equals(parentId)) {
            result.sendResult(createBrowsableMediaItemsForRoot(resources));
            return;
        }

        if (MEDIA_ID_MUSICS_GENRES.equals(parentId)) {
            loadGenres(result);
            return;
        }

        if (MEDIA_ID_MUSICS_FOLDERS.equals(parentId)) {
            loadFolders(result);
            return;
        }

        if (parentId.startsWith(MEDIA_ID_MUSICS_FOLDER + LEAF_SEPARATOR)) {
            String folderId = parentId.substring((MEDIA_ID_MUSICS_FOLDER + LEAF_SEPARATOR).length());
            loadFolderStations(folderId, result);
            return;
        }

        if (MEDIA_ID_MUSICS_RECENT.equals(parentId)) {
            loadRecentStations(result);
            return;
        }

        if (parentId.startsWith(MEDIA_ID_MUSICS_GENRE + LEAF_SEPARATOR)) {
            // The genre and the page are separated by the leaf separator, so
            // that a client can walk through the list page by page.
            String remainder = parentId.substring((MEDIA_ID_MUSICS_GENRE + LEAF_SEPARATOR).length());
            String genre = remainder;
            int page = 0;
            int lastSeparator = remainder.lastIndexOf(LEAF_SEPARATOR);
            if (lastSeparator >= 0) {
                genre = remainder.substring(0, lastSeparator);
                page = parsePage(remainder.substring(lastSeparator + 1));
            }
            loadStations("json/stations?tag=" + encode(genre)
                    + "&limit=" + STATION_LIST_SIZE
                    + "&offset=" + (page * STATION_LIST_SIZE)
                    + "&order=clickcount&reverse=true", result);
            return;
        }

        if (MEDIA_ID_MUSICS_TOP.equals(parentId)) {
            loadStations("json/stations/topvote/" + STATION_LIST_SIZE, result);
            return;
        }

        List<DataRadioStation> stations = null;

        switch (parentId) {
            case MEDIA_ID_MUSICS_FAVORITE: {
                stations = radioDroidApp.getFavouriteManager().getList();
                break;
            }
            case MEDIA_ID_MUSICS_HISTORY: {
                stations = radioDroidApp.getHistoryManager().getList();
                break;
            }
        }

        if (stations != null && !stations.isEmpty()) {
            sendStations(stations, result);
        } else {
            result.sendResult(new ArrayList<>());
        }
    }

    /**
     * Parses the page number of a media id.
     *
     * @return the page, or 0 when the value is not a number.
     */
    private static int parsePage(@NonNull String value) {
        try {
            int page = Integer.parseInt(value);
            return page > 0 ? page : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Loads the folders of the favourites.
     *
     * <p>Only the top level folders are listed here. The child folders are
     * reached through their parent, so the tree of the car mirrors the tree
     * of the phone.</p>
     */
    private void loadFolders(MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        result.detach();

        networkExecutor.execute(() -> {
            List<MediaBrowserCompat.MediaItem> items = new ArrayList<>();
            try {
                FolderManager folderManager = new FolderManager(radioDroidApp);
                for (StationFolder folder : folderManager.getChildren(null)) {
                    androidx.media3.common.MediaItem item = BrowserItemFactory.browsableItem(
                            MEDIA_ID_MUSICS_FOLDER + LEAF_SEPARATOR + folder.id,
                            folder.name,
                            null);
                    items.add(BrowserItemFactory.toBrowserItem(item, null));
                }
            } catch (Exception e) {
                AppLog.e(TAG, "Could not load the folders: " + e.getMessage());
            }
            mainHandler.post(() -> result.sendResult(items));
        });
    }

    /**
     * Loads the stations of a folder.
     *
     * <p>An empty folder id means the favourites that are not in a folder.
     * When the local database does not know the folder yet, the favourites
     * of the app are shown, so that the car never shows an empty list where
     * the phone shows stations.</p>
     */
    private void loadFolderStations(@NonNull String folderId,
                                    MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        result.detach();

        networkExecutor.execute(() -> {
            List<DataRadioStation> stations = new ArrayList<>();
            try {
                FolderManager folderManager = new FolderManager(radioDroidApp);
                for (StationEntity entity : folderManager.getStations(
                        folderId.isEmpty() ? null : folderId)) {
                    stations.add(entity.toStation());
                }
            } catch (Exception e) {
                AppLog.e(TAG, "Could not load the stations of the folder: " + e.getMessage());
            }

            if (stations.isEmpty() && FOLDER_ID_ROOT.equals(folderId)) {
                stations.addAll(radioDroidApp.getFavouriteManager().getList());
            }
            sendStations(stations, result);
        });
    }

    /**
     * Loads the stations that were played the last time.
     */
    private void loadRecentStations(MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        result.detach();

        networkExecutor.execute(() -> {
            List<DataRadioStation> stations = new ArrayList<>();
            try {
                StationRepository repository = new StationRepository(radioDroidApp);
                stations.addAll(repository.getRecentlyPlayed(RECENT_LIST_SIZE));
            } catch (Exception e) {
                AppLog.e(TAG, "Could not load the recent stations: " + e.getMessage());
            }
            if (stations.isEmpty()) {
                // The local database may not know the stations yet, the
                // history of the app is the fallback.
                stations.addAll(radioDroidApp.getHistoryManager().getList());
            }
            sendStations(stations, result);
        });
    }

    /**
     * Handles the search of the client.
     *
     * <p>The search is answered with the stations of the radio browser that
     * match the query. The voice search of the car is answered by the media
     * session of the player service.
     */
    public void onSearch(@NonNull String query,
                         @Nullable Bundle extras,
                         @NonNull MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (query == null || query.trim().isEmpty()) {
            result.sendResult(new ArrayList<>());
            return;
        }

        loadStations("json/stations/search?name=" + encode(query.trim()) + "&limit=" + STATION_LIST_SIZE,
                result);
    }

    @Nullable
    public DataRadioStation getStationById(@NonNull String stationId) {
        return stationIdToStation.get(stationId);
    }

    /**
     * Loads the genres of the radio browser.
     */
    private void loadGenres(MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        result.detach();

        networkExecutor.execute(() -> {
            List<MediaBrowserCompat.MediaItem> items = new ArrayList<>();

            String json = download("json/tags");
            if (json != null) {
                List<Genre> genres = Genre.decode(json);
                // The genres with the most stations are the most useful ones.
                Collections.sort(genres, new Comparator<Genre>() {
                    @Override
                    public int compare(Genre first, Genre second) {
                        return Integer.compare(second.stationCount, first.stationCount);
                    }
                });
                for (Genre genre : genres) {
                    if (items.size() >= GENRE_LIST_SIZE) {
                        break;
                    }
                    androidx.media3.common.MediaItem item = BrowserItemFactory.browsableItem(
                            MEDIA_ID_MUSICS_GENRE + LEAF_SEPARATOR + genre.name,
                            genre.name,
                            null);
                    items.add(BrowserItemFactory.toBrowserItem(item, null));
                }
            }

            mainHandler.post(() -> result.sendResult(items));
        });
    }

    /**
     * Loads the stations of a radio browser endpoint and sends them to the
     * client.
     */
    private void loadStations(String relativeUri,
                              MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        result.detach();

        networkExecutor.execute(() -> {
            List<DataRadioStation> stations = new ArrayList<>();
            String json = download(relativeUri);
            if (json != null) {
                List<DataRadioStation> decoded = DataRadioStation.DecodeJson(json);
                if (decoded != null) {
                    stations.addAll(decoded);
                }
            }
            sendStations(stations, result);
        });
    }

    /**
     * Sends the stations to the client, with their icons.
     */
    private void sendStations(List<DataRadioStation> stations,
                               MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (stations == null || stations.isEmpty()) {
            mainHandler.post(() -> result.sendResult(new ArrayList<>()));
            return;
        }

        stationIdToStation.clear();
        for (DataRadioStation station : stations) {
            if (station.StationUuid != null) {
                stationIdToStation.put(station.StationUuid, station);
            }
        }

        // The icons are loaded by Glide on the main thread, the result is
        // built as soon as they are there.
        Map<String, Bitmap> stationIdToIcon = new HashMap<>();
        CountDownLatch countDownLatch = new CountDownLatch(stations.size());
        List<ImageLoader.BitmapTarget> imageLoadTargets = new ArrayList<>();
        Resources resources = radioDroidApp.getResources();

        for (final DataRadioStation station : stations) {
            ImageLoader.BitmapTarget imageLoadTarget = new ImageLoader.BitmapTarget() {
                @Override
                public void onBitmapLoaded(Bitmap bitmap) {
                    if (station.StationUuid != null) {
                        stationIdToIcon.put(station.StationUuid, bitmap);
                    }
                    countDownLatch.countDown();
                }

                @Override
                public void onBitmapFailed(Drawable errorDrawable) {
                    if (errorDrawable instanceof BitmapDrawable) {
                        onBitmapLoaded(((BitmapDrawable) errorDrawable).getBitmap());
                    } else {
                        countDownLatch.countDown();
                    }
                }

                @Override
                public void onPrepareLoad(Drawable placeHolderDrawable) {
                    // No action needed
                }
            };
            imageLoadTargets.add(imageLoadTarget);

            String iconUrl = station.hasIcon() ? station.IconUrl : resourceToUri(resources, R.drawable.ic_launcher).toString();
            ImageLoader.loadStationIconForBrowser(radioDroidApp, iconUrl, 128,
                    Utils.useCircularIcons(radioDroidApp), imageLoadTarget);
        }

        networkExecutor.execute(() -> {
            try {
                countDownLatch.await(IMAGE_LOAD_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            List<MediaBrowserCompat.MediaItem> mediaItems = buildStationItems(stations, stationIdToIcon);
            mainHandler.post(() -> result.sendResult(mediaItems));
        });
    }

    /**
     * Builds the items of the stations.
     */
    private List<MediaBrowserCompat.MediaItem> buildStationItems(List<DataRadioStation> stations,
                                                                  Map<String, Bitmap> stationIdToIcon) {
        Resources resources = radioDroidApp.getResources();
        List<MediaBrowserCompat.MediaItem> mediaItems = new ArrayList<>();

        // The station that is playing shows the song that it plays, so that
        // the car shows the same song as the phone.
        String playingStationUuid = "";
        String playingSong = "";
        DataRadioStation currentStation = PlayerServiceUtil.getCurrentStation();
        if (currentStation != null && currentStation.StationUuid != null) {
            playingStationUuid = currentStation.StationUuid;
        }
        StreamLiveInfo liveInfo = PlayerServiceUtil.getMetadataLive();
        if (liveInfo != null) {
            playingSong = liveInfo.getTrackAndArtist();
        }

        for (DataRadioStation station : stations) {

            Bitmap stationIcon = stationIdToIcon.get(station.StationUuid);

            if (stationIcon == null) {
                stationIcon = BitmapFactory.decodeResource(resources, R.drawable.ic_launcher);
            }

            Uri artworkUri;
            if (station.IconUrl != null && !station.IconUrl.isEmpty()) {
                String iconUrl = station.IconUrl;
                if (iconUrl.startsWith("http:")) {
                    iconUrl = iconUrl.replace("http:", "https:");
                }
                artworkUri = Uri.parse(iconUrl);
            } else {
                artworkUri = resourceToUri(resources, R.drawable.ic_photo_24dp);
            }

            String subtitle = station.Country + " " + station.TagsAll;
            if (!playingSong.isEmpty() && playingStationUuid.equals(station.StationUuid)) {
                subtitle = playingSong;
            }

            androidx.media3.common.MediaItem item = BrowserItemFactory.stationItem(
                    MEDIA_ID_MUSICS_HISTORY + LEAF_SEPARATOR + station.StationUuid,
                    station.Name,
                    subtitle,
                    artworkUri);

            mediaItems.add(BrowserItemFactory.toBrowserItem(item, stationIcon));
        }

        return mediaItems;
    }

    /**
     * Downloads a feed of the radio browser.
     */
    @Nullable
    private String download(String relativeUri) {
        try {
            return Utils.downloadFeedRelative(HttpClient.getInstance(), radioDroidApp,
                    relativeUri, true, null);
        } catch (Exception e) {
            AppLog.e(TAG, "Could not download " + relativeUri + ": " + e.getMessage());
            return null;
        }
    }

    private List<MediaBrowserCompat.MediaItem> createBrowsableMediaItemsForRoot(Resources resources) {
        List<MediaBrowserCompat.MediaItem> mediaItems = new ArrayList<>();

        mediaItems.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(
                MEDIA_ID_MUSICS_FAVORITE,
                resources.getString(R.string.nav_item_starred),
                resourceToUri(resources, R.drawable.ic_star_white_24)), null));

        mediaItems.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(
                MEDIA_ID_MUSICS_HISTORY,
                resources.getString(R.string.nav_item_history),
                resourceToUri(resources, R.drawable.ic_star_white_24)), null));

        mediaItems.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(
                MEDIA_ID_MUSICS_TOP,
                resources.getString(R.string.action_top_click),
                resourceToUri(resources, R.drawable.ic_restore_black_24dp)), null));

        mediaItems.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(
                MEDIA_ID_MUSICS_GENRES,
                resources.getString(R.string.browser_genres),
                resourceToUri(resources, R.drawable.ic_star_white_24)), null));

        mediaItems.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(
                MEDIA_ID_MUSICS_FOLDERS,
                resources.getString(R.string.settings_folders),
                resourceToUri(resources, R.drawable.ic_folder_white_24dp)), null));

        mediaItems.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(
                MEDIA_ID_MUSICS_RECENT,
                resources.getString(R.string.nav_item_history),
                resourceToUri(resources, R.drawable.ic_restore_black_24dp)), null));

        return mediaItems;
    }

    public static String stationIdFromMediaId(final String mediaId) {
        if (mediaId == null) {
            return "";
        }

        final int separatorIdx = mediaId.indexOf(LEAF_SEPARATOR);

        if (separatorIdx <= 0) {
            return mediaId;
        }

        return mediaId.substring(separatorIdx + 1);
    }

    /**
     * Encodes a value so that it can be used in a url.
     */
    static String encode(String value) {
        try {
            return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8.name());
        } catch (java.io.UnsupportedEncodingException e) {
            return value;
        }
    }

    /**
     * A genre of the radio browser.
     */
    static class Genre {
        final String name;
        final int stationCount;

        Genre(String name, int stationCount) {
            this.name = name;
            this.stationCount = stationCount;
        }

        /**
         * Decodes the answer of the "json/tags" endpoint.
         */
        static List<Genre> decode(String json) {
            List<Genre> genres = new ArrayList<>();
            try {
                org.json.JSONArray array = new org.json.JSONArray(json);
                for (int i = 0; i < array.length(); i++) {
                    org.json.JSONObject object = array.getJSONObject(i);
                    String name = object.optString("name", "");
                    if (name.isEmpty()) {
                        continue;
                    }
                    genres.add(new Genre(name, object.optInt("stationcount", 0)));
                }
            } catch (Exception e) {
                AppLog.e(TAG, "Could not decode the genres: " + e.getMessage());
            }
            return genres;
        }
    }
}
