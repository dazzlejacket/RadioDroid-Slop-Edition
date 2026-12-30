/*
 * Ported from the random-archive retry behaviour of radiodroid-desktop
 * commit 94c7edc (GPL-3.0), adapted as a plain Java decision for Android.
 */
package net.programmierecke.radiodroid2.archives;

/**
 * The stable choices of the random-archive button. Keeping the arithmetic in
 * one plain class makes the retry order testable and avoids the undefined
 * negative result of Math.abs(Long.MIN_VALUE).
 */
public final class ArchiveRandomPick {
    private static final String[] QUERIES = {
            "collection:(radio)", "aircheck AND collection:(radioprograms)",
            "collection:(oldtimeradio)", "collection:(etree)"};

    private ArchiveRandomPick() {
    }

    public static String[] queries() {
        return QUERIES.clone();
    }

    public static int positiveModulo(long value, int bound) {
        if (bound <= 0) {
            return 0;
        }
        long result = value % bound;
        return (int) (result < 0L ? result + bound : result);
    }

    public static String query(long seed) {
        return QUERIES[positiveModulo(seed, QUERIES.length)];
    }

    public static int firstIndex(long seed, int episodeCount) {
        return positiveModulo(seed / 7L, episodeCount);
    }

    public static int attempts(int episodeCount) {
        return Math.min(6, Math.max(0, episodeCount));
    }

    public static int indexAt(long seed, int episodeCount, int step) {
        if (episodeCount <= 0) {
            return 0;
        }
        return (firstIndex(seed, episodeCount) + Math.max(0, step)) % episodeCount;
    }
}
