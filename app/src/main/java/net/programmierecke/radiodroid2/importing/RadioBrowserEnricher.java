package net.programmierecke.radiodroid2.importing;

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
 * Fills the stations of a playlist with what the radio browser knows about
 * them, and finds the stations that are in the playlist more than once.
 *
 * <p>A playlist often knows a station only by its name and by its address.
 * The radio browser knows much more about it: the country, the language, the
 * genres, the bitrate, the codec and the logo. When the station is found
 * there, the missing words are taken over, so that the list of the imported
 * stations is as good as the list of the radio browser.</p>
 *
 * <p>The radio browser also tells whether the playlist holds the same station
 * twice. Two entries with the same address are the same station. Two entries
 * that the radio browser knows under one identifier are the same station as
 * well, even when they have different addresses - that happens when a
 * playlist carries the address of the page of the station and the address of
 * the stream.</p>
 *
 * <p>The class does not need Android, so that the rules can be checked in a
 * unit test. The lookup of the radio browser is given from the outside, so
 * that the test does not need the network.</p>
 */
public final class RadioBrowserEnricher {

    /**
     * The number of questions that are asked at most in one import.
     *
     * <p>A big playlist can hold thousands of stations. The radio browser
     * would not answer such a number of questions in a reasonable time, and
     * the user waits for the answer. The radio browser is also a free
     * service of other people, so it is not asked more than a hundred times
     * for one import. The stations that are left out keep the data of the
     * playlist, so nothing is lost - only the extra words of the radio
     * browser are missing.</p>
     */
    public static final int DEFAULT_MAX_LOOKUPS = 100;

    private RadioBrowserEnricher() {
    }

    /**
     * What the radio browser knows about a station.
     */
    public static final class Entry {

        /** The identifier of the station in the radio browser. */
        public final String uuid;

        /** The name of the station. */
        public final String name;

        /** The address of the stream. */
        public final String streamUrl;

        /** The address of the logo of the station. */
        public final String logoUrl;

        /** The country of the station. */
        public final String country;

        /** The language of the station. */
        public final String language;

        /** The genres of the station, comma separated. */
        public final String tags;

        /** The bitrate of the stream in kbps, or 0 when it is unknown. */
        public final int bitrate;

        /** The codec of the stream. */
        public final String codec;

        /** True when the stream is an HLS stream. */
        public final boolean hls;

        public Entry(@NonNull String uuid, @NonNull String name, @NonNull String streamUrl,
                     @NonNull String logoUrl, @NonNull String country, @NonNull String language,
                     @NonNull String tags, int bitrate, @NonNull String codec, boolean hls) {
            this.uuid = uuid == null ? "" : uuid;
            this.name = name == null ? "" : name;
            this.streamUrl = streamUrl == null ? "" : streamUrl;
            this.logoUrl = logoUrl == null ? "" : logoUrl;
            this.country = country == null ? "" : country;
            this.language = language == null ? "" : language;
            this.tags = tags == null ? "" : tags;
            this.bitrate = bitrate;
            this.codec = codec == null ? "" : codec;
            this.hls = hls;
        }
    }

    /**
     * The place where the radio browser is asked for a station.
     */
    public interface Lookup {

        /**
         * The station of the radio browser that plays the given address.
         *
         * @param streamUrl the address of the stream.
         * @return the station, or null when the radio browser does not know
         *         the address.
         */
        @Nullable
        Entry findByUrl(@NonNull String streamUrl);

        /**
         * The station of the radio browser that has the given name.
         *
         * @param name    the name of the station.
         * @param country the country of the station, may be empty.
         * @return the station, or null when the radio browser does not know
         *         the name.
         */
        @Nullable
        Entry findByName(@NonNull String name, @NonNull String country);
    }

    /**
     * Why an entry of the playlist is the same station as another one.
     */
    public enum DuplicateReason {

        /** The two entries have the same address of the stream. */
        SAME_ADDRESS,

        /** The two entries are the same station in the radio browser. */
        SAME_STATION
    }

    /**
     * An entry of the playlist that is the same station as another one.
     */
    public static final class Duplicate {

        /** The station of the playlist that comes second. */
        public final ImportStation station;

        /** The name of the entry that comes second. */
        public final String stationName;

        /** The name of the entry that comes first. */
        public final String otherStationName;

        /** Why the two entries are the same station. */
        public final DuplicateReason reason;

        public Duplicate(@NonNull ImportStation station, @NonNull String otherStationName,
                         @NonNull DuplicateReason reason) {
            this.station = station;
            this.stationName = station.getDisplayName();
            this.otherStationName = otherStationName;
            this.reason = reason;
        }
    }

    /**
     * What the enrichment did.
     */
    public static final class Result {

        /** The stations that were looked at. */
        public final List<ImportStation> stations;

        /** The number of stations that got words from the radio browser. */
        public final int enriched;

        /** The entries of the playlist that are the same station as another one. */
        public final List<Duplicate> duplicates;

        /** True when the radio browser was not asked for every station. */
        public final boolean incomplete;

        Result(@NonNull List<ImportStation> stations, int enriched,
               @NonNull List<Duplicate> duplicates, boolean incomplete) {
            this.stations = stations;
            this.enriched = enriched;
            this.duplicates = duplicates;
            this.incomplete = incomplete;
        }
    }

