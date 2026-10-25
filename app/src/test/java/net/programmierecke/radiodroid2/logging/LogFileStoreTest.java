package net.programmierecke.radiodroid2.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.List;

/**
 * The log file of the app.
 *
 * <p>The lines of the log are written into a file, so the log of a run is
 * still there after the app was closed. The writing happens on its own
 * thread, so the tests wait for the queue to be empty.</p>
 */
class LogFileStoreTest {

    private static final Charset CHARSET = Charset.forName("UTF-8");

    @Test
    void aLineIsWrittenIntoTheFile(@TempDir File folder) {
        File file = new File(folder, "radiodroid.log");
        LogFileStore store = new LogFileStore(file);

        store.write("the first line");
        store.write("the second line");
        assertTrue(store.flush(), "the lines have to be written");

        List<String> lines = store.readTail(10);
        assertEquals(2, lines.size());
        assertEquals("the first line", lines.get(0));
        assertEquals("the second line", lines.get(1));
    }

    @Test
    void theFileIsMadeWhenItIsMissing(@TempDir File folder) {
        File file = new File(folder, "logs/radiodroid.log");
        LogFileStore store = new LogFileStore(file);

        store.write("a line");
        assertTrue(store.flush());

        assertTrue(file.exists(), "the folder of the log file has to be made");
    }

    @Test
    void onlyTheLastLinesAreRead(@TempDir File folder) {
        File file = new File(folder, "radiodroid.log");
        LogFileStore store = new LogFileStore(file);

        for (int i = 1; i <= 5; i++) {
            store.write("line " + i);
        }
        assertTrue(store.flush());

        List<String> lines = store.readTail(2);
        assertEquals(2, lines.size());
        assertEquals("line 4", lines.get(0));
        assertEquals("line 5", lines.get(1));
    }

    @Test
    void aLineWithoutTextIsNotWritten(@TempDir File folder) {
        File file = new File(folder, "radiodroid.log");
        LogFileStore store = new LogFileStore(file);

        store.write(null);
        assertTrue(store.flush());

        assertTrue(store.readTail(10).isEmpty());
    }

    @Test
    void theFileIsRemovedWhenTheLogIsCleared(@TempDir File folder) throws IOException {
        File file = new File(folder, "radiodroid.log");
        LogFileStore store = new LogFileStore(file);
        store.write("a line");
        assertTrue(store.flush());
        assertTrue(file.exists());

        store.delete();
        assertTrue(store.flush());

        assertFalse(file.exists(), "the log file has to be gone");
    }

    @Test
    void aMissingFileIsNotAnError(@TempDir File folder) {
        File file = new File(folder, "radiodroid.log");
        LogFileStore store = new LogFileStore(file);

        assertTrue(store.readTail(10).isEmpty());
    }
}
