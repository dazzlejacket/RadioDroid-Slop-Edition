package net.programmierecke.radiodroid2.database.station;

import android.content.Context;
import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.sqlite.db.SupportSQLiteDatabase;

import net.programmierecke.radiodroid2.database.RadioDroidDatabase;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * The local station database.
 *
 * <p>The repository is the only place that knows how the stations are stored
 * and how the full text index is kept in sync. The favourites of the user
 * stay in the preferences of the app - the database holds a searchable copy
 * of them, so that a change of the database can never lose a favourite that
 * the preferences still hold.</p>
 */
public class StationRepository {

    private static final String TAG = "StationRepository";

    private final RadioDroidDatabase database;
    private final Executor executor;

    public StationRepository(@NonNull Context context) {
        this(RadioDroidDatabase.getDatabase(context.getApplicationContext()));
    }

    public StationRepository(@NonNull RadioDroidDatabase database) {
        this.database = database;
        this.executor = database.getQueryExecutor();
    }

    /** The number of stations in the local database. */
    public int count() {
        return database.stationDao().count();
    }

    /**
     * The stations that match a filter, in the given order.
     */
    @NonNull
    public List<DataRadioStation> list(@NonNull StationFilter filter, @NonNull StationSort sort, int limit) {
        String sql = StationQueryBuilder.buildQuery(filter, sort, limit);
        List<Object> args = StationQueryBuilder.buildArguments(filter);
        return toStations(database.stationDao().search(new BindArgumentQuery(sql, args.toArray())));
    }

    /**
     * The full text search over the local database.
     *
     * @return the matching stations, or an empty list when the term is empty.
     */
    @NonNull
    public List<DataRadioStation> search(@Nullable String searchTerm, @NonNull StationSort sort, int limit) {
        String match = StationQueryBuilder.buildMatchExpression(searchTerm);
        if (match == null) {
            return new ArrayList<>();
        }
        String sql = StationQueryBuilder.buildSearchQuery(sort, limit);
        return toStations(database.stationDao().search(new BindArgumentQuery(sql, new Object[]{match})));
    }

    /**
     * The search over the imported stations of the local database.
     *
     * <p>The stations that the user brought into the app with a playlist live
     * in the local database only. A search that only asks the radio browser
     * would never find them, so they are searched for here. The field that is
     * looked at is the same one that the radio browser looks at, so that both
     * kinds of stations are found by the same word.</p>
     *
     * @return the matching stations, or an empty list when the term is empty.
     */
    @NonNull
    public List<DataRadioStation> searchImported(@Nullable String searchTerm,
                                                 @NonNull ImportedSearchField field, int limit) {
        String pattern = StationQueryBuilder.buildImportedPattern(field, searchTerm);
        if (pattern.isEmpty()) {
            return new ArrayList<>();
        }
        String sql = StationQueryBuilder.buildImportedQuery(field, limit);
        return toStations(database.stationDao().search(new BindArgumentQuery(sql, new Object[]{pattern})));
    }

    /** The stations that were played the last time. */
    @NonNull
    public List<DataRadioStation> getRecentlyPlayed(int limit) {
        return toStations(database.stationDao().getRecentlyPlayed(limit));
    }

    /** The stations with the most clicks. */
    @NonNull
    public List<DataRadioStation> getMostPopular(int limit) {
        return toStations(database.stationDao().getMostPopular(limit));
    }

    /** The favourites of the user, in the order of their folders. */
    @NonNull
    public List<DataRadioStation> getFavourites() {
        return toStations(database.stationDao().getFavourites());
    }

    /** The stations of one folder. */
    @NonNull
    public List<DataRadioStation> getFavouritesInFolder(@Nullable String folderId) {
        return toStations(database.stationDao().getFavouritesInFolder(folderId));
    }

    /** The genres that the local database knows. */
    @NonNull
    public List<String> getGenres() {
        return database.stationDao().getDistinctTags();
    }

    /** The countries that the local database knows. */
    @NonNull
    public List<String> getCountries() {
        return database.stationDao().getDistinctCountries();
    }

    /** The languages that the local database knows. */
    @NonNull
    public List<String> getLanguages() {
        return database.stationDao().getDistinctLanguages();
    }

    /** The codecs that the local database knows. */
    @NonNull
    public List<String> getCodecs() {
        return database.stationDao().getDistinctCodecs();
    }

    /**
     * Puts a station into the local database.
     *
     * @return the id of the row.
     */
    public long upsert(@NonNull StationEntity station) {
        long id = database.stationDao().insert(station);
        station.id = id;
        updateSearchIndex(station);
        return id;
    }

