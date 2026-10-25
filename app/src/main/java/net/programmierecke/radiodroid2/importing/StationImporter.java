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

import java.util.List;

/**
 * Brings the stations of a playlist into the local database.
 *
 * <p>The stations of a playlist go into the folder of their source, which
 * lives under the folder of the imported playlists. The stations are not
 * favourites of the user - the favourites of the user are never touched by an
 * import.</p>
 *
 * <p>A station that the database already knows is changed in place, so that
 * it keeps its folder, its order, the time it was added and its history. A
 * station that raises an error does not stop the import, it is counted and
 * the next station is tried.</p>
 */
public class StationImporter {

    private static final String TAG = "StationImporter";

    private final StationRepository repository;
    private final FolderManager folderManager;

    public StationImporter(@NonNull Context context) {
        this.repository = new StationRepository(context);
        this.folderManager = new FolderManager(context);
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
        ImportSummary.Builder summary = new ImportSummary.Builder();
        summary.parsed(parsed).selected(stations.size())
                .operationId(ImportSummary.newOperationId());

        String folderId = null;
        int sortOrder = 0;
        try {
            folderId = makeFolders(source);
        } catch (Exception e) {
            AppLog.e(TAG, "The folders of the import could not be made: " + e);
        }
        if (folderId != null) {
            sortOrder = repository.countInFolder(folderId);
        }

        for (ImportStation station : stations) {
            try {
                station.ensureUuid();

                StationEntity existing = findExisting(station);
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
                        entity.folderId = folderId;
                        entity.sortOrder = sortOrder;
                        entity.addedAt = System.currentTimeMillis();
                        if (repository.insertImported(entity) > 0) {
                            sortOrder++;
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
            } catch (Exception e) {
                // One station that fails does not stop the whole import.
                AppLog.e(TAG, "The station '" + station.getDisplayName()
                        + "' could not be imported: " + e);
                summary.failed();
            }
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
        return repository.findByNormalizedUrl(ImportDecision.normalize(station.streamUrl));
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
                entity.hls, entity.xmPlaylistChannelId, entity.xtreamStreamId, entity.xmPlaylistChannelNumber);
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
        dataStation.Group = station.group == null ? "" : station.group;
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
