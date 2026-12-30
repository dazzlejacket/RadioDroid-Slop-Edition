package net.programmierecke.radiodroid2.service;

import android.graphics.Bitmap;
import android.support.v4.media.MediaMetadataCompat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaMetadata;

import net.programmierecke.radiodroid2.station.live.metadata.NormalizedTrackMetadata;

/**
 * Builds the metadata of the media session.
 *
 * <p>The metadata is built with the Media3 model ({@link MediaMetadata}), which
 * is the model that the media session of Media3 uses. The AndroidX media
 * session that the app still uses for the playback is fed from the same
 * model, so there is exactly one place that decides which title, artist and
 * artwork are published.
 *
 * <p>The title and the artist are separate values: a scrobbler like Pano
 * Scrobbler needs the real title and the real artist, and not the whole
 * "Artist - Title" string. The name of the station is the album, so that the
 * identity of the station stays apart from the artist of the song.
 */
public final class MediaMetadataFactory {

    private MediaMetadataFactory() {
    }

    /**
     * Builds the metadata model of the session from the values that the
     * normalisation found.
     *
     * @param metadata the metadata of the track that is playing
     */
    public static MediaMetadata buildMediaMetadata(@NonNull NormalizedTrackMetadata metadata) {
        return buildMediaMetadata(metadata, true);
    }

    public static MediaMetadata buildMediaMetadata(@NonNull NormalizedTrackMetadata metadata,
                                                    boolean stationScrobblingAllowed) {
        // A recent external play-log record does not establish what a delayed relay is playing.
        // Keep it in the UI with its freshness label, but do not offer it to scrobblers as heard audio.
        if (!stationScrobblingAllowed || !metadata.mayPublishSongTags()) {
            return buildMediaMetadata("", "", metadata.getStationName());
        }
        MediaMetadata.Builder builder = new MediaMetadata.Builder();

        String title = metadata.getSongTitle();
        String artist = metadata.getSongArtist();
        String album = metadata.getAlbum();

        if (!title.isEmpty()) {
            builder.setTitle(title);
            builder.setDisplayTitle(title);
        }
        if (!artist.isEmpty()) {
            builder.setArtist(artist);
            builder.setSubtitle(artist);
        }
        if (!album.isEmpty()) {
            builder.setAlbumTitle(album);
        }

        return builder.build();
    }

    /**
     * Builds the metadata model of the session.
     *
     * @param title   the title of the track, may be empty
     * @param artist  the artist of the track, may be empty
     * @param station the name of the station, used as the album
     */
    public static MediaMetadata buildMediaMetadata(String title,
                                                    String artist,
                                                    String station) {
        MediaMetadata.Builder builder = new MediaMetadata.Builder();

        if (title != null && !title.isEmpty()) {
            builder.setTitle(title);
            builder.setDisplayTitle(title);
        }
        if (artist != null && !artist.isEmpty()) {
            builder.setArtist(artist);
            builder.setSubtitle(artist);
        }
        if (station != null && !station.isEmpty()) {
            builder.setAlbumTitle(station);
        }

        return builder.build();
    }

    /**
     * Whether the album that artwork lookup found may fill the album field.
     *
     * <p>The album of the artwork is only a fallback for a stream that did
     * not name an album. A station-owned playlist entry that names the album
     * is stronger evidence than the release the artwork search happened to
     * choose, so it must never be overwritten by that search.</p>
     */
    public static boolean shouldUseArtworkAlbum(@Nullable String metadataAlbum,
                                                 @Nullable String stationName) {
        String album = metadataAlbum == null ? "" : metadataAlbum.trim();
        return album.isEmpty() || album.equals(stationName == null ? "" : stationName);
    }

    /**
     * Converts the metadata model into the metadata of the AndroidX media
     * session.
     *
     * @param artwork the artwork of the station, may be null
     */
    public static MediaMetadataCompat toMediaMetadataCompat(MediaMetadata metadata,
                                                             @Nullable Bitmap artwork) {
        MediaMetadataCompat.Builder builder = new MediaMetadataCompat.Builder();

        builder.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, -1);

        if (metadata.title != null) {
            builder.putString(MediaMetadataCompat.METADATA_KEY_TITLE, metadata.title.toString());
        }
        if (metadata.artist != null) {
            builder.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, metadata.artist.toString());
        }
        if (metadata.albumTitle != null) {
            builder.putString(MediaMetadataCompat.METADATA_KEY_ALBUM, metadata.albumTitle.toString());
        }

        // The title and the subtitle that the lock screen and the car show.
        // They carry the same values as the title and the artist, so that no
        // screen can show them the other way round.
        if (metadata.displayTitle != null) {
            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE,
                    metadata.displayTitle.toString());
        }
        if (metadata.subtitle != null) {
            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE,
                    metadata.subtitle.toString());
        }

        if (artwork != null) {
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, artwork);
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork);
            // Android Auto and some Bluetooth/notification clients read ART
            // rather than ALBUM_ART; publish the same verified cover to both.
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, artwork);
        }

        return builder.build();
    }
}
