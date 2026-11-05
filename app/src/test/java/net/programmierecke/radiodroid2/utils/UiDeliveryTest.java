package net.programmierecke.radiodroid2.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The rule that decides on which thread the observers of a list are told
 * about a change.
 *
 * <p>The observers of a list update views, and a view may only be touched by
 * the thread that created it. The lists of the app are changed from more than
 * one thread, so the observers have to be called on the thread of the user
 * interface, whichever thread changed the list.</p>
 *
 * <p>Before the rule was in place, a change of the list of the history that
 * came from another thread went straight into the recycler of the screen and
 * ended the app with {@code CalledFromWrongThreadException} when the screen
 * was turned.</p>
 */
class UiDeliveryTest {

    /** A handover that only remembers the work instead of running it. */
    private static final class CollectingHandover implements UiDelivery.Handover {
        final List<Runnable> handedOver = new ArrayList<>();

        @Override
        public void handOver(Runnable work) {
            handedOver.add(work);
        }
    }

    @Test
    void workOnTheThreadOfTheUserInterfaceRunsRightAway() {
        final CollectingHandover handover = new CollectingHandover();
        final Thread uiThread = Thread.currentThread();
        final UiDelivery delivery = new UiDelivery(handover, uiThread);
        final boolean[] ran = new boolean[1];

        delivery.deliver(() -> ran[0] = true);

        assertTrue(ran[0], "the work has to run right away on the thread of the user interface");
        assertTrue(handover.handedOver.isEmpty(), "nobody may be waited for on the thread of the user interface");
    }

    @Test
    void workFromAnotherThreadIsHandedOver() {
        final CollectingHandover handover = new CollectingHandover();
        final Thread uiThread = new Thread();
        final UiDelivery delivery = new UiDelivery(handover, uiThread);
        final boolean[] ran = new boolean[1];

        delivery.deliver(() -> ran[0] = true);

        assertFalse(ran[0], "the work may not run on the thread that changed the list");
        assertEquals(1, handover.handedOver.size(), "the work has to be handed over once");
    }

    @Test
    void theHandedOverWorkIsTheWorkThatWasAskedFor() {
        final CollectingHandover handover = new CollectingHandover();
        final Thread uiThread = new Thread();
        final UiDelivery delivery = new UiDelivery(handover, uiThread);
        final AtomicBoolean ran = new AtomicBoolean();

        delivery.deliver(() -> ran.set(true));

        assertNotNull(handover.handedOver.get(0), "the work has to be handed over");
        handover.handedOver.get(0).run();

        assertTrue(ran.get(), "the work that was handed over is the work that has to run");
    }

    @Test
    void anotherThreadIsNotTheThreadOfTheUserInterface() throws Exception {
        final CollectingHandover handover = new CollectingHandover();
        final Thread uiThread = Thread.currentThread();
        final UiDelivery delivery = new UiDelivery(handover, uiThread);
        final AtomicReference<Boolean> isUiThread = new AtomicReference<>();

        final Thread worker = new Thread(() -> isUiThread.set(delivery.isUiThread()));
        worker.start();
        worker.join(5000);

        assertFalse(isUiThread.get(), "another thread is not the thread of the user interface");
    }

    @Test
    void theWorkRunsOnTheThreadOfTheUserInterfaceWhenItComesFromAThreadThatWorks() throws Exception {
        final AtomicReference<Thread> threadOfTheWork = new AtomicReference<>();
        final Thread uiThread = Thread.currentThread();

        // The handover of the app puts the work into the queue of the thread
        // of the user interface, and that thread runs it.
        final BlockingQueue<Runnable> queue = new LinkedBlockingQueue<>();
        final UiDelivery delivery = new UiDelivery(work -> {
            try {
                queue.put(work);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }, uiThread);

        final Thread worker = new Thread(() -> delivery.deliver(() ->
                threadOfTheWork.set(Thread.currentThread())));
        worker.start();
        worker.join(5000);

        final Runnable work = queue.poll(5, TimeUnit.SECONDS);
        assertNotNull(work, "the work has to be handed over to the thread of the user interface");

        work.run();

        assertEquals(uiThread, threadOfTheWork.get(),
                "the work has to run on the thread of the user interface");
    }
}
