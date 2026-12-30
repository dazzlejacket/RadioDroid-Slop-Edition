package net.programmierecke.radiodroid2.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.database.station.StationEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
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
        @NonNull
        public final List<String> artworkUrls;

        Summary(int stationCount, @NonNull List<String> artworkUrls) {
            this.stationCount = stationCount;
            this.artworkUrls = artworkUrls;
            this.artworkUrl = artworkUrls.isEmpty() ? null : artworkUrls.get(0);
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
        Set<String> artworkSet = new LinkedHashSet<>();
        int count = 0;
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
                if (station.iconUrl != null && !station.iconUrl.isEmpty()) {
                    artworkSet.add(station.iconUrl);
                }
            }
        }
        List<String> artwork = new ArrayList<>();
        for (String url : artworkSet) {
            if (artwork.size() == 4) {
                break;
            }
            artwork.add(url);
        }
        return new Summary(count, artwork);
    }
}
