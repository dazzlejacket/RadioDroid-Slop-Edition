package net.programmierecke.radiodroid2.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Puts the stations of the radio browser together with the stations that the
 * user brought into the app with a playlist.
 *
 * <p>The radio browser does not know the stations of a playlist. A search that
 * only asks the radio browser therefore never finds them, even though they sit
 * in the local database. This class merges the two lists into one.</p>
 *
 * <p>The class is pure: it neither touches Android nor the database. The
 * order of the radio browser is kept and the imported stations are added after
 * it, so that the stations that the whole world listens to stay at the top.
 * A station that is in both lists is shown only once - the radio browser
 * knows more about it - but it keeps the channel of the playlist, so that the
 * lookup of the song of a SiriusXM channel still works.</p>
 */
public final class ImportedStationMerge {

    private ImportedStationMerge() {
    }

    /**
     * Merges the stations of the radio browser with the imported stations.
     *
     * @param remote   the stations that the radio browser knows.
     * @param imported the stations that the user imported, may be empty.
     * @return the merged list; the list of the radio browser is not changed.
     */
    @NonNull
    public static List<DataRadioStation> merge(@Nullable List<DataRadioStation> remote,
                                               @Nullable List<DataRadioStation> imported) {
        List<DataRadioStation> merged = new ArrayList<>();
        if (remote != null) {
            merged.addAll(remote);
        }
        if (imported == null || imported.isEmpty()) {
            return merged;
        }

        Map<String, DataRadioStation> known = new HashMap<>();
        for (DataRadioStation station : merged) {
            for (String key : keysOf(station)) {
                known.put(key, station);
            }
        }

        for (DataRadioStation station : imported) {
            if (station == null) {
                continue;
            }
            Set<String> keys = keysOf(station);
            DataRadioStation twin = null;
            for (String key : keys) {
                DataRadioStation found = known.get(key);
                if (found != null) {
                    twin = found;
                    break;
                }
            }
            if (twin != null) {
                // The station is known to the radio browser as well. It is
                // shown only once, but it keeps the channel of the playlist.
                keepPlaylistData(twin, station);
                continue;
            }
            merged.add(station);
            for (String key : keys) {
                known.put(key, station);
            }
        }
        return merged;
    }

    /**
     * The keys under which a station is known.
     *
     * <p>A station is known by its uuid and by the address of its stream. The
     * two lists of a merge can use different keys for the same station, so
     * both of them are needed to recognise it.</p>
     */
    @NonNull
    private static Set<String> keysOf(@Nullable DataRadioStation station) {
        Set<String> keys = new HashSet<>();
        if (station == null) {
            return keys;
        }
        if (station.StationUuid != null && !station.StationUuid.trim().isEmpty()) {
            keys.add("uuid:" + station.StationUuid.trim().toLowerCase(Locale.US));
        }
        if (station.StreamUrl != null && !station.StreamUrl.trim().isEmpty()) {
            keys.add("url:" + station.StreamUrl.trim().toLowerCase(Locale.US));
        }
        return keys;
    }

    /**
     * Gives the station of the radio browser the channel of the playlist.
     *
     * <p>The radio browser does not know the channel of a SiriusXM station,
     * so without this the lookup of the song of that channel would not work
     * for a station that the radio browser knows as well.</p>
     */
    private static void keepPlaylistData(@NonNull DataRadioStation target,
                                         @NonNull DataRadioStation source) {
        if (isEmpty(target.XmPlaylistChannelId) && !isEmpty(source.XmPlaylistChannelId)) {
            target.XmPlaylistChannelId = source.XmPlaylistChannelId;
        }
        if (isEmpty(target.XmPlaylistChannelNumber) && !isEmpty(source.XmPlaylistChannelNumber)) {
            target.XmPlaylistChannelNumber = source.XmPlaylistChannelNumber;
        }
        if (isEmpty(target.XtreamStreamId) && !isEmpty(source.XtreamStreamId)) {
            target.XtreamStreamId = source.XtreamStreamId;
        }
    }

    /** Whether a text is not there at all. */
    private static boolean isEmpty(@Nullable String text) {
        return text == null || text.trim().isEmpty();
    }
}
