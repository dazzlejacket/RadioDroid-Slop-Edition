package net.programmierecke.radiodroid2.importing;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.add.PrivateAddress;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import okhttp3.OkHttpClient;

/**
 * Asks the radio browser about the stations of a playlist.
 *
 * <p>The class knows the addresses of the radio browser and the way its
 * answers are read. The rules of the enrichment itself are in
 * {@link RadioBrowserEnricher}, so that they can be checked without the
 * network.</p>
 *
 * <p>The answers are kept in the app for the time of the import, so that a
 * station that is asked for twice does not go to the network twice.</p>
 */
public class RadioBrowserLookup implements RadioBrowserEnricher.Lookup {

    /** The number of stations that are asked for at one search by name. */
    private static final int NAME_SEARCH_LIMIT = 5;

    private final Context context;
    private final OkHttpClient httpClient;

    /** The stations that were already looked for, by their address. */
    private final Map<String, RadioBrowserEnricher.Entry> byUrl =
            new HashMap<>();

    /** The stations that were already looked for, by their name. */
    private final Map<String, RadioBrowserEnricher.Entry> byName =
            new HashMap<>();

    public RadioBrowserLookup(@NonNull Context context, @NonNull OkHttpClient httpClient) {
        this.context = context;
        this.httpClient = httpClient;
    }

    @Nullable
    @Override
    public RadioBrowserEnricher.Entry findByUrl(@NonNull String streamUrl) {
        if (streamUrl == null || streamUrl.trim().isEmpty()) {
            return null;
        }
        String key = streamUrl.trim().toLowerCase(Locale.US);
        if (byUrl.containsKey(key)) {
            return byUrl.get(key);
        }
        if (!mayBeSent(streamUrl)) {
            // The radio browser is a service of other people. An address that
            // names a host of the network of the user or that carries the
            // name of an account or a token is not told to it.
            byUrl.put(key, null);
            return null;
        }

        Map<String, String> params = new HashMap<>();
        params.put("url", streamUrl.trim());
        params.put("hidebroken", "true");

        RadioBrowserEnricher.Entry entry = pick(ask("json/stations/byurl", params), streamUrl, true);
        byUrl.put(key, entry);
        return entry;
    }

    /**
     * Whether the address may be told to the radio browser.
     *
     * <p>The radio browser is a service of other people. Only an address that
     * is a plain place of the internet is told to it: an address of a host of
     * the network of the user is not, and neither is an address that carries
     * the name of an account or a token.</p>
     *
     * @param streamUrl the address of the station.
     * @return true when the address may be told to the radio browser.
     */
    private static boolean mayBeSent(@NonNull String streamUrl) {
        if (PrivateAddress.isPrivate(PrivateAddress.hostOf(streamUrl))) {
            return false;
        }
        if (PrivateAddress.hasAccount(streamUrl)) {
            return false;
        }
        return !PrivateAddress.hasQuery(streamUrl);
    }

    @Nullable
    @Override
    public RadioBrowserEnricher.Entry findByName(@NonNull String name, @NonNull String country) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        String key = name.trim().toLowerCase(Locale.US) + "|" + (country == null ? "" : country.trim());
        if (byName.containsKey(key)) {
            return byName.get(key);
        }

        Map<String, String> params = new HashMap<>();
        params.put("name", name.trim());
        if (country != null && !country.trim().isEmpty()) {
            params.put("country", country.trim());
        }
        params.put("limit", String.valueOf(NAME_SEARCH_LIMIT));
        params.put("order", "clickcount");
        params.put("reverse", "true");
        params.put("hidebroken", "true");

        RadioBrowserEnricher.Entry entry = pick(ask("json/stations/search", params), name, false);
        byName.put(key, entry);
        return entry;
    }

    /**
     * Asks the radio browser and reads the answer.
     *
     * @param endpoint the part of the address of the radio browser.
     * @param params   the parameters of the question.
     * @return the stations of the answer, or null when the radio browser did
     *         not answer.
     */
    @Nullable
    private List<DataRadioStation> ask(@NonNull String endpoint, @NonNull Map<String, String> params) {
        String result = Utils.downloadFeedRelative(httpClient, context, endpoint, true, params);
        if (result == null || result.trim().isEmpty()) {
            return null;
        }
        return DataRadioStation.DecodeJson(result);
    }

    /**
     * The station of the answer that fits the station of the playlist best.
     *
     * <p>A search by address answers with the stations that play the address.
     * A search by name answers with the stations that have words of the name
     * in common, and the first of them is not always the one that is meant.
     * The station whose name is the same is therefore preferred.</p>
     *
     * @param stations  the stations of the answer.
     * @param wanted    the address or the name of the station of the playlist.
     * @param byAddress true when the answer came from a search by address.
     * @return the station that fits, or null when none fits.
     */
    @Nullable
    private static RadioBrowserEnricher.Entry pick(@Nullable List<DataRadioStation> stations,
                                                    @NonNull String wanted, boolean byAddress) {
        if (stations == null || stations.isEmpty()) {
            return null;
        }
        String needle = wanted.trim().toLowerCase(Locale.US);

        DataRadioStation best = null;
        for (DataRadioStation station : stations) {
            if (station == null || !station.hasValidUuid()) {
                continue;
            }
            if (!byAddress && station.Name != null
                    && station.Name.trim().toLowerCase(Locale.US).equals(needle)) {
                // The name is the same, so this is the station that is meant.
                best = station;
                break;
            }
            if (best == null || (best.Working && !station.Working)) {
                // A station that works is better than one that does not.
                best = station;
            }
        }
        if (best == null) {
            return null;
        }
        return new RadioBrowserEnricher.Entry(best.StationUuid, best.Name, best.StreamUrl,
                best.IconUrl, best.Country, best.Language, best.TagsAll, best.Bitrate,
                best.Codec, best.Hls);
    }
}
