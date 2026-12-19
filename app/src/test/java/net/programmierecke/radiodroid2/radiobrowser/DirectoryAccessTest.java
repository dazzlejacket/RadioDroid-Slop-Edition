package net.programmierecke.radiodroid2.radiobrowser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The rules of the way the app asks the radio browser for something.
 *
 * <p>These rules decide whether the app hammers a mirror that is broken, and
 * whether the app is still usable while the directory of the radio browser is
 * gone.</p>
 */
class DirectoryAccessTest {

    private static final String MIRROR = "de1.api.radio-browser.info";
    private static final String OTHER = "nl1.api.radio-browser.info";

    /** The time of the app, moved by hand. */
    private static final class TestClock implements DirectoryAccess.Clock {
        private long now = 0L;

        @Override
        public long now() {
            return now;
        }

        void move(long millis) {
            now += millis;
        }
    }

    /** The mirrors that were asked, and what they answer. */
    private static final class FakeDirectory implements DirectoryAccess.Question {
        final List<String> asked = new ArrayList<>();
        final List<String> broken;

        FakeDirectory(List<String> broken) {
            this(broken, "answer of ");
        }

        FakeDirectory(List<String> broken, String answerPrefix) {
            this.broken = new ArrayList<>(broken);
            this.answerPrefix = answerPrefix;
        }

        private final String answerPrefix;

        @Override
        public DirectoryAccess.Result ask(String mirror) {
            asked.add(mirror);
            if (broken.contains(mirror)) {
                return new DirectoryAccess.Result(null, true);
            }
            if (answerPrefix == null) {
                // The mirror answers that it has nothing to say.
                return new DirectoryAccess.Result(null, false);
            }
            return new DirectoryAccess.Result(answerPrefix + mirror, false);
        }
    }

    /** The answer that was kept from the last time. */
    private static final class KeptAnswer implements DirectoryAccess.Cached {
        private final String body;

        KeptAnswer(String body) {
            this.body = body;
        }

        @Override
        public String cached() {
            return body;
        }
    }

    private DirectoryAccess access(TestClock clock, int maxAttempts) {
        return new DirectoryAccess(new MirrorCircuit(1, 1000L, 8000L),
                new RequestGate(), maxAttempts, clock);
    }

    @Test
    void theMirrorThatAnswersIsUsed() {
        TestClock clock = new TestClock();
        DirectoryAccess access = access(clock, 3);
        FakeDirectory directory = new FakeDirectory(Arrays.asList(MIRROR));

        DirectoryAccess.Answer answer = access.ask("key", Arrays.asList(MIRROR, OTHER),
                directory, new KeptAnswer(null));

        assertNotNull(answer);
        assertEquals(OTHER, answer.getMirror());
        assertEquals("answer of " + OTHER, answer.getBody());
        assertFalse(answer.isFromCache());
        assertEquals(2, answer.getAttempts());
        assertEquals(1, answer.getFailures());
    }

    @Test
    void aBrokenMirrorIsNotAskedAgainForTheNextQuestion() {
        TestClock clock = new TestClock();
        DirectoryAccess access = access(clock, 3);
        FakeDirectory directory = new FakeDirectory(Arrays.asList(MIRROR));

        access.ask("one", Arrays.asList(MIRROR), directory, new KeptAnswer(null));
        assertEquals(1, directory.asked.size());

        // The mirror is in its pause now, so the network is not asked again.
        access.ask("two", Arrays.asList(MIRROR), directory, new KeptAnswer(null));

        assertEquals(1, directory.asked.size());
    }

    @Test
    void theMirrorIsAskedAgainAfterItsPauseIsOver() {
        TestClock clock = new TestClock();
        DirectoryAccess access = access(clock, 3);
        FakeDirectory directory = new FakeDirectory(Arrays.asList(MIRROR));

        access.ask("one", Arrays.asList(MIRROR), directory, new KeptAnswer(null));
        clock.move(1000L);
        access.ask("two", Arrays.asList(MIRROR), directory, new KeptAnswer(null));

        assertEquals(2, directory.asked.size());
    }

    @Test
    void theKeptAnswerIsUsedWhenTheDirectoryCannotBeReached() {
        TestClock clock = new TestClock();
        DirectoryAccess access = access(clock, 3);
        FakeDirectory directory = new FakeDirectory(Arrays.asList(MIRROR));

        DirectoryAccess.Answer answer = access.ask("one", Arrays.asList(MIRROR),
                directory, new KeptAnswer("the answer of the last time"));

        assertNotNull(answer);
        assertTrue(answer.isFromCache());
        assertEquals("the answer of the last time", answer.getBody());
        assertNull(answer.getMirror());
    }

