package net.programmierecke.radiodroid2.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import android.media.AudioManager;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the audio focus handling of the player service.
 */
class AudioFocusHelperTest {

    @Test
    @DisplayName("A permanent focus loss stops the playback")
    void permanentLossPauses() {
        assertEquals(AudioFocusHelper.FocusAction.PAUSE,
                AudioFocusHelper.actionFor(AudioManager.AUDIOFOCUS_LOSS, false));
    }

    @Test
    @DisplayName("A transient focus loss pauses but allows to continue")
    void transientLossPauses() {
        assertEquals(AudioFocusHelper.FocusAction.PAUSE_TRANSIENT,
                AudioFocusHelper.actionFor(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, false));
    }

    @Test
    @DisplayName("A focus loss that allows ducking only lowers the volume")
    void duckingDoesNotPause() {
        assertEquals(AudioFocusHelper.FocusAction.DUCK,
                AudioFocusHelper.actionFor(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK, false));
    }

    @Test
    @DisplayName("Regaining the focus restores the volume when nothing was paused")
    void gainRestoresVolume() {
        assertEquals(AudioFocusHelper.FocusAction.RESTORE_VOLUME,
                AudioFocusHelper.actionFor(AudioManager.AUDIOFOCUS_GAIN, false));
    }

    @Test
    @DisplayName("Regaining the focus continues a playback that was paused by a transient loss")
    void gainResumesAfterTransientLoss() {
        assertEquals(AudioFocusHelper.FocusAction.RESUME,
                AudioFocusHelper.actionFor(AudioManager.AUDIOFOCUS_GAIN, true));
    }

    @Test
    @DisplayName("An unknown focus change is ignored")
    void unknownChangeIsIgnored() {
        assertEquals(AudioFocusHelper.FocusAction.NONE,
                AudioFocusHelper.actionFor(Integer.MIN_VALUE, false));
        assertEquals(AudioFocusHelper.FocusAction.NONE,
                AudioFocusHelper.actionFor(Integer.MIN_VALUE, true));
    }
}
