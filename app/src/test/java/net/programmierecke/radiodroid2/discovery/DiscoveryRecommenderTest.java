package net.programmierecke.radiodroid2.discovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

class DiscoveryRecommenderTest {

    private static DiscoveryStation station(
            String id, String name, String tags, String lang,
            int bitrate, int votes, int trend, boolean working, String homepage) {
        return new DiscoveryStation(id, name, tags, lang, "US", "MP3", bitrate, votes, votes * 2, trend, working, homepage);
    }

    @Test
    void buildsWeightedTasteProfileFromFavoritesAndHistoryAndStripsNoiseTags() {
        List<DiscoveryStation> favs = Collections.singletonList(
                station("fav-1", "WFMU", "freeform, indie, music, radio, mp3, 128k", "english", 128, 500, 3, true, "https://wfmu.org")
        );
        List<DiscoveryStation> history = Arrays.asList(
                station("h-1", "KEXP", "indie, alternative, online", "english", 128, 800, 2, true, "https://kexp.org"),
                station("h-2", "WWOZ", "jazz, blues", "english", 128, 400, 1, true, "https://wwoz.org")
        );

        TasteProfile profile = TasteProfile.build(favs, history, Collections.emptyList(), Collections.emptySet(), Collections.emptySet());

        assertFalse(profile.isColdStart());
        assertFalse(profile.likesNewsOrTalk());
        List<TasteProfile.WeightedTerm> top = profile.topTags(5);
        assertEquals("indie", top.get(0).term);
        assertEquals("freeform", top.get(1).term);
        assertEquals(0.0, profile.tagWeight("music"));
        assertEquals(0.0, profile.tagWeight("mp3"));
        assertEquals("WFMU", profile.favoriteExampleForTag("freeform"));
    }

    @Test
    void ranksMatchingMusicStationsAboveUnrelatedNewsTalkAndExcludesFavoritesAndDismissed() {
        DiscoveryStation wfmu = station("fav-wfmu", "WFMU", "freeform, indie, eclectic", "english", 128, 500, 2, true, "https://wfmu.org");
        TasteProfile profile = TasteProfile.build(
                Collections.singletonList(wfmu),
                Collections.emptyList(),
                Collections.emptyList(),
                new HashSet<>(Collections.singletonList("dismissed-1")),
                Collections.emptySet()
        );

        List<DiscoveryStation> candidates = Arrays.asList(
                wfmu, // already favorited -> excluded
                station("dismissed-1", "Dismissed Indie", "freeform, indie", "english", 128, 900, 5, true, "https://dismissed.org"),
                station("broken-1", "Broken Indie", "freeform, indie", "english", 128, 900, 5, false, "https://broken.org"),
                station("fox-news", "Fox News Radio", "news, talk, politics, conservative", "english", 128, 99999, 10, true, "https://foxnews.com"),
                station("match-1", "KFJC 89.7", "freeform, indie, college", "english", 128, 250, 1, true, "https://kfjc.org"),
                station("match-2", "KEXP 90.3", "indie, alternative", "english", 128, 1200, 3, true, "https://kexp.org")
        );

        List<DiscoveryRecommender.Recommendation> ranked = DiscoveryRecommender.rank(profile, candidates, 10);

        assertEquals(2, ranked.size());
        assertEquals("match-1", ranked.get(0).station.id);
        assertTrue(ranked.get(0).reason.contains("Freeform"));
        assertEquals("match-2", ranked.get(1).station.id);
        for (DiscoveryRecommender.Recommendation rec : ranked) {
            assertFalse("fox-news".equals(rec.station.id), "Fox News should not leak into a music listener's For You feed");
            assertFalse("fav-wfmu".equals(rec.station.id));
            assertFalse("dismissed-1".equals(rec.station.id));
            assertFalse("broken-1".equals(rec.station.id));
        }
    }

    @Test
    void capsStationsPerBroadcasterNetworkForDiversity() {
        DiscoveryStation fav = station("fav-1", "Jazz FM", "jazz", "english", 128, 500, 1, true, "https://jazzfm.example");
        TasteProfile profile = TasteProfile.build(
                Collections.singletonList(fav),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptySet(),
                Collections.emptySet()
        );

        List<DiscoveryStation> candidates = Arrays.asList(
                station("c1", "MegaNet Jazz 1", "jazz", "english", 128, 900, 1, true, "https://meganet.example/1"),
                station("c2", "MegaNet Jazz 2", "jazz", "english", 128, 850, 1, true, "https://meganet.example/2"),
                station("c3", "MegaNet Jazz 3", "jazz", "english", 128, 800, 1, true, "https://meganet.example/3"),
                station("c4", "Indie Jazz Co-op", "jazz", "english", 128, 200, 1, true, "https://indiejazz.example")
        );

        List<DiscoveryRecommender.Recommendation> ranked = DiscoveryRecommender.rank(profile, candidates, 10);
        assertEquals(3, ranked.size());
        assertEquals("c4", ranked.get(2).station.id);
    }

    @Test
    void coldStartUsesDiverseDefaultQueryTagsAndProducesReadableReasons() {
        TasteProfile cold = TasteProfile.build(null, null, null, null, null);
        assertTrue(cold.isColdStart());
        List<String> queryTags = DiscoveryRecommender.queryTagsFor(cold, 4);
        assertEquals(4, queryTags.size());
        assertEquals("indie", queryTags.get(0));

        List<DiscoveryRecommender.Recommendation> ranked = DiscoveryRecommender.rank(
                cold,
                Arrays.asList(
                        station("n1", "Big Talk News", "news, talk", "english", 128, 50000, 5, true, "https://talk.example"),
                        station("j1", "Classic Jazz", "jazz", "english", 128, 600, 1, true, "https://jazz.example")
                ),
                5
        );
        assertEquals("j1", ranked.get(0).station.id);
        assertTrue(ranked.get(0).reason.startsWith("Top voted"));
    }
}
