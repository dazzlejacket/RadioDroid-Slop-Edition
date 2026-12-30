package net.programmierecke.radiodroid2.station.live.metadata;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides whether the song of an outside source is the song that plays now.
 *
 * <p>The app hears two very different kinds of information. The tags of the
 * stream come out of the audio that plays, so they describe the audio that
 * plays right now. The name of a track at an outside service describes what
 * that service was told, and the audio of a third party stream is not always
 * in step with it.</p>
 *
 * <p>For a station that names its songs in the stream, the tags of the stream
 * are the proof: the song of the service has to be the song that the stream
 * announced. For a station that names nothing, the stream still shows *when*
 * it changed its song, and the service says *which* song it is. The place of
 * the change in the audio and the name of the service belong together, so the
 * name of the service is the song that plays at that place.</p>
 *
 * <p>A proof has to survive more than one song. The service of a station has
 * to agree with the announcements of the stream at least twice, at two
 * different songs, before the app trusts it. An agreement of one song can be
 * a coincidence; an agreement of two songs at two different moments cannot
 * be.</p>
 *
 * <p>Plain Java without an Android dependency, so that it can be checked in a
 * unit test.</p>
 */
public final class ExternalTimingVerifier {

    /**
     * Which proof says that the song of an outside service is the song that
     * plays now.
     *
     * <p>The proofs are tried in the order of their strength, so that the
     * strongest one that holds is the one that is reported. The name of the
     * proof goes into the log of the player, so that a reader can see whether
     * a song was shown because the stream itself named it or because the
     * timing of the station proved it.</p>
     */
    public enum Proof {
        /** The tags of the stream named exactly this song. */
        NATIVE_TAG,
        /**
         * The stream announced this song and the outside service named the
         * same song at two different song changes.
         */
        ANNOUNCEMENT,
        /**
         * The outside service gave the time the song started and the measured
         * delay of the station lines that time up with the place of the song
         * in the audio.
         */
        DELAY,
        /** Nothing proves it. */
        NONE
    }

    /** How many song changes of a station have to agree before it is trusted. */
    public static final int MIN_CORROBORATIONS = 2;

    /** How long an announcement of the stream stays usable, in milliseconds. */
    public static final long ANCHOR_LEASE_MS = 20 * 60 * 1000L;

    /** How closely the delay of the station has to be measured, in milliseconds. */
    public static final long DELAY_TOLERANCE_MS = 3000;

    /**
     * Whether the audio of this player is moving forward right now.
     *
     * <p>The audio has to be playing, it must not be behind the live edge and
     * it has to have moved within the last four seconds. A player that waits
     * for data does not prove anything about the timing of a song.</p>
     */
    public static boolean audioTimingActive(boolean playing, boolean behindLive, long lastProgress, long now) {
        return playing && !behindLive && lastProgress > 0 && now >= lastProgress && now - lastProgress <= 4000;
    }

    /**
     * Whether a tag that just arrived may be used.
     */
    public static boolean pendingTagIsRecent(long receivedAt, long now) {
        return receivedAt > 0 && now >= receivedAt && now - receivedAt <= 5000;
    }

    /**
     * Whether a proof may be used at this moment.
     *
     * <p>A native tag needs live audio, but not a continuously moving
     * playhead: the tag itself came out of the stream and carries its own
     * short lease. Requiring the renderer to report progress within the same
     * few seconds makes a proven song fall back to the ambiguous text of the
     * stream whenever the player reports progress a moment later, which is
     * the visible KEXP/Radio Paradise flip-flop. The inferred proofs are
     * different: they line an outside clock up with the live edge, so they
     * still need moving, live audio.</p>
     */
    public static boolean mayUseProof(Proof proof, boolean audioTimingActive,
                                      boolean nativeTagActive) {
        if (proof == Proof.NONE) {
            return false;
        }
        return proof == Proof.NATIVE_TAG ? nativeTagActive : audioTimingActive;
    }

    private static final class Anchor {
        final String key;
        final long positionMillis;
        final long at;

