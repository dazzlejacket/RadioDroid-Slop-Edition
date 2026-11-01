package net.programmierecke.radiodroid2.station.live.metadata;

import java.util.ArrayList;
import java.util.List;

/**
 * The places in the audio of a station where the song changed.
 *
 * <p>The places come from the stream itself. A station that names its songs
 * names them for a moment and is quiet again, and every name that arrives
 * says that the song changed at that place in the audio. The place is the
 * position of the player when the name arrived, so it is a place in the same
 * clock as every other place of the audio.</p>
 *
 * <p>These places are the evidence of the audio that an outside service can
 * be lined up with. They say when the station changed its song; the service
 * says which song it was.</p>
 *
 * <p>Plain Java without an Android dependency, so that it can be checked in a
 * unit test.</p>
 */
public final class AudioSongBoundaryDetector {

    /** How many places are remembered. */
    private static final int MAX_BOUNDARIES = 16;

    /**
     * One place where the song changed.
     */
    public static final class Boundary {
        /** The place in the audio, in milliseconds. */
        public final long positionMillis;
        /** The song that the stream named at this place, empty when it named none. */
        public final String songKey;
        /** The moment the place was seen. */
        public final long at;

        Boundary(long positionMillis, String songKey, long at) {
            this.positionMillis = positionMillis;
            this.songKey = songKey == null ? "" : songKey;
            this.at = at;
        }
    }

    private final List<Boundary> boundaries = new ArrayList<>();

    /**
     * The stream named a song at this place in the audio.
     *
     * @param songKey        the identity of the song, empty when the stream named none
     * @param positionMillis the place in the audio
     * @param now            the moment the name arrived
     */
    public void addBoundary(long positionMillis, String songKey, long now) {
        if (boundaries.size() >= MAX_BOUNDARIES) {
            boundaries.remove(0);
        }
        boundaries.add(new Boundary(positionMillis, songKey, now));
    }

    /**
     * The places where the song changed, oldest first.
     */
    public List<Boundary> boundaries() {
        return boundaries;
    }

    /**
     * The places where the song changed, in milliseconds.
     */
    public List<Long> positions() {
        List<Long> result = new ArrayList<>(boundaries.size());
        for (Boundary boundary : boundaries) {
            result.add(boundary.positionMillis);
        }
        return result;
    }

    /**
     * The place where the song changed last, empty when the stream never
     * named a song.
     */
    public Boundary latest() {
        Boundary latest = null;
        for (Boundary boundary : boundaries) {
            if (latest == null || boundary.at >= latest.at) {
                latest = boundary;
            }
        }
        return latest;
    }

    /**
     * Forgets everything, for a new station.
     */
    public void reset() {
        boundaries.clear();
    }
}
