package net.programmierecke.radiodroid2.station.live;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.NormalizedTrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;

import java.util.List;
import java.util.Map;

/**
 * The information about the track that is playing.
 *
 * <p>The title and the artist are the values that the normalisation found.
 * They are the same values that the notification, the media session, the
 * screens and the scrobbler show. The text that the station sent is kept in
 * {@link #getRawTitle()} and {@link #getRawArtist()}, so that nothing is
 * lost.</p>
 */
public class StreamLiveInfo implements Parcelable {

    /**
     * The key of the current track in the raw metadata.
     */
    public static final String KEY_STREAM_TITLE = "StreamTitle";

    public StreamLiveInfo(Map<String, String> rawMetadata) {
        this(rawMetadata, TrackTitleSplitter.DEFAULT_SEPARATORS);
    }

    public StreamLiveInfo(Map<String, String> rawMetadata, List<String> separators) {
        this.rawMetadata = rawMetadata;

        if (rawMetadata == null) {
            return;
        }

        String streamTitle = rawMetadata.get(KEY_STREAM_TITLE);
        if (streamTitle == null) {
            return;
        }

        rawTitle = TrackTitleSplitter.normalize(streamTitle);
        title = rawTitle;
        if (title.isEmpty()) {
            return;
        }

        TrackTitleSplitter.Result result = TrackTitleSplitter.split(title, separators);
        artist = result.getArtist();
        track = result.getTrack();
    }

    /**
     * Creates the info from metadata that already carries the artist and the
     * title separately, for example the ID3 tags of a stream.
     */
    public static StreamLiveInfo fromArtistAndTitle(Map<String, String> rawMetadata,
                                                    String artist,
                                                    String title) {
        StreamLiveInfo info = new StreamLiveInfo((Map<String, String>) null);
        info.rawMetadata = rawMetadata;
        info.rawTitle = TrackTitleSplitter.normalize(title);
        info.rawArtist = TrackTitleSplitter.normalize(artist);
        info.title = info.rawTitle;
        info.artist = info.rawArtist;
        info.track = info.rawTitle;
        // The tags of a stream carry the artist in a field of its own, so
        // the app knows that it is the artist of the song and not a part of
        // the title.
        info.source = MetadataSource.STREAM_ID3;
        return info;
    }

    /**
     * Creates the info from the values that the normalisation found.
     *
     * <p>This is the way the player service builds the info that the rest of
     * the app sees, so that every screen shows the same song.</p>
     */
    public static StreamLiveInfo fromNormalized(@Nullable Map<String, String> rawMetadata,
                                                 @NonNull NormalizedTrackMetadata metadata) {
        StreamLiveInfo info = new StreamLiveInfo((Map<String, String>) null);
        info.rawMetadata = rawMetadata;
        info.rawTitle = metadata.getRawTitle();
        info.rawArtist = metadata.getRawArtist();
        info.title = metadata.getDisplayTitle();
        info.artist = metadata.getSongArtist();
        info.track = metadata.getSongTitle();
        info.source = metadata.getSource();
        info.freshness = metadata.getFreshness();
        info.eventStamp = metadata.getEventStamp();
        return info;
    }

    /**
     * The title that is shown: the name of the song, the name of the artist
     * when only the artist is known, or the name of the station when nothing
     * is known.
     */
    public @NonNull
    String getTitle() {
        return title;
    }

    public
    boolean hasArtistAndTrack() {
        return ! (artist.isEmpty() || track.isEmpty());
    }

    /**
     * The artist of the song. Empty when the station did not name one.
     */
    public @NonNull
    String getArtist() {
        return artist;
    }

    /**
     * The name of the song. Empty when the station did not name one.
     */
    public @NonNull
    String getTrack() {
        return track;
    }

    /**
     * The title exactly as the station sent it.
     */
    public @NonNull
    String getRawTitle() {
        return rawTitle;
    }

    /**
     * The artist exactly as the station sent it. Empty when the station did
     * not send an artist of its own.
     */
    public @NonNull
    String getRawArtist() {
        return rawArtist;
    }

    /**
     * Where the information came from.
     */
    @NonNull
    public MetadataSource getSource() {
        return source;
    }