        Anchor(String key, long positionMillis, long at) {
            this.key = key;
            this.positionMillis = positionMillis;
            this.at = at;
        }
    }

    private final List<Anchor> transitions = new ArrayList<>();
    private final List<Long> offsets = new ArrayList<>();
    private final java.util.Set<String> paired = new java.util.HashSet<>();
    private final java.util.Set<String> correlatedTransitions = new java.util.HashSet<>();
    /** The songs at which the service and the stream of the audio agreed. */
    private final java.util.Set<String> corroboratedSongs = new java.util.HashSet<>();
    private final ExternalSongTimeline timeline = new ExternalSongTimeline();
    private String binding = "";
    private String currentKey = "", station = "";
    private long audioSeenAt;

    /** The announcements of the stream: the song it named and where it was. */
    private final AudioSongBoundaryDetector boundaries = new AudioSongBoundaryDetector();
    /** The song the outside service names now. */
    private String platformKey = "";
    /** How many song changes of the station the service and the stream agreed on. */
    private int corroborations;
    /** The time the playback of the station started. */
    private long playbackStartEpoch;

    public void observeAudio(NormalizedTrackMetadata audio, long now) {
        if (audio == null || !audio.hasSong() || audio.getFreshness() != TrackFreshness.VERIFIED
                || audio.getSource().isExternalService()) {
            currentKey = "";
            audioSeenAt = 0;
            return;
        }
        if (!station.equals(audio.getStationId())) { reset(); station = audio.getStationId(); }
        String key = key(audio);
        if (!currentKey.isEmpty() && !sameAudioKey(currentKey, key)) {
            if (transitions.size() >= 8) transitions.remove(0);
            transitions.add(new Anchor(key, now, now));
        }
        currentKey = key;
        audioSeenAt = now;
    }

    /**
     * The playback of a station started at this time.
     */
    public void beginStation(String stationId, long playbackStartEpoch) {
        reset();
        station = stationId == null ? "" : stationId;
        this.playbackStartEpoch = playbackStartEpoch;
    }

    /**
     * The stream named a song at this place in the audio.
     *
     * <p>The place is the position of the player when the announcement
     * arrived. It is the only evidence of the audio that does not come from
     * the service, and it is what lines the service up with the audio.</p>
     *
     * @param songArtist    the artist of the song, as the normalisation found it
     * @param songTitle     the name of the song, as the normalisation found it
     * @param positionMillis the place of the announcement in the audio
     * @param now           the moment the announcement arrived
     */
    public void observeAnnouncement(String songArtist, String songTitle, long positionMillis, long now) {
        String key = songKey(songArtist, songTitle);
        if (key.isEmpty()) {
            return;
        }
        boundaries.addBoundary(positionMillis, key, now);
        countAgreement(key, now, true);
    }

    /**
     * The outside service names this song now.
     *
     * @param songArtist the artist of the song, as the normalisation found it
     * @param songTitle  the name of the song, as the normalisation found it
     * @param exactStart the time the service gave for the start of the song, 0 when it gave none
     * @param now        the moment the service was asked
     */
    public void observePlatformSong(String songArtist, String songTitle, long exactStart, long now) {
        String key = songKey(songArtist, songTitle);
        if (key.isEmpty()) {
            return;
        }
        platformKey = key;
        countAgreement(key, now, false);
        timeline.observe(key, exactStart, now);
    }

    /**
     * Counts the song changes at which the service and the stream of the audio
     * agree.
     *
     * <p>The two sides do not arrive in the same order. The service may name
     * the song a moment before the stream names it, and the agreement still
     * holds. So the agreement is looked for every time one of the two sides
     * says something, and every song is counted only once, because a station
     * may write the same name again and again while the song plays.</p>
     */
    private void countAgreement(String key, long now, boolean audioKey) {
        if (platformKey.isEmpty() || (audioKey && !audioKeyCoversPlatformKey(key, platformKey))) {
            return;
        }
        AudioSongBoundaryDetector.Boundary match = null;
        for (AudioSongBoundaryDetector.Boundary boundary : boundaries.boundaries()) {
            if (audioKeyCoversPlatformKey(boundary.songKey, platformKey)) {
                match = boundary;
            }
        }
        if (match == null) {
            return;
        }
        if (now - match.at > ANCHOR_LEASE_MS) {
            return;
        }
        if (!corroboratedSongs.add(platformKey)) {
            return;
        }
        corroborations++;
    }