    /**
     * Puts a list of stations into the local database.
     *
     * @return the number of stations that were written.
     */
    public int upsertAll(@NonNull List<StationEntity> stations) {
        if (stations.isEmpty()) {
            return 0;
        }
        database.stationDao().insertAll(stations);
        rebuildSearchIndex();
        return stations.size();
    }

    /**
     * Puts an imported station into the local database.
     *
     * <p>A station that is already in the database is never replaced, so that
     * it keeps its folder, its order, the time it was added and its
     * history.</p>
     *
     * @return the id of the new row, or -1 when the station was already
     *         there.
     */
    public long insertImported(@NonNull StationEntity station) {
        long id = database.stationDao().insertIfAbsent(station);
        if (id > 0) {
            station.id = id;
            updateSearchIndex(station);
        }
        return id;
    }

    /**
     * Puts a station of the user into the local database.
     *
     * <p>A station that the user added by hand is a favourite of the user. It
     * is not an imported station: it came from no playlist and from no
     * account, so it has no place in the tree of the imported playlists.</p>
     *
     * <p>A station that is already in the database is never replaced, so that
     * it keeps its folder, its order, the time it was added and its history.
     * Only the flag of the favourite is set, so that the search and the list
     * of the car find the station.</p>
     *
     * <p>The station is looked for by its identity and by its stream. A
     * station that came from a playlist has another identity than a station
     * that the user added by hand, but it is the same station, and the app
     * holds one station and not two.</p>
     *
     * @return true when the station is in the database now.
     */
    public boolean insertManual(@NonNull StationEntity station) {
        StationEntity existing = database.stationDao().findByUuid(station.stationUuid);
        if (existing == null) {
            existing = database.stationDao().findByNormalizedUrl(
                    DataRadioStation.normalizeStreamUrl(station.streamUrl));
        }
        if (existing != null) {
            database.stationDao().setFavourite(existing.stationUuid);
            updateSearchIndexByUuid(existing.stationUuid);
            return true;
        }
        long id = database.stationDao().insertIfAbsent(station);
        if (id > 0) {
            station.id = id;
            updateSearchIndex(station);
            return true;
        }
        return false;
    }

    /**
     * Marks a station that is already in the database as an imported one.
     *
     * <p>A station that the database already knew was never written with the
     * imported flag, so it would stay invisible in the list of the imported
     * stations and in the search. This method sets the flag without touching
     * any other column of the station.</p>
     *
     * @return true when the flag was set.
     */
    public boolean markImported(@NonNull String uuid) {
        if (uuid == null || uuid.isEmpty()) {
            return false;
        }
        return database.stationDao().markImported(uuid) > 0;
    }

    /**
     * Changes the data of a station that is already in the local database.
     *
     * <p>Only the data that a playlist can bring is written. The favourite
     * flag, the folder, the order and the history of the station stay as they
     * are.</p>
     *
     * <p>A word that the playlist does not have is not written over the word
     * that the database holds. A playlist that knows nothing about the logo,
     * the country, the language, the genres or the codec of a station must
     * not wipe out the words that the radio browser gave - the station would
     * lose its picture and its description at every import.</p>
     *
     * @return true when the station was changed.
     */
    public boolean updateImported(@NonNull StationEntity station) {
        StationEntity current = database.stationDao().findByUuid(station.stationUuid);

        String name = station.name;
        String iconUrl = station.iconUrl;
        String country = station.country;
        String countryCode = station.countryCode;
        String state = station.state;
        String tags = station.tags;
        String language = station.language;
        String codec = station.codec;
        String group = station.group;
        int bitrate = station.bitrate;

        if (current != null) {
            name = keepWhenEmpty(name, current.name);
            iconUrl = keepWhenEmpty(iconUrl, current.iconUrl);
            country = keepWhenEmpty(country, current.country);
            countryCode = keepWhenEmpty(countryCode, current.countryCode);
            state = keepWhenEmpty(state, current.state);
            tags = keepWhenEmpty(tags, current.tags);
            language = keepWhenEmpty(language, current.language);
            codec = keepWhenEmpty(codec, current.codec);
            group = keepWhenEmpty(group, current.group);
            if (bitrate <= 0) {
                bitrate = current.bitrate;
            }
        }

        int changed = database.stationDao().updateImportedContent(
                station.stationUuid,
                name,
                station.streamUrl,
                station.homePageUrl,
                iconUrl,
                country,
                countryCode,
                state,
                tags,
                language,
                codec,
                bitrate,
                station.working,
                station.hls,
                station.latitude,
                station.longitude,
                station.hasGeoInfo,
                group,
                station.xmPlaylistChannelId,
                station.xtreamStreamId,
                station.xmPlaylistChannelNumber);
        if (changed == 0) {
            return false;
        }
        updateSearchIndexByUuid(station.stationUuid);
        return true;
    }

