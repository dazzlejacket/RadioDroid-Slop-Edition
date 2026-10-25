package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Reads the fields of the station that the SiriusXM import puts there.
 *
 * <p>The station carries the stable number of the channel of the service and
 * the number of the channel, so the channel can be found without its name.
 * Both fields are read by their name and not by the class of the station, so
 * the class of the station does not have to know about the SiriusXM
 * integration and this class keeps working when one of the fields is not
 * there.</p>
 */
final class XmPlaylistStationFields {

    private static final String TAG = "XmPlaylistStationFields";

    /** The name of the field with the stable number of the channel. */
    static final String CHANNEL_ID = "XmPlaylistChannelId";

    /** The name of the field with the number of the channel. */
    static final String CHANNEL_NUMBER = "XmPlaylistChannelNumber";

    /** The fields of the station that this class reads. */
    private static final Map<String, Field> FIELDS = new HashMap<>();

    /** The fields that the station does not have. */
    private static final Set<String> MISSING = new HashSet<>();

    static {
        for (String name : new String[]{CHANNEL_ID, CHANNEL_NUMBER}) {
            try {
                FIELDS.put(name, DataRadioStation.class.getField(name));
            } catch (NoSuchFieldException | SecurityException e) {
                // The station does not have the field, so it carries no value.
            }
        }
    }

    private XmPlaylistStationFields() {
    }

    /**
     * The stable number of the channel that the station carries.
     *
     * @param station the station that plays right now.
     * @return the number, or an empty string when the station carries none.
     */
    @NonNull
    static String channelIdOf(@Nullable DataRadioStation station) {
        return read(station, CHANNEL_ID);
    }

    /**
     * The number of the channel that the station carries.
     *
     * @param station the station that plays right now.
     * @return the number, or an empty string when the station carries none.
     */
    @NonNull
    static String channelNumberOf(@Nullable DataRadioStation station) {
        return read(station, CHANNEL_NUMBER);
    }

    /**
     * Reads one of the fields of the station.
     */
    @NonNull
    private static String read(@Nullable DataRadioStation station, @NonNull String name) {
        if (station == null) {
            return "";
        }

        Field field = FIELDS.get(name);
        if (field == null) {
            reportMissing(name);
            return "";
        }

        try {
            Object value = field.get(station);
            if (value instanceof String) {
                return ((String) value).trim();
            }
            return "";
        } catch (IllegalAccessException | RuntimeException e) {
            AppLog.w(TAG, "the field '" + name + "' could not be read: " + e.getMessage());
            return "";
        }
    }

    /**
     * Writes a note into the log, when the station does not have the field.
     *
     * <p>The note is written only once, so the log does not fill up with
     * the same line.</p>
     */
    private static synchronized void reportMissing(@NonNull String name) {
        if (MISSING.add(name)) {
            AppLog.w(TAG, "the station has no field '" + name
                    + "', so the channel has to be found by its name or its number");
        }
    }
}
