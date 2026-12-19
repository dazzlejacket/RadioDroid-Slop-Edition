package net.programmierecke.radiodroid2.station.live.metadata.srm;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SrmConfirmationTest {
    private static SrmConfirmation.Match match(double seconds) {
        return new SrmConfirmation.Match("key", "Artist", "Title", seconds);
    }

    @Test void independentlyConfirmsOnce() {
        SrmConfirmation confirmation = new SrmConfirmation();
        assertNull(confirmation.observe(1, 0, 12_000, match(3)));
        assertNull(confirmation.observe(1, 22_000, 34_000, match(25)));
        assertNull(confirmation.observe(2, 11_999, 23_999, match(15)));
        assertNotNull(confirmation.observe(3, 22_000, 34_000, match(25)));
        assertNull(confirmation.observe(4, 44_000, 56_000, match(47)));
    }

    @Test void rejectsMismatchedOffsetsAndAmbiguousProviderMatches() throws Exception {
        SrmConfirmation confirmation = new SrmConfirmation();
        assertNull(confirmation.observe(1, 0, 12_000, match(3)));
        assertNull(confirmation.observe(2, 22_000, 34_000, match(3)));
        assertNull(SrmProvider.parse(new org.json.JSONObject(
                "{\"track\":{\"key\":\"key\",\"title\":\"Title\",\"subtitle\":\"Artist\"},"
                        + "\"matches\":[{\"offset\":3},{\"offset\":4}]}")));
    }
}
