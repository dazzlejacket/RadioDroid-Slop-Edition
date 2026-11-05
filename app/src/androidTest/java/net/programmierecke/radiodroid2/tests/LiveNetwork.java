package net.programmierecke.radiodroid2.tests;

/**
 * The checks that need the real network of the phone.
 *
 * <p>The checks of the workspace are hermetic: the requests of the app go to
 * a server of the checks, and the data lives in the database and in the
 * preferences of the checks. A check that needs the stations of the real
 * internet - a check of the streams of the radio stations - carries this
 * mark, and it is left out of the hermetic run.</p>
 *
 * <p>The run with the real network is a run of its own:</p>
 *
 * <pre>
 * gradlew connectedFreeDebugAndroidTest -PliveNetworkTests
 * </pre>
 */
public interface LiveNetwork {
    // A mark and nothing else.
}
