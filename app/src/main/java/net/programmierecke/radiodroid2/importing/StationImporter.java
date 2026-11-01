package net.programmierecke.radiodroid2.importing;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.database.station.FolderManager;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Brings the stations of a playlist into the local database.
 *
 * <p>The stations of a playlist go into the folder of their source, which
 * lives under the folder of the imported playlists. A station that has a category
 * goes into the folder of that category, so that the tree of the folders shows an
 * the categories of the playlist. The stations are not favourites of the user - the favourites of the user are never touched by an import.</p>
 *
 * <p>A station that the database already knows is changed in place, so that
 * it keeps its folder, its order, the time it was added and its history. A
 * station that raises an error does not stop the import, it is counted and
 * the next station is tried.</p>
 *
 * <p>The user can stop an import that runs. The import stops at the border of
 * a station, so that no write is cut in half, and the stations that were
 * written before stay in the database.</p>
 */
public class StationImporter {

    private static final String TAG = "StationImporter";

    private final StationRepository repository;
    private final FolderManager folderManager;

    /**
     * True when the user wants the import to stop.
     *
     * <p>The flag is read by the thread that writes the stations and written
     * by the thread of the screen, so it has to be volatile.</p>
     */
    private volatile boolean cancelled;

    public StationImporter(@NonNull Context context) {
        this(new StationRepository(context), new FolderManager(context));
    }

    StationImporter(@NonNull StationRepository repository, @NonNull FolderManager folderManager) {
        this.repository = repository;
        this.folderManager = folderManager;
    }

    /**
     * Stops the import that runs at the moment.
     *
     * <p>The import stops before the next station is written. The stations
     * that were written before stay in the database, so that the work that
     * was done is not lost.</p>
     */
    public void cancel() {
        cancelled = true;
    }

    /** Whether the import was stopped by the user. */
    public boolean isCancelled() {
        return cancelled;
    }

    /**
     * Writes the stations of a playlist into the local database.
     *
     * @param stations the stations that the user picked.
     * @param source   the source the stations came from.
     * @param parsed   the number of stations that the source gave.
     * @return what the import did.
     */
    @NonNull
    public ImportSummary importStations(@NonNull List<ImportStation> stations,
                                        @NonNull ImportSource source, int parsed) {
        return importStations(stations, source, parsed, null);
    }