    /**
     * Fills the stations of a playlist with what the radio browser knows.
     *
     * @param stations the stations of the playlist.
     * @param lookup   the place where the radio browser is asked.
     * @return what the enrichment did.
     */
    @NonNull
    public static Result enrich(@NonNull List<ImportStation> stations, @NonNull Lookup lookup) {
        return enrich(stations, lookup, DEFAULT_MAX_LOOKUPS);
    }

    /**
     * Fills the stations of a playlist with what the radio browser knows.
     *
     * @param stations   the stations of the playlist.
     * @param lookup     the place where the radio browser is asked.
     * @param maxLookups the number of questions that are asked at most.
     * @return what the enrichment did.
     */
    @NonNull
    public static Result enrich(@NonNull List<ImportStation> stations, @NonNull Lookup lookup,
                                int maxLookups) {
        List<Duplicate> duplicates = new ArrayList<>();
        Map<String, ImportStation> byAddress = new HashMap<>();
        Map<String, ImportStation> byStation = new HashMap<>();

        int lookups = 0;
        int enriched = 0;
        boolean incomplete = false;

        for (ImportStation station : stations) {
            if (station == null) {
                continue;
            }

            boolean byUrl = false;
            Entry entry = null;

            if (station.radioBrowserUuid == null || station.radioBrowserUuid.isEmpty()) {
                if (!station.isUsable()) {
                    // A station that the app can not play is not worth a
                    // question to the radio browser.
                    entry = null;
                } else if (lookups >= maxLookups) {
                    // The radio browser is a free service of other people and
                    // is not asked more than the budget allows.
                    incomplete = true;
                } else {
                    entry = lookup.findByUrl(station.streamUrl);
                    lookups++;
                    byUrl = entry != null;
                    if (entry == null) {
                        if (lookups < maxLookups) {
                            entry = lookup.findByName(station.getDisplayName(), station.country);
                            lookups++;
                        } else {
                            // The budget is used up, so the station was not
                            // asked for by its name.
                            incomplete = true;
                        }
                    }
                }
            }

            if (entry != null && entry.uuid != null && !entry.uuid.isEmpty()) {
                if (station.radioBrowserUuid == null || station.radioBrowserUuid.isEmpty()) {
                    station.radioBrowserUuid = entry.uuid;
                    enriched++;
                }
                fillMissingWords(station, entry, byUrl);
            }

            findDuplicate(station, byAddress, byStation, duplicates);
        }

        return new Result(stations, enriched, duplicates, incomplete);
    }

    /**
     * Takes the words that the playlist did not bring from the radio browser.
     *
     * <p>The playlist wins when it knows something. The radio browser only
     * fills the gaps, so that an import does not throw away what the user
     * has.</p>
     *
     * @param station the station of the playlist.
     * @param entry   what the radio browser knows.
     * @param byUrl   true when the station was found by its address.
     */
    private static void fillMissingWords(@NonNull ImportStation station, @NonNull Entry entry,
                                         boolean byUrl) {
        if (isEmpty(station.country)) {
            station.country = entry.country;
        }
        if (isEmpty(station.language)) {
            station.language = entry.language;
        }
        if (isEmpty(station.tags)) {
            station.tags = entry.tags;
        }
        if (isEmpty(station.logoUrl)) {
            station.logoUrl = entry.logoUrl;
        }
        if (isEmpty(station.codec)) {
            station.codec = entry.codec;
        }
        if (station.bitrate <= 0) {
            station.bitrate = entry.bitrate;
        }
        // The mark of an HLS stream is only taken over when the station was
        // found by its address. A station that was found by its name could
        // be a different station of the same name.
        if (byUrl && entry.hls) {
            station.hls = true;
        }
    }

    /**
     * Looks whether the station is already in the list.
     *
     * @param station    the station of the playlist.
     * @param byAddress  the stations that were seen, by their address.
     * @param byStation  the stations that were seen, by their identifier.
     * @param duplicates the list of the duplicates that were found.
     */
    private static void findDuplicate(@NonNull ImportStation station,
                                      @NonNull Map<String, ImportStation> byAddress,
                                      @NonNull Map<String, ImportStation> byStation,
                                      @NonNull List<Duplicate> duplicates) {
        String address = ImportDecision.normalize(station.streamUrl);
        if (!address.isEmpty()) {
            ImportStation other = byAddress.get(address);
            if (other != null) {
                duplicates.add(new Duplicate(station, other.getDisplayName(),
                        DuplicateReason.SAME_ADDRESS));
                return;
            }
            byAddress.put(address, station);
        }

        String uuid = station.radioBrowserUuid == null ? "" : station.radioBrowserUuid.trim();
        if (!uuid.isEmpty()) {
            ImportStation other = byStation.get(uuid.toLowerCase(Locale.US));
            if (other != null) {
                duplicates.add(new Duplicate(station, other.getDisplayName(),
                        DuplicateReason.SAME_STATION));
                return;
            }
            byStation.put(uuid.toLowerCase(Locale.US), station);
        }
    }

    /**
     * Whether the word is not there.
     */
    private static boolean isEmpty(@Nullable String word) {
        return word == null || word.trim().isEmpty();
    }

    /**
     * The names that are already used, for the check of the duplicates.
     */
    @NonNull
    static Set<String> namesOf(@NonNull List<ImportStation> stations) {
        Set<String> names = new HashSet<>();
        for (ImportStation station : stations) {
            if (station != null) {
                names.add(station.getDisplayName());
            }
        }
        return names;
    }
}
