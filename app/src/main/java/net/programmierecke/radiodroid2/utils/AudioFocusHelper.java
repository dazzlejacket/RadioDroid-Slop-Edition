package net.programmierecke.radiodroid2.utils;

import android.media.AudioManager;

/**
 * Maps an audio focus change to the action the player has to take.
 *
 * <p>The mapping is kept free of Android dependencies so it can be unit
 * tested. {@link AudioManager} is only referenced for the constants.
 */
public final class AudioFocusHelper {

    /**
     * What has to happen when the audio focus changes.
     */
    public enum FocusAction {
        /** Nothing to do. */
        NONE,
        /** The volume has to be restored to the full volume. */
        RESTORE_VOLUME,
        /** The playback was paused by a transient focus loss and has to continue. */
        RESUME,
        /** The volume has to be lowered (ducking). */
        DUCK,
        /** The playback has to be paused, but may continue when the focus returns. */
        PAUSE_TRANSIENT,
        /** The playback has to be stopped, the focus will not come back. */
        PAUSE
    }

    private AudioFocusHelper() {
    }

    /**
     * Determines the action for the given focus change.
     *
     * @param focusChange                one of the {@link AudioManager} AUDIOFOCUS_* constants
     * @param pausedForTransientLoss     true when the playback is currently paused because
     *                                   the focus was lost transiently
     */
    public static FocusAction actionFor(int focusChange, boolean pausedForTransientLoss) {
        switch (focusChange) {
            case AudioManager.AUDIOFOCUS_GAIN:
                return pausedForTransientLoss ? FocusAction.RESUME : FocusAction.RESTORE_VOLUME;
            case AudioManager.AUDIOFOCUS_LOSS:
                return FocusAction.PAUSE;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                return FocusAction.PAUSE_TRANSIENT;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                return FocusAction.DUCK;
            default:
                return FocusAction.NONE;
        }
    }
}
