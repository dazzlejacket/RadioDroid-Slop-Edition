package net.programmierecke.radiodroid2;

import android.content.Context;
import android.content.SharedPreferences;
import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.preference.PreferenceManager;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Random;
import java.util.Vector;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Created by segler on 15.02.18.
 */

public class RadioBrowserServerManager {
    /**
     * The mirror that worked the last time.
     *
     * <p>The field is written by one thread and read by another one, so it is
     * volatile. The methods that read it and write it are synchronized, so
     * that two threads do not pick two different mirrors and that the list of
     * the mirrors is not built twice at the same time.</p>
     */
    static volatile String currentServer = null;

    /**
     * The mirrors of the directory that are known.
     *
     * <p>The list lives as long as the process. It is not written to the disk,
     * because the mirrors of the directory are found again by the name of the
     * host, and a mirror that is not in the list any more is of no use to the
     * app.</p>
     */
    static volatile String[] serverList = null;

    /**
     * Suffix every official Radio Browser API mirror uses. The public mirrors are
     * named like de1.api.radio-browser.info / nl1.api.radio-browser.info, and the
     * round robin entry is all.api.radio-browser.info.
     *
     * Reverse DNS is attacker influenceable (see issue #243), so a host name that
     * comes back from a PTR lookup is only trusted when it matches this suffix.
     */
    static final String ALLOWED_MIRROR_SUFFIX = ".api.radio-browser.info";

    /**
     * The round robin entry which resolves to all mirrors.
     */
    static final String ROUND_ROBIN_SERVER = "all.api.radio-browser.info";

    /**
     * Test if a server is reachable
     * @param serverName the server to test
     * @param httpClient the configured OkHttpClient to use for SSL/TLS handling
     * @param context the application context to access preferences
     * @return true if server is reachable, false otherwise
     */
    private static boolean isServerAvailable(String serverName, OkHttpClient httpClient, Context context) {
        // Check if Radio Browser server checking is disabled in preferences
        if (context != null) {
            SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
            boolean checkRadioBrowserServer = sharedPreferences.getBoolean("settings_check_radio_browser_server", true);

            if (!checkRadioBrowserServer) {
                AppLog.i("DNS", "Radio Browser server checking disabled in preferences, skipping server availability check for " + serverName);
                return true;
            }
        } else {
            AppLog.w("DNS", "Context is null, skipping server availability check for " + serverName);
            // If context is null, we cannot access preferences, so we skip the check
            return true;
        }
        
        // On API level 24 and below, always return true to avoid potential compatibility issues
        if (android.os.Build.VERSION.SDK_INT <= 24) {
            AppLog.i("DNS", "API level <= 24: Skipping server availability check for " + serverName);
            return true;
        }

        try {
            Request request = new Request.Builder()
                    .url("https://" + serverName + "/")
                    .head() // HEAD avoids downloading the (multi MB) station index
                    .build();
            
            try (Response response = httpClient.newCall(request).execute()) {
                return response.isSuccessful();
            }
        } catch (IOException e) {
            AppLog.w("DNS", "Server " + serverName + " is not available: " + e.getMessage());
            return false;
        }
    }

