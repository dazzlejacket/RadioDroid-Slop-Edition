package net.programmierecke.radiodroid2.lyrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.junit.jupiter.api.Test;

import java.util.Collections;

/**
 * The decision what the lyrics sheet shows, and the wiring of the repository
 * that does the lookup.
 */
class LyricsSheetStateTest {

    @Test
    void aTrackWithArtistAndTitleIsLoading() {
        assertEquals(LyricsSheetState.State.LOADING,
                LyricsSheetState.initialState("Pink Floyd", "Money"));
        assertTrue(LyricsSheetState.hasTrackInfo("Pink Floyd", "Money"));
    }

    @Test
    void aMissingArtistIsNoTrack() {
        assertEquals(LyricsSheetState.State.NO_TRACK,
                LyricsSheetState.initialState("", "Money"));
        assertEquals(LyricsSheetState.State.NO_TRACK,
                LyricsSheetState.initialState(null, "Money"));
        assertEquals(LyricsSheetState.State.NO_TRACK,
                LyricsSheetState.initialState("   ", "Money"));
    }

    @Test
    void aMissingTitleIsNoTrack() {
        assertEquals(LyricsSheetState.State.NO_TRACK,
                LyricsSheetState.initialState("Pink Floyd", ""));
        assertEquals(LyricsSheetState.State.NO_TRACK,
                LyricsSheetState.initialState("Pink Floyd", null));
        assertEquals(LyricsSheetState.State.NO_TRACK,
                LyricsSheetState.initialState("Pink Floyd", "  "));
    }

    @Test
    void aResultWithContentIsFound() {
        LyricsResult result = new LyricsResult("Pink Floyd", "Money", null,
                "Money is on the money", null, false, LrclibProvider.ID);

        assertEquals(LyricsSheetState.State.FOUND,
                LyricsSheetState.stateAfterLookup("Pink Floyd", "Money", result));
    }

    @Test
    void anInstrumentalTrackIsFound() {
        LyricsResult result = new LyricsResult("Pink Floyd", "Money", null,
                null, null, true, LrclibProvider.ID);

        assertEquals(LyricsSheetState.State.FOUND,
                LyricsSheetState.stateAfterLookup("Pink Floyd", "Money", result));
    }

    @Test
    void aMissingResultIsNotFound() {
        assertEquals(LyricsSheetState.State.NOT_FOUND,
                LyricsSheetState.stateAfterLookup("Pink Floyd", "Money", null));
    }

    @Test
    void anEmptyResultIsNotFound() {
        LyricsResult result = new LyricsResult("Pink Floyd", "Money", null,
                "   ", null, false, LrclibProvider.ID);

        assertEquals(LyricsSheetState.State.NOT_FOUND,
                LyricsSheetState.stateAfterLookup("Pink Floyd", "Money", result));
    }

    @Test
    void aTrackWithoutArtistStaysNoTrackAfterTheLookup() {
        LyricsResult result = new LyricsResult("Pink Floyd", "Money", null,
                "Money is on the money", null, false, LrclibProvider.ID);

        assertEquals(LyricsSheetState.State.NO_TRACK,
                LyricsSheetState.stateAfterLookup("", "Money", result));
    }

    @Test
    void thePlainLyricsAreShown() {
        LyricsResult result = new LyricsResult("Pink Floyd", "Money", null,
                "  Money is on the money  ", "[00:01.00]ignored", false, LrclibProvider.ID);

        assertEquals("Money is on the money", LyricsSheetState.lyricsText(result));
    }

    @Test
    void theTimeCodesAreRemovedFromTheSyncedLyrics() {
        LyricsResult result = new LyricsResult("Pink Floyd", "Money", null,
                null, "[00:12.00] Money is on the money\n[00:15.50]That is the money",
                false, LrclibProvider.ID);

        assertEquals("Money is on the money\nThat is the money",
                LyricsSheetState.lyricsText(result));
    }

    @Test
    void aResultWithoutAnyTextHasNoText() {
        assertEquals("", LyricsSheetState.lyricsText(null));
    }

    @Test
    void theRepositoryAsksTheProviderAndCachesTheResult() {
        LyricsResult expected = new LyricsResult("Pink Floyd", "Money", null,
                "Money is on the money", null, false, "fake");
        FakeProvider provider = new FakeProvider(expected);
        LyricsRepository repository =
                new LyricsRepository(Collections.singletonList(provider));

        assertEquals(Collections.singletonList("fake"), repository.getProviderIds());

        LyricsResult result = repository.getLyrics("Pink Floyd", "Money", 240);
        assertNotNull(result);
        assertEquals("Money is on the money", result.plainLyrics);
        assertEquals(1, provider.calls);

        // The second lookup comes from the cache.
        assertNotNull(repository.getLyrics("Pink Floyd", "Money", 240));
        assertEquals(1, provider.calls);
    }

    @Test
    void theRepositoryDoesNotLookUpATrackWithoutArtistOrTitle() {
        FakeProvider provider = new FakeProvider(null);
        LyricsRepository repository =
                new LyricsRepository(Collections.singletonList(provider));

        assertNull(repository.getLyrics("", "Money", null));
        assertNull(repository.getLyrics("Pink Floyd", "", null));
        assertEquals(0, provider.calls);
    }

    /**
     * A provider that always answers with the same result.
     */
    private static class FakeProvider implements LyricsProvider {

        private final LyricsResult result;
        int calls = 0;

        FakeProvider(@Nullable LyricsResult result) {
            this.result = result;
        }

        @NonNull
        @Override
        public String getId() {
            return "fake";
        }

        @Nullable
        @Override
        public LyricsResult fetch(@NonNull String artist, @NonNull String track,
                                  @Nullable Integer durationSeconds) {
            calls++;
            return result;
        }
    }
}
