package net.programmierecke.radiodroid2.database.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

/**
 * The fields of the stations that were imported from a playlist.
 *
 * <p>The group of the playlist, the identifier of the channel at the
 * xmplaylist service and the identifier of the stream at the provider have
 * to survive the trip through the local database and the trip through the
 * json of the favourites.</p>
 */
class StationEntityImportTest {

    private static DataRadioStation importedStation() {
        DataRadioStation station = new DataRadioStation();
        station.Name = "Sirius One";
        station.StreamUrl = "http://example.com/stream";
        station.StationUuid = DataRadioStation.deriveImportedUuid(station.StreamUrl);
        station.IconUrl = "http://example.com/logo.png";
        station.Group = "SiriusXM";
        station.XmPlaylistChannelId = "sxm.siriusone";
        station.XtreamStreamId = "4711";
        station.setImported(true);
        return station;
    }

    @Test
    void theFieldsOfAnImportedStationSurviveTheDatabase() {
        StationEntity entity = StationEntity.from(importedStation());

        assertEquals("SiriusXM", entity.group);
        assertEquals("sxm.siriusone", entity.xmPlaylistChannelId);
        assertEquals("4711", entity.xtreamStreamId);
        assertTrue(entity.imported);

        DataRadioStation station = entity.toStation();

        assertEquals("SiriusXM", station.Group);
        assertEquals("sxm.siriusone", station.XmPlaylistChannelId);
        assertEquals("4711", station.XtreamStreamId);
        assertTrue(station.isImported());
    }

    @Test
    void aStationOfTheRadioBrowserHasNoIdentifierOfAPlaylist() {
        DataRadioStation station = new DataRadioStation();
        station.Name = "BBC Radio 4";
        station.StreamUrl = "http://example.com/stream";
        station.StationUuid = "961c150a-0d16-11ec-8a3d-0a40c9a0e1c0";

        StationEntity entity = StationEntity.from(station);

        assertEquals("", entity.group);
        assertEquals("", entity.xmPlaylistChannelId);
        assertEquals("", entity.xtreamStreamId);
        assertFalse(entity.imported);
    }

    @Test
    void theFieldsOfAnImportedStationSurviveTheJson() throws Exception {
        JSONObject json = importedStation().toJson();

        assertEquals("SiriusXM", json.getString("group"));
        assertEquals("sxm.siriusone", json.getString("xmplaylistchannelid"));
        assertEquals("4711", json.getString("xtreamstreamid"));
    }
}
