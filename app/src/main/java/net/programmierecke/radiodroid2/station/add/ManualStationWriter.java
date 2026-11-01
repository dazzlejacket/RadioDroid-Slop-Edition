package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import android.os.Handler;
import android.os.Looper;

import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.UUID;

/**
 * Writes a station that the user added by hand into the app.
 *
 * <p>A station that the user adds by hand is a favourite of the user. It is
 * not an imported station: it came from no playlist and from no account, so
 * it has no place in the tree of the imported playlists and it does not
 * belong to a source or to a category.</p>
 *
 * <p>The identity of the station is built from the address of its stream, so
 * that the same station is not added twice. The station is therefore known to
 * the app alone and is never looked up in the directory of the radio browser
 * - it is not missing there, it was never there.</p>
 *
 * <p>The class has no Android dependency in its rules, so that every rule can
 * be checked in a unit test.</p>
 */
public final class ManualStationWriter {

    private static final String TAG = "ManualStationWriter";

    /** The beginning of the address of the stream of a station of the user. */
    public static final String STREAM_PREFIX = "radiodroid-added:";

    private ManualStationWriter() {
    }

    /**
     * The identity of a station that the user added by hand.
     *
     * <p>The identity is built from the address of the stream, so that the
     * same station is not added twice. The address is put in small letters,
     * because the address of a stream does not depend on the case of its
     * letters.</p>
     *
     * @param streamUrl the address of the stream of the station.
     * @return the identity of the station, or an empty string when there is
     *         no address.
     */
    @NonNull
    public static String uuidOf(@Nullable String streamUrl) {
        if (streamUrl == null) {
            return "";
        }
        String key = streamUrl.trim().toLowerCase(java.util.Locale.US);
        if (key.isEmpty()) {
            return "";
        }
        return UUID.nameUUIDFromBytes((STREAM_PREFIX + key).getBytes()).toString();
    }

    /**
     * Builds the station of the user out of the stream that was found.
     *
     * @param candidate the stream that was found, may be null.
     * @param name      the name that the user gave, may be empty. The name of
     *                  the station is used when the user gave none.
     * @return the station, or null when there is no stream.
     */
    @Nullable
    public static DataRadioStation stationOf(@Nullable StreamCandidate candidate, @Nullable String name) {
        if (candidate == null || candidate.streamUrl.trim().isEmpty()) {
            return null;
        }
        DataRadioStation station = new DataRadioStation();
        station.StreamUrl = candidate.streamUrl.trim();
        station.StationUuid = uuidOf(station.StreamUrl);
        station.StationId = "";
        station.ChangeUuid = "";

        String given = name == null ? "" : name.trim();
        if (!given.isEmpty()) {
            station.Name = given;
        } else if (!candidate.name.trim().isEmpty()) {
            station.Name = candidate.name.trim();
        } else {
            station.Name = nameFromUrl(station.StreamUrl);
        }

        station.HomePageUrl = candidate.homePageUrl;
        station.IconUrl = "";
        station.Country = "";
        station.CountryCode = "";
        station.State = "";
        station.TagsAll = "";
        station.Language = "";
        station.Codec = "";
        station.Bitrate = 0;
        station.ClickCount = 0;
        station.Votes = 0;
        station.Working = true;
        station.Hls = false;
        station.latitude = 0;
        station.longitude = 0;
        station.hasGeoInfo = false;
        station.Group = "";
        station.XmPlaylistChannelId = "";
        station.XmPlaylistChannelNumber = "";
        station.XtreamStreamId = "";
        // The station came from no playlist and from no account.
        station.setImported(false);
        return station;
    }

