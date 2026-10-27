package net.programmierecke.radiodroid2.station;

import android.content.Context;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import java.util.ArrayList;
import java.util.List;
import okhttp3.OkHttpClient;

/** Background I/O for the shared Favorites/History resolution policy. */
public final class SavedStationLoader {
    private SavedStationLoader() {}

    public static List<DataRadioStation> load(Context context, OkHttpClient client,
                                               List<DataRadioStation> saved, boolean refreshRemote) {
        StationRepository repository = new StationRepository(context);
        List<DataRadioStation> local = new ArrayList<>();
        for (DataRadioStation station : saved) {
            StationEntity row = repository.findByUuid(station.StationUuid);
            if (row != null && row.toStation().isImported()) local.add(row.toStation());
        }
        List<DataRadioStation> resolved = SavedStationRefresh.merge(saved, local, null);
        List<String> uuids = SavedStationRefresh.directoryUuids(resolved);
        List<DataRadioStation> remote = refreshRemote && !uuids.isEmpty()
                ? Utils.getStationsByUuid(client, context, uuids) : null;
        return SavedStationRefresh.merge(resolved, local, remote);
    }
}
