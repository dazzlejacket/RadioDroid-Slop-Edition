/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.webdav;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the extended M3U flavour that RadioDroid writes for its favourites.
 *
 * <p>The format is the one the app already exports, so the file stays usable
 * with any other M3U player:</p>
 *
 * <pre>
 * #EXTM3U
 * #RADIOBROWSERUUID:&lt;uuid&gt;
 * #EXTINF:-1,&lt;name&gt;
 * &lt;stream url&gt;
 * </pre>
 *
 * <p>The parser is deliberately free of Android and of network access: it
 * only reads what is in the file. The caller can then refresh the stations
 * from the radio browser, and falls back to the entries of the file when the
 * server cannot be reached.</p>
 */
public final class M3uBackupParser {

    /** The marker that carries the radio browser uuid of a station. */
    public static final String UUID_PREFIX = "#RADIOBROWSERUUID:";

    private M3uBackupParser() {
    }

    /**
     * Parses the stations of an extended M3U document.
     *
     * @return the parsed stations, in the order of the file. Never {@code null}.
     */
    @NonNull
    public static List<DataRadioStation> parse(@NonNull Reader reader) throws IOException {
        List<DataRadioStation> stations = new ArrayList<>();

        String pendingUuid = null;
        String pendingName = null;

        BufferedReader reader2 = new BufferedReader(reader);
        String line;
        while ((line = reader2.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            if (trimmed.startsWith(UUID_PREFIX)) {
                pendingUuid = trimmed.substring(UUID_PREFIX.length()).trim();
                continue;
            }

            if (trimmed.startsWith("#EXTINF:")) {
                int comma = trimmed.indexOf(',');
                pendingName = comma >= 0 ? trimmed.substring(comma + 1).trim() : trimmed;
                continue;
            }

            if (trimmed.startsWith("#")) {
                // Any other directive - for example "#EXTM3U" - is ignored.
                continue;
            }

            // A plain line is the stream URL and ends the entry.
            DataRadioStation station = new DataRadioStation();
            station.StationUuid = pendingUuid == null ? "" : pendingUuid;
            station.Name = pendingName == null ? trimmed : pendingName;
            station.StreamUrl = trimmed;
            station.StationId = "";
            stations.add(station);

            pendingUuid = null;
            pendingName = null;
        }
        return stations;
    }

    /**
     * Parses the stations of an extended M3U document held in memory.
     */
    @NonNull
    public static List<DataRadioStation> parse(@NonNull byte[] content) throws IOException {
        return parse(new java.io.InputStreamReader(
                new java.io.ByteArrayInputStream(content), java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * The uuid of a station, or an empty string when it has none.
     */
    @NonNull
    public static String uuidOf(@Nullable DataRadioStation station) {
        if (station == null || station.StationUuid == null) {
            return "";
        }
        return station.StationUuid.trim();
    }
}
