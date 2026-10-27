package net.programmierecke.radiodroid2.importing;

import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;

class XtreamOutputFormatTest {
    @Test void missingChannelExtensionUsesAdvertisedHls() {
        assertEquals("m3u8", XtreamOutputFormat.choose("", Arrays.asList("m3u8", "ts", "rtmp")));
    }
    @Test void explicitChannelFormatIsPreserved() {
        assertEquals("ts", XtreamOutputFormat.choose(".TS", Collections.singletonList("m3u8")));
    }
    @Test void traditionalServersWithoutFormatHintsStillUseTs() {
        assertEquals("ts", XtreamOutputFormat.choose(null, Collections.emptyList()));
    }
    @Test void untrustedExtensionCannotAddPathOrQueryComponents() {
        assertEquals("m3u8", XtreamOutputFormat.choose("../bad?token=example", Collections.singletonList("m3u8")));
    }
}