    /**
     * Writes the stations of a playlist into the local database.
     *
     * <p>The listener is told about every station that the import has
     * finished with, so that the screen can show how far the import has
     * come.</p>
     *
     * @param stations the stations that the user picked.
     * @param source   the source the stations came from.
     * @param parsed   the number of stations that the source gave.
     * @param listener the one that wants to know how far the import has come,
     *                 may be null.
     * @return what the import did.
     */
    @NonNull
    public ImportSummary importStations(@NonNull List<ImportStation> stations,
                                        @NonNull ImportSource source, int parsed,
                                        @Nullable ImportProgress.Listener listener) {
        ImportSummary.Builder summary = new ImportSummary.Builder();
        summary.parsed(parsed).selected(stations.size())
                .operationId(ImportSummary.newOperationId());

        ImportProgress progress = new ImportProgress(stations.size(), listener);

        String folderId = null;
        // The order of the stations is counted for every folder on its own,
        // because every category has its own folder.
        Map<String, Integer> sortOrders = new HashMap<>();
        try {
            folderId = makeFolders(source);
        } catch (Exception e) {
            AppLog.e(TAG, "The folders of the import could not be made: " + e);
        }

        for (ImportStation station : stations) {
            // The import stops at the border of a station, so that no write
            // is cut in half. The stations that were written before stay in
            // the database.
            if (cancelled) {
                summary.cancelled();
                break;
            }
            try {
                station.ensureUuid();

                String stationFolderId = folderOfStation(folderId, station);

                StationEntity existing = findExisting(station);
                if (existing != null) {
                    station.preserveMissingChannelIdentity(existing.xmPlaylistChannelId, existing.xmPlaylistChannelNumber);
                }
                ImportDecision decision = ImportDecision.decide(station, toExisting(existing));

                switch (decision.outcome) {
                    case SKIPPED:
                        summary.skipped();
                        break;
                    case NEW: {
                        StationEntity entity = toEntity(station);
                        // An imported station is not a favourite of the user.
                        entity.favourite = false;
                        entity.imported = true;
                        entity.folderId = stationFolderId;
                        entity.sortOrder = nextSortOrder(sortOrders, stationFolderId);
                        entity.addedAt = System.currentTimeMillis();
                        if (repository.insertImported(entity) > 0) {
                            summary.added();
                        } else {
                            summary.existing();
                        }
                        break;
                    }
                    case UPDATED: {
                        StationEntity entity = toEntity(station);
                        // The station keeps the uuid that it already had.
                        entity.stationUuid = existing.stationUuid;
                        if (repository.updateImported(entity)) {
                            // The station follows its category, when the
                            // playlist moved it into another one. A station
                            // that the user moved into a folder of their own
                            // stays where it is.
                            if (needsMove(existing.folderId, stationFolderId, folderId)) {
                                repository.moveToFolder(entity.stationUuid, stationFolderId,
                                        nextSortOrder(sortOrders, stationFolderId));
                            }
                            summary.updated();
                        } else {
                            summary.existing();
                        }
                        break;
                    }
                    case UNCHANGED:
                    default:
                        summary.existing();
                        break;
                }

                // A station that the import has stored belongs to the
                // import, even when the database knew it already - the user
                // may have had it as a favourite, or a playlist may have been
                // imported before. Such a station was never written with the
                // imported flag, so without this it would stay invisible in
                // the list of the imported stations and in the search.
                if (decision.outcome.isStored()) {
                    repository.markImported(uuidOf(station, existing));
                }
            } catch (Exception e) {
                // One station that fails does not stop the whole import.
                // The reason of the error is kept, so that the user can see
                // why the station was left out. The message of the error can
                // carry a secret, so it goes through the redactor first.
                AppLog.e(TAG, "The station '" + station.getDisplayName()
                        + "' could not be imported: " + e);
                summary.failed(station.getDisplayName(), ImportFailureReason.of(e));
            }
            progress.stationDone();
        }

        return summary.build();
    }

    /**
     * Makes the folder of the source and the folder that holds it.
     *
     * @param source the source the stations came from.
     * @return the id of the folder of the source.
     */
    @NonNull
    private String makeFolders(@NonNull ImportSource source) {
        folderManager.ensureFolder(ImportSource.ROOT_FOLDER_ID, ImportSource.ROOT_FOLDER_NAME, null);
        StationFolder folder = folderManager.ensureFolder(
                source.getFolderId(), source.getName(), ImportSource.ROOT_FOLDER_ID);
        return folder.id;
    }

    /**
     * The folder a station belongs in.
     *
     * <p>A station that has a category goes into the folder of that
     * category, which lives under the folder of the source. A station
     * without a category goes into the folder of the source itself.</p>
     *
     * @param sourceFolderId the id of the folder of the source.
     * @param station        the station of the playlist.
     * @return the id of the folder of the station.
     */
    @Nullable
    private String folderOfStation(@Nullable String sourceFolderId, @NonNull ImportStation station) {
        if (sourceFolderId == null) {
            return null;
        }
        String category = ImportCategories.categoryName(station.group);
        if (category.isEmpty()) {
            return sourceFolderId;
        }
        try {
            StationFolder folder = folderManager.ensureFolder(
                    ImportCategories.categoryFolderId(sourceFolderId, category), category, sourceFolderId);
            return folder.id;
        } catch (Exception e) {
            AppLog.e(TAG, "The folder of the category '" + category
                    + "' could not be made: " + e);
            return sourceFolderId;
        }
    }

    /**
     * The order that the next station of a folder gets.
     *
     * <p>The order is counted for every folder on its own, so that the
     * stations of a category are numbered on their own.</p>
     */
    private int nextSortOrder(@NonNull Map<String, Integer> sortOrders, @Nullable String folderId) {
        if (folderId == null) {
            return 0;
        }
        Integer order = sortOrders.get(folderId);
        if (order == null) {
            order = repository.countInFolder(folderId);
        }
        sortOrders.put(folderId, order + 1);
        return order;
    }

