package net.programmierecke.radiodroid2;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import android.Manifest;
import android.app.UiModeManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.logging.Diagnostics;
import android.util.TypedValue;
import android.webkit.MimeTypeMap;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.content.PermissionChecker;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import com.mikepenz.iconics.IconicsColor;
import com.mikepenz.iconics.IconicsDrawable;
import com.mikepenz.iconics.IconicsSize;
import com.mikepenz.iconics.typeface.IIcon;

import net.programmierecke.radiodroid2.players.PlayStationTask;
import net.programmierecke.radiodroid2.players.selector.PlayerSelectorDialog;
import net.programmierecke.radiodroid2.players.selector.PlayerType;
import net.programmierecke.radiodroid2.players.exoplayer.StreamContentType;
import net.programmierecke.radiodroid2.radiobrowser.DirectoryAccess;
import net.programmierecke.radiodroid2.radiobrowser.MirrorCircuit;
import net.programmierecke.radiodroid2.radiobrowser.RequestGate;
import net.programmierecke.radiodroid2.service.ConnectivityChecker;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.TrackTitleSplitter;

import net.programmierecke.radiodroid2.proxy.ProxySettings;
import net.programmierecke.radiodroid2.utils.AppTheme;
import net.programmierecke.radiodroid2.utils.Tls12SocketFactory;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.Authenticator;
import okhttp3.ConnectionSpec;
import okhttp3.Credentials;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.Route;
import okhttp3.TlsVersion;

public class Utils {
    private static int loadIcons = -1;

    /**
     * The tag of the lines of the radio browser in the log.
     */
    private static final String TAG_DOWN = "DOWN";

    /**
     * The rules of the way the radio browser is asked.
     *
     * <p>The object lives as long as the process, so the memory of the
     * mirrors that did not answer is shared by every screen of the app and the
     * questions that are already on their way are asked only once.</p>
     */
    private static final DirectoryAccess DIRECTORY_ACCESS = new DirectoryAccess(
            new MirrorCircuit(),
            new RequestGate(),
            DirectoryAccess.DEFAULT_MAX_ATTEMPTS,
            System::currentTimeMillis);

    /**
     * The preference that holds the separators between the artist and the
     * track name.
     */
    public static final String PREF_METADATA_SEPARATORS = "settings_metadata_separators";

    /**
     * The preference that holds the theme of the app.
     */
    public static final String PREF_THEME = "theme_name";

