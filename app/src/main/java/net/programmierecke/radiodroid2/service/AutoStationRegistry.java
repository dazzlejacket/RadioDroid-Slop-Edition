package net.programmierecke.radiodroid2.service;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The stations that the car is looking at.
 *
 * <p>The browse tree hands its stations to the car as a list of items. When
 * the user taps one of them, the car sends the uuid of the station back to
 * the media session, which has to turn it into a station that can be
 * played.</p>
 *
 * <p>The registry keeps the stations that the tree has built, so that the
 * lookup does not need a database query or a network request. The older
 * versions of the app kept only the stations of the list that was built last
 * and threw the rest away - a tap on a station of an older list then did
 * nothing at all. This registry keeps the stations of every list, until the
 * list grows too long.</p>
 *
 * <p>The browser service and the player service run in the same process, so
 * one shared instance is enough. The class has no Android dependency and can
 * be checked in a unit test.</p>
 */
public final class AutoStationRegistry {

    /**
     * The number of stations that are kept. The tree never shows more than a
     * few hundred stations at a time, so this is far more than the car can
     * show.
     */
    static final int MAX_ENTRIES = 512;

    private static final AutoStationRegistry INSTANCE = new AutoStationRegistry();

    public static AutoStationRegistry getInstance() {
        return INSTANCE;
    }

    /**
     * The stations by their uuid. The order of the entries is the order in
     * which they were used, so that the station that is used the least is
     * dropped first.
     */
    private final Map<String, DataRadioStation> stations =
            new LinkedHashMap<String, DataRadioStation>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, DataRadioStation> eldest) {
                    return size() > MAX_ENTRIES;
                }
            };

    private AutoStationRegistry() {
    }

    /**
     * Remembers a station.
     */
    public synchronized void put(@Nullable DataRadioStation station) {
        if (station == null || station.StationUuid == null || station.StationUuid.isEmpty()) {
            return;
        }
        stations.put(station.StationUuid, station);
    }

    /**
     * Remembers a list of stations.
     */
    public synchronized void putAll(@Nullable List<DataRadioStation> list) {
        if (list == null) {
            return;
        }
        for (DataRadioStation station : list) {
            put(station);
        }
    }

    /**
     * The station with that uuid.
     *
     * @return the station, or null when the registry does not know it.
     */
    @Nullable
    public synchronized DataRadioStation get(@Nullable String uuid) {
        if (uuid == null || uuid.isEmpty()) {
            return null;
        }
        return stations.get(uuid);
    }

    /**
     * Whether the registry knows a station with that uuid.
     */
    public synchronized boolean has(@Nullable String uuid) {
        return get(uuid) != null;
    }

    /**
     * The number of stations that the registry holds.
     */
    public synchronized int size() {
        return stations.size();
    }

    /**
     * Forgets every station.
     */
    public synchronized void clear() {
        stations.clear();
    }

    /**
     * Remembers a station under a known uuid.
     *
     * <p>A station that the radio browser does not know has no uuid of its
     * own. Such a station can still be identified by the address of its
     * stream, so that it can be played from the car.</p>
     */
    public synchronized void put(@NonNull String uuid, @NonNull DataRadioStation station) {
        if (uuid.isEmpty()) {
            return;
        }
        stations.put(uuid, station);
    }
}