    @Test
    void withoutAKeptAnswerThereIsNoAnswerAtAll() {
        TestClock clock = new TestClock();
        DirectoryAccess access = access(clock, 3);
        FakeDirectory directory = new FakeDirectory(Arrays.asList(MIRROR));

        DirectoryAccess.Answer answer = access.ask("one", Arrays.asList(MIRROR),
                directory, new KeptAnswer(null));

        assertNull(answer);
    }

    @Test
    void theNumberOfTheAttemptsIsBounded() {
        TestClock clock = new TestClock();
        DirectoryAccess access = access(clock, 2);
        FakeDirectory directory = new FakeDirectory(Arrays.asList(MIRROR, OTHER));

        access.ask("one", Arrays.asList(MIRROR, OTHER), directory, new KeptAnswer(null));

        assertEquals(2, directory.asked.size());
    }

    @Test
    void aMirrorThatKnowsNothingIsAHealthyMirror() {
        TestClock clock = new TestClock();
        DirectoryAccess access = access(clock, 3);
        // The mirror answers that it does not know the station. That is an
        // answer and not a failure, so the mirror is not put into its pause.
        FakeDirectory directory = new FakeDirectory(Arrays.asList(), null);

        DirectoryAccess.Answer answer = access.ask("one", Arrays.asList(MIRROR),
                directory, new KeptAnswer(null));

        assertNotNull(answer);
        assertNull(answer.getBody());
        assertFalse(answer.isFromCache());
        assertTrue(access.getCircuit().allows(MIRROR, clock.now()));
    }

    @Test
    void aMirrorThatAnswersWithAnErrorIsAHealthyMirror() {
        TestClock clock = new TestClock();
        DirectoryAccess access = access(clock, 3);
        // A mirror that answers with the code 404 knows the station not, and
        // it is not broken.
        FakeDirectory directory = new FakeDirectory(Arrays.asList(), null);

        access.ask("one", Arrays.asList(MIRROR), directory, new KeptAnswer(null));

        assertTrue(access.getCircuit().allows(MIRROR, clock.now()));
        assertEquals(0, access.getCircuit().failureCount(MIRROR));
    }

    @Test
    void twoQuestionsThatRunAtTheSameTimeAreAskedOnlyOnce() throws Exception {
        TestClock clock = new TestClock();
        DirectoryAccess access = access(clock, 3);
        FakeDirectory directory = new FakeDirectory(Arrays.asList());
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        Thread owner = new Thread(() -> {
            try {
                access.ask("same", Arrays.asList(MIRROR), mirror -> {
                    started.countDown();
                    release.await(5, TimeUnit.SECONDS);
                    return new DirectoryAccess.Result("answer of " + mirror, false);
                }, new KeptAnswer(null));
            } catch (Exception e) {
                // the test only looks at the number of the questions
            }
        });
        owner.start();
        assertTrue(started.await(5, TimeUnit.SECONDS));

        Thread waiter = new Thread(() -> {
            try {
                access.ask("same", Arrays.asList(MIRROR), mirror -> {
                    directory.asked.add(mirror);
                    return new DirectoryAccess.Result("second answer", false);
                }, new KeptAnswer(null));
            } catch (Exception e) {
                // the test only looks at the number of the questions
            }
        });
        waiter.start();

        Thread.sleep(200);
        release.countDown();
        owner.join(5000);
        waiter.join(5000);

        // The second question waited for the first one instead of asking the
        // network of the directory a second time.
        assertEquals(0, directory.asked.size());
    }

    @Test
    void aMirrorThatAnswersIsHealthyAgain() {
        TestClock clock = new TestClock();
        DirectoryAccess access = access(clock, 3);
        FakeDirectory directory = new FakeDirectory(Arrays.asList(MIRROR));

        access.ask("one", Arrays.asList(MIRROR), directory, new KeptAnswer(null));
        assertFalse(access.getCircuit().allows(MIRROR, clock.now()));

        // The mirror comes back.
        directory.broken.clear();
        clock.move(1000L);
        DirectoryAccess.Answer answer = access.ask("two", Arrays.asList(MIRROR),
                directory, new KeptAnswer(null));

        assertNotNull(answer);
        assertEquals(MIRROR, answer.getMirror());
        assertTrue(access.getCircuit().allows(MIRROR, clock.now()));
    }

    @Test
    void incompleteBatchTriesAnotherMirrorWithoutPenalizingTheFirst() {
        TestClock clock = new TestClock();
        DirectoryAccess directory = access(clock, 2);
        DirectoryAccess.Answer answer = directory.ask("byuuid", Arrays.asList(MIRROR, OTHER),
                mirror -> MIRROR.equals(mirror)
                        ? new DirectoryAccess.Result("partial", false, true)
                        : new DirectoryAccess.Result("complete", false),
                () -> null);
        assertNotNull(answer);
        assertEquals("complete", answer.getBody());
        assertEquals(2, answer.getAttempts());
        assertEquals(0, answer.getFailures());
        assertTrue(directory.getCircuit().allows(MIRROR, clock.now()));
    }
}
