package net.programmierecke.radiodroid2.service;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.support.v4.media.MediaBrowserCompat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media.MediaBrowserServiceCompat;
import static androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE;
import static androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE;
import static androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM;
import static androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM;

import net.programmierecke.radiodroid2.HttpClient;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.station.FolderManager;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.database.station.StationSort;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.ImportedStationQuery;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static net.programmierecke.radiodroid2.Utils.resourceToUri;

/**
 * The browse tree that the car shows.
 *
 * <p>Three things make the difference between a tree that feels slow in the
 * car and one that feels quick:</p>
 *
 * <ul>
 *   <li><b>Nothing is loaded on the thread of the car.</b> Every list is
 *       built on a background thread, so the car never waits for the
 *       database of the phone or for the radio browser.</li>
 *   <li><b>The result is sent as soon as it is there.</b> The icons of the
 *       stations are not waited for - the car loads them itself from the
 *       address that the item carries. Waiting for them cost the user up to
 *       two seconds per list, and the bitmaps of fifty stations were bigger
 *       than a binder transaction can hold, which made the car crash on the
 *       long lists.</li>
 *   <li><b>Every station keeps its own identifier.</b> The identifiers carry
 *       the kind of the list, so that a station of a genre cannot be mistaken
 *       for a favourite, and the stations of every list stay known, so that a
 *       tap on a station of an older list still plays it.</li>
 * </ul>
 */
public class RadioDroidBrowser {
    private static final String TAG = "RadioDroidBrowser";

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

    /**
     * The number of stations that a search returns.
     */
    private static final int SEARCH_LIST_SIZE = 30;

    /**
     * The number of imported stations that are shown.
     */
    private static final int IMPORTED_LIST_SIZE = 50;

    /**
     * How long the content of a node is kept, so that the car gets it again
     * without a new request and without a new download.
     */
    private static final long CACHE_TTL_MS = 30_000L;

    /**
     * The longest subtitle that a station gets. The car shows one line, so a
     * long list of tags is only noise there.
     */
    private static final int MAX_SUBTITLE_LENGTH = 60;

    /**
     * Told when the content of a node changed and the car should ask again.
     */
    public interface Listener {
        void onBrowseChildrenChanged(@NonNull String parentId);
    }

    private final RadioDroidApp radioDroidApp;

    /**
     * The stations of every list that the car has seen, so that a tap on a
     * station of an older list still plays it.
     */
    private final AutoStationRegistry registry = AutoStationRegistry.getInstance();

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

    /**
     * The content of the nodes that were built already.
     */
    private final Map<String, BrowseResult> cache = new ConcurrentHashMap<>();

    private Listener listener;

    public RadioDroidBrowser(RadioDroidApp radioDroidApp) {
        this.radioDroidApp = radioDroidApp;
    }

    /**
     * Sets the one that has to be told when a node changed.
     */
    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    @Nullable
    public MediaBrowserServiceCompat.BrowserRoot onGetRoot(@NonNull String clientPackageName,
                                                           int clientUid,
                                                           @Nullable Bundle rootHints) {
        SharedPreferences sharedPref = AppPreferences.of(
                radioDroidApp.getApplicationContext().getApplicationContext());

        Bundle extras = new Bundle();
        extras.putInt(DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM);

        if (sharedPref.getBoolean("load_icons", false)
                && sharedPref.getBoolean("icons_only_favorites_style", false)) {
            AppLog.d(TAG, "Setting grid style for playables");
            extras.putInt(DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                    DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM);
        } else {
            AppLog.d(TAG, "Setting list style for playables");
            extras.putInt(DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                    DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM);
        }

        return new MediaBrowserServiceCompat.BrowserRoot(AutoBrowseIds.ROOT, extras);
    }