    /**
     * Whether the song of the outside service is the song that plays now,
     * proven by the timing of the station and not by the text.
     *
     * <p>Some services write the name of a song in a way that the stream does
     * not write it, so the two texts cannot be compared. The service also
     * says when the song started. The delay of the station - the distance
     * between the song changes of the service and the song changes of the
     * audio - is the same for every song of the station, so it can be
     * measured from the songs that both sides name alike. With that delay
     * known, the start time of the service says in which place of the audio
     * the song begins, and the song that the stream announced at that place
     * is the song that plays.</p>
     *
     * @param exactStart the time the service gave for the start of the song, 0 when it gave none
     * @param now        the moment the question is asked
     */
    public boolean verifiedByDelay(long exactStart, long now) {
        if (exactStart <= 0 || playbackStartEpoch <= 0) {
            return false;
        }
        List<Long> positions = announcementPositions();
        if (positions.size() < ExternalTimelineAligner.MIN_MATCHES) {
            return false;
        }
        ExternalTimelineAligner.Alignment alignment = ExternalTimelineAligner.fit(timeline.entries(),
                positions, playbackStartEpoch, DELAY_TOLERANCE_MS);
        if (!alignment.isReliable()) {
            return false;
        }
        AudioSongBoundaryDetector.Boundary latest = latestAnnouncement();
        if (latest == null) {
            return false;
        }
        long place = exactStart - playbackStartEpoch - alignment.offsetMillis;
        if (Math.abs(latest.positionMillis - place) > DELAY_TOLERANCE_MS) {
            return false;
        }
        return now - latest.at <= ANCHOR_LEASE_MS;
    }

    /**
     * The last announcement of the stream.
     */
    private AudioSongBoundaryDetector.Boundary latestAnnouncement() {
        return boundaries.latest();
    }

    /**
     * Whether the song of the outside service is the song that plays now.
     *
     * <p>Three things have to hold. The service has to name the song that the
     * stream announced last, because a stream that already announced another
     * song shows that the service is behind. The service has to have agreed
     * with the stream at least twice before, at two different songs. And the
     * announcement of the stream has to be recent enough to still be the song
     * that plays.</p>
     *
     * @param songArtist the artist of the song, as the normalisation found it
     * @param songTitle  the name of the song, as the normalisation found it
     * @param now        the moment the question is asked
     */
    public boolean verifiedByAnnouncement(String songArtist, String songTitle, long now) {
        String key = songKey(songArtist, songTitle);
        if (key.isEmpty() || !key.equals(platformKey)) {
            return false;
        }
        if (corroborations < MIN_CORROBORATIONS) {
            return false;
        }
        AudioSongBoundaryDetector.Boundary latest = latestAnnouncement();
        if (latest == null || !audioKeyCoversPlatformKey(latest.songKey, key)) {
            return false;
        }
        return now - latest.at <= ANCHOR_LEASE_MS;
    }

    /**
     * How many song changes of the station the service and the stream agreed
     * on.
     */
    public int corroborations() {
        return corroborations;
    }

    /**
     * The song the outside service names now, empty when it named none.
     */
    public String platformKey() {
        return platformKey;
    }

    /**
     * The places in the audio where the stream named a song.
     */
    public List<Long> announcementPositions() {
        return boundaries.positions();
    }

    /**
     * The songs of the outside service, with the times it gave for them.
     */
    public ExternalSongTimeline timeline() {
        return timeline;
    }

    public boolean verify(NormalizedTrackMetadata external, long now) {
        return verify(external, now, "");
    }

