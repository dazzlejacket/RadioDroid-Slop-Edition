package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.live.TrackTitleSplitter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Turns the text that a station sends into the name of the song, the name of
 * the artist and the information about the concert.
 *
 * <p>This is the one place where that happens. The rules are tried in the
 * order that they are written down and the rule that was used is kept, so
 * that the log shows why a title looks the way it does.</p>
 *
 * <p>The rules never guess. When the text of the station is too ambiguous,
 * the original text is kept as the title and no artist is made up.</p>
 */
public final class TrackMetadataNormalizer {

    /**
     * The station sent nothing.
     */
    public static final String RULE_EMPTY = "empty";

    /**
     * The source sent the artist in its own field.
     */
    public static final String RULE_EXPLICIT_ARTIST = "explicit_artist";

    /**
     * The artist of the station is the artist of the song.
     */
    public static final String RULE_EXPLICIT_ARTIST_STATION = "explicit_artist_station";

    /**
     * The station announced a concert of its artist.
     */
    public static final String RULE_CONCERT_INFO = "concert_info";

    /**
     * The text is "Song by Artist".
     */
    public static final String RULE_BY_ARTIST = "by_artist";

    /**
     * The text is "Artist - Song by Artist".
     */
    public static final String RULE_TRACK_BY_ARTIST = "track_by_artist";

    /**
     * The text is "Artist - Song".
     */
    public static final String RULE_ARTIST_TRACK_SEPARATOR = "artist_track_separator";

    /**
     * The text is "Song - Artist" and the artist was known from another
     * source.
     */
    public static final String RULE_TRACK_ARTIST_SEPARATOR = "track_artist_separator";

    /**
     * The text could not be split. The whole text is the title.
     */
    public static final String RULE_UNSPLIT = "unsplit";

    /**
     * The name of the station was removed from the front of the text.
     */
    public static final String RULE_STATION_PREFIX = "station_prefix";

    /**
     * The name of the station was removed from the end of the text.
     */
    public static final String RULE_STATION_SUFFIX = "station_suffix";

    /**
     * The word that separates the song from the artist in the text
     * "Song by Artist". Only the small letter is used, because a big "By" in
     * the middle of a title belongs to the title.
     */
    private static final String BY = " by ";

    /**
     * The words that are not the name of an artist. They are the words that
     * follow the "by" in a text like "Stand by Me".
     */
    private static final List<String> NOT_ARTISTS = Collections.unmodifiableList(Arrays.asList(
            "me", "my", "mine", "you", "your", "yours", "it", "its", "him", "his", "her",
            "hers", "them", "they", "we", "us", "our", "ours", "this", "that", "these",
            "those", "the", "a", "an", "and", "or", "but", "so", "if", "then", "now",
            "here", "there", "way", "time", "times", "night", "day", "days", "love",
            "all", "no", "not", "never", "always", "still", "again", "back", "out",
            "over", "under", "alone", "together", "forever", "who", "what", "when",
            "where", "why", "how"));

    /**
     * The words at the end of the name of a station that say something about
     * the quality of the stream and not about the station itself.
     */
    private static final List<String> QUALITY_WORDS = Collections.unmodifiableList(Arrays.asList(
            "hd", "fm", "am", "tv", "aac", "mp3", "stereo", "mono", "live", "radio"));

    private TrackMetadataNormalizer() {
    }

    /**
     * Makes the metadata of the track that is playing.
     *
     * @param input the values that are known about the track
     * @return the metadata in the shape that the whole app uses
     */
    @NonNull
    public static NormalizedTrackMetadata normalize(@NonNull NormalizedTrackMetadata.Builder input) {
        return new Normalizer(input).run();
    }

    /**
     * The work of the normalisation.
     */
    private static final class Normalizer {

        private final NormalizedTrackMetadata.Builder input;
        private final String stationId;
        private final String stationName;
        private final String rawTitle;
        private final String rawArtist;
        private final String album;
        private final MetadataSource source;
        private final long timestamp;
        private final List<String> separators;
        private final String knownArtist;
        private final StationArtistIdentity identity;