    /**
     * The word that stays in the database when the playlist brings none.
     *
     * <p>The rule is plain and without Android, so that it can be checked in
     * a unit test.</p>
     *
     * @param incoming the word of the playlist.
     * @param current  the word of the database.
     * @return the word that is written.
     */
    @NonNull
    public static String keepWhenEmpty(@Nullable String incoming, @Nullable String current) {
        if (incoming != null && !incoming.trim().isEmpty()) {
            return incoming;
        }
        return current == null ? "" : current;
    }

    /** The station with that uuid, or {@code null} when there is none. */
    @Nullable
    public StationEntity findByUuid(@NonNull String uuid) {
        return database.stationDao().findByUuid(uuid);
    }

    /**
     * The station with that address, or {@code null} when there is none.
     *
     * <p>The spaces and the case of the address do not matter.</p>
     */
    @Nullable
    public StationEntity findByNormalizedUrl(@NonNull String streamUrl) {
        return database.stationDao().findByNormalizedUrl(streamUrl);
    }

    /**
     * The number of stations of a folder.
     */
    @Nullable
    public StationEntity findXtreamIdentity(@NonNull String baseUrl, @NonNull String streamId) {
        String provider = net.programmierecke.radiodroid2.importing.XtreamIdentity.provider(baseUrl);
        if (provider.isEmpty() || streamId.isEmpty()) return null;
        StationEntity match = null;
        for (StationEntity row : database.stationDao().findByXtreamStreamId(streamId)) {
            if (provider.equals(net.programmierecke.radiodroid2.importing.XtreamIdentity.provider(row.streamUrl))) {
                if (match != null) return null;
                match = row;
            }
        }
        return match;
    }

    public int countInFolder(@NonNull String folderId) {
        return database.stationDao().countStationsInFolder(folderId);
    }

    /**
     * Marks a station as a favourite of the user.
     *
     * @return true when the station was known.
     */
    public boolean markFavourite(@NonNull String stationUuid, long addedAt) {
        int changed = database.stationDao().markFavourite(stationUuid, addedAt);
        if (changed == 0) {
            return false;
        }
        updateSearchIndexByUuid(stationUuid);
        return true;
    }

    /** Removes the favourite flag of a station. */
    public boolean clearFavourite(@NonNull String stationUuid) {
        int changed = database.stationDao().clearFavourite(stationUuid);
        if (changed == 0) {
            return false;
        }
        updateSearchIndexByUuid(stationUuid);
        return true;
    }

    /**
     * Brings the copy of the favourites in the database in step with the list
     * of the preferences.
     *
     * <p>The favourites of the user live in the preferences. The database only
     * holds a copy of them, so that the search for the favourites and the list
     * of the Android Auto can find them. Without this copy being in step, a
     * station that the user has removed would still be found by the search for
     * the favourites and would still be shown in the car.</p>
     *
     * <p>The full text index does not hold the favourite flag, so the index
     * does not have to be rebuilt.</p>
     *
     * @param favouriteUuids the uuids of the favourites of the user.
     */
    public void syncFavouriteFlags(@NonNull List<String> favouriteUuids) {
        database.stationDao().clearAllFavourites();
        for (String uuid : favouriteUuids) {
            if (uuid != null && !uuid.isEmpty()) {
                database.stationDao().setFavourite(uuid);
            }
        }
    }

    /** Makes favorites saved from discovery available to the folder views. */
    public void ensureFavoriteRows(@NonNull List<DataRadioStation> favorites) {
        database.runInTransaction(() -> {
            for (DataRadioStation station : favorites) {
                String uuid = station.StationUuid;
                if (uuid == null || uuid.isEmpty()) {
                    continue;
                }
                StationEntity existing = database.stationDao().findByUuid(uuid);
                if (existing == null) {
                    StationEntity added = StationEntity.from(station);
                    added.favourite = true;
                    database.stationDao().insert(added);
                    updateSearchIndexByUuid(uuid);
                } else if (!existing.favourite) {
                    database.stationDao().setFavourite(uuid);
                }
            }
        });
    }

    /** Moves a station into a folder. */
    public boolean moveToFolder(@NonNull String stationUuid, @Nullable String folderId, int sortOrder) {
        int changed = database.stationDao().moveToFolder(stationUuid, folderId, sortOrder);
        if (changed == 0) {
            return false;
        }
        updateSearchIndexByUuid(stationUuid);
        return true;
    }

