package net.programmierecke.radiodroid2.utils;

import org.junit.jupiter.api.Test;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class NetworkCallbackDeliveryTest {
    @Test void networkThreadOnlyQueuesAndOwnerThreadRunsTheCallback() throws Exception {
        LinkedBlockingQueue<Runnable> queue = new LinkedBlockingQueue<>();
        NetworkCallbackDelivery delivery = new NetworkCallbackDelivery(queue::add);
        AtomicReference<Thread> calledOn = new AtomicReference<>();
        delivery.activate(() -> calledOn.set(Thread.currentThread()));
        Thread network = new Thread(delivery::available, "network-callback-test");
        network.start();
        network.join();
        assertNull(calledOn.get());
        assertEquals(1, queue.size());
        queue.remove().run();
        assertSame(Thread.currentThread(), calledOn.get());
    }

    @Test void unregisterInvalidatesAnAlreadyQueuedAvailability() {
        LinkedBlockingQueue<Runnable> queue = new LinkedBlockingQueue<>();
        NetworkCallbackDelivery delivery = new NetworkCallbackDelivery(queue::add);
        AtomicInteger calls = new AtomicInteger();
        delivery.activate(calls::incrementAndGet);
        delivery.available();
        delivery.deactivate();
        queue.remove().run();
        assertEquals(0, calls.get());
    }

    @Test void oldAvailabilityCannotResumeANewRegistration() {
        LinkedBlockingQueue<Runnable> queue = new LinkedBlockingQueue<>();
        NetworkCallbackDelivery delivery = new NetworkCallbackDelivery(queue::add);
        AtomicInteger oldCalls = new AtomicInteger();
        AtomicInteger newCalls = new AtomicInteger();
        delivery.activate(oldCalls::incrementAndGet);
        delivery.available();
        delivery.deactivate();
        delivery.activate(newCalls::incrementAndGet);
        queue.remove().run();
        assertEquals(0, oldCalls.get());
        assertEquals(0, newCalls.get());
        delivery.available();
        queue.remove().run();
        assertEquals(1, newCalls.get());
    }

    @Test void availabilityWithoutAnActiveRegistrationDoesNothing() {
        LinkedBlockingQueue<Runnable> queue = new LinkedBlockingQueue<>();
        NetworkCallbackDelivery delivery = new NetworkCallbackDelivery(queue::add);
        delivery.available();
        assertTrue(queue.isEmpty());
    }
}
