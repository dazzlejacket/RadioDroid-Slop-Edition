/*
 * Ported from the in-progress-slot decision of radiodroid-desktop commit
 * 94c7edc (GPL-3.0), adapted as a plain Java decision for Android.
 */
package net.programmierecke.radiodroid2.archives.kexp;

/** Decides whether a KEXP schedule row is still being recorded. */
public final class KexpArchiveSlotState {
    private KexpArchiveSlotState() {
    }

    /**
     * The newest started schedule slot is the programme that is on air until
     * the station replaces it with the next slot. A future or malformed start
     * is not an archive in progress.
     */
    public static boolean newestSlotIsInProgress(long startMs, long nowMs, boolean newest) {
        return newest && startMs > 0L && startMs <= nowMs;
    }
}