    /** Records that a station was played. */
    public void markPlayed(@NonNull String stationUuid, long timestamp) {
        database.stationDao().setLastPlayedAt(stationUuid, timestamp);
    }

    /**
     * Writes the identity of the channel of a station into the database.
     *
     * <p>The identity is the stable number of the channel and the number of the
     * channel. It is written so that the channel is found by the stable number
     * the next time the station plays, and not by the name of the station,
     * which the service may change.</p>
     *
     * <p>Only the two fields of the channel are written. The favourite flag, the
     * folder and the history of the station stay as they are.</p>
     *
     * @param stationUuid the station that plays the channel.
     * @param channelId the stable number of the channel.
     * @param channelNumber the number of the channel.
     * @return true when the station was found and was written.
     */
    public boolean storeChannelIdentity(@NonNull String stationUuid, @NonNull String channelId,
                                        @NonNull String channelNumber) {
        if (stationUuid.isEmpty() || channelId.isEmpty()) {
            return false;
        }
        return database.stationDao().updateChannelIdentity(stationUuid, channelId, channelNumber) > 0;
    }

    /**
     * Copies the favourites of the user into the local database.
     *
     * <p>The favourites stay in the preferences - this method only adds a
     * searchable copy of them. A station that is already in the database
     * keeps its folder, so running this again never loses an arrangement
     * that the user has already made.</p>
     *
     * @return the number of favourites that are in the database now.
     */
    public int migrateFavourites(@NonNull List<DataRadioStation> favourites) {
        int migrated = 0;
        for (DataRadioStation station : favourites) {
            if (station.StationUuid == null || station.StationUuid.isEmpty()) {
                continue;
            }
            StationEntity existing = database.stationDao().findByUuid(station.StationUuid);
            if (existing != null && (existing.toStation().isImported() || station.isImported())) {
                // Preferences are a saved snapshot; never overwrite newer imported content.
                database.stationDao().setFavourite(existing.stationUuid);
                database.stationDao().markImported(existing.stationUuid);
                migrated++;
                continue;
            }
            StationEntity entity = StationEntity.from(station);
            entity.favourite = true;
            if (existing != null) {
                // Public-directory Favorites retain their original metadata refresh behavior.
                entity.id = existing.id;
                entity.folderId = existing.folderId;
                entity.sortOrder = existing.sortOrder;
                entity.addedAt = existing.addedAt != 0 ? existing.addedAt : entity.addedAt;
                entity.lastPlayedAt = existing.lastPlayedAt;
            }
            database.stationDao().insert(entity);
            migrated++;
        }
        rebuildSearchIndex();
        return migrated;
    }

    /**
     * Rebuilds the full text index from the station table.
     *
     * <p>The index is a plain FTS4 table that Room does not know about, so
     * it is filled by hand. Rebuilding it is cheap enough to be done after
     * every import.</p>
     */
    public void rebuildSearchIndex() {
        try {
            SupportSQLiteDatabase db = database.getOpenHelper().getWritableDatabase();
            db.execSQL(StationFts.DELETE_ALL);
            db.execSQL(StationFts.INSERT_ALL);
        } catch (Exception e) {
            AppLog.w(TAG, "Could not rebuild the search index: " + e);
        }
    }

    /** Updates the full text index of a single station. */
    private void updateSearchIndex(@NonNull StationEntity station) {
        try {
            SupportSQLiteDatabase db = database.getOpenHelper().getWritableDatabase();
            db.execSQL(StationFts.DELETE_ONE, new Object[]{station.id});
            db.execSQL(StationFts.INSERT_ONE, new Object[]{station.id});
        } catch (Exception e) {
            AppLog.w(TAG, "Could not update the search index: " + e);
        }
    }

    /** Updates the full text index of a station that is known by its uuid. */
    private void updateSearchIndexByUuid(@NonNull String stationUuid) {
        StationEntity station = database.stationDao().findByUuid(stationUuid);
        if (station != null) {
            updateSearchIndex(station);
        }
    }

    @NonNull
    private static List<DataRadioStation> toStations(@NonNull List<StationEntity> entities) {
        List<DataRadioStation> stations = new ArrayList<>(entities.size());
        for (StationEntity entity : entities) {
            stations.add(entity.toStation());
        }
        return stations;
    }

    /** The executor that the database queries run on. */
    @NonNull
    public Executor getExecutor() {
        return executor;
    }
}