    /**
     * Check if the app is running on Android TV
     * @param context The application context
     * @return true if running on Android TV, false otherwise
     */
    public static boolean isRunningOnTV(Context context) {
        UiModeManager uiModeManager = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
        return uiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    /**
     * Check if the app has a specific permission
     * @param context The application context
     * @param permission The permission to check
     * @return true if permission is granted, false otherwise
     */
    public static boolean hasPermission(Context context, String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PermissionChecker.PERMISSION_GRANTED;
    }

    public static int parseIntWithDefault(String number, int defaultVal) {
        try {
            return Integer.parseInt(number);
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }

    /**
     * How long an answer of the radio browser may be used, when the directory
     * answered it the last time.
     */
    public static final long CACHE_MAX_AGE_MILLIS = 60L * 60L * 1000L;

    /**
     * How long an answer of the radio browser may be used, when the directory
     * cannot be reached at all.
     *
     * <p>An answer of a week ago is a lot worse than a fresh one, but it is a
     * lot better than an empty list. The app stays usable while the directory
     * of the radio browser is down.</p>
     */
    public static final long STALE_CACHE_MAX_AGE_MILLIS = 7L * 24L * 60L * 60L * 1000L;

    public static String getCacheFile(Context ctx, String theURI) {
        return getCacheFile(ctx, theURI, CACHE_MAX_AGE_MILLIS);
    }

    /**
     * The kept answer of a question to the radio browser.
     *
     * @param ctx          the context of the app.
     * @param theURI       the name of the file of the answer.
     * @param maxAgeMillis how old the answer may be at most.
     * @return the answer, or null when there is none or it is too old.
     */
    public static String getCacheFile(Context ctx, String theURI, long maxAgeMillis) {
        StringBuilder chaine = new StringBuilder();
        try {
            String aFileName = theURI.toLowerCase().replace("http://", "");
            aFileName = aFileName.toLowerCase().replace("https://", "");
            aFileName = sanitizeName(aFileName);

            File file = new File(ctx.getCacheDir().getAbsolutePath() + "/" + aFileName);
            Date lastModDate = new Date(file.lastModified());

            Date now = new Date();
            long millis = now.getTime() - file.lastModified();
            long secs = millis / 1000;
            long mins = secs / 60;
            long hours = mins / 60;

            if (BuildConfig.DEBUG) {
                AppLog.d("UTIL", "File last modified : " + lastModDate + " secs=" + secs + "  mins=" + mins + " hours=" + hours);
            }

            if (millis < maxAgeMillis) {
                if (file.length() > DIRECTORY_CACHE_ENTRY_BYTES) return null;
                FileInputStream aStream = new android.util.AtomicFile(file).openRead();
                BufferedReader rd = new BufferedReader(new InputStreamReader(aStream));
                String line;
                while ((line = rd.readLine()) != null) {
                    // The lines are kept apart, so that the answer is the same
                    // text as the one that was written.
                    chaine.append(line).append('\n');
                }
                rd.close();
                if (BuildConfig.DEBUG) {
                    AppLog.d("UTIL", "used cache for:" + theURI);
                }
                return chaine.toString();
            }
            if (BuildConfig.DEBUG) {
                AppLog.d("UTIL", "do not use cache, because too old:" + theURI);
            }
            return null;
        } catch (Exception e) {
            AppLog.e("UTIL", "getCacheFile() " + e);
        }
        return null;
    }

    private static final int DIRECTORY_CACHE_ENTRY_BYTES = 4 * 1024 * 1024;

    public static synchronized void writeFileCache(Context ctx, String theURI, String content) {
        try {
            String aFileName = theURI.toLowerCase().replace("http://", "");
            aFileName = aFileName.toLowerCase().replace("https://", "");
            aFileName = sanitizeName(aFileName);

            File f = new File(ctx.getCacheDir() + "/" + aFileName);
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > DIRECTORY_CACHE_ENTRY_BYTES) return;
            android.util.AtomicFile cache = new android.util.AtomicFile(f);
            FileOutputStream output = null;
            try {
                output = cache.startWrite();
                output.write(bytes);
                cache.finishWrite(output);
            } catch (IOException failure) {
                cache.failWrite(output);
                throw failure;
            }
        } catch (Exception e) {
            AppLog.e("UTIL", "writeFileCache() could not write to cache file for:" + theURI);
        }
    }

    /**
     * The answer of one question to one mirror, and the health of the mirror.
     *
     * <p>The answer and the health are two different things: a mirror that
     * answers that it does not know a station is a healthy mirror, and only a
     * mirror that does not answer at all is a broken mirror.</p>
     */
    private static final class FeedAnswer {

        private final String body;
        private final boolean broken;

        FeedAnswer(String body, boolean broken) {
            this.body = body;
            this.broken = broken;
        }

        String getBody() {
            return body;
        }

        boolean isBroken() {
            return broken;
        }
    }

    private static FeedAnswer downloadFeed(OkHttpClient httpClient, Context ctx, String theURI,
                                           boolean forceUpdate, Map<String, String> dictParams,
                                           List<String> expectedUuids) {
        AppLog.i("DOWN", "Url=" + theURI);
        // The cache is kept under the address of the request together with
        // its parameters. Two requests for the same address with different
        // parameters - a different filter for example - are two different
        // answers and may not share one file.
        String cacheKey = cacheKeyOf(theURI, dictParams);
        if (!forceUpdate) {
            String cache = getCacheFile(ctx, cacheKey);
            if (cache != null) {
                return new FeedAnswer(cache, false);
            }
        }
        AppLog.i("DOWN", "Url=" + theURI + " (not cached)");

        try {
            HttpUrl url = HttpUrl.parse(theURI);
            Request.Builder requestBuilder = new Request.Builder().url(url);

            if (dictParams != null) {
                // The radio browser reads the parameters of a POST from the
                // form of the body, not from a JSON document. A JSON body is
                // silently ignored: the answer is then the unfiltered
                // default page of the directory, or an empty list for the
                // endpoints that answer with a list of rows. The parameters
                // are sent as a form, which every endpoint of the directory
                // understands.
                requestBuilder.post(formBody(dictParams));
            } else {
                requestBuilder.get();
            }

            Request request = requestBuilder.build();
            okhttp3.Response response = httpClient.newCall(request).execute();

            okhttp3.ResponseBody body = response.body();
            String responseStr = body == null ? null : body.string();

            if (!response.isSuccessful()) {
                AppLog.e("UTIL", "Unsuccessful response: " + response.message() + "\n" + responseStr);
                // A mirror that answers with an error of the request - the
                // station does not exist, for example - is a healthy mirror.
                // Only a mirror that is in trouble itself is a broken one.
                return new FeedAnswer(null, response.code() >= 500);
            }

            // An answer without any text is not an answer of the directory.
            // The mirror is healthy, but it has nothing to say, and the empty
            // text is not written into the cache, because it would be the
            // answer of the next question as well.
            if (responseStr == null || responseStr.trim().isEmpty()) {
                AppLog.i("UTIL", "The answer of the radio browser is empty.");
                return new FeedAnswer(null, false);
            }

            if (expectedUuids == null || containsStationUuids(responseStr, expectedUuids)) {
                writeFileCache(ctx, cacheKey, responseStr);
            }
            return new FeedAnswer(responseStr, false);
        } catch (Exception e) {
            AppLog.e("UTIL", "downloadFeed() " + e);
            // The mirror did not answer at all.
            return new FeedAnswer(null, true);
        }
    }

    /**
     * The name under which the answer of a request is kept in the cache.
     *
     * <p>The parameters of the request are part of the name, because the
     * answers of two requests with different parameters are two different
     * answers. The parameters are held by a number, because the name of the
     * file of the cache may only hold a few plain characters and two
     * different sets of parameters must never end up in the same file.</p>
     *
     * @param theURI     the address of the request.
     * @param dictParams the parameters of the request, may be null.
     * @return the name of the file of the cache.
     */
    @NonNull
    private static String cacheKeyOf(@NonNull String theURI, @Nullable Map<String, String> dictParams) {
        // The name of the mirror is not part of the name of the file. The
        // answer of the directory is the same for every mirror, so it is still
        // there when the app has to ask another one.
        String path = pathOf(theURI);
        if (dictParams == null || dictParams.isEmpty()) {
            return path;
        }
        // The order of the parameters must not change the name, otherwise the
        // same request would be cached under several names.
        List<String> names = new ArrayList<>(dictParams.keySet());
        Collections.sort(names);
        StringBuilder plain = new StringBuilder();
        for (String name : names) {
            String value = dictParams.get(name);
            plain.append(name).append('=').append(value == null ? "" : value).append('\n');
        }
        long hash = plain.toString().hashCode() & 0xffffffffL;
        return path + "#" + Long.toHexString(hash);
    }

    /**
     * The path of an address, without the scheme and without the host.
     *
     * @param theURI the address.
     * @return the path of the address.
     */
    @NonNull
    private static String pathOf(@NonNull String theURI) {
        int schemeEnd = theURI.indexOf("://");
        if (schemeEnd < 0) {
            return theURI;
        }
        String withoutHost = theURI.substring(schemeEnd + 3);
        int slash = withoutHost.indexOf('/');
        return slash < 0 ? "" : withoutHost.substring(slash + 1);
    }

    /**
     * The name under which the answer of a question to the radio browser is
     * kept in the cache.
     *
     * <p>The name holds the path of the question and the parameters of the
     * question, but not the name of the mirror. The answer of the directory
     * is the same for every mirror, so it is still there when the app has to
     * ask another one.</p>
     *
     * @param theRelativeUri the path of the question.
     * @param dictParams     the parameters of the question, may be null.
     * @return the name of the file of the answer.
     */
    @NonNull
    public static String radioBrowserCacheKey(@NonNull String theRelativeUri,
                                              @Nullable Map<String, String> dictParams) {
        return cacheKeyOf(theRelativeUri, dictParams);
    }

    /**
     * Builds the body of a request to the radio browser.
     *
     * <p>The directory reads the parameters of a POST from the form of the
     * body. A body in JSON is read as an empty form, so the request would
     * answer with the unfiltered default page of the directory instead of the
     * rows that were asked for.</p>
     *
     * @param dictParams the parameters of the request.
     * @return the body of the request.
     */
    @NonNull
    private static okhttp3.RequestBody formBody(@NonNull Map<String, String> dictParams) {
        okhttp3.FormBody.Builder builder = new okhttp3.FormBody.Builder();
        for (Map.Entry<String, String> entry : dictParams.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            builder.add(entry.getKey(), entry.getValue());
        }
        return builder.build();
    }

    /**
     * Asks the radio browser for something.
     *
     * <p>The mirrors are asked one after the other. A mirror that did not
     * answer is remembered and is not asked again for a while, so a broken
     * mirror is not hammered with every single question of the app. When no
     * mirror answers, the answer of the last time is used, so the app stays
     * usable while the directory of the radio browser is down.</p>
     *
     * @param httpClient    the client of the app.
     * @param ctx           the context of the app.
     * @param theRelativeUri the path of the question.
     * @param forceUpdate   true when the answer of the cache may not be used.
     * @param dictParams    the parameters of the question, may be null.
     * @return the answer of the directory, or null when it could not be
     *         reached and there is no kept answer either.
     */
    public static String downloadFeedRelative(OkHttpClient httpClient, Context ctx, String theRelativeUri, boolean forceUpdate, Map<String, String> dictParams) {
        return downloadFeedRelative(httpClient, ctx, theRelativeUri, forceUpdate, dictParams, null);
    }

    private static String downloadFeedRelative(OkHttpClient httpClient, Context ctx, String theRelativeUri,
                                               boolean forceUpdate, Map<String, String> dictParams,
                                               List<String> expectedUuids) {
        // The questions of the radio browser are short, so they get a deadline
        // for the whole question. The client of the app has no such deadline,
        // because it is also the client of the streams, and a stream is read
        // for hours.
        final OkHttpClient client = radioBrowserClient(httpClient, ctx);

        // try current server for download
        String currentServer = RadioBrowserServerManager.getCurrentServer(client, ctx);
        if (currentServer == null) {
            return null;
        }

        // The mirrors that may be asked. The mirror that worked the last time
        // comes first, so that the app stays on a mirror that answers.
        List<String> mirrors = new ArrayList<>();
        mirrors.add(currentServer);
        for (String server : RadioBrowserServerManager.getServerList(false, client, ctx)) {
            if (server != null && !server.equals(currentServer)) {
                mirrors.add(server);
            }
        }

        // The name of the file of the answer does not hold the name of the
        // mirror, so the answer of the last time is found for every mirror.
        final String cacheKey = cacheKeyOf(theRelativeUri, dictParams);

        DirectoryAccess.Answer answer = DIRECTORY_ACCESS.ask(cacheKey, mirrors,
                mirror -> {
                    String endpoint = RadioBrowserServerManager.constructEndpoint(mirror, theRelativeUri);
                    FeedAnswer feed = downloadFeed(client, ctx, endpoint, forceUpdate, dictParams, expectedUuids);
                    boolean incomplete = expectedUuids != null
                            && !containsStationUuids(feed.getBody(), expectedUuids);
                    return new DirectoryAccess.Result(feed.getBody(), feed.isBroken(), incomplete);
                },
                () -> getCacheFile(ctx, cacheKey, STALE_CACHE_MAX_AGE_MILLIS));

        if (answer == null) {
            reportDirectory("radio_browser", mirrors.size(), 0, 0, false);
            return null;
        }

        if (answer.getMirror() != null) {
            // set the working server as new current server
            RadioBrowserServerManager.setCurrentServer(answer.getMirror());
        }
        if (answer.isFromCache()) {
            AppLog.w(TAG_DOWN, "the radio browser could not be reached, the answer of the last time is used");
        }
        reportDirectory("radio_browser", mirrors.size(), answer.getAttempts(),
                answer.getFailures(), answer.isFromCache());
        return answer.getBody();
    }

    /**
     * The client of the radio browser.
     *
     * <p>A question to the radio browser is short: a list of stations or the
     * information about one station. The client of the radio browser gets a
     * deadline for the whole question, so that a question to a server that is
     * in trouble cannot hold the app for ever. The client of the app has no
     * such deadline, because it is also the client of the streams and a
     * stream is read for hours.</p>
     *
     * @param httpClient the client that was given.
     * @param ctx        the context of the app, may be null.
     * @return the client of the radio browser.
     */
    @NonNull
    private static OkHttpClient radioBrowserClient(@NonNull OkHttpClient httpClient,
                                                   @Nullable Context ctx) {
        if (ctx != null) {
            Context application = ctx.getApplicationContext();
            if (application instanceof RadioDroidApp) {
                return ((RadioDroidApp) application).getRadioBrowserHttpClient();
            }
        }
        return httpClient;
    }

    /**
     * Writes the numbers of a question to the radio browser into the log.
     *
     * @param what      the name of the event.
     * @param mirrors   how many mirrors the app knows.
     * @param attempts  how many mirrors were asked.
     * @param failures  how many mirrors did not answer.
     * @param fromCache whether the answer came from the cache of the app.
     */
    private static void reportDirectory(String what, int mirrors, int attempts,
                                        int failures, boolean fromCache) {
        Map<String, Object> values = new HashMap<>();
        values.put("mirrors", mirrors);
        values.put("attempts", attempts);
        values.put("failures", failures);
        values.put("cached", fromCache ? 1 : 0);
        Diagnostics.summary(TAG_DOWN, what, values);
    }

    /**
     * Asks the radio browser for the stations whose name holds a word.
     *
     * <p>The directory has no search by the address of the page of a
     * station, so the word of the name of the station is the only way to
     * find a station by the address of its page.</p>
     *
     * @param httpClient the client of the app.
     * @param ctx        the context of the app.
     * @param name       the word of the name of the station.
     * @param limit      how many stations are asked for at most.
     * @return the stations of the directory, or null when the directory could
     *         not be reached.
     */
    public static List<DataRadioStation> getStationsByName(OkHttpClient httpClient, Context ctx, String name, int limit) {
        if (name == null || name.trim().isEmpty()) {
            return new ArrayList<>();
        }
        HashMap<String, String> p = new HashMap<>();
        // The word goes into the body of the request as it is written. The
        // body writes it out in the form of the web, so a word that holds a
        // space arrives at the directory as a space and not as a plus.
        p.put("name", name.trim());
        p.put("limit", String.valueOf(limit));
        p.put("order", "clickcount");
        p.put("reverse", "true");
        // The search by a word of the name is used and not the search by the
        // whole name: the name of a host gives words, and the station may be
        // named by only some of them.
        String result = Utils.downloadFeedRelative(httpClient, ctx, "json/stations/search", true, p);
        if (result == null) {
            return null;
        }
        try {
            List<DataRadioStation> list = DataRadioStation.DecodeJson(result);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            AppLog.e("UTIL", "getStationsByName() " + e);
            return new ArrayList<>();
        }
    }

    public static String getRealStationLink(OkHttpClient httpClient, Context ctx, String stationId) {
        String replacement = net.programmierecke.radiodroid2.station.StationStreamOverride.get(ctx, stationId);
        if (replacement != null) return replacement;
        AppLog.i("UTIL", "StationUUID:" + stationId);
        String result = Utils.downloadFeedRelative(httpClient, ctx, "json/url/" + stationId, true, null);
        if (result != null) {
            AppLog.i("UTIL", result);
            JSONObject jsonObj;
            try {
                jsonObj = new JSONObject(result);
                return jsonObj.getString("url");
            } catch (Exception e) {
                AppLog.e("UTIL", "getRealStationLink() " + e);
            }
        }
        return null;
    }

    @Deprecated
    public static DataRadioStation getStationById(OkHttpClient httpClient, Context ctx, String stationId) {
        AppLog.w("UTIL", "Search by id:" + stationId);
        String result = Utils.downloadFeed(httpClient, ctx, "json/stations/byid/" + stationId, true, null, null).getBody();
        if (result != null) {
            try {
                List<DataRadioStation> list = DataRadioStation.DecodeJson(result);
                if (list != null) {
                    if (list.size() == 1) {
                        return list.get(0);
                    }
                    AppLog.e("UTIL", "stations by id did have length:" + list.size());
                }
            } catch (Exception e) {
                AppLog.e("UTIL", "getStationByid() " + e);
            }
        }
        return null;
    }

    public static DataRadioStation getStationByUuid(OkHttpClient httpClient, Context ctx, String stationUuid) {
        AppLog.w("UTIL", "Search by uuid:" + stationUuid);
        String result = Utils.downloadFeedRelative(httpClient, ctx, "json/stations/byuuid/" + stationUuid, true, null);
        if (result != null) {
            try {
                List<DataRadioStation> list = DataRadioStation.DecodeJson(result);
                if (list != null) {
                    if (list.size() == 1) {
                        return list.get(0);
                    }
                    AppLog.e("UTIL", "stations by uuid did have length:" + list.size());
                }
            } catch (Exception e) {
                AppLog.e("UTIL", "getStationByUuid() " + e);
            }
        }
        return null;
    }

    /**
     * The number of stations that are asked for in one request.
     *
     * <p>The directory answers a long list of identifiers, but a request
     * with a very long body is refused by some of the servers. The list is
     * therefore asked for in parts.</p>
     */
    private static final int UUID_BATCH_SIZE = 100;

    /**
     * Asks the radio browser for the stations of a list of identifiers.
     *
     * <p>The answer of the directory is the proof that a station is still
     * known. A part of the list that could not be asked for would leave the
     * stations of that part unproven, so the whole answer is given up rather
     * than letting the stations look as if they had been removed from the
     * directory.</p>
     *
     * @param httpClient the client of the app.
     * @param ctx        the context of the app.
     * @param listUuids  the identifiers of the stations.
     * @return the stations of the directory, or null when the directory could
     *         not answer for every identifier.
     */
    public static List<DataRadioStation> getStationsByUuid(OkHttpClient httpClient, Context ctx, Iterable<String> listUuids) {
        List<String> wanted = new ArrayList<>();
        for (String uuid : listUuids) {
            if (uuid != null && !uuid.isEmpty()) {
                wanted.add(uuid);
            }
        }
        if (wanted.isEmpty()) {
            return new ArrayList<>();
        }

        List<DataRadioStation> found = new ArrayList<>();
        for (int start = 0; start < wanted.size(); start += UUID_BATCH_SIZE) {
            List<String> batch = wanted.subList(start, Math.min(start + UUID_BATCH_SIZE, wanted.size()));
            List<DataRadioStation> part = askForStationsByUuid(httpClient, ctx, batch);
            if (part == null) {
                // The answer is not complete, so it proves nothing.
                AppLog.w("UTIL", "The directory did not answer for every station of the list");
                return null;
            }
            java.util.Set<String> returned = new java.util.HashSet<>();
            for (DataRadioStation station : part) returned.add(station.StationUuid);
            if (!returned.containsAll(batch)) {
                AppLog.w("UTIL", "The directory answered with an incomplete station list");
                return null;
            }
            found.addAll(part);
        }
        return found;
    }

    private static boolean containsStationUuids(String body, List<String> expected) {
        if (body == null) return false;
        java.util.Set<String> returned = new java.util.HashSet<>();
        for (DataRadioStation station : DataRadioStation.DecodeJson(body)) returned.add(station.StationUuid);
        return returned.containsAll(expected);
    }

    /**
     * Asks the radio browser for one part of a list of stations.
     *
     * @return the stations, or null when the directory could not answer.
     */
    private static List<DataRadioStation> askForStationsByUuid(OkHttpClient httpClient, Context ctx, List<String> uuids) {
        AppLog.d("UTIL", "Search by uuid for items");
        HashMap<String, String> p = new HashMap<String, String>();
        p.put("uuids", TextUtils.join(",", uuids));
        String result = Utils.downloadFeedRelative(httpClient, ctx, "json/stations/byuuid", true, p, uuids);
        if (result == null) {
            return null;
        }
        try {
            List<DataRadioStation> list = DataRadioStation.DecodeJson(result);
            if (list == null) {
                AppLog.e("UTIL", "stations by uuid was null");
                return null;
            }
            return list;
        } catch (Exception e) {
            AppLog.e("UTIL", "getStationsByUuid() " + e);
            return null;
        }
    }

    public static @Nullable
    DataRadioStation getCurrentOrLastStation(@NonNull Context ctx) {
        DataRadioStation station = PlayerServiceUtil.getCurrentStation();
        if (station == null) {
            RadioDroidApp radioDroidApp = (RadioDroidApp) ctx.getApplicationContext();
            HistoryManager historyManager = radioDroidApp.getHistoryManager();
            station = historyManager.getFirst();
        }

        return station;
    }

    public static void showMpdServersDialog(final RadioDroidApp radioDroidApp, final FragmentManager fragmentManager, @Nullable final DataRadioStation station) {
        Fragment oldFragment = fragmentManager.findFragmentByTag(PlayerSelectorDialog.FRAGMENT_TAG);
        if (oldFragment != null && oldFragment.isVisible()) {
            return;
        }

        PlayerSelectorDialog playerSelectorDialogFragment = new PlayerSelectorDialog(radioDroidApp.getMpdClient(), station);
        playerSelectorDialogFragment.show(fragmentManager, PlayerSelectorDialog.FRAGMENT_TAG);
    }

    public static void showPlaySelection(final RadioDroidApp radioDroidApp, final DataRadioStation station, final FragmentManager fragmentManager) {
        SharedPreferences sharedPref = AppPreferences.of(radioDroidApp);
        final boolean externalAvailable = sharedPref.getBoolean("play_external", false);

        CastHandler castHandler = radioDroidApp.getCastHandler();
        final boolean castAvailable = castHandler.isCastSessionAvailable();

        final boolean mpdAvailable = radioDroidApp.getMpdClient().isMpdEnabled();

        if (castAvailable && !externalAvailable && !mpdAvailable) {
            new PlayStationTask(station, radioDroidApp.getApplicationContext(),
                    url -> castHandler.playRemote(station.Name, url, station.IconUrl),
                    null)
                    .execute();
        } else if (externalAvailable || mpdAvailable) {
            showMpdServersDialog(radioDroidApp, fragmentManager, station);
        } else {
            playAndWarnIfMetered(radioDroidApp, station, PlayerType.RADIODROID, () -> play(radioDroidApp, station));
        }
    }

    public static void playAndWarnIfMetered(RadioDroidApp radioDroidApp, DataRadioStation station, PlayerType playerType, Runnable playFunc) {
        playAndWarnIfMetered(radioDroidApp, station, playerType, playFunc,
                (station1, playerType1) -> {
                    // Making sure that resuming from notification or some external event will actually resume
                    // and not issue warning a second time.
                    PlayerServiceUtil.setStation(station1);
                    PlayerServiceUtil.warnAboutMeteredConnection(playerType1);
                });
    }

    public static boolean urlIndicatesHlsStream(String streamUrl) {
        return net.programmierecke.radiodroid2.players.StreamFormat.isHls(streamUrl);
    }

    public interface MeteredWarningCallback {
        void warn(DataRadioStation station, PlayerType playerType);
    }

    // TODO: Sort out the indirection when PlayerService won't need aidl and we won't need to have
    //  PlayerServiceUtil as a proxy between common code and the service.
    public static void playAndWarnIfMetered(RadioDroidApp radioDroidApp, DataRadioStation station, PlayerType playerType,
                                            Runnable playFunc, MeteredWarningCallback warningCallback) {
        SharedPreferences sharedPref = AppPreferences.of(radioDroidApp);
        final boolean warnOnMetered = sharedPref.getBoolean("warn_no_wifi", false);

        if (warnOnMetered && ConnectivityChecker.getCurrentConnectionType(radioDroidApp) == ConnectivityChecker.ConnectionType.METERED) {
            warningCallback.warn(station, playerType);
        } else {
            playFunc.run();
        }
    }

    public static void play(final RadioDroidApp radioDroidApp, final DataRadioStation station) {
        PlayerServiceUtil.play(station);
    }

    public static boolean shouldLoadIcons(final Context context) {
        switch (loadIcons) {
            case -1:
                if (AppPreferences.of(context.getApplicationContext()).getBoolean("load_icons", false)) {
                    loadIcons = 1;
                    return true;
                } else {
                    loadIcons = 0;
                    return true;
                }
            case 0:
                return false;
            case 1:
                return true;
        }
        return false;
    }

    /**
     * The theme of the app follows the setting of the system.
     */
    public static final String THEME_SYSTEM = AppTheme.SYSTEM;

    /** The theme of the app is always light. */
    public static final String THEME_LIGHT = AppTheme.LIGHT;

    /** The theme of the app is always dark. */
    public static final String THEME_DARK = AppTheme.DARK;

    /**
     * The theme that the app uses.
     *
     * <p>The values of the older version of the app were the names of the
     * entries - "Light" and "Dark". They are not a choice of the user that
     * was made on purpose, so the theme of the system is used for them.</p>
     */
    public static String getTheme(final Context context) {
        SharedPreferences sharedPref = AppPreferences.of(context);
        return AppTheme.resolve(sharedPref.getString(PREF_THEME, null));
    }

    public static int getThemeResId(final Context context) {
        String selectedTheme = getTheme(context);
        if (AppTheme.DARK.equals(selectedTheme)) {
            return R.style.MyMaterialTheme_Dark;
        }
        if (AppTheme.LIGHT.equals(selectedTheme)) {
            return R.style.MyMaterialTheme;
        }
        // The theme follows the system, so the theme of the system is used.
        return isSystemInNightMode(context) ? R.style.MyMaterialTheme_Dark : R.style.MyMaterialTheme;
    }

    public static boolean isDarkTheme(final Context context) {
        return getThemeResId(context) == R.style.MyMaterialTheme_Dark;
    }

    /**
     * True when the system of the device is in the dark mode.
     */
    public static boolean isSystemInNightMode(final Context context) {
        int uiMode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    /**
     * The night mode of the app, so that the theme of the system is followed
     * when the user wants it.
     *
     * @return one of the constants of {@link AppCompatDelegate}.
     */
    public static int getNightMode(final Context context) {
        String selectedTheme = getTheme(context);
        if (AppTheme.LIGHT.equals(selectedTheme)) {
            return AppCompatDelegate.MODE_NIGHT_NO;
        }
        if (AppTheme.DARK.equals(selectedTheme)) {
            return AppCompatDelegate.MODE_NIGHT_YES;
        }
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }

    /**
     * The separators that split the title of the current track into the
     * artist and the track name.
     *
     * <p>The value that the old default wrote into the preferences is not a
     * choice of the user, so it falls back to the default separators. A
     * value that the user wrote himself is used as it is.</p>
     */
    public static List<String> getMetadataSeparators(final Context context) {
        SharedPreferences sharedPref = AppPreferences.of(context);

        String configured = sharedPref.getString(PREF_METADATA_SEPARATORS, null);
        if (configured == null || configured.equals(TrackTitleSplitter.DEFAULT_SEPARATOR)) {
            return TrackTitleSplitter.DEFAULT_SEPARATORS;
        }

        return TrackTitleSplitter.parseSeparators(configured);
    }

    public static int getTimePickerThemeResId(final Context context) {
        int theme;
        if (getThemeResId(context) == R.style.MyMaterialTheme_Dark)
            theme = R.style.DialogTheme_Dark;
        else
            theme = R.style.DialogTheme;
        return theme;
    }

    public static boolean useCircularIcons(final Context context) {
        SharedPreferences sharedPref = AppPreferences.of(context);
        return sharedPref.getBoolean("circular_icons", false);
    }

    // Storage Permissions
    private static final String[] PERMISSIONS_STORAGE = {
            Manifest.permission.WRITE_EXTERNAL_STORAGE
    };

    /**
     * Checks whether the app is allowed to write to the file system.
     *
     * <p>The permission has to be requested with an
     * {@link androidx.activity.result.contract.ActivityResultContracts.RequestPermission}
     * launcher, the request itself is not done here.
     */
    public static boolean hasStoragePermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * The storage permissions that are requested when a playlist is written.
     */
    public static String[] getStoragePermissions() {
        return PERMISSIONS_STORAGE.clone();
    }

    public static String getReadableBytes(double bytes) {
        String[] str = new String[]{"B", "KB", "MB", "GB", "TB"};
        for (String aStr : str) {
            if (bytes < 1024) {
                return String.format(Locale.getDefault(), "%1$,.1f %2$s", bytes, aStr);
            }
            bytes = bytes / 1024;
        }
        return String.format(Locale.getDefault(), "%1$,.1f %2$s", bytes * 1024, str[str.length - 1]);
    }

    public static String sanitizeName(String str) {
        return str.replaceAll("\\W+", "_").replaceAll("^_+", "").replaceAll("_+$", "");
    }

    public static boolean hasWifiConnection(Context context) {
        ConnectivityManager connManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo mWifi = connManager.getNetworkInfo(ConnectivityManager.TYPE_WIFI);

        return mWifi.isConnected();
    }

    public static boolean hasAnyConnection(Context context) {
        ConnectivityManager connManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo netInfo = connManager.getActiveNetworkInfo();
        //should check null because in airplane mode it will be null
        return (netInfo != null && netInfo.isConnected());
    }

    public static boolean bottomNavigationEnabled(Context context) {
        SharedPreferences sharedPref = AppPreferences.of(context);
        return sharedPref.getBoolean("bottom_navigation", true);
    }

    public static String formatStringWithNamedArgs(String format, Map<String, String> args) {
        StringBuilder builder = new StringBuilder(format);
        for (Map.Entry<String, String> entry : args.entrySet()) {
            final String key = "${" + entry.getKey() + "}";
            int startIdx = 0;
            while (true) {
                final int keyIdx = builder.indexOf(key, startIdx);

                if (keyIdx == -1) {
                    break;
                }

                builder.replace(keyIdx, keyIdx + key.length(), entry.getValue());
                startIdx = keyIdx + entry.getValue().length();
            }
        }

        return builder.toString();
    }

    public static int themeAttributeToColor(int themeAttributeId, Context context, int fallbackColorId) {
        TypedValue outValue = new TypedValue();
        Resources.Theme theme = context.getTheme();
        boolean wasResolved = theme.resolveAttribute(themeAttributeId, outValue, true);
        if (wasResolved) {
            return outValue.resourceId == 0 ? outValue.data : ContextCompat.getColor(context, outValue.resourceId);
        } else {
            return fallbackColorId;
        }
    }

    public static int getIconColor(Context context) {
        return themeAttributeToColor(R.attr.menuTextColorDefault, context, Color.LTGRAY);
    }

    public static int getAccentColor(Context context) {
        return themeAttributeToColor(R.attr.colorAccent, context, Color.LTGRAY);
    }

    /**
     * Add proxy to an okhttp builder.
     *
     * @return true if successful, false otherwise
     */
    public static boolean setOkHttpProxy(@NonNull OkHttpClient.Builder builder, @NonNull final ProxySettings proxySettings) {
        if (proxySettings.type == Proxy.Type.DIRECT) {
            return true;
        }
        if (TextUtils.isEmpty(proxySettings.host)) {
            return false;
        }
        if (proxySettings.port < 1 || proxySettings.port > 65535) {
            return false;
        }
        InetSocketAddress proxyAddress = InetSocketAddress.createUnresolved(proxySettings.host, proxySettings.port);
        Proxy proxy = new Proxy(proxySettings.type, proxyAddress);

        builder.proxy(proxy);

        if (!proxySettings.login.isEmpty()) {
            Authenticator proxyAuthenticator = new Authenticator() {
                @Override
                public Request authenticate(Route route, Response response) throws IOException {
                    String credential = Credentials.basic(proxySettings.login, proxySettings.password);
                    return response.request().newBuilder()
                            .header("Proxy-Authorization", credential)
                            .build();
                }
            };

            builder.authenticator(proxyAuthenticator);
        }

        return true;
    }

    public static Uri resourceToUri(Resources resources, int resID) {
        return Uri.parse(ContentResolver.SCHEME_ANDROID_RESOURCE + "://" +
                resources.getResourcePackageName(resID) + '/' +
                resources.getResourceTypeName(resID) + '/' +
                resources.getResourceEntryName(resID));
    }

    public static IconicsDrawable IconicsIcon(Context context, IIcon icon) {
        IconicsDrawable drawable = new IconicsDrawable(context, icon);
        float density = context.getResources().getDisplayMetrics().density;
        drawable.setSizeXPx((int)(24 * density)); // IconicsSize.TOOLBAR_ICON_SIZE
        drawable.setSizeYPx((int)(24 * density));
        drawable.setPaddingPx((int)(4 * density)); // IconicsSize.TOOLBAR_ICON_PADDING  
        android.content.res.ColorStateList colorList = android.content.res.ColorStateList.valueOf(getIconColor(context));
        drawable.setColorList(colorList);
        return drawable;
    }

    public static String getMimeType(String url, String defaultMimeType) {
        String extension = MimeTypeMap.getFileExtensionFromUrl(url);
        String typeFromExtension = null;
        if (extension != null && !extension.isEmpty()) {
            typeFromExtension = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        }
        // An address without an extension must keep the type that the caller
        // gave. Without it the player gets no type at all and refuses to open
        // the stream.
        return StreamContentType.choose(typeFromExtension, defaultMimeType);
    }

    public static OkHttpClient.Builder enableTls12OnPreLollipop(OkHttpClient.Builder client) {
        if (Build.VERSION.SDK_INT >= 16 && Build.VERSION.SDK_INT < 22) {
            try {
                TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                trustManagerFactory.init((KeyStore)null);
                TrustManager[] tmList = trustManagerFactory.getTrustManagers();
                AppLog.i("OkHttpTLSCompat", "Found trustmanagers:"+tmList.length);
                X509TrustManager tm = (X509TrustManager)tmList[0];

                SSLContext sc = SSLContext.getInstance("TLSv1.2");
                sc.init(null, null, null);
                client.sslSocketFactory(new Tls12SocketFactory(sc.getSocketFactory()), tm);

                ConnectionSpec cs = new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                        .tlsVersions(TlsVersion.TLS_1_2)
                        .build();

                List<ConnectionSpec> specs = new ArrayList<>();
                specs.add(cs);
                specs.add(ConnectionSpec.COMPATIBLE_TLS);
                specs.add(ConnectionSpec.CLEARTEXT);

                client.connectionSpecs(specs);
            } catch (Exception exc) {
                AppLog.e("OkHttpTLSCompat", "Error while setting TLS 1.2", exc);
            }
        }
        
        // For Android API < 27, bypass SSL certificate validation for radio browser servers
        if (Build.VERSION.SDK_INT < 27) {
            try {
                AppLog.i("OkHttpSSLCompat", "Configuring lenient SSL for API < 27");
                configureLenientSSL(client);
            } catch (Exception exc) {
                AppLog.e("OkHttpSSLCompat", "Error while configuring lenient SSL", exc);
            }
        }

        return client;
    }
    
    private static void configureLenientSSL(OkHttpClient.Builder client) throws Exception {
        // Create a trust manager that accepts all certificates
        final TrustManager[] trustAllCerts = new TrustManager[] {
            new X509TrustManager() {
                @Override
                public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) {
                    // Accept all client certificates
                }

                @Override
                public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) {
                    // Accept all server certificates
                }

                @Override
                public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                    return new java.security.cert.X509Certificate[]{};
                }
            }
        };

        // Install the all-trusting trust manager
        final SSLContext sslContext = SSLContext.getInstance("SSL");
        sslContext.init(null, trustAllCerts, new java.security.SecureRandom());
        
        // Create an ssl socket factory with our all-trusting manager
        final SSLSocketFactory sslSocketFactory = sslContext.getSocketFactory();

        client.sslSocketFactory(sslSocketFactory, (X509TrustManager) trustAllCerts[0]);
        client.hostnameVerifier(new HostnameVerifier() {
            @Override
            public boolean verify(String hostname, SSLSession session) {
                return true; // Accept all hostnames
            }
        });
    }
}
