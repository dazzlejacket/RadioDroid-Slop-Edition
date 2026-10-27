package net.programmierecke.radiodroid2.station;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Resolves saved identities without treating a private import as a directory entry. */
public final class SavedStationRefresh {
    private SavedStationRefresh() {}

    public static List<String> directoryUuids(List<DataRadioStation> saved) {
        List<String> result = new ArrayList<>();
        for (DataRadioStation station : saved) {
            if (!station.isImported()) result.add(station.StationUuid);
        }
        return result;
    }

    /** A null remote result means unavailable, not deleted. Local rows are authoritative. */
    public static List<DataRadioStation> merge(List<DataRadioStation> saved,
                                               List<DataRadioStation> local,
                                               List<DataRadioStation> remote) {
        Map<String, DataRadioStation> imports = new HashMap<>();
        Map<String, DataRadioStation> directory = new HashMap<>();
        for (DataRadioStation station : local) {
            if (station.isImported()) imports.put(station.StationUuid, station);
        }
        if (remote != null) {
            for (DataRadioStation station : remote) directory.put(station.StationUuid, station);
        }
        List<DataRadioStation> result = new ArrayList<>();
        for (DataRadioStation previous : saved) {
            DataRadioStation station = imports.get(previous.StationUuid);
            if (station != null || previous.isImported()) {
                if (station == null) station = previous;
                station.setImported(true);
                station.DeletedOnServer = false;
            } else {
                station = directory.get(previous.StationUuid);
                if (station == null) {
                    station = previous;
                    if (remote != null) station.DeletedOnServer = true;
                }
            }
            station.queue = previous.queue;
            result.add(station);
        }
        return result;
    }
}
