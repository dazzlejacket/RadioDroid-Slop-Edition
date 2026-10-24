package net.programmierecke.radiodroid2.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.List;

/**
 * The home screen widget.
 *
 * <p>The widget shows the station that plays right now and offers a button
 * that opens the app. It never holds a connection of its own - the widget
 * only reads the state that the player service already knows.</p>
 */
public class StationWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId);
        }
    }

    /**
     * Refreshes a single widget.
     */
    public static void updateWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_station);

        String stationName = currentStationName(context);
        views.setTextViewText(R.id.widget_station_name, stationName);
        views.setTextViewText(R.id.widget_station_state, context.getString(R.string.widget_play_now));

        Intent intent = new Intent(context, ActivityMain.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_station_button, pendingIntent);

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }

    /**
     * The name of the station that plays right now.
     *
     * @return the name, or a placeholder when nothing plays.
     */
    private static String currentStationName(Context context) {
        try {
            RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
            List<DataRadioStation> history = app.getHistoryManager().getList();
            if (history != null && !history.isEmpty()) {
                DataRadioStation station = history.get(0);
                if (station != null && station.Name != null && !station.Name.trim().isEmpty()) {
                    return station.Name.trim();
                }
            }
        } catch (Exception e) {
            // The widget must never crash the launcher.
        }
        return context.getString(R.string.widget_no_station);
    }
}
