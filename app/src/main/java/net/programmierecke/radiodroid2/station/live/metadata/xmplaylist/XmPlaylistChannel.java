package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One channel of the SiriusXM service, as it is described by xmplaylist.
 *
 * <p>The class is a plain data holder without any Android dependency, so the
 * matching of a station to a channel can be tested in a unit test.</p>
 */
public class XmPlaylistChannel {

    /**
     * The stable number of the channel, for example
     * "194adbca-34d6-cb94-b153-3488ee563308".
     *
     * <p>The number does not change when the service renames the channel, so
     * it is the one thing that a station can be matched by.</p>
     */
    public final String id;

    /** The name of the channel, for example "SiriusXM Hits 1". */
    public final String name;

    /** The number of the channel, for example "2". */
    public final String number;

    /** The short name that the address of the channel uses. */
    public final String deeplink;

    /** The genres of the channel. */
    public final List<String> genres;

    /** The address of the picture of the channel. */
    public final String imageUrl;

    /** The short description of the channel. */
    public final String description;

    public XmPlaylistChannel(@Nullable String id, @NonNull String name, @Nullable String number,
                             @Nullable String deeplink, @NonNull List<String> genres,
                             @Nullable String imageUrl, @Nullable String description) {
        this.id = id == null ? "" : id.trim();
        this.name = name == null ? "" : name.trim();
        this.number = number == null ? "" : number.trim();
        this.deeplink = deeplink == null ? "" : deeplink.trim();
        this.genres = (genres == null) ? new ArrayList<>() : new ArrayList<>(genres);
        this.imageUrl = imageUrl == null ? "" : imageUrl.trim();
        this.description = description == null ? "" : description.trim();
    }

    /**
     * A channel whose stable number is not known.
     *
     * <p>It is used by the callers that only have the name of the channel.</p>
     */
    public XmPlaylistChannel(@NonNull String name, @Nullable String number, @Nullable String deeplink,
                             @NonNull List<String> genres, @Nullable String imageUrl,
                             @Nullable String description) {
        this("", name, number, deeplink, genres, imageUrl, description);
    }

    /** Whether the channel has a stable number. */
    public boolean hasId() {
        return !id.isEmpty();
    }

    /**
     * The name without the parts that are only decoration.
     *
     * <p>"SiriusXM Hits 1" and "Hits 1" are the same channel, so the
     * comparison has to ignore the prefix of the brand and everything that is
     * not a letter or a digit.</p>
     */
    @NonNull
    public String getNormalizedName() {
        return normalize(name);
    }

    /**
     * The short name without the decoration.
     */
    @NonNull
    public String getNormalizedDeeplink() {
        return normalize(deeplink);
    }

    /**
     * Brings a name into the shape that is used for the comparison.
     *
     * <p>The playlists write the brand of the service in many ways - "SiriusXM
     * Hits 1", "SXM Hits 1", "Sirius XM Hits 1" - and they write the name of
     * the channel with all kinds of decoration. So the brand words are
     * removed and what is left is put together without the spaces.</p>
     */
    @NonNull
    public static String normalize(@Nullable String value) {
        if (value == null) {
            return "";
        }

        String lower = value.toLowerCase(Locale.US);

        // The name is split into the words it is made of.
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char character = lower.charAt(i);
            if (Character.isLetterOrDigit(character)) {
                word.append(character);
            } else if (word.length() > 0) {
                words.add(word.toString());
                word.setLength(0);
            }
        }
        if (word.length() > 0) {
            words.add(word.toString());
        }

        // The brand of the service is cut out, but only when something else
        // is left, so that a name that is only the brand keeps its meaning.
        List<String> withoutBrand = new ArrayList<>();
        for (String candidate : words) {
            if (isBrandWord(candidate)) {
                continue;
            }
            withoutBrand.add(candidate);
        }
        if (!withoutBrand.isEmpty()) {
            words = withoutBrand;
        }

        StringBuilder builder = new StringBuilder();
        for (String candidate : words) {
            builder.append(candidate);
        }

        return builder.toString();
    }

    /**
     * Whether a word is one of the ways the brand of the service is written.
     */
    private static boolean isBrandWord(@NonNull String word) {
        return word.equals("siriusxm") || word.equals("sxm") || word.equals("sirius")
                || word.equals("xm");
    }
}
