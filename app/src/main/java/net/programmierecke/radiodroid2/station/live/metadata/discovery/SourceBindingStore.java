package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import okhttp3.HttpUrl;

/**
 * The places that were proven to belong to a station, kept on the device.
 *
 * <p>The store is a file of the preferences of the app, and not a table of
 * the database of the stations, because a place that names the songs of a
 * station is not part of the station itself: it may be gone tomorrow, and it
 * may come back. The file holds only places that were proven, so that the
 * search does not have to walk the site of the station again and again.</p>
 *
 * <p>The user is never overruled. A place that the user gave with their own
 * hands is always used first, and the file never replaces it.</p>
 */
public final class SourceBindingStore {

    /** The name of the file of the preferences. */
    private static final String FILE = "metadata_source_bindings";

    /** The name of the key of the address of the stream. */
    private static final String KEY_STREAM = "s";

    /** The name of the key of the address of the place. */
    private static final String KEY_ENDPOINT = "e";

    /** The name of the key of the kind of the place. */
    private static final String KEY_KIND = "k";

    /** The name of the key of the kind of the place in the order of the strength. */
    private static final String KEY_TIER = "t";

    /** The name of the key of the proof. */
    private static final String KEY_PROOF = "p";

    /** The name of the key of the moment of the proof. */
    private static final String KEY_VERIFIED = "v";

    /** How many places are kept at most. */
    private static final int MAX_ENTRIES = 64;

    private final SharedPreferences preferences;

    /**
     * The store of the places that were proven.
     *
     * @param context the context of the app
     */
    public SourceBindingStore(@NonNull Context context) {
        preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /**
     * The place that was proven for the stream.
     *
     * @param stream the address of the stream of the station
     * @param now    the moment of the search
     * @return the place, or null when there is none or it is too old.
     */
    @Nullable
    public SourceBinding find(@NonNull HttpUrl stream, long now) {
        String key = stream.toString().toLowerCase(Locale.ROOT);
        Map<String, ?> all = preferences.getAll();
        Map.Entry<String, ?> entry = null;
        for (Map.Entry<String, ?> candidate : all.entrySet()) {
            if (key.equals(candidate.getKey()) && candidate.getValue() instanceof String) {
                entry = candidate;
                break;
            }
        }
        if (entry == null) {
            return null;
        }
        SourceBinding binding = read((String) entry.getValue());
        return (binding != null && binding.isFresh(now)) ? binding : null;
    }

    /**
     * Keeps a place that was proven.
     *
     * @param binding the place
     */
    public void save(@NonNull SourceBinding binding) {
        SharedPreferences.Editor editor = preferences.edit();
        editor.putString(binding.getKey(), write(binding));
        if (preferences.getAll().size() >= MAX_ENTRIES) {
            String oldest = null;
            long oldestAt = Long.MAX_VALUE;
            for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
                if (!(entry.getValue() instanceof String)) {
                    continue;
                }
                SourceBinding known = read((String) entry.getValue());
                if (known != null && known.verifiedAt < oldestAt) {
                    oldestAt = known.verifiedAt;
                    oldest = entry.getKey();
                }
            }
            if (oldest != null) {
                editor.remove(oldest);
            }
        }
        editor.apply();
    }

    /**
     * Forgets the place of a stream.
     *
     * @param stream the address of the stream of the station
     */
    public void remove(@NonNull HttpUrl stream) {
        preferences.edit().remove(stream.toString().toLowerCase(Locale.ROOT)).apply();
    }

    /**
     * The places that are kept, for the log and for the tests.
     *
     * @return the places.
     */
    @NonNull
    public List<SourceBinding> all() {
        List<SourceBinding> bindings = new ArrayList<>();
        for (Object value : preferences.getAll().values()) {
            if (value instanceof String) {
                SourceBinding binding = read((String) value);
                if (binding != null) {
                    bindings.add(binding);
                }
            }
        }
        return bindings;
    }

    /**
     * Writes a place in one line.
     */
    private static String write(SourceBinding binding) {
        return binding.streamUrl + "\n" + binding.endpointUrl + "\n" + binding.kind + "\n"
                + binding.tier.name() + "\n" + binding.proof.name() + "\n" + binding.verifiedAt;
    }

    /**
     * Reads a place from one line.
     */
    @Nullable
    private static SourceBinding read(String text) {
        String[] parts = text.split("\n", -1);
        if (parts.length < 6) {
            return null;
        }
        try {
            return new SourceBinding(parts[0], parts[1], parts[2], MetadataSourceTier.valueOf(parts[3]),
                    MetadataIdentityProof.valueOf(parts[4]), Long.parseLong(parts[5]));
        } catch (IllegalArgumentException broken) {
            return null;
        }
    }
}
