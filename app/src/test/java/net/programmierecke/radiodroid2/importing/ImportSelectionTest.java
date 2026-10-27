package net.programmierecke.radiodroid2.importing;

import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;

class ImportSelectionTest {
    @Test void picksSurviveFilteringToAnotherStation() {
        ImportStation grateful = new ImportStation();
        grateful.name = "Grateful Dead";
        grateful.stationUuid = "one";
        ImportStation pearl = new ImportStation();
        pearl.name = "Pearl Jam Radio";
        pearl.stationUuid = "two";
        ImportStation hits = new ImportStation();
        hits.name = "SiriusXM Hits 1";
        hits.stationUuid = "three";
        hits.selected = false;
        assertEquals(Arrays.asList(grateful, pearl), ImportSelection.selected(Arrays.asList(grateful, pearl, hits)));
        assertEquals(Collections.emptyList(), ImportSelection.selected(Collections.singletonList(hits)));
    }
}
