package net.programmierecke.radiodroid2.service;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;

/**
 * Finds the station that the user tapped in the car.
 *
 * <p>The station is looked for in three places, and the first one that knows
 * it wins:</p>
 *
 * <ol>
 *   <li>the memory of the browse tree - the station was on the screen, so it
 *       is already there and no request is needed at all,</li>
 *   <li>the local database - the station is a favourite, an import or a
 *       station that was played before,</li>
 *   <li>the radio browser - the station was only seen in a list of the radio
 *       browser, so it has to be asked for.</li>
 * </ol>
 *
 * <p>The radio browser is only asked when the station is nowhere else, so a
 * tap in the car works without a network whenever it can.</p>
 */
public final class AutoStationResolver {

    private static final String TAG = "AutoStationResolver";

    private AutoStationResolver() {
    }

    /**
     * The station with that uuid.
     *
     * @return the station, or null when it cannot be found.
     */
    @Nullable
    public static DataRadioStation resolve(@NonNull Context context, @NonNull String uuid) {
        if (uuid.isEmpty()) {
            return null;
        }

        DataRadioStation station = AutoStationRegistry.getInstance().get(uuid);
        if (station != null) {
            return station;
        }

        station = fromDatabase(context, uuid);
        if (station != null) {
            AutoStationRegistry.getInstance().put(station);
            return station;
        }

        return fromRadioBrowser(context, uuid);
    }

    /**
     * The station with that uuid, out of the local database.
     */
    @Nullable
    private static DataRadioStation fromDatabase(@NonNull Context context, @NonNull String uuid) {
        try {
            StationEntity entity = new StationRepository(context).findByUuid(uuid);
            if (entity == null) {
                return null;
            }
            return entity.toStation();
        } catch (Exception e) {
            AppLog.e(TAG, "Could not look the station up in the database: " + e.getMessage());
            return null;
        }
    }

    /**
     * The station with that uuid, out of the radio browser.
     */
    @Nullable
    private static DataRadioStation fromRadioBrowser(@NonNull Context context, @NonNull String uuid) {
        try {
            RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
            DataRadioStation station = Utils.getStationByUuid(app.getHttpClient(), app, uuid);
            if (station != null) {
                AutoStationRegistry.getInstance().put(station);
            }
            return station;
        } catch (Exception e) {
            AppLog.e(TAG, "Could not look the station up in the radio browser: " + e.getMessage());
            return null;
        }
    }
}
