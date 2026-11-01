package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.DataRadioStation;

/**
 * The decision what has to be done with a station of a playlist.
 *
 * <p>The decision is a pure function of the station of the playlist and of the
 * station that the database already knows. It does not touch the database, so
 * every rule can be checked in a unit test.</p>
 */
public final class ImportDecision {

    /** What has to be done with a station of the playlist. */
    public enum Outcome {
        /** The station is new and has to be written into the database. */
        NEW,
        /** The station is known and its data has changed. */
        UPDATED,
        /** The station is known and nothing has changed. */
        UNCHANGED,
        /** The station can not be used and has to be left out. */
        SKIPPED;

        /**
         * Whether the station is in the database after the import.
         *
         * <p>A station that the database knew already is in it as well - it
         * is only the data of the playlist that was written again. Such a
         * station belongs to the import, even when the database held it
         * before, because the user asked for the stations of this
         * playlist.</p>
         *
         * <p>A station that was left out is not in the database and does not
         * belong to the import.</p>
         */
        public boolean isStored() {
            return this != SKIPPED;
        }
    }

    /** What has to be done with the station. */
    public final Outcome outcome;

    private ImportDecision(@NonNull Outcome outcome) {
        this.outcome = outcome;
    }

    /**
     * The station is new and has to be written into the database.
     */
    @NonNull
    public static ImportDecision newStation() {
        return new ImportDecision(Outcome.NEW);
    }

    /**
     * The station is known and its data has changed.
     */
    @NonNull
    public static ImportDecision updated() {
        return new ImportDecision(Outcome.UPDATED);
    }

    /**
     * The station is known and nothing has changed.
     */
    @NonNull
    public static ImportDecision unchanged() {
        return new ImportDecision(Outcome.UNCHANGED);
    }

    /**
     * The station can not be used.
     */
    @NonNull
    public static ImportDecision skipped() {
        return new ImportDecision(Outcome.SKIPPED);
    }

    /**
     * Decides what has to be done with a station of the playlist.
     *
     * @param station  the station of the playlist.
     * @param existing the station that the database already knows, or
     *                 {@code null} when the database does not know it.
     * @return the decision.
     */
    @NonNull
    public static ImportDecision decide(@NonNull ImportStation station, @Nullable Existing existing) {
        if (!station.isUsable()) {
            return skipped();
        }
        if (existing == null) {
            return newStation();
        }
        if (hasChanged(station, existing)) {
            return updated();
        }
        return unchanged();
    }

    /**
     * Whether the data of the station of the playlist differs from the data
     * that the database holds.
     *
     * <p>A word that the playlist does not have is not a change. A playlist
     * that knows nothing about the logo, the country, the language, the
     * genres, the codec or the category of a station must not wipe out what
     * the app knows about it - the words of the radio browser and the
     * arrangement of the user would be lost at every import.</p>
     */
    private static boolean hasChanged(@NonNull ImportStation station, @NonNull Existing existing) {
        return !same(station.getDisplayName(), existing.name)
                || !same(normalize(station.streamUrl), normalize(existing.streamUrl))
                || !sameUnlessEmpty(station.logoUrl, existing.logoUrl)
                || !sameUnlessEmpty(ImportCategories.categoryName(station.group),
                        ImportCategories.categoryName(existing.group))
                || !sameUnlessEmpty(station.tags, existing.tags)
                || !sameUnlessEmpty(station.language, existing.language)
                || !sameUnlessEmpty(station.country, existing.country)
                || !sameUnlessEmpty(station.codec, existing.codec)
                || (station.bitrate > 0 && station.bitrate != existing.bitrate)
                || station.hls != existing.hls
                || !same(station.xmPlaylistChannelId, existing.xmPlaylistChannelId)
                || !same(station.xmPlaylistChannelNumber, existing.xmPlaylistChannelNumber)
                || !same(station.xtreamStreamId, existing.xtreamStreamId);
    }

    /**
     * Whether two texts are the same.
     *
     * <p>A text that is not there at all is the same as an empty one.</p>
     */
    private static boolean same(@Nullable String one, @Nullable String two) {
        String left = one == null ? "" : one;
        String right = two == null ? "" : two;
        return left.equals(right);
    }

    /**
     * Whether two texts are the same, when the playlist says nothing about
     * the one of the playlist.
     *
     * <p>An empty text of the playlist means that the playlist knows nothing
     * about that word. The word of the database then stays as it is.</p>
     */
    private static boolean sameUnlessEmpty(@Nullable String one, @Nullable String two) {
        String left = one == null ? "" : one.trim();
        if (left.isEmpty()) {
            return true;
        }
        return left.equals(two == null ? "" : two);
    }

