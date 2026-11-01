package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;

/**
 * One song that a source named.
 *
 * <p>The class is plain Java, so that the rules that read a list of songs can
 * be checked in a unit test.</p>
 */
public final class DiscoveredSong {

    /** The name of the artist, may be empty. */
    @NonNull
    public final String artist;

    /** The name of the song, may be empty. */
    @NonNull
    public final String title;

    /** The moment at which the song started, 0 when the source named none. */
    public final long startMillis;

    /** The place of the song in the list of the source, 0 is the newest. */
    public final int position;

    /** Whether the source itself marked the song as the one that plays now. */
    public final boolean live;

    /**
     * A song that a source named.
     *
     * @param artist      the name of the artist, may be null
     * @param title       the name of the song, may be null
     * @param startMillis the moment at which the song started, 0 when it is unknown
     * @param position    the place of the song in the list of the source
     */
    public DiscoveredSong(String artist, String title, long startMillis, int position) {
        this(artist, title, startMillis, position, false);
    }

    /**
     * A song that a source named.
     *
     * @param artist      the name of the artist, may be null
     * @param title       the name of the song, may be null
     * @param startMillis the moment at which the song started, 0 when it is unknown
     * @param position    the place of the song in the list of the source
     * @param live        whether the source marked the song as the one that plays now
     */
    public DiscoveredSong(String artist, String title, long startMillis, int position, boolean live) {
        this.artist = artist == null ? "" : artist.trim();
        this.title = title == null ? "" : title.trim();
        this.startMillis = startMillis;
        this.position = position;
        this.live = live;
    }

    /**
     * Whether the source named the moment at which the song started.
     *
     * @return true when the moment is known.
     */
    public boolean hasStart() {
        return startMillis > 0;
    }

    /**
     * Whether the song carries something to show.
     *
     * @return true when the song has a name or an artist.
     */
    public boolean isUsable() {
        return !title.isEmpty() || !artist.isEmpty();
    }

    /**
     * The identity of the song: the artist and the name in one key.
     *
     * @return a key in lower case.
     */
    @NonNull
    public String getKey() {
        return (artist + " - " + title).toLowerCase(java.util.Locale.ROOT).trim();
    }
}