        Normalizer(@NonNull NormalizedTrackMetadata.Builder input) {
            this.input = input;
            this.stationId = orEmpty(input.getStationId());
            this.stationName = orEmpty(input.getStationName());
            this.rawTitle = orEmpty(input.getRawTitle());
            this.rawArtist = orEmpty(input.getRawArtist());
            this.album = orEmpty(input.getAlbum());
            this.source = input.getSource();
            this.timestamp = input.getTimestamp();
            this.separators = separatorsOf(input);
            this.knownArtist = orEmpty(input.getKnownArtist());
            this.identity = StationArtistIdentity.Registry.find(
                    input.getXmPlaylistChannelId(),
                    input.getChannelNumber(),
                    stationName);
        }

        @NonNull
        NormalizedTrackMetadata run() {
            // The source sent the artist in its own field. That is the most
            // reliable text there is, so it is used as it is.
            if (!rawArtist.trim().isEmpty()) {
                return withExplicitArtist();
            }

            String work = TrackTitleSplitter.normalize(rawTitle);
            if (work.isEmpty()) {
                return build(work, "", RULE_EMPTY, "", NormalizationConfidence.NONE, null);
            }

            String stationRuleId = "";
            String stripped = removeStationPrefix(work);
            if (stripped != null) {
                work = stripped;
                stationRuleId = RULE_STATION_PREFIX;
            } else {
                stripped = removeStationSuffix(work);
                if (stripped != null) {
                    work = stripped;
                    stationRuleId = RULE_STATION_SUFFIX;
                }
            }

            Split split = findSeparator(work);

            // A station of an artist can announce the concert in the title.
            if (split != null) {
                ConcertInfo concert = ConcertInfo.parse(split.right);
                if (concert != null && identity != null && isConcertOfStationArtist(split.right)) {
                    String title = split.left + " (" + concert.getFullText() + ")";
                    return build(title, identity.getArtist(), RULE_CONCERT_INFO, stationRuleId,
                            NormalizationConfidence.HIGH, concert);
                }
            }

            // "Song by Artist".
            ByArtist whole = byArtist(work);
            if (whole != null) {
                return build(whole.title, whole.artist, RULE_BY_ARTIST, stationRuleId,
                        NormalizationConfidence.HIGH, null);
            }

            if (split == null) {
                // Nothing separates the artist from the song. The text is the
                // title and no artist is made up.
                return build(work, "", RULE_UNSPLIT, stationRuleId,
                        NormalizationConfidence.LOW, null);
            }

            ByArtist byRight = byArtist(split.right);
            ByArtist byLeft = byArtist(split.left);

            if (byRight != null && byLeft == null) {
                // "Artist - Song by Artist".
                return build(byRight.title, byRight.artist, RULE_TRACK_BY_ARTIST, stationRuleId,
                        NormalizationConfidence.HIGH, null);
            }

            if (byLeft != null && byRight == null) {
                // "Song by Artist - something". The something is dropped,
                // because the name of the artist is the stronger sign.
                return build(byLeft.title, byLeft.artist, RULE_BY_ARTIST, stationRuleId,
                        NormalizationConfidence.MEDIUM, null);
            }

            // "Song - Artist", when the artist is known from another source.
            if (!knownArtist.trim().isEmpty()
                    && sameText(split.right, knownArtist)
                    && !sameText(split.left, knownArtist)) {
                return build(split.left, split.right, RULE_TRACK_ARTIST_SEPARATOR, stationRuleId,
                        NormalizationConfidence.HIGH, null);
            }

            // "Artist - Song".
            if (TrackTitleSplitter.looksLikeArtist(split.left)) {
                return build(split.right, split.left, RULE_ARTIST_TRACK_SEPARATOR, stationRuleId,
                        NormalizationConfidence.MEDIUM, null);
            }

            // The text is ambiguous, so it is kept as it is.
            return build(work, "", RULE_UNSPLIT, stationRuleId,
                    NormalizationConfidence.NONE, null);
        }

        /**
         * The source sent the artist in its own field.
         */
        @NonNull
        private NormalizedTrackMetadata withExplicitArtist() {
            String artist = TrackTitleSplitter.normalize(rawArtist);
            String title = TrackTitleSplitter.normalize(rawTitle);

            ConcertInfo concert = ConcertInfo.parse(artist);
            if (concert != null && identity != null && isConcertOfStationArtist(artist)) {
                // The concert is put into the title, so that the details of the
                // concert are not lost, and the artist of the station takes the
                // place of the concert in the field of the artist.
                String withConcert = appendConcert(title, concert.getFullText());
                return build(withConcert, identity.getArtist(), RULE_CONCERT_INFO, "",
                        NormalizationConfidence.HIGH, concert);
            }

            if (identity != null && sameText(artist, identity.getArtist())) {
                // The station already sent the artist of the station.
                return build(title, artist, RULE_EXPLICIT_ARTIST_STATION, "",
                        NormalizationConfidence.HIGH, null);
            }

            return build(title, artist, RULE_EXPLICIT_ARTIST, "",
                    NormalizationConfidence.HIGH, null);
        }

