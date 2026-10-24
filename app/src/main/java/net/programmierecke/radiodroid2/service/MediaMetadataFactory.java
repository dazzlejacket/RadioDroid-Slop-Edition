package net.programmierecke.radiodroid2.service;

import android.graphics.Bitmap;
import android.support.v4.media.MediaMetadataCompat;

import androidx.annotation.Nullable;
import androidx.media3.common.MediaMetadata;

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
 * "Artist - Title" string.
 */
public final class MediaMetadataFactory {

    private MediaMetadataFactory() {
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
        }
        if (artist != null && !artist.isEmpty()) {
            builder.setArtist(artist);
        }
        if (station != null && !station.isEmpty()) {
            builder.setAlbumTitle(station);
        }

        return builder.build();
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

        if (artwork != null) {
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, artwork);
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork);
        }

        return builder.build();
    }
}
