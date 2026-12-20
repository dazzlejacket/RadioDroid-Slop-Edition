package net.programmierecke.radiodroid2.backup.portable;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Merges the station lists of a backup into the lists of the device.
 *
 * <p>A restore never creates a second copy of a station. A station is the
 * same station when its stable uuid matches or when it plays the same stream;
 * both are checked, because a manually added station and an imported station
 * can have different uuids for the same stream.</p>
 */
public final class PortableBackupMerger {

    /** The result of a merge of station lists. */
    public static final class StationMerge {
        public final List<DataRadioStation> stations;
        public final int added;
        public final int skipped;

        private StationMerge(List<DataRadioStation> stations, int added, int skipped) {
            this.stations = stations;
            this.added = added;
            this.skipped = skipped;
        }
    }

    private PortableBackupMerger() {
    }

    /**
     * Appends the stations of the backup that the device does not have.
     *
     * <p>The order of the device is kept. On an empty device the order of the
     * backup is therefore reproduced exactly; on a device that already has
     * stations, new stations are appended in the order of the backup.</p>
     */
    @NonNull
    public static StationMerge mergeStations(@NonNull List<DataRadioStation> existing,
                                             @NonNull List<DataRadioStation> incoming) {
        List<DataRadioStation> merged = new ArrayList<>(existing);
        Set<String> uuids = new HashSet<>();
        Set<String> streams = new HashSet<>();
        for (DataRadioStation station : existing) {
            addKeys(station, uuids, streams);
        }
        int added = 0;
        int skipped = 0;
        for (DataRadioStation station : incoming) {
            String uuid = uuidKey(station);
            String stream = streamKey(station);
            if ((!uuid.isEmpty() && uuids.contains(uuid))
                    || (!stream.isEmpty() && streams.contains(stream))) {
                skipped++;
                continue;
            }
            merged.add(station);
            addKeys(station, uuids, streams);
            added++;
        }
        return new StationMerge(merged, added, skipped);
    }

    private static void addKeys(DataRadioStation station, Set<String> uuids, Set<String> streams) {
        String uuid = uuidKey(station);
        String stream = streamKey(station);
        if (!uuid.isEmpty()) {
            uuids.add(uuid);
        }
        if (!stream.isEmpty()) {
            streams.add(stream);
        }
    }

    @NonNull
    private static String uuidKey(DataRadioStation station) {
        if (station == null || station.StationUuid == null) {
            return "";
        }
        return station.StationUuid.trim().toLowerCase(Locale.US);
    }

    @NonNull
    private static String streamKey(DataRadioStation station) {
        if (station == null) {
            return "";
        }
        return DataRadioStation.normalizeStreamUrl(station.StreamUrl);
    }
}