    /**
     * Which proof holds for the song of an outside service.
     *
     * <p>This is the one place where the proofs are tried, so that the
     * decision that the player shows and the decision that the log reports
     * can never be two different decisions.</p>
     *
     * @param external            the song of the outside service
     * @param now                 the moment the question is asked
     * @param sourceBinding       the key that says which source the song came from
     * @param exactStart          the time the service gave for the start of the song, 0 when it gave none
     * @param requiresAudioIdentity whether the source still has to be tied to the audio of the player
     * @return the proof that holds, {@link Proof#NONE} when none holds
     */
    public Proof proof(NormalizedTrackMetadata external, long now, String sourceBinding,
                       long exactStart, boolean requiresAudioIdentity) {
        if (external == null || !station.equals(external.getStationId())) {
            return Proof.NONE;
        }
        // The tags of the stream come out of the audio itself, so they are the
        // strongest proof there is.
        if (verify(external, now, sourceBinding)
                && (!requiresAudioIdentity || proxyIdentityCorroborated())) {
            return Proof.NATIVE_TAG;
        }
        // The stream announced the song and the service agrees with it, twice.
        if (verifiedByAnnouncement(external.getSongArtist(), external.getSongTitle(), now)) {
            return Proof.ANNOUNCEMENT;
        }
        // The service gave the time of the song and the measured delay of the
        // station lines that time up with the audio.
        if (verifiedByDelay(exactStart, now)) {
            return Proof.DELAY;
        }
        return Proof.NONE;
    }

    public boolean verify(NormalizedTrackMetadata external, long now, String sourceBinding) {
        if (external == null || !station.equals(external.getStationId())) return false;
        if (!binding.equals(sourceBinding)) {
            offsets.clear(); paired.clear(); correlatedTransitions.clear(); binding = sourceBinding;
        }
        String key = key(external);
        if (external.getEventStamp() > 0) {
            for (Anchor anchor : transitions) {
                String pair = key + "\0" + external.getEventStamp();
                if (audioKeyCoversPlatformKey(anchor.key, key) && !paired.contains(pair)) {
                    long offset = anchor.at - external.getEventStamp();
                    if (offset >= 0 && offset <= 120_000) {
                        if (offsets.size() >= 8) offsets.remove(0);
                        offsets.add(offset);
                        if (paired.size() >= 64) paired.clear();
                        paired.add(pair);
                    }
                }
            }
        }
        // Exact current artist AND title from this player's audio, with a short lease.
        // A learned delay is diagnostic evidence only; it never authorizes speculative future tags.
        boolean matched = !external.getSongTitle().isEmpty() && !external.getSongArtist().isEmpty()
                && audioKeyCoversPlatformKey(currentKey, key)
                && now >= audioSeenAt && now - audioSeenAt <= 15_000;
        if (matched) {
            for (Anchor anchor : transitions) {
                if (audioKeyCoversPlatformKey(anchor.key, key)) correlatedTransitions.add(key);
            }
        }
        return matched;
    }

    /** A different advertised port is an unproven proxy alias until three audio transitions agree. */
    public boolean proxyIdentityCorroborated() { return correlatedTransitions.size() >= 3; }

    public long stableDelayMillis() {
        if (offsets.size() < 3) return -1;
        long low = Long.MAX_VALUE, high = Long.MIN_VALUE, total = 0;
        for (long offset : offsets) { low = Math.min(low, offset); high = Math.max(high, offset); total += offset; }
        return high - low <= 5000 ? total / offsets.size() : -1;
    }

    public void reset() {
        transitions.clear(); offsets.clear(); paired.clear(); correlatedTransitions.clear(); binding = "";
        currentKey = ""; station = ""; audioSeenAt = 0;
        boundaries.reset(); platformKey = ""; corroborations = 0;
        corroboratedSongs.clear();
        timeline.reset();
    }

    private static String key(NormalizedTrackMetadata value) {
        return songKey(value.getSongArtist(), value.getSongTitle());
    }