    /**
     * Whether a station has to be moved into the folder of its category.
     *
     * <p>Only a station that the import put into one of its own folders is
     * moved. A station that the user moved into a folder of their own stays
     * where the user put it.</p>
     */
    private static boolean needsMove(@Nullable String existingFolderId, @Nullable String newFolderId,
                                     @Nullable String sourceFolderId) {
        if (sourceFolderId == null || newFolderId == null || existingFolderId == null) {
            return false;
        }
        if (existingFolderId.equals(newFolderId)) {
            return false;
        }
        return ImportCategories.isFolderOfSource(existingFolderId, sourceFolderId);
    }

    /**
     * The uuid under which the station is known in the local database.
     *
     * <p>A station that the database knew already keeps the uuid that it
     * had there. A station that was looked up by its address may carry a
     * different uuid than the one that the playlist gives it, and the one of
     * the database is the one that the row has.</p>
     *
     * @param station  the station of the playlist.
     * @param existing the station that the database already knows, or
     *                 {@code null} when the database does not know it.
     * @return the uuid of the row in the database.
     */
    @NonNull
    private static String uuidOf(@NonNull ImportStation station, @Nullable StationEntity existing) {
        if (existing != null && existing.stationUuid != null && !existing.stationUuid.isEmpty()) {
            return existing.stationUuid;
        }
        return station.stationUuid;
    }

    /**
     * The station that the database already knows.
     *
     * <p>The station is looked up by its uuid. A station that was imported
     * before its uuid was built from its address is looked up by its
     * address, so that it is not imported twice.</p>
     */
    @Nullable
    private StationEntity findExisting(@NonNull ImportStation station) {
        StationEntity existing = repository.findByUuid(station.stationUuid);
        if (existing != null) {
            return existing;
        }
        existing = repository.findByNormalizedUrl(ImportDecision.normalize(station.streamUrl));
        if (existing != null) return existing;
        return repository.findXtreamIdentity(station.xtreamBaseUrl, station.xtreamStreamId);
    }

    /**
     * The data of a station that the database knows, in the form that the
     * decision wants it.
     */
    @Nullable
    private static ImportDecision.Existing toExisting(@Nullable StationEntity entity) {
        if (entity == null) {
            return null;
        }
        return new ImportDecision.Existing(entity.name, entity.streamUrl, entity.iconUrl,
                entity.group, entity.tags, entity.language, entity.codec, entity.bitrate,
                entity.hls, entity.xmPlaylistChannelId, entity.xtreamStreamId, entity.xmPlaylistChannelNumber,
                entity.country);
    }

    /**
     * Turns an imported station into a station of the app.
     */
    @NonNull
    private static StationEntity toEntity(@NonNull ImportStation station) {
        DataRadioStation dataStation = new DataRadioStation();
        dataStation.Name = station.getDisplayName();
        dataStation.StationUuid = station.stationUuid;
        dataStation.StreamUrl = station.streamUrl;
        dataStation.HomePageUrl = "";
        dataStation.IconUrl = station.logoUrl == null ? "" : station.logoUrl;
        dataStation.Country = station.country == null ? "" : station.country;
        dataStation.CountryCode = "";
        dataStation.State = "";
        dataStation.TagsAll = station.tags == null ? "" : station.tags;
        dataStation.Language = station.language == null ? "" : station.language;
        dataStation.Group = ImportCategories.categoryName(station.group);
        dataStation.XmPlaylistChannelId = station.xmPlaylistChannelId == null ? "" : station.xmPlaylistChannelId;
        dataStation.XmPlaylistChannelNumber = station.xmPlaylistChannelNumber == null ? "" : station.xmPlaylistChannelNumber;
        dataStation.XtreamStreamId = station.xtreamStreamId == null ? "" : station.xtreamStreamId;
        dataStation.ClickCount = 0;
        dataStation.ClickTrend = 0;
        dataStation.Votes = 0;
        dataStation.RefreshRetryCount = 0;
        dataStation.Bitrate = station.bitrate;
        dataStation.Codec = station.codec == null ? "" : station.codec;
        dataStation.Working = true;
        dataStation.Hls = station.hls;
        dataStation.StationId = station.channelId == null ? "" : station.channelId;
        // The station was not taken from the radio browser, so the radio
        // browser must not be asked for its address.
        dataStation.setImported(true);
        return StationEntity.from(dataStation);
    }
}