    /**
     * Blocking: do dns request do get a list of all available servers
     * @param httpClient the configured OkHttpClient to use for SSL/TLS handling
     * @param context the application context to access preferences
     */
    private static String[] doDnsServerListing(OkHttpClient httpClient, Context context) {
        AppLog.d("DNS", "doDnsServerListing()");
        Vector<String> listResult = new Vector<String>();
        // Mirrors that passed the allowlist, but are not (yet) known to answer requests.
        // They are only used when not a single mirror answered.
        Vector<String> allowlistedButUnreachable = new Vector<String>();
        try {
            // add all round robin servers one by one to select them separately
            InetAddress[] list = InetAddress.getAllByName(ROUND_ROBIN_SERVER);
            for (InetAddress item : list) {
                // do not use original variable, it could fall back to "all.api.radio-browser.info"
                String currentHostAddress = item.getHostAddress();
                InetAddress new_item = InetAddress.getByName(currentHostAddress);
                AppLog.i("DNS", "Found: " + new_item + " -> " + new_item.getCanonicalHostName());
                String name = item.getCanonicalHostName();
                // Only accept mirrors that belong to the radio-browser.info API domain
                // (note the minus between "radio" and "browser"); reverse DNS can
                // return a host outside it. See issue #243.
                if (!name.equals(ROUND_ROBIN_SERVER)
                        && !name.equals(currentHostAddress)
                        && name.endsWith(ALLOWED_MIRROR_SUFFIX)) {
                    // Test if server is available before adding it
                    if (isServerAvailable(name, httpClient, context)) {
                        AppLog.i("DNS", "Added entry: '" + name + "'");
                        listResult.add(name);
                    } else {
                        AppLog.i("DNS", "Skipping unavailable server: '" + name + "'");
                        allowlistedButUnreachable.add(name);
                    }
                }
            }
        } catch (UnknownHostException e) {
            e.printStackTrace();
        }
        if (listResult.isEmpty()){
            // should we inform people that their internet provider is not able to do reverse lookups? (= is shit)
            AppLog.w("DNS", "Fallback to all.api.radio-browser.info because dns call did not work.");
            if (!allowlistedButUnreachable.isEmpty()) {
                // Every allowlisted mirror failed the availability probe. This is most
                // likely a temporary network problem rather than a dead mirror set, so
                // fall back to the allowlisted hosts instead of leaving the app without
                // any server at all.
                AppLog.w("DNS", "No mirror answered the availability probe, falling back to the allowlisted mirrors: " + allowlistedButUnreachable);
                listResult.addAll(allowlistedButUnreachable);
            } else if (isServerAvailable(ROUND_ROBIN_SERVER, httpClient, context)) {
                // Check if fallback server is available
                listResult.add(ROUND_ROBIN_SERVER);
            } else {
                // The round robin entry is part of the allowlist, so it is safe to use
                // it even when the probe failed. Otherwise the app would have no
                // server at all and the station list would stay empty.
                AppLog.e("DNS", "Fallback server is also unavailable, using it anyway to keep the app functional.");
                listResult.add(ROUND_ROBIN_SERVER);
            }
        }
        AppLog.d("DNS", "doDnsServerListing() Found servers: " + listResult.size());
        return listResult.toArray(new String[0]);
    }

    /**
     * Blocking: return current cached server list. Generate list if still null.
     * @param forceRefresh whether to force refresh the server list
     * @param httpClient the configured OkHttpClient to use for SSL/TLS handling
     * @param context the application context to access preferences
     */
    public static synchronized String[] getServerList(boolean forceRefresh, OkHttpClient httpClient, Context context){
        if (serverList == null || serverList.length == 0 || forceRefresh){
            serverList = doDnsServerListing(httpClient, context);
        }
        return serverList;
    }

    /**
     * Blocking: return current cached server list. Generate list if still null.
     * @deprecated Use getServerList(boolean, OkHttpClient, Context) instead for proper SSL/TLS handling
     */
    @Deprecated
    public static String[] getServerList(boolean forceRefresh){
        // Fallback to HttpClient.getInstance() for backward compatibility
        return getServerList(forceRefresh, HttpClient.getInstance(), null);
    }
    
    /**
     * Blocking: return current cached server list. Generate list if still null.
     * @deprecated Use getServerList(boolean, OkHttpClient, Context) instead for proper SSL/TLS handling and preference support
     */
    @Deprecated
    public static String[] getServerList(boolean forceRefresh, OkHttpClient httpClient){
        // Fallback to null context for backward compatibility
        return getServerList(forceRefresh, httpClient, null);
    }

    /**
     * Blocking: return current selected server. Select one, if there is no current server.
     * @param httpClient the configured OkHttpClient to use for SSL/TLS handling
     * @param context the application context to access preferences
     */
    public static synchronized String getCurrentServer(OkHttpClient httpClient, Context context) {
        if (currentServer == null){
            String[] serverList = getServerList(false, httpClient, context);
            if (serverList.length > 0){
                Random rand = new Random();
                currentServer = serverList[rand.nextInt(serverList.length)];
                AppLog.d("SRV", "Selected new default server: " + currentServer);
            }else{
                AppLog.e("SRV", "no servers found");
            }
        }
        return currentServer;
    }

    /**
     * Blocking: return current selected server. Select one, if there is no current server.
     * @deprecated Use getCurrentServer(OkHttpClient, Context) instead for proper SSL/TLS handling and preference support
     */
    @Deprecated
    public static String getCurrentServer() {
        // Fallback to HttpClient.getInstance() for backward compatibility
        return getCurrentServer(HttpClient.getInstance(), null);
    }
    
    /**
     * Blocking: return current selected server. Select one, if there is no current server.
     * @deprecated Use getCurrentServer(OkHttpClient, Context) instead for proper SSL/TLS handling and preference support
     */
    @Deprecated
    public static String getCurrentServer(OkHttpClient httpClient) {
        // Fallback to null context for backward compatibility
        return getCurrentServer(httpClient, null);
    }

    /**
     * Set new server as current
     */
    public static synchronized void setCurrentServer(String newServer){
        currentServer = newServer;
    }

    /**
     * Construct full url from server and path
     */
    public static String constructEndpoint(String server, String path){
        return "https://" + server + "/" + path;
    }
}
