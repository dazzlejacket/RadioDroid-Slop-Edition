package net.programmierecke.radiodroid2.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.database.station.StationEntity;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The artwork and the station count of a folder tile. A nested folder speaks
 * for its whole branch: a parent that directly holds no station still shows
 * the stations of its children.
 */
public final class FolderTilePlanner {

    public static final class Summary {
        public final int stationCount;
        @Nullable
        public final String artworkUrl;

        Summary(int stationCount, @Nullable String artworkUrl) {
            this.stationCount = stationCount;
            this.artworkUrl = artworkUrl;
        }
    }

    private FolderTilePlanner() {
    }

    /** Counts the stations of a folder branch once and chooses its first artwork. */
    @NonNull
    public static Summary summarize(@NonNull String folderId,
                                    @NonNull List<FolderTreeBuilder.FolderItem> folders,
                                    @NonNull Map<String, List<StationEntity>> stationsByFolder) {
        Set<String> branch = FolderTreeBuilder.branchIds(folders, folderId);
        Set<String> countedStations = new HashSet<>();
        int count = 0;
        String artwork = null;
        for (FolderTreeBuilder.FolderItem folder : folders) {
            if (!branch.contains(folder.id)) {
                continue;
            }
            List<StationEntity> stations = stationsByFolder.get(folder.id);
            if (stations == null) {
                continue;
            }
            for (StationEntity station : stations) {
                String key = station.stationUuid == null || station.stationUuid.isEmpty()
                        ? "row-" + station.id : station.stationUuid;
                if (!countedStations.add(key)) {
                    continue;
                }
                count++;
                if (artwork == null && station.iconUrl != null && !station.iconUrl.isEmpty()) {
                    artwork = station.iconUrl;
                }
            }
        }
        return new Summary(count, artwork);
    }
}