    /**
     * The form of an address that does not depend on the spaces and on the
     * case of the address.
     *
     * <p>The rule is the one of the app, so that the import and the database
     * know one station by its stream and not by the way it was written
     * down.</p>
     */
    @NonNull
    static String normalize(@Nullable String streamUrl) {
        return DataRadioStation.normalizeStreamUrl(streamUrl);
    }

    /**
     * The data of a station that the database already knows.
     *
     * <p>Only the fields that the playlist can bring are held, so that the
     * decision does not depend on the database.</p>
     */
    public static final class Existing {

        /** The name of the station. */
        public final String name;

        /** The address of the stream. */
        public final String streamUrl;

        /** The address of the logo of the station. */
        public final String logoUrl;

        /** The group of the station. */
        public final String group;

        /** The genres of the station. */
        public final String tags;

        /** The language of the station. */
        public final String language;

        /** The codec of the stream. */
        public final String codec;

        /** The bitrate of the stream. */
        public final int bitrate;

        /** True when the stream is an HLS stream. */
        public final boolean hls;

        /** The identifier of the channel at the xmplaylist service. */
        public final String xmPlaylistChannelId;

        /** The number of the channel of the station. */
        public final String xmPlaylistChannelNumber;

        /** The identifier of the stream at the provider. */
        public final String xtreamStreamId;

        /** The country of the station. */
        public final String country;

        /**
         * Builds the data of a station that the database knows.
         */
        public Existing(@Nullable String name, @Nullable String streamUrl, @Nullable String logoUrl,
                        @Nullable String group, @Nullable String tags, @Nullable String language,
                        @Nullable String codec, int bitrate, boolean hls,
                        @Nullable String xmPlaylistChannelId, @Nullable String xtreamStreamId) {
            this(name, streamUrl, logoUrl, group, tags, language, codec, bitrate, hls,
                    xmPlaylistChannelId, xtreamStreamId, null);
        }

        /**
         * Creates the values of a station that is already in the database.
         *
         * @param name                     the name of the station
         * @param streamUrl                the address of the stream
         * @param logoUrl                  the icon of the station
         * @param group                    the group of the station
         * @param tags                     the tags of the station
         * @param language                 the language of the station
         * @param codec                    the codec of the stream
         * @param bitrate                  the bitrate of the stream
         * @param hls                      whether the stream is an HLS stream
         * @param xmPlaylistChannelId      the identifier of the channel
         * @param xtreamStreamId           the identifier of the stream
         * @param xmPlaylistChannelNumber  the number of the channel
         */
        public Existing(@Nullable String name, @Nullable String streamUrl, @Nullable String logoUrl,
                        @Nullable String group, @Nullable String tags, @Nullable String language,
                        @Nullable String codec, int bitrate, boolean hls,
                        @Nullable String xmPlaylistChannelId, @Nullable String xtreamStreamId,
                        @Nullable String xmPlaylistChannelNumber) {
            this(name, streamUrl, logoUrl, group, tags, language, codec, bitrate, hls,
                    xmPlaylistChannelId, xtreamStreamId, xmPlaylistChannelNumber, null);
        }

        /**
         * Creates the values of a station that is already in the database.
         *
         * @param name                     the name of the station
         * @param streamUrl                the address of the stream
         * @param logoUrl                  the icon of the station
         * @param group                    the group of the station
         * @param tags                     the tags of the station
         * @param language                 the language of the station
         * @param codec                    the codec of the stream
         * @param bitrate                  the bitrate of the stream
         * @param hls                      whether the stream is an HLS stream
         * @param xmPlaylistChannelId      the identifier of the channel
         * @param xtreamStreamId           the identifier of the stream
         * @param xmPlaylistChannelNumber  the number of the channel
         * @param country                  the country of the station
         */
        public Existing(@Nullable String name, @Nullable String streamUrl, @Nullable String logoUrl,
                        @Nullable String group, @Nullable String tags, @Nullable String language,
                        @Nullable String codec, int bitrate, boolean hls,
                        @Nullable String xmPlaylistChannelId, @Nullable String xtreamStreamId,
                        @Nullable String xmPlaylistChannelNumber, @Nullable String country) {
            this.name = name == null ? "" : name;
            this.streamUrl = streamUrl == null ? "" : streamUrl;
            this.logoUrl = logoUrl == null ? "" : logoUrl;
            this.group = group == null ? "" : group;
            this.tags = tags == null ? "" : tags;
            this.language = language == null ? "" : language;
            this.codec = codec == null ? "" : codec;
            this.bitrate = bitrate;
            this.hls = hls;
            this.xmPlaylistChannelId = xmPlaylistChannelId == null ? "" : xmPlaylistChannelId;
            this.xtreamStreamId = xtreamStreamId == null ? "" : xtreamStreamId;
            this.xmPlaylistChannelNumber = xmPlaylistChannelNumber == null ? "" : xmPlaylistChannelNumber;
            this.country = country == null ? "" : country;
        }
    }
}
