package net.programmierecke.radiodroid2.service;

import android.net.Uri;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaDescriptionCompat;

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

    /**
     * The identifier of the list of the imported stations.
     *
     * <p>The identifiers of the other nodes of the tree live in
     * {@link AutoBrowseIds}. This one belongs to a list that the app builds
     * itself - the stations that the user imported - so it lives here, next to
     * the item that carries it.</p>
     */
    public static final String IMPORTED_STATIONS = "__IMPORTED_STATIONS__";

    private BrowserItemFactory() {
    }

    /**
     * Builds the node of the list of the imported stations.
     *
     * <p>The node can be browsed, but it cannot be played - the stations
     * inside of it are the ones that the user imported.</p>
     *
     * @param title      the name of the node
     * @param artworkUri the icon of the node
     */
    public static MediaItem importedStationsItem(String title, @Nullable Uri artworkUri) {
        return browsableItem(IMPORTED_STATIONS, title, artworkUri);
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
     * <p>The item carries the address of the icon and not the icon itself.
     * The client loads the address by itself, so the list of the car is shown
     * right away. Fifty bitmaps of a list would also be more than a binder
     * transaction can carry, which made the client fail on the long
     * lists.</p>
     */
    public static MediaBrowserCompat.MediaItem toBrowserItem(@NonNull MediaItem item) {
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
