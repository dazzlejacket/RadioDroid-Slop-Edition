package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rules that decide whether a broken stream is retried.
 *
 * <p>Before these rules existed, the load error policy, the stop watchdog and
 * the network monitor each had their own budget, so a stream could be stopped
 * by one of them while another one was still retrying it.</p>
 */
class ReconnectControllerTest {

    @Test
    void aFailingStreamIsReconnectedWhileTheAttemptsAreLeft() {
        ReconnectController controller = new ReconnectController(new RetryPolicy(3, 1000, 30_000));

        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
    }

    @Test
    void thePlaybackGivesUpWhenTheAttemptsAreUsedUp() {
        ReconnectController controller = new ReconnectController(new RetryPolicy(3, 1000, 30_000));

        controller.onStreamFailure(true);
        controller.onStreamFailure(true);

        assertEquals(ReconnectController.Decision.GIVE_UP, controller.onStreamFailure(true));
    }

    @Test
    void theDelayGrowsWithEveryAttempt() {
        ReconnectController controller = new ReconnectController(new RetryPolicy(5, 1000, 30_000));

        controller.onStreamFailure(true);
        assertEquals(1000, controller.getDelayMillis());

        controller.onStreamFailure(true);
        assertEquals(2000, controller.getDelayMillis());

        controller.onStreamFailure(true);
        assertEquals(4000, controller.getDelayMillis());
    }

    @Test
    void aFailureWithoutANetworkDoesNotBurnAnAttempt() {
        ReconnectController controller = new ReconnectController(new RetryPolicy(2, 1000, 30_000));

        for (int i = 0; i < 10; i++) {
            assertEquals(ReconnectController.Decision.WAIT_FOR_NETWORK, controller.onStreamFailure(false));
        }

        // The attempts were not used, so the stream still gets its full budget
        // once the network is back.
        assertEquals(0, controller.getAttempt());
        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
    }

    @Test
    void theNetworkComingBackRestoresTheAttemptBudget() {
        ReconnectController controller = new ReconnectController(new RetryPolicy(3, 1000, 30_000));

        controller.onStreamFailure(true);
        assertEquals(1, controller.getAttempt());

        controller.onNetworkRestored();

        assertEquals(0, controller.getAttempt());
        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
        assertEquals(ReconnectController.Decision.GIVE_UP, controller.onStreamFailure(true));
    }

    @Test
    void aFailureIsIgnoredAfterTheUserPaused() {
        ReconnectController controller = new ReconnectController(new RetryPolicy());

        controller.onUserPaused();

        assertEquals(ReconnectController.Decision.IGNORE, controller.onStreamFailure(true));
    }

    @Test
    void aFailureIsIgnoredAfterTheUserStopped() {
        ReconnectController controller = new ReconnectController(new RetryPolicy());

        controller.onUserStopped();

        assertEquals(ReconnectController.Decision.IGNORE, controller.onStreamFailure(true));
        assertEquals(ReconnectController.Decision.IGNORE, controller.onStreamFailure(false));
    }

    @Test
    void resumingAfterAPauseAllowsTheRetryAgain() {
        ReconnectController controller = new ReconnectController(new RetryPolicy());

        controller.onUserPaused();
        controller.onUserResumed();

        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
    }

    @Test
    void aManualReconnectAlwaysGetsAFreshBudget() {
        ReconnectController controller = new ReconnectController(new RetryPolicy(2, 1000, 30_000));

        controller.onStreamFailure(true);
        assertEquals(ReconnectController.Decision.GIVE_UP, controller.onStreamFailure(true));

        controller.onManualReconnectRequested();

        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
    }

    @Test
    void aManualReconnectWorksAfterTheUserStopped() {
        ReconnectController controller = new ReconnectController(new RetryPolicy());

        controller.onUserStopped();
        controller.onManualReconnectRequested();

        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
    }

    @Test
    void aNewStreamStartsWithAFullBudget() {
        ReconnectController controller = new ReconnectController(new RetryPolicy(2, 1000, 30_000));

        controller.onStreamFailure(true);
        controller.onPlaybackStarted();

        assertEquals(0, controller.getAttempt());
        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
    }

    @Test
    void aNewPolicyReplacesTheBackoff() {
        ReconnectController controller = new ReconnectController(new RetryPolicy(5, 1000, 30_000));

        controller.setPolicy(new RetryPolicy(5, 2000, 60_000));

        controller.onStreamFailure(true);

        assertEquals(2000, controller.getDelayMillis());
        assertEquals(5, controller.getMaxAttempts());
    }

    @Test
    void aNullPolicyKeepsTheCurrentOne() {
        ReconnectController controller = new ReconnectController(new RetryPolicy(5, 1000, 30_000));

        controller.setPolicy(null);

        controller.onStreamFailure(true);

        assertEquals(1000, controller.getDelayMillis());
    }
}
