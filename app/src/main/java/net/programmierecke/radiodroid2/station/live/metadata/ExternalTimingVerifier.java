package net.programmierecke.radiodroid2.station.live.metadata;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Audio-rendered tags are the timing anchor. HTTP receipt and feed age cannot verify audio. */
public final class ExternalTimingVerifier {
    public static boolean audioTimingActive(boolean playing, boolean behindLive, long lastProgress, long now) {
        return playing && !behindLive && lastProgress > 0 && now >= lastProgress && now - lastProgress <= 4000;
    }

    public static boolean pendingTagIsRecent(long receivedAt, long now) {
        return receivedAt > 0 && now >= receivedAt && now - receivedAt <= 5000;
    }
    private static final class Anchor {
        final String key;
        final long heardAt;
        Anchor(String key, long heardAt) { this.key = key; this.heardAt = heardAt; }
    }
    private final List<Anchor> transitions = new ArrayList<>();
    private final List<Long> offsets = new ArrayList<>();
    private final java.util.Set<String> paired = new java.util.HashSet<>();
    private final java.util.Set<String> correlatedTransitions = new java.util.HashSet<>();
    private String binding = "";
    private String currentKey = "", station = "";
    private long audioSeenAt;

    public void observeAudio(NormalizedTrackMetadata audio, long now) {
        if (audio == null || !audio.hasSong() || audio.getFreshness() != TrackFreshness.VERIFIED
                || audio.getSource().isExternalService()) {
            currentKey = "";
            audioSeenAt = 0;
            return;
        }
        if (!station.equals(audio.getStationId())) { reset(); station = audio.getStationId(); }
        String key = key(audio);
        if (!currentKey.isEmpty() && !currentKey.equals(key)) {
            if (transitions.size() >= 8) transitions.remove(0);
            transitions.add(new Anchor(key, now));
        }
        currentKey = key;
        audioSeenAt = now;
    }

    public boolean verify(NormalizedTrackMetadata external, long now) {
        return verify(external, now, "");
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
                if (anchor.key.equals(key) && !paired.contains(pair)) {
                    long offset = anchor.heardAt - external.getEventStamp();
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
                && currentKey.equals(key) && now >= audioSeenAt && now - audioSeenAt <= 15_000;
        if (matched) {
            for (Anchor anchor : transitions) {
                if (anchor.key.equals(key)) correlatedTransitions.add(key);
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
    }

    private static String key(NormalizedTrackMetadata value) {
        return value.getSongTitle().trim().toLowerCase(Locale.ROOT) + "\0"
                + value.getSongArtist().trim().toLowerCase(Locale.ROOT);
    }
}