    /**
     * The children of a node of the tree.
     */
    public void onLoadChildren(@NonNull String parentId,
                               @NonNull MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        String target = AutoBrowseIds.moreTarget(parentId);
        if (target != null) {
            // The node with the "more" entry holds the next page of its list.
            parentId = target;
        }

        // A page of a list is a node of its own - the list that it belongs to
        // and the number of the page have to be taken out of the identifier.
        String baseId = AutoBrowseIds.baseOf(parentId);
        int page = AutoBrowseIds.pageOf(parentId);

        if (AutoBrowseIds.ROOT.equals(baseId)) {
            result.sendResult(createRootItems());
            return;
        }

        if (AutoBrowseIds.GENRES.equals(baseId)) {
            loadGenres(result);
            return;
        }

        if (AutoBrowseIds.FOLDERS.equals(baseId)) {
            loadFolders(result);
            return;
        }

        if (BrowserItemFactory.IMPORTED_STATIONS.equals(baseId)) {
            loadImportedStations(result);
            return;
        }

        if (AutoBrowseIds.RECENT.equals(baseId)) {
            loadRecentStations(result);
            return;
        }

        if (AutoBrowseIds.FAVORITES.equals(baseId)) {
            loadFavourites(result);
            return;
        }

        if (AutoBrowseIds.HISTORY.equals(baseId)) {
            loadHistory(result);
            return;
        }

        if (AutoBrowseIds.TOP.equals(baseId)) {
            loadTopStations(baseId, page, result);
            return;
        }

        if (baseId.startsWith(AutoBrowseIds.GENRE + "|")) {
            loadGenreStations(baseId, page, result);
            return;
        }

        if (baseId.startsWith(AutoBrowseIds.FOLDER + "|")) {
            loadFolderStations(baseId, result);
            return;
        }

        result.sendResult(new ArrayList<>());
    }

    /**
     * The stations that match the search of the client.
     *
     * <p>The stations of the user come first - the favourites, the imports and
     * the stations that were played - because those are the ones the user
     * knows. The radio browser fills the rest of the list.</p>
     */
    public void onSearch(@NonNull String query,
                         @Nullable Bundle extras,
                         @NonNull MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (query == null || query.trim().isEmpty()) {
            result.sendResult(new ArrayList<>());
            return;
        }

        String term = query.trim();
        String cacheKey = AutoBrowseIds.SEARCH + "|" + AutoBrowseIds.encode(term);

        if (sendFromCache(cacheKey, result)) {
            return;
        }

        result.detach();

        networkExecutor.execute(() -> {
            List<DataRadioStation> stations = new ArrayList<>();
            Set<String> uuids = new HashSet<>();

            // The stations of the user first: they are known without a
            // network request and they are the ones the user is after.
            for (DataRadioStation station : readLocalMatches(term)) {
                if (station.StationUuid == null || uuids.add(station.StationUuid)) {
                    stations.add(station);
                }
            }

            // The radio browser fills the list up.
            for (DataRadioStation station : readRadioBrowserMatches(term)) {
                if (stations.size() >= SEARCH_LIST_SIZE) {
                    break;
                }
                if (station.StationUuid == null || uuids.add(station.StationUuid)) {
                    stations.add(station);
                }
            }

            deliverStations(cacheKey, stations, result);
        });
    }

    /**
     * The genres of the radio browser.
     *
     * <p>The genres of the stations of the user are known without a network
     * request, so they are shown right away. The genres of the radio browser
     * are a big download that can take seconds - they are added afterwards,
     * and the car is told that the list changed.</p>
     */
    private void loadGenres(MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (sendFromCache(AutoBrowseIds.GENRES, result)) {
            return;
        }

        result.detach();

        networkExecutor.execute(() -> {
            List<String> localGenres = readLocalGenres();
            List<MediaBrowserCompat.MediaItem> items = buildGenreItems(localGenres);
            cache.put(AutoBrowseIds.GENRES, new BrowseResult(items));
            sendResult(result, items);

            // The genres of the radio browser are added in the background.
            networkExecutor.execute(() -> {
                List<String> allGenres = new ArrayList<>(localGenres);
                Set<String> known = new HashSet<>(localGenres);
                for (String genre : readRadioBrowserGenres()) {
                    if (known.add(genre)) {
                        allGenres.add(genre);
                    }
                }
                if (allGenres.size() == localGenres.size()) {
                    // Nothing new, the list that the car has is already the
                    // complete one.
                    return;
                }
                List<MediaBrowserCompat.MediaItem> updated = buildGenreItems(allGenres);
                cache.put(AutoBrowseIds.GENRES, new BrowseResult(updated));
                notifyChanged(AutoBrowseIds.GENRES);
            });
        });
    }

