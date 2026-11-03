package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The rules of the list of the entries that the app has left open.
 */
class RecordingJournalTest {

    /**
     * A list that is kept in the memory.
     */
    private static final class MemoryStore implements RecordingJournal.Store {
        private final List<String> uris = new ArrayList<>();

        @Override
        public String[] read() {
            return uris.toArray(new String[0]);
        }

        @Override
        public void write(String[] written) {
            uris.clear();
            uris.addAll(Arrays.asList(written));
        }
    }

    @Test
    public void aNewJournalKnowsNothing() {
        final RecordingJournal journal = new RecordingJournal(new MemoryStore());

        assertTrue(journal.pendingUris().isEmpty());
    }

    @Test
    public void anEntryIsWrittenDown() {
        final RecordingJournal journal = new RecordingJournal(new MemoryStore());

        journal.remember("content://media/external/audio/media/12");

        assertEquals(1, journal.pendingUris().size());
        assertTrue(journal.knows("content://media/external/audio/media/12"));
    }

    @Test
    public void anEntryIsWrittenDownOnlyOnce() {
        final RecordingJournal journal = new RecordingJournal(new MemoryStore());

        journal.remember("content://media/external/audio/media/12");
        journal.remember("content://media/external/audio/media/12");

        assertEquals(1, journal.pendingUris().size());
    }

    @Test
    public void anEntryIsForgotten() {
        final RecordingJournal journal = new RecordingJournal(new MemoryStore());

        journal.remember("content://media/external/audio/media/12");
        journal.forget("content://media/external/audio/media/12");

        assertTrue(journal.pendingUris().isEmpty());
        assertFalse(journal.knows("content://media/external/audio/media/12"));
    }

    @Test
    public void anEntryThatIsNotWrittenDownStaysUnknown() {
        final RecordingJournal journal = new RecordingJournal(new MemoryStore());

        journal.forget("content://media/external/audio/media/12");

        assertTrue(journal.pendingUris().isEmpty());
    }

    @Test
    public void severalEntriesAreKept() {
        final RecordingJournal journal = new RecordingJournal(new MemoryStore());

        journal.remember("content://media/external/audio/media/12");
        journal.remember("content://media/external/audio/media/13");
        journal.forget("content://media/external/audio/media/12");

        assertEquals(1, journal.pendingUris().size());
        assertTrue(journal.knows("content://media/external/audio/media/13"));
    }

    @Test
    public void nothingIsWrittenDownWhenTheEntryIsEmpty() {
        final RecordingJournal journal = new RecordingJournal(new MemoryStore());

        journal.remember(null);
        journal.remember("");
        journal.forget(null);
        journal.forget("");

        assertTrue(journal.pendingUris().isEmpty());
    }

    @Test
    public void theListSurvivesANewJournal() {
        final MemoryStore store = new MemoryStore();

        new RecordingJournal(store).remember("content://media/external/audio/media/12");

        // The app starts again: the list is still there.
        final RecordingJournal journal = new RecordingJournal(store);
        assertEquals(1, journal.pendingUris().size());
    }

    @Test
    public void aBrokenListDoesNotBreakTheJournal() {
        final RecordingJournal journal = new RecordingJournal(new RecordingJournal.Store() {
            @Override
            public String[] read() {
                return new String[]{null, "", "content://media/external/audio/media/12"};
            }

            @Override
            public void write(String[] uris) {
                // Nothing is kept.
            }
        });

        assertEquals(1, journal.pendingUris().size());
    }

    @Test
    public void theListOfTheStoreIsNotShared() {
        final Set<String> uris = new LinkedHashSet<>();
        uris.add("content://media/external/audio/media/12");

        final RecordingJournal journal = new RecordingJournal(new RecordingJournal.Store() {
            @Override
            public String[] read() {
                return uris.toArray(new String[0]);
            }

            @Override
            public void write(String[] written) {
                uris.clear();
                uris.addAll(Arrays.asList(written));
            }
        });

        journal.forget("content://media/external/audio/media/12");

        assertTrue(journal.pendingUris().isEmpty());
    }
}
