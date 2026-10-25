package net.programmierecke.radiodroid2.utils;

import android.content.Context;
import android.os.AsyncTask;
import android.os.RemoteException;

import net.programmierecke.radiodroid2.IPlayerService;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.lang.ref.WeakReference;

import okhttp3.OkHttpClient;

public class GetRealLinkAndPlayTask extends AsyncTask<Void, Void, String> {
    private final WeakReference<Context> contextRef;
    private final DataRadioStation station;
    private final WeakReference<IPlayerService> playerServiceRef;

    private final OkHttpClient httpClient;

    public GetRealLinkAndPlayTask(Context context, DataRadioStation station, IPlayerService playerService) {
        this.contextRef = new WeakReference<>(context);
        this.station = station;
        this.playerServiceRef = new WeakReference<>(playerService);

        RadioDroidApp radioDroidApp = (RadioDroidApp) context.getApplicationContext();
        httpClient = radioDroidApp.getHttpClient();
    }

    @Override
    protected String doInBackground(Void... params) {
        Context context = contextRef.get();
        if (context == null) {
            return null;
        }

        if (station.isImported()) {
            // The station was imported into the app, so the radio browser
            // does not know it and the address of the playlist is used.
            return station.StreamUrl;
        }

        String link = Utils.getRealStationLink(httpClient, context.getApplicationContext(), station.StationUuid);

        if ((link == null || link.isEmpty()) && station.StreamUrl != null
                && !station.StreamUrl.isEmpty()) {
            // The radio browser does not know the station, but it carries its
            // own address, so that one is used.
            link = station.StreamUrl;
        }

        return link;
    }

    @Override
    protected void onPostExecute(String result) {
        IPlayerService playerService = playerServiceRef.get();
        if (result != null && playerService != null && !isCancelled()) {
            try {
                station.playableUrl = result;
                playerService.SetStation(station);
                playerService.Play(false);
            } catch (RemoteException e) {
                e.printStackTrace();
            }
        }
        super.onPostExecute(result);
    }
}