    /**
     * The folders of the favourites.
     *
     * <p>Only the top level folders are listed here. The child folders are
     * reached through their parent, so the tree of the car mirrors the tree
     * of the phone.</p>
     */
    private void loadFolders(MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (sendFromCache(AutoBrowseIds.FOLDERS, result)) {
            return;
        }

        result.detach();

        networkExecutor.execute(() -> {
            List<MediaBrowserCompat.MediaItem> items = new ArrayList<>();
            try {
                FolderManager folderManager = new FolderManager(radioDroidApp);
                for (StationFolder folder : folderManager.getChildren(null)) {
                    items.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(
                            AutoBrowseIds.folder(folder.id),
                            folder.name,
                            null)));
                }
            } catch (Exception e) {
                AppLog.e(TAG, "Could not load the folders: " + e.getMessage());
            }
            cache.put(AutoBrowseIds.FOLDERS, new BrowseResult(items));
            sendResult(result, items);
        });
    }

    /**
     * The stations that the user imported into the app.
     *
     * <p>The import puts the stations into the local database, so the car can
     * show them without asking the radio browser for them. They are the
     * stations of every playlist and of every Xtream account, in one flat
     * list - the same list that the screen of the phone shows.</p>
     */
    private void loadImportedStations(MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (sendFromCache(BrowserItemFactory.IMPORTED_STATIONS, result)) {
            return;
        }

        result.detach();

        networkExecutor.execute(() -> {
            List<DataRadioStation> stations = new ArrayList<>();
            try {
                StationRepository repository = new StationRepository(radioDroidApp);
                stations.addAll(repository.list(ImportedStationQuery.buildFilter(),
                        ImportedStationQuery.getSort(), IMPORTED_LIST_SIZE));
            } catch (Exception e) {
                AppLog.e(TAG, "Could not load the imported stations: " + e.getMessage());
            }
            deliverStations(BrowserItemFactory.IMPORTED_STATIONS, stations, result);
        });
    }

    /**
     * The stations that were played the last time.
     */
    private void loadRecentStations(MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (sendFromCache(AutoBrowseIds.RECENT, result)) {
            return;
        }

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
                stations.addAll(readHistory());
            }
            deliverStations(AutoBrowseIds.RECENT, stations, result);
        });
    }

    /**
     * The favourites of the user.
     */
    private void loadFavourites(MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (sendFromCache(AutoBrowseIds.FAVORITES, result)) {
            return;
        }

        result.detach();

        networkExecutor.execute(() -> {
            List<DataRadioStation> stations = readFavourites();
            deliverStations(AutoBrowseIds.FAVORITES, stations, result);
        });
    }

    /**
     * The stations that the user played.
     */
    private void loadHistory(MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (sendFromCache(AutoBrowseIds.HISTORY, result)) {
            return;
        }

        result.detach();

        networkExecutor.execute(() -> {
            List<DataRadioStation> stations = readHistory();
            deliverStations(AutoBrowseIds.HISTORY, stations, result);
        });
    }

    /**
     * The stations of one folder.
     *
     * <p>An empty folder id means the favourites that are not in a folder.
     * When the local database does not know the folder yet, the favourites
     * of the app are shown, so that the car never shows an empty list where
     * the phone shows stations.</p>
     */
    private void loadFolderStations(@NonNull String baseId,
                                    MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        String folderId = AutoBrowseIds.folderId(baseId);
        if (folderId == null) {
            result.sendResult(new ArrayList<>());
            return;
        }

        String cacheKey = AutoBrowseIds.folder(folderId);
        if (sendFromCache(cacheKey, result)) {
            return;
        }

        result.detach();

        networkExecutor.execute(() -> {
            List<MediaBrowserCompat.MediaItem> items = new ArrayList<>();
            try {
                FolderManager folderManager = new FolderManager(radioDroidApp);

                // The folders inside of this one are nodes of their own. Without
                // them a folder that only holds folders looks empty, and the
                // user can never walk deeper into the tree - the folder
                // "Imported Playlists" was a dead end in the car.
                List<AutoFolderContent.Row> childFolders = new ArrayList<>();
                for (StationFolder folder : folderManager.getChildren(folderId)) {
                    childFolders.add(AutoFolderContent.folderRow(folder.id, folder.name));
                }

                // The stations that are in this folder.
                List<DataRadioStation> stations = new ArrayList<>();
                for (StationEntity entity : folderManager.getStations(
                        folderId.isEmpty() ? null : folderId)) {
                    stations.add(entity.toStation());
                }

                if (stations.isEmpty() && folderId.isEmpty()) {
                    stations.addAll(readFavourites());
                }

                List<AutoFolderContent.Row> stationRows = new ArrayList<>();
                for (DataRadioStation station : stations) {
                    stationRows.add(AutoFolderContent.stationRow(station.StationUuid, station.Name));
                }

                for (AutoFolderContent.Row row : AutoFolderContent.rowsOf(childFolders, stationRows)) {
                    if (row.kind() == AutoFolderContent.Kind.FOLDER) {
                        items.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(
                                row.mediaId(), row.name(), null)));
                    }
                }

                if (!stations.isEmpty()) {
                    registry.putAll(stations);
                    items.addAll(buildStationItems(stations));
                }
            } catch (Exception e) {
                AppLog.e(TAG, "Could not load the stations of the folder: " + e.getMessage());
            }

            cache.put(cacheKey, new BrowseResult(items));
            sendResult(result, items);
        });
    }

    /**
     * The stations of one genre.
     */
    private void loadGenreStations(@NonNull String baseId,
                                   int page,
                                   MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        String genre = AutoBrowseIds.genreName(baseId);
        if (genre == null) {
            result.sendResult(new ArrayList<>());
            return;
        }

        String cacheKey = AutoBrowseIds.page(baseId, page);
        if (sendFromCache(cacheKey, result)) {
            return;
        }

        result.detach();

        networkExecutor.execute(() -> {
            String relativeUri = "json/stations?tag=" + AutoBrowseIds.encode(genre)
                    + "&limit=" + STATION_LIST_SIZE
                    + "&offset=" + (page * STATION_LIST_SIZE)
                    + "&order=clickcount&reverse=true";
            List<DataRadioStation> stations = readRadioBrowserStations(relativeUri);
            deliverPagedStations(cacheKey, baseId, page, stations, result);
        });
    }

    /**
     * The stations with the most clicks of the radio browser.
     */
    private void loadTopStations(@NonNull String baseId,
                                 int page,
                                 MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        String cacheKey = AutoBrowseIds.page(baseId, page);
        if (sendFromCache(cacheKey, result)) {
            return;
        }

        result.detach();

        networkExecutor.execute(() -> {
            String relativeUri = "json/stations?order=clickcount&reverse=true"
                    + "&limit=" + STATION_LIST_SIZE
                    + "&offset=" + (page * STATION_LIST_SIZE);
            List<DataRadioStation> stations = readRadioBrowserStations(relativeUri);
            deliverPagedStations(cacheKey, baseId, page, stations, result);
        });
    }

    /**
     * Sends the stations of a list to the car and remembers them.
     */
    private void deliverStations(@NonNull String cacheKey,
                                 @NonNull List<DataRadioStation> stations,
                                 @NonNull MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (stations.isEmpty()) {
            cache.put(cacheKey, new BrowseResult(new ArrayList<>()));
            sendResult(result, new ArrayList<>());
            return;
        }

        registry.putAll(stations);

        List<MediaBrowserCompat.MediaItem> items = buildStationItems(stations);
        cache.put(cacheKey, new BrowseResult(items));
        sendResult(result, items);
    }

    /**
     * Sends the stations of a page to the car and remembers them.
     *
     * <p>When the page is full, a node with the next page is added, so that
     * the user can walk through a long list. The older versions of the app
     * had the pages in the identifier of a genre, but no node that led to
     * them - the user could never see more than the first fifty
     * stations.</p>
     */
    private void deliverPagedStations(@NonNull String cacheKey,
                                      @NonNull String baseId,
                                      int page,
                                      @NonNull List<DataRadioStation> stations,
                                      @NonNull MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        if (stations.isEmpty()) {
            cache.put(cacheKey, new BrowseResult(new ArrayList<>()));
            sendResult(result, new ArrayList<>());
            return;
        }

        registry.putAll(stations);

        List<MediaBrowserCompat.MediaItem> items = buildStationItems(stations);

        if (stations.size() >= STATION_LIST_SIZE) {
            items.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(
                    AutoBrowseIds.more(AutoBrowseIds.page(baseId, page + 1)),
                    radioDroidApp.getString(R.string.browser_more),
                    null)));
        }

        cache.put(cacheKey, new BrowseResult(items));
        sendResult(result, items);
    }

    /**
     * Builds the items of a list of stations.
     *
     * <p>The items carry the address of the icon of the station and not the
     * icon itself. The car loads the address by itself, so the list is shown
     * right away - and fifty icons would be more than a binder transaction
     * can carry, which made the car fail on the long lists.</p>
     */
    private List<MediaBrowserCompat.MediaItem> buildStationItems(@NonNull List<DataRadioStation> stations) {
        Resources resources = radioDroidApp.getResources();
        List<MediaBrowserCompat.MediaItem> items = new ArrayList<>(stations.size());

        // The station that is playing shows the song that it plays, so that
        // the car shows the same song as the phone.
        String playingStationUuid = "";
        String playingSong = "";
        DataRadioStation currentStation = PlayerServiceUtil.getCurrentStation();
        if (currentStation != null && currentStation.StationUuid != null) {
            playingStationUuid = currentStation.StationUuid;
        }
        StreamLiveInfo liveInfo = PlayerServiceUtil.getMetadataLive();
        if (liveInfo != null && (!liveInfo.getSource().requiresVerificationToPublish()
                || liveInfo.getFreshness() == net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness.VERIFIED)) {
            playingSong = liveInfo.getTrackAndArtist();
        }

        for (DataRadioStation station : stations) {
            String uuid = station.StationUuid;
            if (uuid == null || uuid.isEmpty()) {
                // A station without a uuid cannot be addressed, so the car
                // could not play it again.
                continue;
            }

            String subtitle = buildSubtitle(station);
            if (!playingSong.isEmpty() && playingStationUuid.equals(uuid)) {
                subtitle = playingSong;
            }

            items.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.stationItem(
                    AutoBrowseIds.station(uuid),
                    station.Name,
                    subtitle,
                    buildArtworkUri(resources, station))));
        }

        return items;
    }

    /**
     * The line under the name of a station.
     */
    private static String buildSubtitle(@NonNull DataRadioStation station) {
        StringBuilder subtitle = new StringBuilder();

        if (station.Country != null && !station.Country.isEmpty()) {
            subtitle.append(station.Country);
        }

        String tags = station.TagsAll;
        if (tags != null && !tags.isEmpty()) {
            if (subtitle.length() > 0) {
                subtitle.append(" - ");
            }
            subtitle.append(tags);
        }

        String text = subtitle.toString().trim();
        if (text.length() > MAX_SUBTITLE_LENGTH) {
            text = text.substring(0, MAX_SUBTITLE_LENGTH - 1).trim() + "\u2026";
        }
        return text;
    }

    /**
     * The address of the icon of a station.
     */
    private static Uri buildArtworkUri(@NonNull Resources resources, @NonNull DataRadioStation station) {
        String iconUrl = station.IconUrl;
        if (iconUrl != null && !iconUrl.isEmpty()) {
            if (iconUrl.startsWith("http:")) {
                iconUrl = iconUrl.replace("http:", "https:");
            }
            try {
                return Uri.parse(iconUrl);
            } catch (Exception e) {
                AppLog.w(TAG, "Could not read the address of the icon: " + iconUrl);
            }
        }
        return resourceToUri(resources, R.drawable.ic_photo_24dp);
    }

    /**
     * Builds the items of the genre list.
     */
    private List<MediaBrowserCompat.MediaItem> buildGenreItems(@NonNull List<String> genres) {
        List<MediaBrowserCompat.MediaItem> items = new ArrayList<>(Math.min(genres.size(), GENRE_LIST_SIZE));

        for (String genre : genres) {
            if (items.size() >= GENRE_LIST_SIZE) {
                break;
            }
            items.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(
                    AutoBrowseIds.genre(genre),
                    genre,
                    null)));
        }

        return items;
    }

    /**
     * The nodes of the root of the tree.
     */
    private List<MediaBrowserCompat.MediaItem> createRootItems() {
        Resources resources = radioDroidApp.getResources();
        List<MediaBrowserCompat.MediaItem> items = new ArrayList<>();

        items.add(rootItem(AutoBrowseIds.FAVORITES,
                resources.getString(R.string.nav_item_starred),
                resourceToUri(resources, R.drawable.ic_star_white_24)));

        items.add(rootItem(AutoBrowseIds.FOLDERS,
                resources.getString(R.string.settings_folders),
                resourceToUri(resources, R.drawable.ic_folder_white_24dp)));

        items.add(BrowserItemFactory.toBrowserItem(BrowserItemFactory.importedStationsItem(
                resources.getString(R.string.nav_item_imported),
                resourceToUri(resources, R.drawable.ic_load_playlist_24dp))));

        items.add(rootItem(AutoBrowseIds.RECENT,
                resources.getString(R.string.browser_recently_played),
                resourceToUri(resources, R.drawable.ic_list_24dp)));

        items.add(rootItem(AutoBrowseIds.HISTORY,
                resources.getString(R.string.nav_item_history),
                resourceToUri(resources, R.drawable.ic_restore_white_24)));

        items.add(rootItem(AutoBrowseIds.TOP,
                resources.getString(R.string.action_top_click),
                resourceToUri(resources, R.drawable.ic_trending_up_black_24dp)));

        items.add(rootItem(AutoBrowseIds.GENRES,
                resources.getString(R.string.browser_genres),
                resourceToUri(resources, R.drawable.ic_tune_24dp)));

        return items;
    }

    private static MediaBrowserCompat.MediaItem rootItem(@NonNull String mediaId,
                                                         @NonNull String title,
                                                         @NonNull Uri icon) {
        return BrowserItemFactory.toBrowserItem(BrowserItemFactory.browsableItem(mediaId, title, icon));
    }

    /**
     * The favourites of the user.
     *
     * <p>The list of the preferences holds the favourites that the user has
     * arranged, the database holds a searchable copy of them. Both are read,
     * so that the car shows every favourite and none of them twice.</p>
     */
    @NonNull
    private List<DataRadioStation> readFavourites() {
        List<DataRadioStation> stations = new ArrayList<>();
        Set<String> uuids = new HashSet<>();

        try {
            for (DataRadioStation station : radioDroidApp.getFavouriteManager().getList()) {
                if (station.StationUuid != null && uuids.add(station.StationUuid)) {
                    stations.add(station);
                }
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Could not read the favourites: " + e.getMessage());
        }

        try {
            for (DataRadioStation station : new StationRepository(radioDroidApp).getFavourites()) {
                if (station.StationUuid != null && uuids.add(station.StationUuid)) {
                    stations.add(station);
                }
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Could not read the favourites of the database: " + e.getMessage());
        }

        return stations;
    }

    /**
     * The stations that the user played.
     */
    @NonNull
    private List<DataRadioStation> readHistory() {
        List<DataRadioStation> stations = new ArrayList<>();
        try {
            for (DataRadioStation station : radioDroidApp.getHistoryManager().getList()) {
                stations.add(station);
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Could not read the history: " + e.getMessage());
        }
        return stations;
    }

    /**
     * The stations of the user that match a search term.
     */
    @NonNull
    private List<DataRadioStation> readLocalMatches(@NonNull String term) {
        List<DataRadioStation> stations = new ArrayList<>();
        Set<String> uuids = new HashSet<>();
        String lowerTerm = term.toLowerCase();

        try {
            List<DataRadioStation> found = new StationRepository(radioDroidApp)
                    .search(term, StationSort.NAME, SEARCH_LIST_SIZE);
            for (DataRadioStation station : found) {
                if (station.StationUuid != null && uuids.add(station.StationUuid)) {
                    stations.add(station);
                }
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Could not search the local database: " + e.getMessage());
        }

        // The stations of the preferences are not always in the database, so
        // they are looked at as well.
        for (DataRadioStation station : readFavourites()) {
            if (stations.size() >= SEARCH_LIST_SIZE) {
                break;
            }
            if (station.Name != null && station.Name.toLowerCase().contains(lowerTerm)
                    && station.StationUuid != null && uuids.add(station.StationUuid)) {
                stations.add(station);
            }
        }

        return stations;
    }

    /**
     * The stations of the radio browser that match a search term.
     */
    @NonNull
    private List<DataRadioStation> readRadioBrowserMatches(@NonNull String term) {
        List<DataRadioStation> stations = readRadioBrowserStations(
                "json/stations/search?name=" + AutoBrowseIds.encode(term)
                        + "&limit=" + SEARCH_LIST_SIZE
                        + "&order=clickcount&reverse=true");

        // The radio browser can answer with the same station twice.
        Set<String> uuids = new HashSet<>();
        List<DataRadioStation> unique = new ArrayList<>(stations.size());
        for (DataRadioStation station : stations) {
            if (station.StationUuid == null || uuids.add(station.StationUuid)) {
                unique.add(station);
            }
        }
        return unique;
    }

    /**
     * The genres of the radio browser.
     */
    @NonNull
    private List<String> readRadioBrowserGenres() {
        List<String> genres = new ArrayList<>();

        String json = download("json/tags");
        if (json == null) {
            return genres;
        }

        List<Genre> decoded = Genre.decode(json);
        // The genres with the most stations are the most useful ones.
        Collections.sort(decoded, new Comparator<Genre>() {
            @Override
            public int compare(Genre first, Genre second) {
                return Integer.compare(second.stationCount, first.stationCount);
            }
        });

        for (Genre genre : decoded) {
            genres.add(genre.name);
        }

        return genres;
    }

    /**
     * The genres of the stations of the user.
     *
     * <p>The database keeps the genres of a station as one comma separated
     * list, so the list has to be split before the genres can be asked for
     * one by one.</p>
     */
    @NonNull
    private List<String> readLocalGenres() {
        List<String> genres = new ArrayList<>();
        Set<String> known = new HashSet<>();

        try {
            for (String tagList : new StationRepository(radioDroidApp).getGenres()) {
                if (tagList == null) {
                    continue;
                }
                for (String tag : tagList.split(",")) {
                    String trimmed = tag.trim();
                    if (!trimmed.isEmpty() && known.add(trimmed)) {
                        genres.add(trimmed);
                    }
                }
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Could not read the genres of the database: " + e.getMessage());
        }
        return genres;
    }

    /**
     * Reads a list of stations of the radio browser.
     */
    @NonNull
    private List<DataRadioStation> readRadioBrowserStations(@NonNull String relativeUri) {
        List<DataRadioStation> stations = new ArrayList<>();

        String json = download(relativeUri);
        if (json == null) {
            return stations;
        }

        List<DataRadioStation> decoded = DataRadioStation.DecodeJson(json);
        if (decoded != null) {
            stations.addAll(decoded);
        }
        return stations;
    }

    /**
     * Downloads a feed of the radio browser.
     */
    @Nullable
    private String download(@NonNull String relativeUri) {
        try {
            return Utils.downloadFeedRelative(HttpClient.getInstance(), radioDroidApp,
                    relativeUri, true, null);
        } catch (Exception e) {
            AppLog.e(TAG, "Could not download " + relativeUri + ": " + e.getMessage());
            return null;
        }
    }

    /**
     * Sends the content of a node that was built already.
     *
     * @return true when the node was in the cache and the car was told.
     */
    private boolean sendFromCache(@NonNull String cacheKey,
                                  @NonNull MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result) {
        BrowseResult cached = cache.get(cacheKey);
        if (cached == null || !cached.isFresh()) {
            return false;
        }
        result.sendResult(cached.items);
        return true;
    }

    /**
     * Sends the result of a request to the car.
     */
    private void sendResult(@NonNull MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>> result,
                            @NonNull List<MediaBrowserCompat.MediaItem> items) {
        mainHandler.post(() -> result.sendResult(items));
    }

    /**
     * Tells the car that the content of a node changed.
     */
    private void notifyChanged(@NonNull String parentId) {
        Listener current = listener;
        if (current == null) {
            return;
        }
        mainHandler.post(() -> current.onBrowseChildrenChanged(parentId));
    }

    /**
     * The content of a node that was built already.
     */
    private static class BrowseResult {
        final List<MediaBrowserCompat.MediaItem> items;
        final long createdAt;

        BrowseResult(@NonNull List<MediaBrowserCompat.MediaItem> items) {
            this.items = items;
            this.createdAt = System.currentTimeMillis();
        }

        boolean isFresh() {
            return System.currentTimeMillis() - createdAt < CACHE_TTL_MS;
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
