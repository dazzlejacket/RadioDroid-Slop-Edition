package net.programmierecke.radiodroid2.utils;

import android.os.Looper;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Existing-network callback only: no settings or user data are changed. */
public class NetworkMonitorContractTest {
    @Test public void connectivityCallbackIsDeliveredOnTheApplicationMainThread() throws Exception {
        NetworkMonitor monitor = new NetworkMonitor();
        CountDownLatch received = new CountDownLatch(1);
        AtomicReference<Looper> callbackLooper = new AtomicReference<>();
        android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        try {
            instrumentation.runOnMainSync(() -> monitor.register(instrumentation.getTargetContext(), () -> {
                callbackLooper.set(Looper.myLooper());
                received.countDown();
            }));
            assertTrue("An internet network must be available for this contract", received.await(10, TimeUnit.SECONDS));
            assertSame(Looper.getMainLooper(), callbackLooper.get());
        } finally {
            instrumentation.runOnMainSync(() -> monitor.unregister(instrumentation.getTargetContext()));
        }
    }
}
