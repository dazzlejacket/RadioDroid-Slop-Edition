package net.programmierecke.radiodroid2.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.service.PlayerService;

/**
 * The home screen widget.
 *
 * <p>The widget shows the station that plays right now and offers a play/pause button
 * that drives the real player. It never holds a connection of its own - the widget only
 * reads the state that the player service publishes into the shared preferences and
 * refreshes itself when the player service announces a state change.</p>
 */
public class StationWidgetProvider extends AppWidgetProvider {

    private static final String TAG = "StationWidget";

    /**
     * Action strings understood by {@code PlayerService.onStartCommand(...)}.
     *
     * <p>The service keeps its own constants private, so the literal values are
     * duplicated here. They must be kept in sync with the constants of PlayerService.</p>
     */
    private static final String ACTION_PAUSE = "pause";
    private static final String ACTION_RESUME = "resume";

    private static final int REQUEST_CODE_OPEN_APP = 0;
    private static final int REQUEST_CODE_PAUSE = 1;
    private static final int REQUEST_CODE_RESUME = 2;

    private static final Object RECEIVER_LOCK = new Object();

    /** The receiver is kept in a static field, because the provider instance is short lived. */
    @Nullable
    private static BroadcastReceiver stateChangeReceiver;

    @Override
    public void onReceive(Context context, Intent intent) {
        // The receiver is registered in a static field, so it is gone when the process
        // was killed. Registering here makes sure the widget follows the player again.
        registerStateReceiver(context);
        super.onReceive(context, intent);
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        registerStateReceiver(context);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        super.onUpdate(context, appWidgetManager, appWidgetIds);
        registerStateReceiver(context);
        for (int appWidgetId : appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        super.onDeleted(context, appWidgetIds);
        // The remaining widgets may show a stale state.
        refreshAllWidgets(context);
    }

    @Override
    public void onDisabled(Context context) {
        super.onDisabled(context);
        // The last widget is gone, the receiver is not needed anymore.
        unregisterStateReceiver(context);
    }

    /**
     * Refreshes a single widget.
     */
    public static void updateWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_station);

        StationWidgetState state = StationWidgetState.read(context);
        boolean playing = state.isPlaying();

        views.setTextViewText(R.id.widget_station_state, stateText(context, state));
        views.setTextViewText(R.id.widget_station_name, state.hasStationName()
                ? state.getStationName()
                : context.getString(R.string.widget_no_station));

        // The station name opens the app.
        views.setOnClickPendingIntent(R.id.widget_station_name, openAppIntent(context));

        // The play/pause button drives the real player service.
        views.setTextViewText(R.id.widget_station_play_pause, context.getString(
                playing ? R.string.widget_action_pause : R.string.widget_action_play));
        views.setOnClickPendingIntent(R.id.widget_station_play_pause, playPauseIntent(context, playing));

        // The button of the first widget version keeps opening the app.
        views.setOnClickPendingIntent(R.id.widget_station_button, openAppIntent(context));

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }

    /**
     * The text of the small state line above the station name.
     */
    private static String stateText(Context context, StationWidgetState state) {
        if (state.isPlaying()) {
            return context.getString(R.string.widget_play_now);
        }
        if (state.hasStationName()) {
            return context.getString(R.string.widget_state_paused);
        }
        return context.getString(R.string.widget_state_no_station);
    }

    /**
     * Opens the app, the station name and the app button use it.
     */
    private static PendingIntent openAppIntent(Context context) {
        Intent intent = new Intent(context, ActivityMain.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context, REQUEST_CODE_OPEN_APP, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * Starts the player service with the action that the current state needs.
     */
    private static PendingIntent playPauseIntent(Context context, boolean playing) {
        Intent intent = new Intent(context, PlayerService.class);
        intent.setAction(playing ? ACTION_PAUSE : ACTION_RESUME);
        return PendingIntent.getService(context, playing ? REQUEST_CODE_PAUSE : REQUEST_CODE_RESUME, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * Refreshes every widget of this provider.
     */
    private static void refreshAllWidgets(@NonNull Context context) {
        Context appContext = context.getApplicationContext();
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(appContext);
        int[] appWidgetIds = appWidgetManager.getAppWidgetIds(
                new ComponentName(appContext, StationWidgetProvider.class));
        if (appWidgetIds == null || appWidgetIds.length == 0) {
            return;
        }
        for (int appWidgetId : appWidgetIds) {
            updateWidget(appContext, appWidgetManager, appWidgetId);
        }
    }

    /**
     * Registers the receiver that refreshes the widgets on a player state change.
     */
    private static void registerStateReceiver(@NonNull Context context) {
        synchronized (RECEIVER_LOCK) {
            if (stateChangeReceiver != null) {
                return;
            }
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context receiverContext, Intent intent) {
                    if (BuildConfig.DEBUG) AppLog.d(TAG, "player state changed, refreshing the widget");
                    refreshAllWidgets(receiverContext);
                }
            };
            LocalBroadcastManager.getInstance(context.getApplicationContext()).registerReceiver(
                    receiver, new IntentFilter(PlayerService.PLAYER_SERVICE_STATE_CHANGE));
            stateChangeReceiver = receiver;
            if (BuildConfig.DEBUG) AppLog.d(TAG, "player state receiver registered");
        }
    }

    /**
     * Unregisters the receiver again, so that nothing is leaked.
     */
    private static void unregisterStateReceiver(@NonNull Context context) {
        synchronized (RECEIVER_LOCK) {
            if (stateChangeReceiver == null) {
                return;
            }
            try {
                LocalBroadcastManager.getInstance(context.getApplicationContext())
                        .unregisterReceiver(stateChangeReceiver);
            } catch (Exception e) {
                if (BuildConfig.DEBUG) AppLog.w(TAG, "could not unregister the player state receiver", e);
            }
            stateChangeReceiver = null;
            if (BuildConfig.DEBUG) AppLog.d(TAG, "player state receiver unregistered");
        }
    }
}