    /**
     * How sure the app is that the track is the track that plays now.
     *
     * <p>A track that the stream itself reported is the song that plays now.
     * A track that an outside service named is very likely the song that
     * plays, but the app did not hear it in the audio.</p>
     */
    @NonNull
    public TrackFreshness getFreshness() {
        return freshness;
    }

    /**
     * The time the song was started, 0 when the source does not say.
     */
    public long getEventStamp() {
        return eventStamp;
    }

    /**
     * @return the text that is shown as the title of the notification and of
     * the media session: "Track - Artist"
     */
    public @NonNull
    String getTrackAndArtist() {
        return TrackTitleSplitter.formatTrackAndArtist(track, artist);
    }

    public Map<String, String> getRawMetadata() {
        return rawMetadata;
    }

    /**
     * Keeps a track that was found, but that may not say that it plays now.
     *
     * <p>A service outside of the station may follow another channel of the
     * same station, and a list of a station may be older than the song that
     * plays now. Both are kept apart from the song that plays now, so that
     * the app can show them without claiming them.</p>
     *
     * @param artist the artist of the hint
     * @param title  the name of the song of the hint
     * @param reason why the hint may not say that the song plays now
     */
    public void withHint(@Nullable String artist, @Nullable String title, @Nullable String reason) {
        this.hintArtist = artist == null ? "" : artist;
        this.hintTitle = title == null ? "" : title;
        this.hintReason = reason == null ? "" : reason;
    }

    /**
     * The name of the song of the hint.
     */
    public @NonNull
    String getHintTitle() {
        return hintTitle;
    }

    /**
     * The artist of the song of the hint.
     */
    public @NonNull
    String getHintArtist() {
        return hintArtist;
    }

    /**
     * Why the hint may not say that the song plays now.
     */
    public @NonNull
    String getHintReason() {
        return hintReason;
    }

    /**
     * Whether a hint is known.
     */
    public boolean hasHint() {
        return !hintTitle.isEmpty() || !hintArtist.isEmpty();
    }

    public void setArtwork(String url, String album) {
        artworkUrl = url;
        artworkAlbum = album;
    }

    public String getArtworkUrl() {
        return artworkUrl;
    }

    public String getArtworkAlbum() {
        return artworkAlbum;
    }

    private String artworkUrl = "";
    private String artworkAlbum = "";
    private String title = "";
    private String artist = "";
    private String track = "";
    private String rawTitle = "";
    private String rawArtist = "";
    private MetadataSource source = MetadataSource.NONE;
    private TrackFreshness freshness = TrackFreshness.UNKNOWN;
    private long eventStamp;
    private Map<String, String> rawMetadata;
    private String hintTitle = "";
    private String hintArtist = "";
    private String hintReason = "";

    protected StreamLiveInfo(Parcel in) {
        title = in.readString();
        artist = in.readString();
        track = in.readString();
        rawMetadata = new java.util.HashMap<>();
        in.readMap(rawMetadata, String.class.getClassLoader());
        rawTitle = in.readString();
        rawArtist = in.readString();
        source = MetadataSource.values()[in.readInt()];
        freshness = TrackFreshness.values()[in.readInt()];
        eventStamp = in.readLong();
        hintTitle = in.readString();
        hintArtist = in.readString();
        hintReason = in.readString();
        artworkUrl = in.readString();
        artworkAlbum = in.readString();
    }

    public static final Creator<StreamLiveInfo> CREATOR = new Creator<StreamLiveInfo>() {
        @Override
        public StreamLiveInfo createFromParcel(Parcel in) {
            return new StreamLiveInfo(in);
        }

        @Override
        public StreamLiveInfo[] newArray(int size) {
            return new StreamLiveInfo[size];
        }
    };

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel parcel, int i) {
        parcel.writeString(title);
        parcel.writeString(artist);
        parcel.writeString(track);
        parcel.writeMap(rawMetadata);
        parcel.writeString(rawTitle);
        parcel.writeString(rawArtist);
        parcel.writeInt(source.ordinal());
        parcel.writeInt(freshness.ordinal());
        parcel.writeLong(eventStamp);
        parcel.writeString(hintTitle);
        parcel.writeString(hintArtist);
        parcel.writeString(hintReason);
        parcel.writeString(artworkUrl);
        parcel.writeString(artworkAlbum);
    }
}
