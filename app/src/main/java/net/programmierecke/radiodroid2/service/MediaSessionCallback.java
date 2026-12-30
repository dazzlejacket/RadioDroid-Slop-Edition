package net.programmierecke.radiodroid2.service;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.RemoteException;
import android.support.v4.media.session.MediaSessionCompat;
import android.view.KeyEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.IPlayerService;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.StationNameMatcher;
import net.programmierecke.radiodroid2.utils.GetRealLinkAndPlayTask;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The commands that the car, the lock screen and a bluetooth headset send
 * to the player.
 */
public class MediaSessionCallback extends MediaSessionCompat.Callback {
    private static final String TAG = "MediaSessionCallback";

    public static final String ACTION_PLAY_STATION_BY_UUID = "PLAY_STATION_BY_UUID";
    public static final String EXTRA_STATION_UUID = "STATION_UUID";

    /**
     * The number of stations that the radio browser is asked for when the
     * user speaks a name in the car.
     */
    private static final int VOICE_SEARCH_SIZE = 10;

    private final Context context;
    private final IPlayerService playerService;

    /**
     * A station of the car is looked for and started on a background thread.
     *
     * <p>The radio browser may have to be asked for the station, and a request
     * on the thread of the car would be refused by Android.</p>
     */
    private final ExecutorService playExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "RadioDroidAutoPlay");
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });

    public MediaSessionCallback(Context context, IPlayerService playerService) {
        this.context = context;
        this.playerService = playerService;
    }

    /**
     * Stops the thread that starts the stations of the car.
     */
    public void release() {
        playExecutor.shutdownNow();
    }

    @Override
    public boolean onMediaButtonEvent(Intent mediaButtonEvent) {
        final KeyEvent event = mediaButtonEvent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);

        if (event.getKeyCode() == KeyEvent.KEYCODE_HEADSETHOOK) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isLongPress()) {
                try {
                    if (playerService.isPlaying()) {
                        playerService.Pause(PauseReason.USER);
                    } else {
                        playerService.Resume();
                    }
                } catch (RemoteException e) {
                    e.printStackTrace();
                }
            }
            return true;
        } else {
            return super.onMediaButtonEvent(mediaButtonEvent);
        }
    }

    @Override
    public void onPause() {
        try {
            playerService.Pause(PauseReason.USER);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onPlay() {
        try {
            playerService.Resume();
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onSkipToNext() {
        try {
            playerService.SkipToNext();
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onSkipToPrevious() {
        try {
            playerService.SkipToPrevious();
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onSeekTo(long pos) {
        try {
            if (playerService.isArchivePlayback()) {
                playerService.seekArchive(pos);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onStop() {
        try {
            playerService.Stop();
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onRewind() {
        // Rewind feature: -15s from the system media controls / lock screen.
        try {
            playerService.SeekBackward(15000);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onCustomAction(String action, Bundle extras) {
        // Rewind feature: Android 13+ renders the notification's -15s button as a custom
        // action, which arrives here.
        try {
            if (PlayerService.CUSTOM_ACTION_REWIND.equals(action)) {
                playerService.SeekBackward(15000);
            } else if (PlayerService.CUSTOM_ACTION_GO_LIVE.equals(action)) {
                playerService.SeekToLive();
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    /**
     * The user tapped a station of the browse tree.
     *
     * <p>The station is looked for in the list that the car is showing, in
     * the local database and in the radio browser. The older versions of the
     * app only knew the stations of the list that was built last, so a tap on
     * a station of an older list did nothing at all.</p>
     */
    @Override
    public void onPlayFromMediaId(String mediaId, Bundle extras) {
        final String stationUuid = AutoBrowseIds.stationUuid(mediaId);
        if (stationUuid == null) {
            AppLog.w(TAG, "The car asked for an unknown station: " + mediaId);
            return;
        }

        playExecutor.execute(() -> {
            DataRadioStation station = AutoStationResolver.resolve(context, stationUuid);
            if (station == null) {
                AppLog.w(TAG, "Could not find the station " + stationUuid);
                return;
            }
            playStation(station);
        });
    }

    /**
     * The user spoke the name of a station in the car.
     *
     * <p>The stations of the user are looked for first, because they are
     * known without a network request. The radio browser is asked when the
     * name does not match one of them exactly - so that a station that the
     * user never saved can be played by name as well, and so that "BBC Radio
     * 1" does not play the favourite "BBC Radio 2".</p>
     */
    @Override
    public void onPlayFromSearch(String query, Bundle extras) {
        final String term = cleanVoiceQuery(query);
        if (term.isEmpty()) {
            AppLog.w(TAG, "The car asked for an empty name");
            return;
        }

        playExecutor.execute(() -> {
            // The station whose name is the name that the user spoke.
            DataRadioStation station = findExactLocalMatch(term);

            if (station == null) {
                station = findRadioBrowserMatch(term);
            }

            if (station == null) {
                // A name of the user that is close to what was spoken.
                station = findLocalMatch(term);
            }

            if (station == null) {
                // Nothing matched the name of the user, but a station that is
                // close to it is better than nothing at all.
                station = findClosestLocalMatch(term);
            }

            if (station == null) {
                AppLog.w(TAG, "No station matches '" + term + "'");
                return;
            }
            playStation(station);
        });
    }

    /**
     * Starts a station.
     */
    private void playStation(@NonNull DataRadioStation station) {
        new GetRealLinkAndPlayTask(context, station, playerService).execute();
    }

    /**
     * The station of the user whose name is the name that was spoken.
     */
    @Nullable
    private DataRadioStation findExactLocalMatch(@NonNull String term) {
        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();

        DataRadioStation station = StationNameMatcher.exactMatch(
                app.getFavouriteManager().getList(), term);
        if (station == null) {
            station = StationNameMatcher.exactMatch(app.getHistoryManager().getList(), term);
        }
        if (station == null) {
            station = StationNameMatcher.exactMatch(app.getFallbackStationsManager().getList(), term);
        }
        return station;
    }

    /**
     * The station of the user whose name matches the query.
     */
    @Nullable
    private DataRadioStation findLocalMatch(@NonNull String term) {
        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();

        DataRadioStation station = StationNameMatcher.bestMatch(
                app.getFavouriteManager().getList(), term,
                StationNameMatcher.DEFAULT_MAX_DISTANCE);
        if (station == null) {
            station = StationNameMatcher.bestMatch(
                    app.getHistoryManager().getList(), term,
                    StationNameMatcher.DEFAULT_MAX_DISTANCE);
        }
        if (station == null) {
            station = StationNameMatcher.bestMatch(
                    app.getFallbackStationsManager().getList(), term,
                    StationNameMatcher.DEFAULT_MAX_DISTANCE);
        }
        return station;
    }

    /**
     * The station of the user whose name is the closest to the query, even
     * when the name does not really match.
     */
    @Nullable
    private DataRadioStation findClosestLocalMatch(@NonNull String term) {
        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();

        DataRadioStation station = StationNameMatcher.bestMatch(
                app.getFavouriteManager().getList(), term);
        if (station == null) {
            station = StationNameMatcher.bestMatch(app.getHistoryManager().getList(), term);
        }
        if (station == null) {
            station = StationNameMatcher.bestMatch(app.getFallbackStationsManager().getList(), term);
        }
        return station;
    }

    /**
     * The station of the radio browser whose name matches the query.
     */
    @Nullable
    private DataRadioStation findRadioBrowserMatch(@NonNull String term) {
        try {
            RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
            String json = Utils.downloadFeedRelative(app.getHttpClient(), app,
                    "json/stations/search?name=" + AutoBrowseIds.encode(term)
                            + "&limit=" + VOICE_SEARCH_SIZE
                            + "&order=clickcount&reverse=true",
                    true, null);
            if (json == null) {
                return null;
            }

            List<DataRadioStation> stations = DataRadioStation.DecodeJson(json);
            return StationNameMatcher.bestMatch(stations, term);
        } catch (Exception e) {
            AppLog.e(TAG, "Could not search the radio browser: " + e.getMessage());
            return null;
        }
    }

    /**
     * Removes the parts of a spoken name that do not belong to it.
     */
    @NonNull
    static String cleanVoiceQuery(@Nullable String query) {
        if (query == null) {
            return "";
        }
        // remove voice search residues like " with radiodroid"
        String cleaned = query.replaceAll("(?i) \\w+ radio\\s*droid.*", "");
        return cleaned.trim();
    }
}