        /**
         * Whether the text in the field of the artist is the concert of the
         * artist of the station. The text is not the artist of the station
         * itself, that would be a normal artist and not a concert.
         */
        private boolean isConcertOfStationArtist(@NonNull String text) {
            return identity != null && !sameText(text, identity.getArtist());
        }

        /**
         * Puts the concert into the title, but only once. The title of a
         * station that is refreshed must not grow a second pair of brackets.
         */
        @NonNull
        private static String appendConcert(@NonNull String title, @NonNull String concertText) {
            String bracket = "(" + concertText + ")";
            if (title.endsWith(bracket) || title.contains(bracket)) {
                return title;
            }
            if (title.isEmpty()) {
                return bracket;
            }
            return title + " " + bracket;
        }

        /**
         * Removes the name of the station from the front of the text.
         */
        @Nullable
        private String removeStationPrefix(@NonNull String work) {
            String name = TrackTitleSplitter.normalize(stationName);
            if (name.isEmpty() || name.length() >= work.length()) {
                return null;
            }
            if (!work.regionMatches(true, 0, name, 0, name.length())) {
                return null;
            }
            String rest = work.substring(name.length());
            for (String separator : separators) {
                if (!separator.isEmpty() && rest.startsWith(separator)) {
                    String out = TrackTitleSplitter.normalize(rest.substring(separator.length()));
                    return out.isEmpty() ? null : out;
                }
            }
            return null;
        }

        /**
         * Removes the name of the station from the end of the text.
         *
         * <p>Some stations put their name and the name of the provider behind
         * the title, for example {@code Classic Vinyl on walmradio.com}. The
         * name of the station is only removed when it is really there, so that
         * no part of the title is lost.</p>
         */
        @Nullable
        private String removeStationSuffix(@NonNull String work) {
            if (stationName.isEmpty()) {
                return null;
            }
            for (String base : stationBaseNames(stationName)) {
                for (String separator : separators) {
                    if (separator.isEmpty()) {
                        continue;
                    }
                    int index = work.lastIndexOf(separator);
                    if (index <= 0) {
                        continue;
                    }
                    String tail = work.substring(index + separator.length()).trim();
                    if (!tail.toLowerCase(Locale.ROOT)
                            .startsWith(base.toLowerCase(Locale.ROOT))) {
                        continue;
                    }
                    String rest = tail.substring(base.length()).trim();
                    if (!isProviderHint(rest)) {
                        continue;
                    }
                    String head = work.substring(0, index).trim();
                    if (!head.isEmpty()) {
                        return head;
                    }
                }
            }
            return null;
        }

        /**
         * The name of the station and the name of the station without the
         * words that say something about the quality of the stream.
         */
        @NonNull
        private static List<String> stationBaseNames(@NonNull String name) {
            List<String> names = new ArrayList<>();
            names.add(name);

            String base = name.replaceAll("\\s*\\([^)]*\\)\\s*$", "").trim();
            boolean changed = true;
            while (changed) {
                changed = false;
                String lower = base.toLowerCase(Locale.ROOT);
                for (String quality : QUALITY_WORDS) {
                    if (lower.endsWith(" " + quality)) {
                        base = base.substring(0, base.length() - quality.length() - 1).trim();
                        changed = true;
                        break;
                    }
                }
            }
            if (!base.isEmpty() && !base.equals(name)) {
                names.add(base);
            }
            return names;
        }

        /**
         * Whether the text behind the name of the station names the provider
         * of the stream, for example {@code on walmradio.com}.
         */
        private static boolean isProviderHint(@NonNull String rest) {
            if (rest.isEmpty()) {
                // The name of the station stands at the end of the text.
                return true;
            }
            String lower = rest.toLowerCase(Locale.ROOT);
            if (!lower.startsWith("on ")) {
                return false;
            }
            String host = rest.substring(3).trim();
            if (host.isEmpty() || host.contains(" ")) {
                return false;
            }
            return host.indexOf('.') > 0;
        }

