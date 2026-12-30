package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.programmierecke.radiodroid2.database.station.StationEntity;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class FolderTilePlannerTest {

    private static StationEntity station(String uuid, String artwork) {
        StationEntity station = new StationEntity();
        station.stationUuid = uuid;
        station.iconUrl = artwork;
        return station;
    }

    @Test
    void aFolderTileCountsItsWholeBranchAndUsesTheFirstArtwork() {
        List<FolderTreeBuilder.FolderItem> folders = Arrays.asList(
                new FolderTreeBuilder.FolderItem("root", "Root", null, 0),
                new FolderTreeBuilder.FolderItem("child", "Child", "root", 0),
                new FolderTreeBuilder.FolderItem("other", "Other", null, 0));
        Map<String, List<StationEntity>> stations = new HashMap<>();
        stations.put("root", Collections.singletonList(station("a", null)));
        stations.put("child", Arrays.asList(station("b", "https://example.org/b.png"),
                station("b", "https://example.org/duplicate.png")));
        stations.put("other", Collections.singletonList(station("c", "https://example.org/c.png")));

        FolderTilePlanner.Summary summary = FolderTilePlanner.summarize("root", folders, stations);

        assertEquals(2, summary.stationCount);
        assertEquals("https://example.org/b.png", summary.artworkUrl);
        assertEquals(Collections.singletonList("https://example.org/b.png"), summary.artworkUrls);
    }

    @Test
    void aFolderTileCollectsUpToFourDistinctArtworksInOrder() {
        List<FolderTreeBuilder.FolderItem> folders = Collections.singletonList(
                new FolderTreeBuilder.FolderItem("root", "Root", null, 0));
        Map<String, List<StationEntity>> stations = new HashMap<>();
        stations.put("root", Arrays.asList(
                station("a", "https://example.org/a.png"),
                station("b", "https://example.org/b.png"),
                station("c", "https://example.org/a.png"),
                station("d", "https://example.org/d.png"),
                station("e", "https://example.org/e.png"),
                station("f", "https://example.org/f.png")));

        FolderTilePlanner.Summary summary = FolderTilePlanner.summarize("root", folders, stations);

        assertEquals(Arrays.asList(
                "https://example.org/a.png",
                "https://example.org/b.png",
                "https://example.org/d.png",
                "https://example.org/e.png"), summary.artworkUrls);
    }
}
