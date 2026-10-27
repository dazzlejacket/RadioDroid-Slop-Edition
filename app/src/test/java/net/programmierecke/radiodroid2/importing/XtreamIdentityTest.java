package net.programmierecke.radiodroid2.importing;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class XtreamIdentityTest {
    @Test void credentialsContainersAndSchemeDoNotChangeTheProviderIdentity() {
        assertEquals(XtreamIdentity.provider("https://panel.test/live/user/old/32.ts"),
                XtreamIdentity.provider("http://panel.test/live/user/new/32.m3u8"));
    }

    @Test void providersPortsPathsAndStreamIdsRemainDistinct() {
        assertNotEquals(XtreamIdentity.uuid("https://one.test", "32"), XtreamIdentity.uuid("https://two.test", "32"));
        assertNotEquals(XtreamIdentity.uuid("https://one.test", "32"), XtreamIdentity.uuid("https://one.test:8080", "32"));
        assertNotEquals(XtreamIdentity.uuid("https://one.test/a", "32"), XtreamIdentity.uuid("https://one.test/b", "32"));
        assertNotEquals(XtreamIdentity.uuid("https://one.test", "32"), XtreamIdentity.uuid("https://one.test", "33"));
    }

    @Test void reimportWithChangedPasswordOrExtensionKeepsTheUuid() {
        ImportStation first = channel("https://panel.test/live/user/old/32.ts");
        ImportStation next = channel("https://panel.test/live/user/new/32.m3u8");
        first.ensureUuid();
        next.ensureUuid();
        assertEquals(first.stationUuid, next.stationUuid);
    }

    @Test void invalidProviderHasNoIdentity() {
        assertEquals("", XtreamIdentity.uuid("not a url", "32"));
        assertEquals("", XtreamIdentity.uuid("https://panel.test", ""));
    }

    private ImportStation channel(String url) {
        ImportStation station = new ImportStation();
        station.xtreamBaseUrl = "https://panel.test";
        station.xtreamStreamId = "32";
        station.streamUrl = url;
        return station;
    }
    @Test void absentProviderMetadataDoesNotEraseTheResolvedChannel() {
        ImportStation station = channel("https://panel.test/live/example/example/32.m3u8");
        station.preserveMissingChannelIdentity("service-channel", "23");
        assertEquals("service-channel", station.xmPlaylistChannelId);
        assertEquals("23", station.xmPlaylistChannelNumber);
        station.xmPlaylistChannelId = "explicit-from-playlist";
        station.preserveMissingChannelIdentity("older-channel", "24");
        assertEquals("explicit-from-playlist", station.xmPlaylistChannelId);
        assertEquals("23", station.xmPlaylistChannelNumber);
    }

}
