package net.programmierecke.radiodroid2.station.curated;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.utils.AppPreferences;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Seeds the bundled curated stations (Melodía Stereo, Radio Paradise mixes, SomaFM)
 * into the local Room database once per catalog version.
 *
 * <p>Existing stations, user favourites, folders and play history are never modified
 * or overwritten. Seeded stations are marked {@code imported = true} so they appear
 * immediately in global Search, Imported Stations, and Android Auto.</p>
 */
public final class CuratedStationsSeeder {

    private static final String TAG = "CuratedStationsSeeder";
    private static final String ASSET_NAME = "curated_stations.json";
    private static final String PREF_SEEDED_VERSION = "curated_stations_seeded_version";

    private CuratedStationsSeeder() {
    }

    /** Seeds curated stations asynchronously on the database executor if needed. */
    public static void seedAsync(@NonNull Context context) {
        final Context appContext = context.getApplicationContext();
        final StationRepository repository;
        try {
            repository = new StationRepository(appContext);
        } catch (Exception e) {
            AppLog.w(TAG, "Curated station seeding skipped (database unavailable): " + e.getMessage());
            return;
        }
        repository.getExecutor().execute(() -> seedBlocking(appContext, repository));
    }

    private static void seedBlocking(@NonNull Context appContext, @NonNull StationRepository repository) {
        try {
            String json = readAsset(appContext);
            CuratedStationsCatalog catalog = CuratedStationsCatalog.parse(json);
            SharedPreferences prefs = AppPreferences.of(appContext);
            int seededVersion = prefs.getInt(PREF_SEEDED_VERSION, 0);
            if (seededVersion >= catalog.version) {
                return;
            }
            int added = 0;
            long now = System.currentTimeMillis();
            for (DataRadioStation station : catalog.stations) {
                if (repository.findByUuid(station.StationUuid) != null) {
                    continue;
                }
                String normalized = DataRadioStation.normalizeStreamUrl(station.StreamUrl);
                if (!normalized.isEmpty() && repository.findByNormalizedUrl(normalized) != null) {
                    continue;
                }
                StationEntity entity = StationEntity.from(station);
                entity.imported = true;
                entity.favourite = false;
                entity.addedAt = now;
                if (repository.insertImported(entity) > 0) {
                    added++;
                }
            }
            prefs.edit().putInt(PREF_SEEDED_VERSION, catalog.version).apply();
            AppLog.i(TAG, "Seeded curated stations v" + catalog.version + ": added=" + added
                    + " total=" + catalog.stations.size());
        } catch (Exception e) {
            AppLog.w(TAG, "Curated station seeding failed: " + e.getMessage());
        }
    }

    @NonNull
    private static String readAsset(@NonNull Context context) throws Exception {
        try (InputStream in = context.getAssets().open(ASSET_NAME)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
