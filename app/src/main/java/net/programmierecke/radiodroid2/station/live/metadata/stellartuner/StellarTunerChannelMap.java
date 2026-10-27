package net.programmierecke.radiodroid2.station.live.metadata.stellartuner;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The map from the identity of a channel to the key that the service uses.
 *
 * <p>The service writes two numbers for every channel: the stable number of
 * the channel, which is the same value that the xmplaylist service uses, and
 * the key under which the channel is found in the answer about the tracks. The
 * map turns the identity that the app already keeps at a station into that
 * key, so a station needs no new field and no new rule in the import.</p>
 *
 * <p>The number of the channel is a way out, when the stable number is not
 * known. It is only used when it belongs to exactly one channel, because a
 * number that several channels carry says nothing.</p>
 *
 * <p>The class is plain Java, so the rules can be checked in a unit test.</p>
 */
public final class StellarTunerChannelMap {

    /** The separator between the parts of a line of the saved text. */
    private static final String SEPARATOR = ";";

    /** The key of the channel, by the stable number of the channel. */
    @NonNull
    private final Map<String, String> idByGuid;

    /** The number of the channel, by the stable number of the channel. */
    @NonNull
    private final Map<String, String> numberByGuid;

    /** The key of the channel, by the number of the channel. */
    @NonNull
    private final Map<String, String> idByNumber;

    private StellarTunerChannelMap(@NonNull Map<String, String> idByGuid,
                                   @NonNull Map<String, String> numberByGuid,
                                   @NonNull Map<String, String> idByNumber) {
        this.idByGuid = idByGuid;
        this.numberByGuid = numberByGuid;
        this.idByNumber = idByNumber;
    }

    /**
     * The map of a list of channels.
     *
     * @param channels the channels of the service.
     * @return the map of those channels.
     */
    @NonNull
    public static StellarTunerChannelMap of(@Nullable List<StellarTunerChannel> channels) {
        Map<String, String> idByGuid = new HashMap<>();
        Map<String, String> numberByGuid = new HashMap<>();
        Map<String, String> idByNumber = new HashMap<>();
        Set<String> ambiguousNumbers = new HashSet<>();

        if (channels != null) {
            for (StellarTunerChannel channel : channels) {
                if (!channel.guid.isEmpty() && !channel.id.isEmpty()) {
                    idByGuid.put(channel.guid, channel.id);
                    if (!channel.number.isEmpty()) {
                        numberByGuid.put(channel.guid, channel.number);
                    }
                }
                if (channel.number.isEmpty() || channel.id.isEmpty()) {
                    continue;
                }
                String known = idByNumber.put(channel.number, channel.id);
                if (known != null && !known.equals(channel.id)) {
                    // The number belongs to more than one channel, so it says
                    // nothing and must not be used.
                    ambiguousNumbers.add(channel.number);
                }
            }
        }

        for (String ambiguous : ambiguousNumbers) {
            idByNumber.remove(ambiguous);
        }
        return new StellarTunerChannelMap(idByGuid, numberByGuid, idByNumber);
    }

    /**
     * The key of the channel with that stable number.
     *
     * @param guid the stable number of the channel, may be null.
     * @return the key of the channel, or null when the channel is not known.
     */
    @Nullable
    public String idForGuid(@Nullable String guid) {
        if (guid == null || guid.isEmpty()) {
            return null;
        }
        return idByGuid.get(guid);
    }

    /**
     * The key of the channel with that number.
     *
     * <p>The number is only used when it belongs to one channel.</p>
     *
     * @param number the number of the channel, may be null.
     * @return the key of the channel, or null when the channel is not known.
     */
    @Nullable
    public String idForNumber(@Nullable String number) {
        if (number == null || number.isEmpty()) {
            return null;
        }
        return idByNumber.get(number);
    }

    /**
     * The key of the channel of a station.
     *
     * <p>The stable number of the channel is asked first, because it does not
     * change. The number of the channel is the way out.</p>
     *
     * @param guid the stable number of the channel, may be null.
     * @param number the number of the channel, may be null.
     * @return the key of the channel, or null when the channel is not known.
     */
    @Nullable
    public String idForChannel(@Nullable String guid, @Nullable String number) {
        String id = idForGuid(guid);
        if (id != null) {
            return id;
        }
        return idForNumber(number);
    }

    /**
     * How many channels the map knows.
     *
     * @return the number of the channels.
     */
    public int size() {
        return idByGuid.size();
    }

    /**
     * Whether the map knows no channel at all.
     *
     * @return true when the map is empty.
     */
    public boolean isEmpty() {
        return idByGuid.isEmpty();
    }

    /**
     * The map as a text that can be saved and read again.
     *
     * <p>The text is small, because it holds only the numbers of the channels
     * and not the whole answer of the service.</p>
     *
     * @return the text of the map.
     */
    @NonNull
    public String toText() {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> entry : idByGuid.entrySet()) {
            text.append(entry.getKey()).append(SEPARATOR).append(entry.getValue());
            String number = numberByGuid.get(entry.getKey());
            if (number != null && !number.isEmpty()) {
                text.append(SEPARATOR).append(number);
            }
            text.append('\n');
        }
        return text.toString();
    }

    /**
     * The map that a saved text stands for.
     *
     * @param text the text of a saved map, may be null.
     * @return the map, empty when the text could not be read.
     */
    @NonNull
    public static StellarTunerChannelMap fromText(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return new StellarTunerChannelMap(Collections.emptyMap(), Collections.emptyMap(),
                    Collections.emptyMap());
        }

        Map<String, String> idByGuid = new HashMap<>();
        Map<String, String> numberByGuid = new HashMap<>();
        Map<String, String> idByNumber = new HashMap<>();
        Set<String> ambiguousNumbers = new HashSet<>();

        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] parts = trimmed.split(SEPARATOR);
            if (parts.length < 2) {
                continue;
            }
            String guid = parts[0].trim();
            String id = parts[1].trim();
            if (guid.isEmpty() || id.isEmpty()) {
                continue;
            }
            idByGuid.put(guid, id);
            if (parts.length < 3) {
                continue;
            }
            String number = parts[2].trim();
            if (number.isEmpty()) {
                continue;
            }
            numberByGuid.put(guid, number);
            String known = idByNumber.put(number, id);
            if (known != null && !known.equals(id)) {
                ambiguousNumbers.add(number);
            }
        }

        for (String ambiguous : ambiguousNumbers) {
            idByNumber.remove(ambiguous);
        }
        return new StellarTunerChannelMap(idByGuid, numberByGuid, idByNumber);
    }
}