    /**
     * The identity of a song, so that the two sides of the proof can be
     * compared.
     *
     * <p>The name is read back into the shape it was written in, so that a
     * service and a stream that wrote the same song in two ways are still
     * recognised as the same song. The proof compares the identity of the
     * song, not the order in which a stream happened to write the two names:
     * KEXP sometimes writes {@code Artist - Title} and sometimes
     * {@code Title - Artist} for the same broadcast, and the name of the album
     * can follow them. A reversal or an added album is bad text of the stream,
     * not another song. The values that the user and the scrobblers see are
     * not changed.</p>
     */
    public static String songKey(String songArtist, String songTitle) {
        StringBuilder out = new StringBuilder();
        addSongKeyParts(out, songArtist);
        addSongKeyParts(out, songTitle);
        return out.toString();
    }

    /**
     * Adds the separator parts of a name in the order in which the stream
     * wrote them. The normalisation always cuts at the first separator, so
     * the field it calls the artist is the first stream part and the field it
     * calls the title carries the following parts. Keeping that order lets
     * the proof tell the first two fields of the stream - the song and the
     * artist in one order or the other - apart from a following album.
     */
    private static void addSongKeyParts(StringBuilder out, String text) {
        String key = SongIdentity.key(text);
        if (key.isEmpty()) {
            return;
        }
        for (String part : key.split("\\s+[-\\u2013\\u2014]\\s+")) {
            String clean = part.trim();
            if (clean.isEmpty()) continue;
            if (out.length() > 0) out.append('\0');
            out.append(clean);
        }
    }

    /**
     * Whether two names that both came out of the stream are the same song.
     * Either one can carry an album after the two fields of the song.
     */
    private static boolean sameAudioKey(String left, String right) {
        return audioKeyCoversPlatformKey(left, right) || audioKeyCoversPlatformKey(right, left);
    }

    /**
     * Whether the key of the audio covers the structured key of a platform.
     *
     * <p>The first fields of the stream have to be exactly the artist and the
     * title, in either order. A stream may add the album after them; those
     * additional fields are not part of the identity of the song. A part of a
     * real title is not ignored: the structured title is split in the same
     * way, so every one of its parts is required inside the fields that are
     * compared.</p>
     */
    private static boolean audioKeyCoversPlatformKey(String audioKey, String platformKey) {
        if (audioKey == null || platformKey == null || audioKey.isEmpty() || platformKey.isEmpty()) {
            return false;
        }
        if (audioKey.equals(platformKey)) {
            return true;
        }
        java.util.List<String> audio = keyParts(audioKey);
        java.util.List<String> platform = keyParts(platformKey);
        if (audio.size() < platform.size()) {
            return false;
        }
        boolean[] used = new boolean[platform.size()];
        for (String needed : platform) {
            boolean found = false;
            for (int i = 0; i < platform.size(); i++) {
                if (!used[i] && keyPartEquals(needed, audio.get(i))) {
                    used[i] = true;
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether two parts of a key are the same.
     *
     * <p>KEXP writes the Unicode replacement character into its stream when
     * the name of an artist contains a letter outside of ASCII, for example
     * {@code G�S} where the station API writes {@code GÅS}. The stream has
     * already lost the letter, so no encoding repair can bring it back. The
     * mark is therefore read as the one missing letter it stands for. It is
     * not a general wildcard: the length and every other letter still have
     * to agree, and the title of the song has to agree as well.</p>
     */
    private static boolean keyPartEquals(String left, String right) {
        if (left.equals(right)) {
            return true;
        }
        if (left.length() != right.length()) {
            return false;
        }
        boolean replaced = false;
        for (int i = 0; i < left.length(); i++) {
            char a = left.charAt(i);
            char b = right.charAt(i);
            if (a == b) {
                continue;
            }
            if (a == '\ufffd' || b == '\ufffd') {
                replaced = true;
                continue;
            }
            return false;
        }
        return replaced;
    }

    private static java.util.List<String> keyParts(String key) {
        java.util.List<String> out = new ArrayList<>();
        int start = 0;
        while (start <= key.length()) {
            int end = key.indexOf('\0', start);
            if (end < 0) {
                out.add(key.substring(start));
                break;
            }
            out.add(key.substring(start, end));
            start = end + 1;
        }
        return out;
    }
}
