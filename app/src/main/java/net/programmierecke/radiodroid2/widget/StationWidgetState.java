package net.programmierecke.radiodroid2.widget;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

/**
 * A snapshot of the live player state.
 *
 * <p>{@code PlayerService} publishes the state of the running player into the default
 * shared preferences. The home screen widget only reads that snapshot, it never talks
 * to the player service directly.</p>
 *
 * <p>When a key is missing (app version without the widget state) the snapshot falls
 * back to "no station selected".</p>
 */
public class StationWidgetState {

    /** Name of the station that plays right now, empty when nothing plays. */
    public static final String PREF_STATION_NAME = "widget_current_station_name";

    /** Uuid of the station that plays right now, empty when nothing plays. */
    public static final String PREF_STATION_UUID = "widget_current_station_uuid";

    /** True while the player is playing. */
    public static final String PREF_IS_PLAYING = "widget_is_playing";

    /** True when a station is selected at all. */
    public static final String PREF_HAS_STATION = "widget_has_station";

    private final String stationName;
    private final String stationUuid;
    private final boolean playing;
    private final boolean hasStation;

    public StationWidgetState(@NonNull String stationName, @NonNull String stationUuid,
                               boolean playing, boolean hasStation) {
        this.stationName = stationName;
        this.stationUuid = stationUuid;
        this.playing = playing;
        this.hasStation = hasStation;
    }

    /**
     * Reads the current player state from the default shared preferences.
     *
     * @param context any context, the application context is used internally.
     * @return the state, never null. A broken preference file results in an empty state.
     */
    @NonNull
    public static StationWidgetState read(@NonNull Context context) {
        try {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(
                    context.getApplicationContext());

            String name = prefs.getString(PREF_STATION_NAME, "");
            String uuid = prefs.getString(PREF_STATION_UUID, "");
            if (name == null) {
                name = "";
            }
            if (uuid == null) {
                uuid = "";
            }
            name = name.trim();
            uuid = uuid.trim();

            // A missing key means an older app version without the widget state.
            boolean hasStation = prefs.contains(PREF_HAS_STATION)
                    ? prefs.getBoolean(PREF_HAS_STATION, false)
                    : !name.isEmpty();
            boolean playing = prefs.getBoolean(PREF_IS_PLAYING, false);

            return new StationWidgetState(name, uuid, playing, hasStation);
        } catch (Exception e) {
            // The widget must never crash because of a broken preference file.
            return new StationWidgetState("", "", false, false);
        }
    }

    /** The name of the station that plays right now, empty when nothing plays. */
    @NonNull
    public String getStationName() {
        return stationName;
    }

    /** The uuid of the station that plays right now, empty when nothing plays. */
    @NonNull
    public String getStationUuid() {
        return stationUuid;
    }

    /** True while the player is playing. */
    public boolean isPlaying() {
        return playing;
    }

    /** True when a station is selected at all. */
    public boolean hasStation() {
        return hasStation;
    }

    /** True when a station name is known and can be shown to the user. */
    public boolean hasStationName() {
        return hasStation && !stationName.isEmpty();
    }
}
