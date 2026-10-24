package net.programmierecke.radiodroid2.service;

import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaDescriptionCompat;
import android.support.v4.media.MediaMetadataCompat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;

/**
 * Builds the items of the browse tree of the Android Auto client.
 *
 * <p>The items are built with the Media3 model ({@link MediaItem}), which is
 * the model that a Media3 library service uses. The AndroidX media browser
 * service that the app still uses receives the same items, so the tree can be
 * handed over to a MediaLibraryService without a second implementation.
 */
public final class BrowserItemFactory {

    private BrowserItemFactory() {
    }

    /**
     * Builds an item of a station that can be played.
     *
     * @param mediaId    the id of the item
     * @param title      the name of the station
     * @param subtitle   additional information, for example the country
     * @param artworkUri the icon of the station
     */
    public static MediaItem stationItem(String mediaId,
                                        String title,
                                        String subtitle,
                                        @Nullable Uri artworkUri) {
        MediaMetadata.Builder metadataBuilder = new MediaMetadata.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setIsBrowsable(false)
                .setIsPlayable(true);

        if (artworkUri != null) {
            metadataBuilder.setArtworkUri(artworkUri);
        }

        return new MediaItem.Builder()
                .setMediaId(mediaId)
                .setMediaMetadata(metadataBuilder.build())
                .build();
    }

    /**
     * Builds an item of a node that can be browsed.
     *
     * @param mediaId    the id of the item
     * @param title      the name of the node
     * @param artworkUri the icon of the node
     */
    public static MediaItem browsableItem(String mediaId,
                                          String title,
                                          @Nullable Uri artworkUri) {
        MediaMetadata.Builder metadataBuilder = new MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false);

        if (artworkUri != null) {
            metadataBuilder.setArtworkUri(artworkUri);
        }

        return new MediaItem.Builder()
                .setMediaId(mediaId)
                .setMediaMetadata(metadataBuilder.build())
                .build();
    }

    /**
     * Converts an item of the Media3 model into the item of the AndroidX
     * media browser.
     *
     * @param artwork the icon of the station, may be null
     */
    public static MediaBrowserCompat.MediaItem toBrowserItem(@NonNull MediaItem item,
                                                             @Nullable Bitmap artwork) {
        MediaMetadata metadata = item.mediaMetadata;

        MediaDescriptionCompat.Builder description = new MediaDescriptionCompat.Builder()
                .setMediaId(item.mediaId);

        if (metadata.title != null) {
            description.setTitle(metadata.title.toString());
        }
        if (metadata.subtitle != null) {
            description.setSubtitle(metadata.subtitle.toString());
        }
        if (metadata.artworkUri != null) {
            description.setIconUri(metadata.artworkUri);
        }

        if (artwork != null) {
            Bundle extras = new Bundle();
            extras.putParcelable(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork);
            extras.putParcelable(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, artwork);
            description.setExtras(extras);
        }

        int flags = 0;
        if (Boolean.TRUE.equals(metadata.isBrowsable)) {
            flags |= MediaBrowserCompat.MediaItem.FLAG_BROWSABLE;
        }
        if (Boolean.TRUE.equals(metadata.isPlayable)) {
            flags |= MediaBrowserCompat.MediaItem.FLAG_PLAYABLE;
        }

        return new MediaBrowserCompat.MediaItem(description.build(), flags);
    }
}
