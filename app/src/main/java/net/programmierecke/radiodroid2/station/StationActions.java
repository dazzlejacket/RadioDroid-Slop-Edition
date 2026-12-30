package net.programmierecke.radiodroid2.station;

import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.View;
import android.widget.TimePicker;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.google.android.material.snackbar.BaseTransientBottomBar;
import com.google.android.material.snackbar.Snackbar;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.FavouritesUndo;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioBrowserServerManager;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.alarm.TimePickerFragment;
import net.programmierecke.radiodroid2.database.station.FolderManager;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.players.selector.PlayerType;
import net.programmierecke.radiodroid2.views.ItemListDialog;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;

public class StationActions {
    private static final String TAG = "StationActions";
    private static final ExecutorService BACKGROUND = Executors.newSingleThreadExecutor(
            runnable -> new Thread(runnable, "RadioDroidStationActions"));

    public static void editStreamLink(FragmentActivity activity, DataRadioStation station) {
        android.widget.EditText address = new android.widget.EditText(activity);
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setHint(R.string.station_relink_hint);
        address.setText(StationStreamOverride.get(activity, station.StationUuid));
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.station_relink)
                .setMessage(R.string.station_relink_explanation)
                .setView(address)
                .setPositiveButton(R.string.station_config_save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (StationStreamOverride.save(activity, station.StationUuid,
                    address.getText().toString().trim())) {
                dialog.dismiss();
            } else {
                address.setError(activity.getString(R.string.station_relink_invalid));
            }
        });
    }

    public static void setAsAlarm(final @NonNull FragmentActivity activity, final @NonNull DataRadioStation station) {
        final RadioDroidApp radioDroidApp = (RadioDroidApp) activity.getApplicationContext();

        final TimePickerFragment newFragment = new TimePickerFragment();
        newFragment.setCallback((timePicker, hourOfDay, minute) -> {
            AppLog.i(TAG, String.format("Alarm time picked %d:%d", hourOfDay, minute));
            radioDroidApp.getAlarmManager().add(station, hourOfDay, minute);
        });
        newFragment.show(activity.getSupportFragmentManager(), "timePicker");
    }

    public static void showWebLinks(final @NonNull FragmentActivity activity, final @NonNull DataRadioStation station) {
        ItemListDialog.create(activity, new int[]{
                R.string.action_station_visit_website, R.string.action_station_copy_stream_url, R.string.action_station_share
        }, resourceId -> {
            if (resourceId == R.string.action_station_visit_website) {
                openStationHomeUrl(activity, station);
            } else if (resourceId == R.string.action_station_copy_stream_url) {
                retrieveAndCopyStreamUrlToClipboard(activity, station);
            } else if (resourceId == R.string.action_station_share) {
                share(activity, station);
            }
        }).show();
    }

    static void openStationHomeUrl(final @NonNull FragmentActivity activity, final @NonNull DataRadioStation station) {
        if (!TextUtils.isEmpty(station.HomePageUrl)) {
            Uri stationUrl = Uri.parse(station.HomePageUrl);
            if (stationUrl != null) {
                Intent newIntent = new Intent(Intent.ACTION_VIEW, stationUrl);
                activity.startActivity(newIntent);
            }
        }
    }

    private static void retrieveAndCopyStreamUrlToClipboard(final @NonNull Context context, final @NonNull DataRadioStation station) {
        LocalBroadcastManager.getInstance(context).sendBroadcast(new Intent(ActivityMain.ACTION_SHOW_LOADING));

        final WeakReference<Context> contextRef = new WeakReference<>(context);

        new AsyncTask<Void, Void, String>() {
            @Override
            protected String doInBackground(Void... params) {
                Context ctx = contextRef.get();
                if (ctx == null) {
                    return null;
                }

                final RadioDroidApp radioDroidApp = (RadioDroidApp) ctx.getApplicationContext();
                final OkHttpClient httpClient = radioDroidApp.getHttpClient();

                return Utils.getRealStationLink(httpClient, radioDroidApp, station.StationUuid);
            }

            @Override
            protected void onPostExecute(String result) {
                Context ctx = contextRef.get();
                if (ctx == null) {
                    super.onPostExecute(result);
                    return;
                }

                LocalBroadcastManager.getInstance(ctx).sendBroadcast(new Intent(ActivityMain.ACTION_HIDE_LOADING));

                if (result != null) {
                    ClipboardManager clipboard = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        ClipData clip = ClipData.newPlainText("Stream Url", result);
                        clipboard.setPrimaryClip(clip);

                        CharSequence toastText = ctx.getResources().getText(R.string.notify_stream_url_copied);
                        Toast.makeText(ctx.getApplicationContext(), toastText, Toast.LENGTH_SHORT).show();
                    } else {
                        AppLog.e(TAG, "Clipboard is NULL!");
                        // TODO: toast general error
                    }
                } else {
                    CharSequence toastText = ctx.getResources().getText(R.string.error_station_load);
                    Toast.makeText(ctx.getApplicationContext(), toastText, Toast.LENGTH_SHORT).show();
                }
                super.onPostExecute(result);
            }
        }.execute();
    }

    public static void markAsFavourite(final @NonNull Context context, final @NonNull DataRadioStation station) {
        final RadioDroidApp radioDroidApp = (RadioDroidApp) context.getApplicationContext();
        radioDroidApp.getFavouriteManager().add(station);

        Toast toast = Toast.makeText(context, context.getString(R.string.notify_starred), Toast.LENGTH_SHORT);
        toast.show();

        vote(context, station);
    }

    /**
     * Lets the user choose the folder of a favourite and moves the station
     * there. The top level entry takes the station out of its folder again.
     */
    public static void moveToFolder(final @NonNull FragmentActivity activity,
                                    final @NonNull DataRadioStation station) {
        if (station.StationUuid == null || station.StationUuid.isEmpty()) {
            return;
        }

        final Context app = activity.getApplicationContext();
        final WeakReference<FragmentActivity> activityRef = new WeakReference<>(activity);
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        BACKGROUND.execute(() -> {
            final List<FolderPickerPlan.Entry> entries = new ArrayList<>();
            try {
                FolderManager folderManager = new FolderManager(app);
                List<FolderTreeBuilder.FolderItem> items = new ArrayList<>();
                for (StationFolder folder : folderManager.getFolders()) {
                    items.add(new FolderTreeBuilder.FolderItem(folder.id, folder.name,
                            folder.parentId, folder.sortOrder));
                }
                entries.addAll(FolderPickerPlan.entries(FavoriteFolderPlan.favoritesTree(items),
                        app.getString(R.string.folders_top_level)));
            } catch (Exception error) {
                AppLog.e(TAG, "Could not read the folders: " + error);
            }

            mainHandler.post(() -> {
                FragmentActivity currentActivity = activityRef.get();
                if (currentActivity == null || currentActivity.isFinishing() || currentActivity.isDestroyed()) {
                    return;
                }
                if (entries.size() <= 1) {
                    Toast.makeText(currentActivity, R.string.folders_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                showMoveToFolderDialog(currentActivity, station, entries);
            });
        });
    }

    private static void showMoveToFolderDialog(final @NonNull FragmentActivity activity,
                                               final @NonNull DataRadioStation station,
                                               final @NonNull List<FolderPickerPlan.Entry> entries) {
        CharSequence[] labels = new CharSequence[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            labels[i] = entries.get(i).label;
        }

        new AlertDialog.Builder(activity)
                .setTitle(R.string.folders_move)
                .setItems(labels, (dialog, which) -> {
                    FolderPickerPlan.Entry destination = entries.get(which);
                    moveStationToFolder(activity, station, destination.folderId);
                })
                .show();
    }

    private static void moveStationToFolder(final @NonNull FragmentActivity activity,
                                            final @NonNull DataRadioStation station,
                                            final @Nullable String folderId) {
        final Context app = activity.getApplicationContext();
        final WeakReference<FragmentActivity> activityRef = new WeakReference<>(activity);
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        BACKGROUND.execute(() -> {
            int moved = 0;
            try {
                StationRepository repository = new StationRepository(app);
                repository.ensureFavoriteRows(Collections.singletonList(station));
                moved = new FolderManager(app).moveStations(
                        Collections.singletonList(station.StationUuid), folderId);
            } catch (Exception error) {
                AppLog.e(TAG, "Could not move the station to a folder: " + error);
            }

            final int result = moved;
            mainHandler.post(() -> {
                FragmentActivity currentActivity = activityRef.get();
                if (currentActivity == null || currentActivity.isFinishing() || currentActivity.isDestroyed()) {
                    return;
                }
                if (result > 0) {
                    Toast.makeText(currentActivity, currentActivity.getResources().getQuantityString(
                            R.plurals.folders_stations_moved, result, result), Toast.LENGTH_SHORT).show();
                    RadioDroidApp radioDroidApp = (RadioDroidApp) currentActivity.getApplication();
                    radioDroidApp.getFavouriteManager().notifyObservers();
                } else {
                    Toast.makeText(currentActivity, R.string.folders_moved_none, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    public static void removeFromFavourites(final @NonNull Context context, final @Nullable View view, final @NonNull DataRadioStation station) {
        final RadioDroidApp radioDroidApp = (RadioDroidApp) context.getApplicationContext();
        final FavouriteManager favouriteManager = radioDroidApp.getFavouriteManager();
        final int removedIdx = favouriteManager.remove(station.StationUuid);

        if (view == null) {
            return;
        }

        final View viewAttachTo = view.getRootView().findViewById(R.id.fragment_player_small);

        if (viewAttachTo == null) {
            // There is no view to hold the message, so the user only gets a
            // toast, without the undo. The station is out of the list in any
            // case.
            Toast toast = Toast.makeText(context, context.getString(R.string.notify_unstarred), Toast.LENGTH_SHORT);
            toast.show();
            return;
        }

        Snackbar snackbar = Snackbar
                .make(viewAttachTo, R.string.notify_station_removed_from_list, 6000);
        snackbar.setAnchorView(viewAttachTo);
        snackbar.setAction(R.string.action_station_removed_from_list_undo, view1 -> favouriteManager.restore(station, removedIdx));
        snackbar.show();
    }

    /**
     * Asks the user whether all of the favourites should be removed and
     * removes them when the user agrees.
     *
     * <p>The list on the screen is empty right after the removal, because the
     * manager tells its observers about the change. The removal can be
     * undone, as long as the user presses the undo button of the message
     * that appears afterwards.</p>
     *
     * <p>The stations of the local database are not touched: a station that
     * was imported from a playlist keeps its row and its folder, it is only
     * not a favourite any more.</p>
     *
     * @param activity the activity that shows the question and the message.
     */
    public static void clearAllFavourites(final @NonNull FragmentActivity activity) {
        final RadioDroidApp radioDroidApp = (RadioDroidApp) activity.getApplicationContext();
        final FavouriteManager favouriteManager = radioDroidApp.getFavouriteManager();

        if (favouriteManager.isEmpty()) {
            return;
        }

        new AlertDialog.Builder(activity)
                .setMessage(activity.getString(R.string.alert_clear_all_favorites))
                .setCancelable(true)
                .setPositiveButton(activity.getString(R.string.yes), (dialog, which) -> {
                    final FavouritesUndo undo = favouriteManager.clearAllFavourites();

                    // The list is empty now, so the action that clears it has
                    // nothing to do any more.
                    activity.invalidateOptionsMenu();

                    showUndoForClearedFavourites(activity, favouriteManager, undo);
                })
                .setNegativeButton(activity.getString(R.string.no), null)
                .show();
    }

    /**
     * Shows the message that tells the user that the favourites are gone and
     * that the removal can be undone.
     *
     * @param activity the activity that shows the message.
     * @param favouriteManager the manager that holds the favourites.
     * @param undo the stations that were removed.
     */
    private static void showUndoForClearedFavourites(final @NonNull FragmentActivity activity,
                                                     final @NonNull FavouriteManager favouriteManager,
                                                     final @NonNull FavouritesUndo undo) {
        // The message sits above the player, like the message of the removal
        // of a single station.
        final View viewAttachTo = activity.findViewById(R.id.fragment_player_small);

        if (viewAttachTo == null) {
            // There is no view to hold the message, so the user only gets a
            // toast, without the undo.
            Toast toast = Toast.makeText(activity, activity.getString(R.string.notify_cleared_all_favorites, undo.size()), Toast.LENGTH_SHORT);
            toast.show();
            return;
        }

        // The user has to look at the whole list to decide whether the
        // removal was a mistake, so the message stays longer than the one of
        // the removal of a single station.
        Snackbar snackbar = Snackbar
                .make(viewAttachTo, activity.getString(R.string.notify_cleared_all_favorites, undo.size()), 10000);
        snackbar.setAnchorView(viewAttachTo);
        snackbar.setAction(R.string.action_station_removed_from_list_undo, view1 -> {
            favouriteManager.restoreAllFavourites(undo);

            // The list is not empty any more, so the action that clears it
            // has something to do again.
            activity.invalidateOptionsMenu();
        });
        snackbar.show();
    }

    public static void share(final @NonNull Context context, final @NonNull DataRadioStation station) {
        LocalBroadcastManager.getInstance(context).sendBroadcast(new Intent(ActivityMain.ACTION_SHOW_LOADING));

        final WeakReference<Context> contextRef = new WeakReference<>(context);

        new AsyncTask<Void, Void, String>() {
            @Override
            protected String doInBackground(Void... params) {
                Context ctx = contextRef.get();
                if (ctx == null) {
                    return null;
                }

                final RadioDroidApp radioDroidApp = (RadioDroidApp) ctx.getApplicationContext();
                final OkHttpClient httpClient = radioDroidApp.getHttpClient();

                return Utils.getRealStationLink(httpClient, radioDroidApp, station.StationUuid);
            }

            @Override
            protected void onPostExecute(String result) {
                Context ctx = contextRef.get();
                if (ctx == null) {
                    return;
                }

                LocalBroadcastManager.getInstance(ctx).sendBroadcast(new Intent(ActivityMain.ACTION_HIDE_LOADING));

                if (result != null) {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_SUBJECT, station.Name);
                    share.putExtra(Intent.EXTRA_TEXT, result);
                    String title = ctx.getResources().getString(R.string.share_action);
                    Intent chooser = Intent.createChooser(share, title);

                    ctx.startActivity(chooser);
                } else {
                    Toast toast = Toast.makeText(ctx.getApplicationContext(), ctx.getResources().getText(R.string.error_station_load), Toast.LENGTH_SHORT);
                    toast.show();
                }
                super.onPostExecute(result);
            }
        }.execute();
    }

    public static void playInRadioDroid(final @NonNull Context context, final @NonNull DataRadioStation station) {
        RadioDroidApp radioDroidApp = (RadioDroidApp) context.getApplicationContext();

        Utils.playAndWarnIfMetered(radioDroidApp, station,
                PlayerType.RADIODROID, () -> Utils.play(radioDroidApp, station));
    }

    private static void vote(final @NonNull Context context, final @NonNull DataRadioStation station) {
        final WeakReference<Context> contextRef = new WeakReference<>(context);

        new AsyncTask<Void, Void, String>() {
            @Override
            protected String doInBackground(Void... params) {
                Context ctx = contextRef.get();
                if (ctx == null) {
                    return null;
                }

                final RadioDroidApp radioDroidApp = (RadioDroidApp) ctx.getApplicationContext();
                final OkHttpClient httpClient = radioDroidApp.getHttpClient();

                return Utils.downloadFeedRelative(httpClient, ctx, "json/vote/" + station.StationUuid, true, null);
            }

            @Override
            protected void onPostExecute(String result) {
                super.onPostExecute(result);
            }
        }.execute();
    }
}
