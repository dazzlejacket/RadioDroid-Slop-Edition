package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.ProviderTrack;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;

/** An exactly identified source record. Unknown audio delay is never promoted to VERIFIED. */
public final class DiscoveryTrack {
    /**
     * How long a song that a platform names as the current one may be shown.
     *
     * <p>The time a platform gives is the time the song started, and a song
     * can be longer than the six minutes that the age of a record allows. The
     * platform that names the song it is playing right now keeps naming it
     * until the song is over, so the record stays usable for the length of a
     * long song. The proof of the timing is what decides whether the song is
     * shown as the song that plays now, so this lease never turns a wrong
     * song into a proven one.</p>
     */
    public static final long CURRENT_SONG_LEASE_MS = 10 * 60 * 1000L;

    /**
     * How long a track that was found may be shown as the song that plays now.
     */
    public static final long MAX_AGE_MILLIS = 60_000L;

    public final String artist, title, album, artworkUrl;
    public final String showName, hostName;
    public final long stamp;
    public final boolean requiresAudioIdentity;
    private final long currentIntervalDeadline;
    public final String bindingKey;
    /** The kind of the place that named the track. */
    public final MetadataSourceTier tier;
    /** The proof that the place belongs to the station. */
    public final MetadataIdentityProof proof;
    /** The moment at which the song started, 0 when the source named none. */
    public final long songStartMillis;

    /**
     * True when the station publishes structured now-playing fields that are
     * more reliable than the display sentence inside the audio stream.
     */
    public final boolean authoritativeNowPlaying;

    public DiscoveryTrack(String artist, String title, long stamp) {
        this(artist, title, stamp, false);
    }

    public DiscoveryTrack(String artist, String title, long stamp, boolean requiresAudioIdentity) {
        this(artist, title, stamp, requiresAudioIdentity, 0);
    }

    public DiscoveryTrack(String artist, String title, long stamp, boolean requiresAudioIdentity,
                          long currentIntervalDeadline) {
        this(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline, "",
                MetadataSourceTier.PLATFORM, MetadataIdentityProof.PLATFORM_MOUNT, 0, "", "", "", "", false);
    }

    private DiscoveryTrack(String artist, String title, long stamp, boolean requiresAudioIdentity,
                           long currentIntervalDeadline, String bindingKey,
                           MetadataSourceTier tier, MetadataIdentityProof proof, long songStartMillis,
                           String album, String artworkUrl, String showName, String hostName,
                           boolean authoritativeNowPlaying) {
        this.artist = artist.trim();
        this.title = title.trim();
        this.album = album.trim();
        this.artworkUrl = artworkUrl;
        this.showName = showName == null ? "" : showName.trim();
        this.hostName = hostName == null ? "" : hostName.trim();
        this.authoritativeNowPlaying = authoritativeNowPlaying;
        this.stamp = stamp;
        this.requiresAudioIdentity = requiresAudioIdentity;
        this.currentIntervalDeadline = currentIntervalDeadline;
        this.bindingKey = bindingKey;
        this.tier = tier;
        this.proof = proof;
        this.songStartMillis = songStartMillis;
    }

    /**
     * The same track with the proof of the place that named it.
     *
     * @param tier            the kind of the place
     * @param proof           the proof that the place belongs to the station
     * @param songStartMillis the moment at which the song started, 0 when unknown
     * @return a new track.
     */
    public DiscoveryTrack withSource(MetadataSourceTier tier, MetadataIdentityProof proof,
                                     long songStartMillis) {
        return new DiscoveryTrack(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline,
                bindingKey, tier, proof, songStartMillis, album, artworkUrl, showName, hostName,
                authoritativeNowPlaying);
    }

    DiscoveryTrack withAlbum(String album, String artworkUrl) {
        return new DiscoveryTrack(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline,
                bindingKey, tier, proof, songStartMillis, album, artworkUrl, showName, hostName,
                authoritativeNowPlaying);
    }

