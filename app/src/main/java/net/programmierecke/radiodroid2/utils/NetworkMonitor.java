package net.programmierecke.radiodroid2.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import net.programmierecke.radiodroid2.logging.AppLog;

/**
 * Replaces the deprecated {@link ConnectivityManager#CONNECTIVITY_ACTION}
 * broadcast with the {@link ConnectivityManager.NetworkCallback} API.
 *
 * <p>The broadcast was deprecated in API 24 and is not delivered to apps that
 * target API 24 or newer when it is registered at runtime, so the playback
 * recovery after a network drop silently stopped working.
 */
public class NetworkMonitor {

    private static final String TAG = "NetworkMonitor";

    /**
     * Called when a network with internet access becomes available again.
     */
    public interface Callback {
        void onNetworkAvailable();
    }

    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean registered;
    private NetworkCallbackDelivery delivery;

    /**
     * Starts listening for network availability.
     */
    public void register(Context context, Callback callback) {
        if (registered) {
            return;
        }

        connectivityManager = (ConnectivityManager) context.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager == null) {
            AppLog.w(TAG, "No connectivity manager, cannot watch the network.");
            return;
        }

        // ConnectivityManager invokes callbacks on its own HandlerThread. Media3
        // belongs to the main application thread; never resume it directly here.
        Handler mainHandler = new Handler(Looper.getMainLooper());
        NetworkCallbackDelivery currentDelivery = new NetworkCallbackDelivery(mainHandler::post);
        currentDelivery.activate(callback::onNetworkAvailable);
        delivery = currentDelivery;
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                AppLog.i(TAG, "Network available.");
                currentDelivery.available();
            }
        };

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connectivityManager.registerDefaultNetworkCallback(networkCallback);
            } else {
                NetworkRequest request = new NetworkRequest.Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        .build();
                connectivityManager.registerNetworkCallback(request, networkCallback);
            }
            registered = true;
        } catch (RuntimeException e) {
            // registerDefaultNetworkCallback throws when too many callbacks are
            // registered for the process. Do not crash the playback for it.
            AppLog.w(TAG, "Could not register the network callback: " + e.getMessage());
            currentDelivery.deactivate();
            networkCallback = null;
        }
    }

    /**
     * Stops listening for network availability.
     */
    public void unregister(Context context) {
        if (delivery != null) {
            delivery.deactivate();
            delivery = null;
        }
        if (!registered || networkCallback == null) {
            registered = false;
            networkCallback = null;
            return;
        }

        try {
            if (connectivityManager != null) {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            }
        } catch (RuntimeException e) {
            AppLog.w(TAG, "Could not unregister the network callback: " + e.getMessage());
        } finally {
            registered = false;
            networkCallback = null;
        }
    }
}
