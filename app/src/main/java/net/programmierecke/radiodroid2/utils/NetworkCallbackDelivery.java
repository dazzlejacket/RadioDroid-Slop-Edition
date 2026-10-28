package net.programmierecke.radiodroid2.utils;

import java.util.concurrent.Executor;

/** Delivers availability on its owner's executor and rejects callbacks after unregister. */
final class NetworkCallbackDelivery {
    private final Executor owner;
    private long generation;
    private Runnable callback;

    NetworkCallbackDelivery(Executor owner) {
        this.owner = owner;
    }

    synchronized void activate(Runnable callback) {
        generation++;
        this.callback = callback;
    }

    synchronized void deactivate() {
        generation++;
        callback = null;
    }

    void available() {
        final long expected;
        synchronized (this) {
            if (callback == null) return;
            expected = generation;
        }
        owner.execute(() -> {
            synchronized (NetworkCallbackDelivery.this) {
                if (generation == expected && callback != null) callback.run();
            }
        });
    }
}
