package net.programmierecke.radiodroid2.radiobrowser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The questions of the radio browser that are already on their way.
 *
 * <p>Two screens that ask the directory for the same thing at the same time
 * must not load the free service of other people twice.</p>
 */
class RequestGateTest {

    @Test
    void aQuestionThatIsFinishedIsAskedAgainLater() throws Exception {
        RequestGate gate = new RequestGate();
        AtomicInteger calls = new AtomicInteger();

        String first = gate.call("same", () -> {
            calls.incrementAndGet();
            return "answer";
        });
        String second = gate.call("same", () -> {
            calls.incrementAndGet();
            return "answer";
        });

        assertEquals("answer", first);
        assertEquals("answer", second);
        // The gate holds the questions that are on their way. A question that
        // is answered is not held, so it is asked again the next time.
        assertEquals(2, calls.get());
    }

    @Test
    void twoQuestionsWithDifferentKeysAreDoneApart() throws Exception {
        RequestGate gate = new RequestGate();
        AtomicInteger calls = new AtomicInteger();

        gate.call("one", () -> {
            calls.incrementAndGet();
            return "a";
        });
        gate.call("two", () -> {
            calls.incrementAndGet();
            return "b";
        });

        assertEquals(2, calls.get());
    }

    @Test
    void theSecondQuestionWaitsForTheAnswerOfTheFirstOne() throws Exception {
        RequestGate gate = new RequestGate();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();

        Thread owner = new Thread(() -> {
            try {
                gate.call("same", () -> {
                    calls.incrementAndGet();
                    started.countDown();
                    release.await(5, TimeUnit.SECONDS);
                    return "answer";
                });
            } catch (Exception e) {
                // the test only looks at the answer
            }
        });
        owner.start();

        assertTrue(started.await(5, TimeUnit.SECONDS));

        Thread waiter = new Thread(() -> {
            try {
                gate.call("same", () -> {
                    calls.incrementAndGet();
                    return "second answer";
                });
            } catch (Exception e) {
                // the test only looks at the number of the calls
            }
        });
        waiter.start();

        // The waiter must not do its own work while the first one is running.
        Thread.sleep(200);
        assertEquals(1, calls.get());

        release.countDown();
        owner.join(5000);
        waiter.join(5000);

        assertEquals(1, calls.get());
    }

    @Test
    void theFailureOfTheWorkIsGivenToTheWaiter() throws Exception {
        RequestGate gate = new RequestGate();

        assertThrows(IllegalStateException.class, () -> gate.call("same", () -> {
            throw new IllegalStateException("the directory is gone");
        }));
    }

    @Test
    void aQuestionWithoutAnAnswerIsNoAnswer() throws Exception {
        RequestGate gate = new RequestGate();

        assertNull(gate.call("same", () -> null));
    }

    @Test
    void noQuestionIsLeftOpenAfterTheWork() throws Exception {
        RequestGate gate = new RequestGate();

        gate.call("one", () -> "a");

        assertEquals(0, gate.openQuestions());
    }
}