    public DiscoveryTrack withShowInfo(String showName, String hostName) {
        return new DiscoveryTrack(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline,
                bindingKey, tier, proof, songStartMillis, album, artworkUrl, showName, hostName,
                authoritativeNowPlaying);
    }

    public DiscoveryTrack withBindingKey(String bindingKey) {
        return new DiscoveryTrack(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline,
                bindingKey, tier, proof, songStartMillis, album, artworkUrl, showName, hostName,
                authoritativeNowPlaying);
    }

    /** Marks the answer as the station's authoritative structured now-playing fields. */
    public DiscoveryTrack withAuthoritativeNowPlaying() {
        return new DiscoveryTrack(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline,
                bindingKey, tier, proof, songStartMillis, album, artworkUrl, showName, hostName, true);
    }

    /**
     * Whether the place that named the track may say that it plays now.
     *
     * @return true when the track may be shown as the song that plays now.
     */
    public boolean mayClaimNowPlaying() {
        return proof.mayClaimNowPlaying();
    }

    /**
     * Whether the track may be shown as the song that plays now.
     *
     * <p>A source that may not say that a song plays now, a track that has
     * to be heard in the audio first, a track that is not fresh any more and
     * a track that was found too long ago may not be shown as the song that
     * plays now. A source outside of the station may follow another channel
     * of the same station, and its name of a track is only a hint.</p>
     *
     * @param now     the moment of the check
     * @param foundAt the moment at which the track was found
     * @return true when the track may be shown as the song that plays now.
     */
    public boolean mayBeShownAsNowPlaying(long now, long foundAt) {
        if (!mayClaimNowPlaying() || requiresAudioIdentity || !fresh(now)) {
            return false;
        }
        // A dated record carries its own lifetime: the time the song started
        // and, when the platform names the song it is playing right now, the
        // end of its current-song interval. It must not be thrown away merely
        // because the last poll happened more than a minute ago; long songs
        // are still the same song. An undated record with no interval of its
        // own needs continuous confirmation; an undated record whose platform
        // published the end of the current song keeps that evidence instead.
        return stamp != 0 || now - foundAt <= MAX_AGE_MILLIS
                || (currentIntervalDeadline > 0 && freshnessAt(now) == TrackFreshness.RECENT);
    }

    public boolean fresh(long now) {
        return !title.isEmpty() && !title.equalsIgnoreCase("null") && !title.equalsIgnoreCase("undefined")
                && title.indexOf('\n') < 0 && title.indexOf('\r') < 0
                && artist.indexOf('\n') < 0 && artist.indexOf('\r') < 0
                && title.length() <= 1024 && artist.length() <= 1024
                && ((stamp == 0 && currentIntervalDeadline <= 0)
                    || freshnessAt(now) == TrackFreshness.RECENT);
    }

    public TrackFreshness freshnessAt(long now) {
        return MetadataFreshness.classify(stamp, now, currentIntervalDeadline);
    }

    /**
     * How fresh the answer is for publication as the current song.
     *
     * <p>An authoritative now-playing endpoint is not merely a hint: while its
     * answer is continuously confirmed, the station is saying that these
     * structured fields are the current segment. That currentness evidence is
     * used without inventing a start timestamp. An undated non-authoritative
     * answer remains {@link TrackFreshness#UNKNOWN}.</p>
     */
    public TrackFreshness publicationFreshnessAt(long now, long foundAt) {
        if (authoritativeNowPlaying && mayBeShownAsNowPlaying(now, foundAt)) {
            return TrackFreshness.RECENT;
        }
        return freshnessAt(now);
    }

    /** Whether the platform itself published the end of the current-song interval. */
    boolean hasCurrentIntervalDeadline() {
        return currentIntervalDeadline > 0;
    }

    public ProviderTrack asProviderTrack() {
        return new ProviderTrack(MetadataSource.DISCOVERY, artist, title, stamp, "", "",
                album, showName, hostName);
    }
}
