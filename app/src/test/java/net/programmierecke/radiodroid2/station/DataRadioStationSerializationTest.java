package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the serialiser of the favourites / history list.
 *
 * <p>The list is stored as a JSON array in the shared preferences, so the
 * serialiser has to keep every field that the decoder expects.
 */
class DataRadioStationSerializationTest {

    private static DataRadioStation createStation() {
        DataRadioStation station = new DataRadioStation();
        station.Name = "Test Radio";
        station.StationUuid = "station-uuid-1";
        station.ChangeUuid = "change-uuid-1";
        station.StreamUrl = "http://example.org/stream";
        station.HomePageUrl = "http://example.org";
        station.IconUrl = "http://example.org/icon.png";
        station.Country = "Germany";
        station.CountryCode = "DE";
        station.State = "Bavaria";
        station.TagsAll = "pop,rock";
        station.Language = "german";
        station.ClickCount = 42;
        station.ClickTrend = 7;
        station.Votes = 13;
        station.Bitrate = 128;
        station.Codec = "MP3";
        station.Working = true;
        return station;
    }

    @Test
    @DisplayName("Every field of a station survives the serialisation")
    void allFieldsAreSerialised() throws Exception {
        DataRadioStation station = createStation();

        JSONObject json = station.toJson();

        assertNotNull(json);
        assertEquals("station-uuid-1", json.getString("stationuuid"));
        assertEquals("change-uuid-1", json.getString("changeuuid"));
        assertEquals("Test Radio", json.getString("name"));
        assertEquals("http://example.org", json.getString("homepage"));
        assertEquals("http://example.org/stream", json.getString("url"));
        assertEquals("http://example.org/icon.png", json.getString("favicon"));
        assertEquals("Germany", json.getString("country"));
        assertEquals("DE", json.getString("countrycode"));
        assertEquals("Bavaria", json.getString("state"));
        assertEquals("pop,rock", json.getString("tags"));
        assertEquals("german", json.getString("language"));
        assertEquals(42, json.getInt("clickcount"));
        assertEquals(7, json.getInt("clicktrend"));
        assertEquals(13, json.getInt("votes"));
        assertEquals("128", json.getString("bitrate"));
        assertEquals("MP3", json.getString("codec"));
        assertEquals("1", json.getString("lastcheckok"));
        assertEquals("0", json.getString("DeletedOnServer"));
    }

    @Test
    @DisplayName("A station without an uuid is stored by its id")
    void stationWithoutUuidUsesTheId() throws Exception {
        DataRadioStation station = createStation();
        station.StationUuid = "";

        JSONObject json = station.toJson();

        assertNotNull(json);
        assertTrue(json.has("id"));
        assertTrue(!json.has("stationuuid"));
    }

    @Test
    @DisplayName("The station list is stored as a json array")
    void listIsStoredAsJsonArray() throws Exception {
        JSONArray array = new JSONArray();
        array.put(createStation().toJson());
        array.put(createStation().toJson());

        String serialised = array.toString();

        JSONArray parsed = new JSONArray(serialised);
        assertEquals(2, parsed.length());
        assertEquals("Test Radio", parsed.getJSONObject(0).getString("name"));
        assertEquals("station-uuid-1", parsed.getJSONObject(1).getString("stationuuid"));
    }

    /**
     * A station that was made without genres has no genres.
     *
     * <p>The list of the genres is never nothing. A station that was put
     * into the favourites without them - a station of a backup of the
     * user, for example - used to take the row of the station down with
     * it, and with it the screen of the folders.</p>
     */
    @Test
    @DisplayName("A station without genres has an empty list of genres")
    void aStationWithoutGenresHasNoGenres() {
        DataRadioStation station = new DataRadioStation();

        assertNotNull(station.TagsAll);
        assertEquals("", station.TagsAll);
    }

    /**
     * A station without genres keeps them empty when it is saved.
     *
     * <p>A station whose list of the genres was nothing was saved without
     * the field, and the decoder could not read it again - the favourite of
     * the user was lost.</p>
     */
    @Test
    @DisplayName("A station without genres keeps the field when it is saved")
    void aStationWithoutGenresKeepsTheField() throws Exception {
        DataRadioStation station = createStation();
        station.TagsAll = null;

        JSONObject json = station.toJson();

        assertNotNull(json);
        assertTrue(json.has("tags"));
        assertEquals("", json.getString("tags"));
    }
}
