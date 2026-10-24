package net.programmierecke.radiodroid2.station.live;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import java.util.List;
import java.util.Map;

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

        title = TrackTitleSplitter.normalize(streamTitle);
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
        info.title = TrackTitleSplitter.normalize(title);
        info.artist = TrackTitleSplitter.normalize(artist);
        info.track = info.title;
        return info;
    }

    public @NonNull
    String getTitle() {
        return title;
    }

    public
    boolean hasArtistAndTrack() {
        return ! (artist.isEmpty() || track.isEmpty());
    }

    public @NonNull
    String getArtist() {
        return artist;
    }

    public @NonNull
    String getTrack() {
        return track;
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

    private String title = "";
    private String artist = "";
    private String track = "";
    private Map<String, String> rawMetadata;

    protected StreamLiveInfo(Parcel in) {
        title = in.readString();
        artist = in.readString();
        track = in.readString();
        in.readMap(rawMetadata, String.class.getClassLoader());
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
    }
}
