package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import android.content.ContextWrapper;

import net.programmierecke.radiodroid2.GoogleProviderHelper;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The logger must never call itself.
 *
 * <p>Before the fix the logger sent every line back into its own public
 * methods, so the first line of the app ended the app with a
 * {@code StackOverflowError}. These tests run the logger on a thread with a
 * small stack, so a cycle is found in a moment and the test fails with a
 * readable message - no phone and no crash reporter are needed.</p>
 */
class AppLogRecursionTest {

    /** The stack of the test thread. Small enough to find a cycle at once. */
    private static final int STACK_SIZE = 256 * 1024;

    /** A sink that keeps every line it sees. */
    private static final class RecordingSink implements LogSink {
        final List<LogLevel> levels = new ArrayList<>();

        @Override
        public void write(LogLevel level, String tag, String message, Throwable error) {
            levels.add(level);
        }
    }

    private RecordingSink sink;

    @BeforeEach
    void prepare() {
        sink = new RecordingSink();
        AppLog.setSink(sink);
        AppLog.applySetting(LogSetting.ALL);
        AppLog.clear();
    }

    @AfterEach
    void restore() {
        AppLog.setSink(null);
        AppLog.applySetting(LogSetting.NORMAL);
        AppLog.clear();
    }

    /**
     * Runs the given work on a thread with a small stack.
     *
     * @param work the work to do
     * @return the error that stopped the work, null when it went through
     */
    private static Throwable runOnSmallStack(Runnable work) {
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread = new Thread(null, new Runnable() {
            @Override
            public void run() {
                try {
                    work.run();
                } catch (Throwable t) {
                    failure.set(t);
                }
            }
        }, "applog-recursion-test", STACK_SIZE);
        thread.start();
        try {
            thread.join(30_000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return e;
        }
        return failure.get();
    }

    @Test
    void aLineDoesNotCallTheLoggerAgain() {
        Throwable failure = runOnSmallStack(new Runnable() {
            @Override
            public void run() {
                AppLog.i("TAG", "one line");
            }
        });

        assertNull(failure, () -> "the logger called itself: " + failure);
        assertEquals(1, sink.levels.size());
        assertEquals(LogLevel.INFO, sink.levels.get(0));
    }

    @Test
    void everyLevelDoesNotCallTheLoggerAgain() {
        Throwable failure = runOnSmallStack(new Runnable() {
            @Override
            public void run() {
                AppLog.v("TAG", "verbose");
                AppLog.d("TAG", "debug");
                AppLog.i("TAG", "info");
                AppLog.w("TAG", "warn");
                AppLog.e("TAG", "error");
                AppLog.v("TAG", "verbose", new RuntimeException("boom"));
                AppLog.d("TAG", "debug", new RuntimeException("boom"));
                AppLog.i("TAG", "info", new RuntimeException("boom"));
                AppLog.w("TAG", "warn", new RuntimeException("boom"));
                AppLog.e("TAG", "error", new RuntimeException("boom"));
            }
        });

        assertNull(failure, () -> "the logger called itself: " + failure);
        assertEquals(10, sink.levels.size());
    }

    @Test
    void theStackTraceOfAnErrorDoesNotCallTheLoggerAgain() {
        Throwable failure = runOnSmallStack(new Runnable() {
            @Override
            public void run() {
                AppLog.getStackTraceString(new RuntimeException("boom"));
            }
        });

        assertNull(failure, () -> "the logger called itself: " + failure);
    }

    @Test
    void theAnswerAboutALineDoesNotCallTheLoggerAgain() {
        Throwable failure = runOnSmallStack(new Runnable() {
            @Override
            public void run() {
                AppLog.isLoggable("TAG", LogLevel.INFO.getPriority());
            }
        });

        assertNull(failure, () -> "the logger called itself: " + failure);
    }

    @Test
    void aSinkThatLogsWhileItLogsDoesNotRunOutOfStack() {
        int reentrancyBefore = AppLog.getReentrancyCount();
        AppLog.setSink(new LogSink() {
            @Override
            public void write(LogLevel level, String tag, String message, Throwable error) {
                // The sink is broken in the worst way: it logs while it logs.
                AppLog.i("REENTRANT", "a line from inside the sink");
            }
        });

        Throwable failure = runOnSmallStack(new Runnable() {
            @Override
            public void run() {
                AppLog.i("TAG", "the line that starts it all");
            }
        });

        assertNull(failure, () -> "the logger called itself: " + failure);
        assertTrue(AppLog.getReentrancyCount() > reentrancyBefore,
                "the cycle has to be noticed and broken");
        assertTrue(AppLog.getEntries().size() > 1,
                "the lines of the sink have to be kept as well");
    }

    @Test
    void theStartOfTheAppDoesNotRunOutOfStack() {
        // The chain of the crash report: the app prepares the log and asks the
        // google helper, which writes the first line of the app.
        final ContextWrapper context = new ContextWrapper(null);

        Throwable failure = runOnSmallStack(new Runnable() {
            @Override
            public void run() {
                AppLog.init(context);
                GoogleProviderHelper.use(context);
            }
        });

        // The google helper of the play flavour talks to the play services,
        // which are not there in a unit test. That is not what this test is
        // about - only the stack overflow is.
        assertFalse(failure instanceof StackOverflowError,
                () -> "the start of the app ran out of stack: " + failure);
        assertTrue(AppLog.getEntries().size() >= 1,
                "the first line of the app has to be kept");
    }
}
