package net.programmierecke.radiodroid2.tests.utils;

import android.content.Context;

import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.database.RadioDroidDatabase;
import net.programmierecke.radiodroid2.database.station.FolderManager;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The data that the checks of the screens need.
 *
 * <p>The checks of the workspace work in the database and in the preferences
 * of the checks, so they begin with nothing. A check that needs favourites,
 * folders or imported stations puts them there itself, with this class, so
 * that the check says the same thing on every phone and never needs the data
 * of the user.</p>
 *
 * <p>The stations of the fixture have names, tags and icons, so that the
 * lists of the car of the television system have something to show.</p>
 */
public final class CheckFixtures {

    /** The identifier of the folder of the playlists of the check. */
    public static final String THE_FOLDER = "check-folder-playlists";

    /** The identifier of the folder inside of the folder of the playlists. */
    public static final String THE_SUBFOLDER = "check-folder-rock";

    /** The stations of the fixture, in the order of the list. */
    public static final List<String> THE_STATIONS = Arrays.asList(
            "check-station-1",
            "check-station-2",
            "check-station-3",
            "check-station-4");

    /** The stations of the fixture that are favourites. */
    public static final List<String> THE_FAVOURITES = Arrays.asList(
            "check-station-1",
            "check-station-2",
            "check-station-3");

    private CheckFixtures() {
        // A class of decisions, not of things.
    }

    /**
     * A station of the fixture.
     *
     * @param uuid the identifier of the station.
     * @param name the name of the station.
     * @param tags the genres of the station.
     * @return the station.
     */
    public static DataRadioStation station(String uuid, String name, String tags) {
        final DataRadioStation station = new DataRadioStation();
        station.Name = name;
        station.StationUuid = uuid;
        station.ChangeUuid = uuid;
        station.StreamUrl = "http://check.example/" + uuid + ".mp3";
        station.HomePageUrl = "http://check.example/" + uuid;
        station.IconUrl = "http://check.example/" + uuid + ".png";
        station.Country = "Nowhere";
        station.CountryCode = "NW";
        station.State = "";
        station.TagsAll = tags;
        station.Language = "English";
        station.ClickCount = 1;
        station.ClickTrend = 1;
        station.Votes = 1;
        station.RefreshRetryCount = 0;
        station.Bitrate = 128;
        station.Codec = "mp3";
        station.Working = true;
        station.Hls = false;
        return station;
    }

    /**
     * Puts the stations of the car of the check into the database of the
     * checks: four stations, three of them favourites, two of them imported,
     * two folders and the genres of the stations.
     *
     * <p>The check of the tree of the car needs the favourites, the imported
     * stations, the folders and the genres. Without them the tree is empty
     * and the check cannot say anything.</p>
     *
     * @param context any context of the app.
     */
    public static void seedTheStationsOfTheCar(Context context) {
        final RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        final RadioDroidDatabase database = RadioDroidDatabase.getDatabase(context);
        final FolderManager folders = new FolderManager(database);

        final StationFolder playlists = folders.ensureFolder(THE_FOLDER, "Playlists of the check", null);
        final StationFolder rock = folders.ensureFolder(THE_SUBFOLDER, "Rock of the check", playlists.id);

        put(database, station(THE_STATIONS.get(0), "Check Station One", "Rock,Pop"), true, true);
        put(database, station(THE_STATIONS.get(1), "Check Station Two", "Rock"), true, true);
        put(database, station(THE_STATIONS.get(2), "Check Station Three", "Jazz"), true, false);
        put(database, station(THE_STATIONS.get(3), "Check Station Four", "Pop"), false, true);

        // Two stations live in the folder of the rock, one of them in the
        // folder of the playlists.
        folders.moveStation(THE_STATIONS.get(0), rock.id, 0);
        folders.moveStation(THE_STATIONS.get(1), rock.id, 1);
        folders.moveStation(THE_STATIONS.get(2), playlists.id, 0);

        // The favourites of the check are in the list of the favourites of
        // the app as well, and not only in the database.
        app.getFavouriteManager().clear();
        for (String uuid : THE_FAVOURITES) {
            app.getFavouriteManager().add(station(uuid, nameOf(uuid), tagsOf(uuid)));
        }
    }

    /**
     * The history of the check.
     *
     * <p>The history of the check lives in the preferences of the checks, so
     * the history of the user is not touched.</p>
     *
     * @param context any context of the app.
     */
    public static void seedTheHistoryOfTheCheck(Context context) {
        final RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        app.getHistoryManager().clear();
        app.getHistoryManager().add(station(THE_STATIONS.get(2), nameOf(THE_STATIONS.get(2)), tagsOf(THE_STATIONS.get(2))));
        app.getHistoryManager().add(station(THE_STATIONS.get(3), nameOf(THE_STATIONS.get(3)), tagsOf(THE_STATIONS.get(3))));
    }

    private static void put(RadioDroidDatabase database, DataRadioStation station,
                            boolean favourite, boolean imported) {
        // The fixture is put in place again and again, so the row of a
        // station that is already there is taken away first.
        final StationEntity existing = database.stationDao().findByUuid(station.StationUuid);
        if (existing != null) {
            database.stationDao().delete(existing);
        }
        final StationEntity entity = StationEntity.from(station);
        entity.favourite = favourite;
        entity.imported = imported;
        entity.addedAt = System.currentTimeMillis();
        database.stationDao().insert(entity);
    }

    private static String nameOf(String uuid) {
        return "Check Station " + uuid.substring(uuid.length() - 1);
    }

    private static String tagsOf(String uuid) {
        return uuid.endsWith("2") ? "Rock" : "Rock,Pop";
    }

    /**
     * The identifiers of the stations of the fixture.
     *
     * @return the identifiers.
     */
    public static List<String> theStations() {
        return new ArrayList<>(THE_STATIONS);
    }
}
