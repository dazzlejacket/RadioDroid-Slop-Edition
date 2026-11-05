package net.programmierecke.radiodroid2.utils;

/**
 * Hands a piece of work over to the thread of the user interface.
 *
 * <p>The rule lives here and nowhere else: <b>the observers of a list of the
 * app are told about a change on the thread of the user interface</b>.</p>
 *
 * <p>The reason is that the observers of a list update views, and a view may
 * only be touched by the thread that created it. The lists of the app are
 * changed from more than one thread - the thread of the user interface, the
 * thread that writes the file of the preferences, the thread that repairs the
 * imported stations and the thread of the checks of the workspace. Before
 * the rule was in place, a change of the list of the history that came from
 * another thread went straight into the recycler of the screen and ended the
 * app with {@code ViewRootImpl$CalledFromWrongThreadException} - the crash
 * that the turning of the screen used to bring with it.</p>
 *
 * <p>Plain Java, so that the rule can be checked in a unit test without a
 * phone. The class does not know anything about Android: the caller gives the
 * way the work is handed over and the thread that is the thread of the user
 * interface.</p>
 */
public final class UiDelivery {

    /** The way the work reaches the thread of the user interface. */
    public interface Handover {
        /**
         * Hands the work over to the thread of the user interface.
         *
         * <p>The work may be run later; the caller of
         * {@link UiDelivery#deliver(Runnable)} must not rely on it having
         * been run when the handover returns.</p>
         */
        void handOver(Runnable work);
    }

    private final Handover handover;
    private final Thread uiThread;

    /**
     * @param handover  the way the work reaches the thread of the user interface.
     * @param uiThread  the thread of the user interface.
     */
    public UiDelivery(Handover handover, Thread uiThread) {
        this.handover = handover;
        this.uiThread = uiThread;
    }

    /**
     * Whether the caller is already on the thread of the user interface.
     */
    public boolean isUiThread() {
        return Thread.currentThread() == uiThread;
    }

    /**
     * Runs the work on the thread of the user interface.
     *
     * <p>When the caller is already on that thread, the work runs right away
     * and nobody is waited for. Otherwise the work is handed over, and it
     * runs later on the thread of the user interface.</p>
     */
    public void deliver(Runnable work) {
        if (isUiThread()) {
            work.run();
        } else {
            handover.handOver(work);
        }
    }
}
