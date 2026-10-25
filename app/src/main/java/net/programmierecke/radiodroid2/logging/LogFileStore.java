package net.programmierecke.radiodroid2.logging;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Writes the log into a file, so the log is still there after the app was
 * closed and can be handed over to somebody else.
 *
 * <p>The writing happens on its own thread. A line of the log must never
 * slow down the playback, so the writer drops lines when it cannot keep up
 * with the log instead of blocking the caller.</p>
 */
final class LogFileStore {

    /** The size the log file may reach before it is started anew. */
    private static final long MAX_FILE_BYTES = 1024 * 1024;

    private static final Charset CHARSET = Charset.forName("UTF-8");

    private final File file;
    private final ThreadPoolExecutor executor;

    LogFileStore(File file) {
        this.file = file;
        this.executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(2000),
                new ThreadFactory() {
                    @Override
                    public Thread newThread(Runnable runnable) {
                        Thread thread = new Thread(runnable, "RadioDroidLogWriter");
                        thread.setPriority(Thread.MIN_PRIORITY);
                        return thread;
                    }
                },
                new ThreadPoolExecutor.DiscardOldestPolicy());
    }

    /**
     * Adds a line to the log file. The line is written later, so this call
     * returns right away.
     *
     * @param line the line to write
     */
    void write(final String line) {
        if (line == null) {
            return;
        }
        try {
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    appendToFile(line);
                }
            });
        } catch (RuntimeException e) {
            // The log file is a nice to have, it must never break the app.
        }
    }

    /**
     * Waits until all lines that are already known are written.
     *
     * @return true when the file is complete
     */
    boolean flush() {
        try {
            final java.util.concurrent.Future<?> pending = executor.submit(new Runnable() {
                @Override
                public void run() {
                    // Nothing to do, this only makes sure the queue is empty.
                }
            });
            pending.get(2, TimeUnit.SECONDS);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** The file the log is written into. */
    File getFile() {
        return file;
    }

    /**
     * Reads the last lines of the log file.
     *
     * <p>The log of the last run of the app is still in the file when the app
     * starts again. It is read back, so a problem that made the app die is
     * still to be seen.</p>
     *
     * @param maxLines the number of lines that are wanted at most
     * @return the lines of the file, the oldest one first
     */
    List<String> readTail(int maxLines) {
        List<String> lines = new ArrayList<>();
        if (!file.exists()) {
            return lines;
        }
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), CHARSET));
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
                if (lines.size() > maxLines) {
                    lines.remove(0);
                }
            }
        } catch (IOException e) {
            // The log file is a nice to have, it must never break the app.
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException e) {
                    // Nothing that can be done about it.
                }
            }
        }
        return lines;
    }

    /** Removes the log file and everything that belongs to it. */
    void delete() {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                deleteFiles();
            }
        });
    }

    private void appendToFile(String line) {
        Writer writer = null;
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            if (file.exists() && file.length() > MAX_FILE_BYTES) {
                rotate();
            }
            writer = new OutputStreamWriter(new FileOutputStream(file, true), CHARSET);
            writer.write(line);
            writer.write('\n');
            writer.flush();
        } catch (IOException e) {
            // The log file is a nice to have, it must never break the app.
        } finally {
            if (writer != null) {
                try {
                    writer.close();
                } catch (IOException e) {
                    // Nothing that can be done about it.
                }
            }
        }
    }

    private void rotate() {
        File old = new File(file.getAbsolutePath() + ".1");
        if (old.exists() && !old.delete()) {
            // The old file stays, the next rotation tries again.
        }
        File renamed = new File(file.getAbsolutePath() + ".old");
        if (renamed.exists() && !renamed.delete()) {
            // The old file stays, the next rotation tries again.
        }
        if (file.exists()) {
            file.renameTo(renamed);
        }
    }

    private void deleteFiles() {
        if (file.exists()) {
            file.delete();
        }
        File old = new File(file.getAbsolutePath() + ".1");
        if (old.exists()) {
            old.delete();
        }
        File renamed = new File(file.getAbsolutePath() + ".old");
        if (renamed.exists()) {
            renamed.delete();
        }
    }
}
