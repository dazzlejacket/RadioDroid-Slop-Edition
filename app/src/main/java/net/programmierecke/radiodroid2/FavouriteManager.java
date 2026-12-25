package net.programmierecke.radiodroid2;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.min;

public class FavouriteManager extends StationSaveManager {
    @Override
    public String getSaveId() {
        return "favourites";
    }

    public FavouriteManager(Context ctx) {
        super(ctx);

        setStationStatusListener((station, favourite) -> {
            Intent local = new Intent();
            local.setAction(DataRadioStation.RADIO_STATION_LOCAL_INFO_CHAGED);
            local.putExtra(DataRadioStation.RADIO_STATION_UUID, station.StationUuid);
            LocalBroadcastManager.getInstance(ctx).sendBroadcast(local);
        });
    }

    @Override
    public void add(DataRadioStation station) {
        if (!has(station.StationUuid)) {
            super.add(station);
        }
    }

    @Override
    public void restore(DataRadioStation station, int pos) {
        if (!has(station.StationUuid)) {
            super.restore(station, positionFor(pos));
        }
    }

    /**
     * Removes every favourite of the user.
     *
     * <p>The empty list is written to the preferences and the observers are
     * told about the change, so that the list on the screen is empty right
     * away and stays empty after the app is started again. The stations that
     * were removed are returned, so that the user can undo the removal.</p>
     *
     * <p>The database of the app is not touched: a station that was imported
     * from a playlist keeps its row and its folder, it is only not a
     * favourite any more.</p>
     *
     * @return the stations that were removed.
     */
    public FavouritesUndo clearAllFavourites() {
        // The list is copied before it is cleared, so that the stations can
        // be put back when the user undoes the removal.
        FavouritesUndo undo = FavouritesUndo.of(stationList.snapshot());
        clear();
        return undo;
    }

    /**
     * Replaces the order of the favourites without notifying the observers.
     * The caller writes and notifies when the gesture that caused the change
     * is finished.
     */
    public void replaceOrderWithoutNotify(@NonNull List<DataRadioStation> stations) {
        stationList.replaceAll(stations);
    }

    /**
     * Puts the favourites back that were removed by
     * {@link #clearAllFavourites()}.
     *
     * <p>Every station goes back to the place it had before the removal. A
     * station that the user has made a favourite again in the meantime stays
     * where it is, because it is in the list already.</p>
     *
     * @param undo the stations that were removed.
     */
    public void restoreAllFavourites(@NonNull FavouritesUndo undo) {
        List<FavouritesUndo.Entry> plan = undo.planFor(stationList.snapshot());
        if (plan.isEmpty()) {
            return;
        }

        for (FavouritesUndo.Entry entry : plan) {
            DataRadioStation station = entry.getStation();
            station.queue = this;
            stationList.insert(entry.getPosition(), station);
        }

        Save();
        notifyObservers();

        if (stationStatusListener != null) {
            for (FavouritesUndo.Entry entry : plan) {
                stationStatusListener.onStationStatusChanged(entry.getStation(), true);
            }
        }
    }

    /**
     * The place a station goes back to when the user undoes a removal.
     *
     * <p>A station that was not in the list has no place to go back to, so
     * it goes to the end of the list.</p>
     *
     * @param pos the place the station had.
     * @return the place the station goes to.
     */
    private int positionFor(int pos) {
        if (pos < 0) {
            return stationList.size();
        }
        return Math.min(pos, stationList.size());
    }

    @Override
    void Load() {
        super.Load();
        updateShortcuts();
    }

    @Override
    void Save() {
        super.Save();
        updateShortcuts();
        syncDatabaseFavourites();
    }

    @Override
    void SaveNow() {
        super.SaveNow();
        updateShortcuts();
        syncDatabaseFavourites();
    }

    /**
     * Keeps the copy of the favourites in the local database in step with the
     * list of the preferences.
     *
     * <p>The favourites of the user live in the preferences. The database only
     * holds a copy of them, so that the search for the favourites and the
     * list of the Android Auto can find them. Without this copy being in
     * step, a station that the user has removed would still be found by the
     * search and would still be shown in the car.</p>
     *
     * <p>The write runs on the thread of the database, because the database
     * does not allow queries on the main thread.</p>
     */
    private void syncDatabaseFavourites() {
        final List<String> uuids = new ArrayList<>();
        for (DataRadioStation station : stationList.snapshot()) {
            if (station.StationUuid != null && !station.StationUuid.isEmpty()) {
                uuids.add(station.StationUuid);
            }
        }
        try {
            StationRepository repository = new StationRepository(context);
            repository.getExecutor().execute(() -> repository.syncFavouriteFlags(uuids));
        } catch (Exception e) {
            AppLog.w("FAV", "Could not update the favourite flags: " + e);
        }
    }

    public void updateShortcuts() {
        if (Build.VERSION.SDK_INT >= 25 && !BuildConfig.IS_TESTING) {
            final List<DataRadioStation> snapshot = stationList.snapshot();
            int number = min(snapshot.size(), ActivityMain.MAX_DYNAMIC_LAUNCHER_SHORTCUTS);
            SetDynamicAppLauncherShortcuts setDynamicAppLauncherShortcuts = new SetDynamicAppLauncherShortcuts(number);
            for (int i = 0; i < number; i++) {
                snapshot.get(i).prepareShortcut(context, setDynamicAppLauncherShortcuts);
            }
        }
    }

    @TargetApi(25)
    class SetDynamicAppLauncherShortcuts implements DataRadioStation.ShortcutReadyListener {
        ArrayList<ShortcutInfo> shortcuts;
        int expectedNumber;

        SetDynamicAppLauncherShortcuts(int expectedNumber) {
            this.expectedNumber = expectedNumber;
            shortcuts = new ArrayList<ShortcutInfo>(expectedNumber);
        }

        @Override
        public void onShortcutReadyListener(ShortcutInfo shortcut) {
            shortcuts.add(shortcut);
            if (shortcuts.size() >= expectedNumber) {
                try {
                    ShortcutManager shortcutManager = context.getApplicationContext().getSystemService(ShortcutManager.class);
                    shortcutManager.removeAllDynamicShortcuts();
                    shortcutManager.setDynamicShortcuts(shortcuts);
                } catch (RuntimeException failure) {
                    AppLog.w("FAV", "The launcher shortcuts could not be written: "
                            + failure.getMessage());
                }
            }
        }
    }
}
