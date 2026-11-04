package net.programmierecke.radiodroid2.players.exoplayer;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The type of the content of a stream.
 *
 * <p>The player needs to know whether the stream is an ordinary music stream
 * or a stream of a television, and it needs to know it before the first byte
 * arrives. The address of the stream often tells it: an address that ends in
 * {@code .m3u8} is a stream of a television, an address that ends in
 * {@code .mp3} is a music stream.</p>
 *
 * <p>Many addresses tell nothing at all: the address of a station of a
 * playlist of a server of a television ends in a number, and the address of a
 * station of a channel of a satellite radio ends in a number as well. The
 * type that the caller gives is then the only type there is, and it has to
 * be kept. Without it the player gets no type at all and refuses to open the
 * stream.</p>
 *
 * <p>The class is plain Java without any Android dependency, so the rule can
 * be checked in a unit test.</p>
 */
public final class StreamContentType {

    private StreamContentType() {
    }

    /**
     * The type of the content of a stream.
     *
     * @param typeFromExtension the type that the address of the stream tells,
     *                          may be null.
     * @param defaultType       the type that the caller gives.
     * @return the type of the content of the stream.
     */
    @NonNull
    public static String choose(@Nullable String typeFromExtension,
                                @NonNull String defaultType) {
        if (typeFromExtension == null || typeFromExtension.isEmpty()) {
            return defaultType;
        }
        return typeFromExtension;
    }
}
