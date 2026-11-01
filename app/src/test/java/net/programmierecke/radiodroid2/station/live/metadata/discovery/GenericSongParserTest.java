package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The reading of a list of songs that the app does not know the shape of.
 */
class GenericSongParserTest {

    private static long epoch(int year, int month, int day, int hour, int minute, int second) {
        java.util.Calendar calendar = new java.util.GregorianCalendar(
                java.util.TimeZone.getTimeZone("UTC"));
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, second);
        return calendar.getTimeInMillis();
    }

    @Test void theShapeOfTheIberoFeedIsRead() {
        String body = "{\"success\":true,\"data\":["
                + "{\"cancion\":\"GODZILLA HOTEL\",\"artista\":\"ANTONY SZMIEREK\",\"fecha\":\"11/01/2026 02:52:21\"},"
                + "{\"cancion\":\"NINJAS\",\"artista\":\"REY PILA\",\"fecha\":\"11/01/2026 02:49:22\"}]}";
        long observed = epoch(2026, 11, 1, 2, 54, 0);
        List<DiscoveredSong> songs = GenericSongParser.parse(body, observed);
        assertEquals(2, songs.size());
        assertEquals("GODZILLA HOTEL", songs.get(0).title);
        assertEquals("ANTONY SZMIEREK", songs.get(0).artist);
        assertEquals(epoch(2026, 11, 1, 2, 52, 21), songs.get(0).startMillis);
        assertEquals("NINJAS", songs.get(1).title);
        assertTrue(songs.get(0).startMillis > songs.get(1).startMillis);
    }

    @Test void theShapeOfAMyRadioEnvivoPageIsRead() {
        String body = "<div itemprop=\"track\" itemscope itemtype=\"https://schema.org/MusicRecording\""
                + " class=\"yt-row live-link\">"
                + "<span itemprop=\"publication\" itemscope itemtype=\"https://schema.org/BroadcastEvent\">"
                + "<span itemprop=\"startDate\" content=\"2026-10-31T21:15:04-06:00\">LIVE</span></span>"
                + "<span itemprop=\"byArtist\">St. Vincent</span> - <span itemprop=\"name\">New York</span>"
                + "</div>"
                + "<div itemprop=\"track\" itemscope itemtype=\"https://schema.org/MusicRecording\" class=\"yt-row\">"
                + "<span itemprop=\"startDate\" content=\"2026-10-31T21:12:44-06:00\"></span>"
                + "<span itemprop=\"byArtist\">El Michels Affair</span> - <span itemprop=\"name\">Snakes</span>"
                + "</div>";
        long observed = epoch(2026, 11, 1, 3, 16, 0);
        List<DiscoveredSong> songs = GenericSongParser.parse(body, observed);
        assertEquals(2, songs.size());
        assertEquals("New York", songs.get(0).title);
        assertEquals("St. Vincent", songs.get(0).artist);
        assertEquals(epoch(2026, 11, 1, 3, 15, 4), songs.get(0).startMillis);
        assertTrue(songs.get(0).live, "the source marks the song that plays now");
        assertFalse(songs.get(1).live);
        assertEquals("Snakes", songs.get(1).title);
    }

    @Test void aRowWithoutAnArtistAndWithoutAMomentIsNotASong() {
        String body = "{\"stations\":[{\"name\":\"Radio Example\",\"state\":\"Playing\",\"url\":\"https://x/\"}]}";
        assertTrue(GenericSongParser.parse(body, System.currentTimeMillis()).isEmpty());
    }

    @Test void theStatusOfAPlatformIsNotReadAsAListOfSongs() {
        String body = "{\"icestats\":{\"server_id\":\"Caster Streaming Server 2.3\","
                + "\"source\":{\"listenurl\":\"https://radio.example.org/live\",\"title\":\"Artist - Song\"}}}";
        assertTrue(GenericSongParser.parse(body, System.currentTimeMillis()).isEmpty(),
                "the status of a platform has its own reader");
    }

    @Test void aListWithEnglishNamesIsReadAsWell() {
        String body = "{\"now_playing\":{\"title\":\"SONG\",\"artist\":\"ARTIST\",\"date\":\"2026-10-31T21:15:04-06:00\"},"
                + "\"history\":[{\"title\":\"OLD SONG\",\"artist\":\"OLD ARTIST\",\"date\":\"2026-10-31T21:12:44-06:00\"}]}";
        long observed = epoch(2026, 11, 1, 3, 16, 0);
        List<DiscoveredSong> songs = GenericSongParser.parse(body, observed);
        assertEquals(2, songs.size());
        assertEquals("SONG", songs.get(0).title);
        assertEquals("ARTIST", songs.get(0).artist);
        assertEquals(epoch(2026, 11, 1, 3, 15, 4), songs.get(0).startMillis);
    }

    @Test void aTableOfTheSongsOfAStationIsRead() {
        String body = "<table class=\"playlists\">"
                + "<tr><th>Played At</th><th>Artist</th><th>Song</th><th>Album</th></tr>"
                + "<tr><td>20:46:38 (Now)</td><td>Khruangbin</td><td>Maria También</td><td>Con Todo El Mundo</td></tr>"
                + "<tr><td>20:39:12</td><td>Khruangbin</td><td>Time (You and I)</td><td>Con Todo El Mundo</td></tr>"
                + "</table>";
        long observed = timeOfDay(2026, 11, 1, 20, 47, 0);
        List<DiscoveredSong> songs = GenericSongParser.parse(body, observed);
        assertEquals(2, songs.size());
        assertEquals("Maria También", songs.get(0).title);
        assertEquals("Khruangbin", songs.get(0).artist);
        assertTrue(songs.get(0).live, "the table marks the song that plays now");
        assertEquals(timeOfDay(2026, 11, 1, 20, 46, 38), songs.get(0).startMillis);
        assertEquals("Time (You and I)", songs.get(1).title);
        assertEquals(timeOfDay(2026, 11, 1, 20, 39, 12), songs.get(1).startMillis);
        assertFalse(songs.get(1).live);
    }

    @Test void aTableWithoutAHeadIsReadInTheOrderOfItsColumns() {
        String body = "<table><tr><td>20:46:38</td><td>Khruangbin</td><td>Maria También</td></tr>"
                + "<tr><td>20:39:12</td><td>Khruangbin</td><td>Time (You and I)</td></tr></table>";
        long observed = timeOfDay(2026, 11, 1, 20, 47, 0);
        List<DiscoveredSong> songs = GenericSongParser.parse(body, observed);
        assertEquals(2, songs.size());
        assertEquals("Maria También", songs.get(0).title);
        assertEquals("Khruangbin", songs.get(0).artist);
    }

    @Test void aTableOfSomethingElseIsNotReadAsASong() {
        String body = "<table><tr><th>Size</th><th>Name</th></tr>"
                + "<tr><td>1024</td><td>file.mp3</td></tr></table>";
        assertTrue(GenericSongParser.parse(body, System.currentTimeMillis()).isEmpty(),
                "a table without a song is not a list of songs");
    }

    @Test void aListOfTheChannelsOfAStationIsNotAListOfSongs() {
        // The shape of the list of the channels of SomaFM: two cells, long
        // texts, and the words of a head hidden in them.
        String body = "<table><tr>"
                + "<td><p><span class=\"red\">Beat Blender:</span> A late night blend of deep-house and downtempo chill.</p></td>"
                + "<td><p><a href=\"/charts/beatblender/\">[charts]</a><br />"
                + "<a href=\"/beatblender/songhistory.html\">[recently played]</a></p></td></tr>"
                + "<tr><td><p><span class=\"red\">Boot Liquor:</span> Americana Roots music for Cowhands and Cowpokes.</p></td>"
                + "<td><p><a href=\"/charts/bootliquor/\">[charts]</a></p></td></tr></table>";
        assertTrue(GenericSongParser.parse(body, System.currentTimeMillis()).isEmpty(),
                "a list of channels is not a list of songs");
    }

    /** The moment of the day, in the time of the place of the test. */
    private static long timeOfDay(int year, int month, int day, int hour, int minute, int second) {
        java.util.Calendar calendar = new java.util.GregorianCalendar();
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, second);
        return calendar.getTimeInMillis();
    }
}