        /**
         * Finds the separator that separates the artist from the song. The
         * separator must not make a number out of the part in front of it, so
         * that {@code 12. Song} is not read as an artist.
         */
        @Nullable
        private Split findSeparator(@NonNull String work) {
            for (String separator : separators) {
                if (separator.isEmpty()) {
                    continue;
                }
                int index = work.indexOf(separator);
                if (index < 0) {
                    continue;
                }
                String left = TrackTitleSplitter.normalize(work.substring(0, index));
                String right = TrackTitleSplitter.normalize(work.substring(index + separator.length()));
                if (left.isEmpty() || right.isEmpty()) {
                    continue;
                }
                if (!TrackTitleSplitter.looksLikeArtist(left)) {
                    continue;
                }
                return new Split(left, right);
            }
            return null;
        }

        /**
         * Reads a text of the form "Song by Artist".
         *
         * <p>The reading is only done when the part behind the "by" can be the
         * name of an artist. A title like "Stand by Me" is not read, because
         * "Me" is not the name of an artist.</p>
         */
        @Nullable
        private static ByArtist byArtist(@NonNull String part) {
            int index = part.indexOf(BY);
            if (index <= 0) {
                return null;
            }
            String left = part.substring(0, index).trim();
            String right = part.substring(index + BY.length()).trim();
            if (left.isEmpty() || right.isEmpty()) {
                return null;
            }
            if (!looksLikeProperName(right)) {
                return null;
            }
            if (wordCount(left) < 2 && wordCount(right) < 2 && wordCount(part) < 3) {
                return null;
            }
            return new ByArtist(left, right);
        }

        /**
         * Whether the text can be the name of an artist. A name has a big
         * letter in it, and it is not one of the words that are used in an
         * ordinary sentence.
         */
        private static boolean looksLikeProperName(@NonNull String text) {
            boolean hasUpperCase = false;
            for (int i = 0; i < text.length(); i++) {
                if (Character.isUpperCase(text.charAt(i))) {
                    hasUpperCase = true;
                    break;
                }
            }
            if (!hasUpperCase) {
                return false;
            }
            return !NOT_ARTISTS.contains(text.toLowerCase(Locale.ROOT));
        }

        private static int wordCount(@NonNull String text) {
            int count = 0;
            for (String word : text.split("\\s+")) {
                if (!word.isEmpty()) {
                    count++;
                }
            }
            return count;
        }

        private static boolean sameText(@Nullable String one, @Nullable String two) {
            if (one == null || two == null) {
                return false;
            }
            return TrackTitleSplitter.normalize(one)
                    .equalsIgnoreCase(TrackTitleSplitter.normalize(two));
        }

        @NonNull
        private NormalizedTrackMetadata build(@NonNull String title,
                                              @NonNull String artist,
                                              @NonNull String ruleId,
                                              @NonNull String stationRuleId,
                                              @NonNull NormalizationConfidence confidence,
                                              @Nullable ConcertInfo concertInfo) {
            return input.stationId(stationId)
                    .stationName(stationName)
                    .rawTitle(rawTitle)
                    .rawArtist(rawArtist)
                    .album(album)
                    .source(source)
                    .timestamp(timestamp)
                    .ruleId(ruleId)
                    .stationRuleId(stationRuleId)
                    .confidence(confidence)
                    .concertInfo(concertInfo)
                    .songTitle(title)
                    .songArtist(artist)
                    .build();
        }
    }

    /**
     * The two parts of a text that was cut at a separator.
     */
    private static final class Split {
        private final String left;
        private final String right;

        Split(@NonNull String left, @NonNull String right) {
            this.left = left;
            this.right = right;
        }
    }

    /**
     * The two parts of a text of the form "Song by Artist".
     */
    private static final class ByArtist {
        private final String title;
        private final String artist;

        ByArtist(@NonNull String title, @NonNull String artist) {
            this.title = title;
            this.artist = artist;
        }
    }

    /**
     * The separators to use. When the user did not choose any, the default
     * ones are used.
     */
    @NonNull
    private static List<String> separatorsOf(@NonNull NormalizedTrackMetadata.Builder input) {
        List<String> separators = input.getSeparators();
        if (separators == null || separators.isEmpty()) {
            return TrackTitleSplitter.DEFAULT_SEPARATORS;
        }
        return separators;
    }

    private static String orEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }
}