    /**
     * The name of a station out of the address of its stream.
     *
     * <p>A stream of a radio server carries the name of the station in the
     * name of the file more often than not: "fip-midfi.mp3" names the station
     * "fip".</p>
     *
     * @param streamUrl the address of the stream.
     * @return the name of the station, or the address itself when the name
     *         cannot be read.
     */
    @NonNull
    public static String nameFromUrl(@NonNull String streamUrl) {
        String text = streamUrl;
        int question = text.indexOf('?');
        if (question >= 0) {
            text = text.substring(0, question);
        }
        int slash = text.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < text.length()) {
            String file = text.substring(slash + 1);
            int dot = file.indexOf('.');
            if (dot > 0) {
                String name = file.substring(0, dot).replace('-', ' ').replace('_', ' ').trim();
                if (!name.isEmpty()) {
                    return name;
                }
            }
        }
        return streamUrl;
    }

    /**
     * Puts the station of the user into the list of the favourites.
     *
     * <p>The station is put into the list of the favourites and into the local
     * database, so that it is found by the search and shown in the car. The
     * station that is already in the app is not added a second time.</p>
     *
     * <p>A station that plays the same stream is already in the app when it
     * came from a playlist. Such a station becomes a favourite and keeps its
     * own identity and its own name: the app holds one station and not two.
     * The name that the user gave is the name of a station that is not in the
     * app yet.</p>
     *
     * <p>The write into the database runs on the thread of the database,
     * because the database does not allow queries on the main thread. The word
     * back to the caller comes on the thread of the screen.</p>
     *
     * @param context  the context of the app.
     * @param station  the station of the user.
     * @param done     the word back to the screen.
     */
    public static void add(@NonNull android.content.Context context, @NonNull DataRadioStation station,
                           @NonNull Done done) {
        if (station.StationUuid == null || station.StationUuid.isEmpty()) {
            done.finished(false, station.Name);
            return;
        }
        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        FavouriteManager favourites = app.getFavouriteManager();
        if (favourites.has(station.StationUuid)) {
            done.finished(false, station.Name);
            return;
        }

        final StationRepository repository;
        try {
            repository = new StationRepository(context);
        } catch (Exception e) {
            AppLog.e(TAG, "the database could not be opened: " + e);
            done.finished(false, station.Name);
            return;
        }

        // The station that is already in the app is looked for on the thread
        // of the database, because the database does not allow questions on
        // the main thread.
        repository.getExecutor().execute(() -> {
            StationEntity existing = null;
            try {
                existing = repository.findByNormalizedUrl(
                        net.programmierecke.radiodroid2.station.DataRadioStation
                                .normalizeStreamUrl(station.StreamUrl));
            } catch (Exception e) {
                AppLog.e(TAG, "the station could not be looked for: " + e);
            }
            final StationEntity known = existing;
            final Handler main = new Handler(Looper.getMainLooper());
            main.post(() -> {
                if (known != null) {
                    // The station is already in the app, maybe as a station of
                    // a playlist. It becomes a favourite of the user and keeps
                    // its own identity, so that the app holds one station.
                    DataRadioStation stationInApp = known.toStation();
                    favourites.add(stationInApp);
                    repository.getExecutor().execute(() -> {
                        try {
                            repository.markFavourite(known.stationUuid, System.currentTimeMillis());
                            AppLog.d(TAG, "the station was already in the app and became a favourite");
                        } catch (Exception e) {
                            AppLog.e(TAG, "the station could not be marked as a favourite: " + e);
                        }
                    });
                    done.finished(true, stationInApp.Name);
                    return;
                }

                favourites.add(station);
                // The copy of the favourites in the database is what the search
                // and the list of the car read. It is written at once, so that
                // the station is found right away and not only after the next
                // start of the app.
                StationEntity entity = StationEntity.from(station);
                entity.favourite = true;
                entity.imported = false;
                entity.folderId = null;
                entity.addedAt = System.currentTimeMillis();
                repository.getExecutor().execute(() -> {
                    try {
                        repository.insertManual(entity);
                        AppLog.d(TAG, "the station of the user was written into the database");
                    } catch (Exception e) {
                        AppLog.e(TAG, "the station of the user could not be written: " + e);
                    }
                });
                done.finished(true, station.Name);
            });
        });
    }

    /**
     * The word back to the screen when the station of the user is in the app.
     */
    public interface Done {

        /**
         * The station of the user is a favourite of the user now.
         *
         * @param added true when the station is in the app now, false when it
         *              was already there.
         * @param name  the name that the station has in the app.
         */
        void finished(boolean added, @NonNull String name);
    }
}
