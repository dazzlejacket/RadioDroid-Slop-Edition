package net.programmierecke.radiodroid2.service;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.support.v4.media.MediaBrowserCompat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media.MediaBrowserServiceCompat;

import net.programmierecke.radiodroid2.IPlayerService;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.logging.AppLog;

import java.util.List;

/**
 * The browse tree that the car shows.
 *
 * <p>The service hands the tree of the browser to the car and the session of
 * the player to the controls of the car. The session token is the link
 * between the two: without it the car can browse but cannot play.</p>
 */
public class RadioDroidBrowserService extends MediaBrowserServiceCompat {
    private static final String TAG = "RadioDroidBrowserService";

    private RadioDroidBrowser radioDroidBrowser;
    private ServiceConnection playerServiceConnection;
    private IPlayerService playerService;

    @Override
    public void onCreate() {
        super.onCreate();

        radioDroidBrowser = new RadioDroidBrowser((RadioDroidApp) getApplication());
        radioDroidBrowser.setListener(this::notifyChildrenChanged);

        Intent anIntent = new Intent(this, PlayerService.class);
        anIntent.putExtra(PlayerService.PLAYER_SERVICE_NO_NOTIFICATION_EXTRA, true);
        try {
            startService(anIntent);
        } catch (IllegalStateException e) {
            // The app is in the background and Android does not allow a new
            // service to be started. The binding below creates the player
            // anyway, so the car can browse and play.
            AppLog.w(TAG, "The player service was not started: " + e.getMessage());
        }

        playerServiceConnection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
                playerService = IPlayerService.Stub.asInterface(iBinder);
                try {
                    RadioDroidBrowserService.this.setSessionToken(playerService.getMediaSessionToken());
                } catch (RemoteException e) {
                    AppLog.e(TAG, "Could not take the session of the player: " + e.getMessage());
                }
            }

            @Override
            public void onServiceDisconnected(ComponentName componentName) {
                playerService = null;
            }
        };

        bindService(anIntent, playerServiceConnection, Context.BIND_AUTO_CREATE);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        if (playerServiceConnection != null) {
            try {
                unbindService(playerServiceConnection);
            } catch (IllegalArgumentException e) {
                AppLog.w(TAG, "The player service was not bound: " + e.getMessage());
            }
            playerServiceConnection = null;
        }
    }

    @Nullable
    @Override
    public BrowserRoot onGetRoot(@NonNull String clientPackageName, int clientUid, @Nullable Bundle rootHints) {
        return radioDroidBrowser.onGetRoot(clientPackageName, clientUid, rootHints);
    }

    @Override
    public void onLoadChildren(@NonNull String parentId, @NonNull Result<List<MediaBrowserCompat.MediaItem>> result) {
        radioDroidBrowser.onLoadChildren(parentId, result);
    }

    @Override
    public void onSearch(@NonNull String query, @Nullable Bundle extras,
                          @NonNull Result<List<MediaBrowserCompat.MediaItem>> result) {
        radioDroidBrowser.onSearch(query, extras, result);
    }
}
