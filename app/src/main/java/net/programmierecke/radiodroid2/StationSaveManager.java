package net.programmierecke.radiodroid2;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.collection.ArraySet;

import net.programmierecke.radiodroid2.database.DatabaseSelection;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.StationListOwner;
import net.programmierecke.radiodroid2.station.StationNameMatcher;
import net.programmierecke.radiodroid2.utils.UiDelivery;

import org.json.JSONArray;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Observable;
import java.util.Vector;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;

public class StationSaveManager extends Observable {
    protected interface StationStatusListener {
        void onStationStatusChanged(DataRadioStation station, boolean favourite);
    }

    Context context;

    /**
     * The list of the stations. It belongs to this manager.
     *
     * <p>The manager changes the list in place, and the screens never see it:
     * they get a copy that cannot change behind the back of a recycler. The
     * owner holds the lock of the list, so a copy is either the list as it
     * was before a change or the list as it is after it.</p>
     */
    protected final StationListOwner stationList = new StationListOwner();

    /**
     * The way the observers of the list are told about a change.
     *
     * <p>The observers update the views of the screens, and a view may only
     * be touched by the thread that created it. The list is changed from
     * several threads, so the observers are called on the thread of the user
     * interface, whichever thread changed the list.</p>
     */
    private final UiDelivery uiDelivery;

    /**
     * The preferences that hold the lists of the stations.
     *
     * <p>While the checks of the workspace run, the lists live in a file of
     * their own. The tests of the screen clear the favourites and the history
     * on purpose and replace the copy of the radio browser by the stations of
     * the test - in the preferences of the app they would destroy the data of
     * the user.</p>
     */
    private final SharedPreferences preferencesOfTheLists;

    /**
     * The station list is written from a single background thread. A single
     * thread keeps the writes in order, so a slower write can never overwrite
     * a newer one.
     */
    private final ExecutorService saveExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "RadioDroidStationSave");
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });

    protected StationStatusListener stationStatusListener;

    public StationSaveManager(Context ctx) {
        this.context = ctx;
        this.preferencesOfTheLists = openThePreferencesOfTheLists(ctx);
        this.uiDelivery = createUiDelivery();
        Load();
    }

    /**
     * The way the work reaches the thread of the user interface.
     *
     * <p>The rule itself lives in {@link UiDelivery}, so that it can be
     * checked in a unit test. This method only says which thread is the
     * thread of the user interface of the phone.</p>
     */
    private static UiDelivery createUiDelivery() {
        final Looper main = Looper.getMainLooper();
        if (main == null) {
            // There is no looper (a unit test without a phone): the work runs
            // where it is, because there is no other thread to run it on.
            return new UiDelivery(work -> work.run(), Thread.currentThread());
        }
        final Handler handler = new Handler(main);
        return new UiDelivery(work -> handler.post(work), main.getThread());
    }

    /**
     * Tells the observers of the list that it has changed.
     *
     * <p>The observers are called on the thread of the user interface. The
     * list is changed from the thread of the user interface, from the thread
     * that writes the file of the preferences and from the thread of the
     * checks of the workspace, and the observers update views - a view may
     * only be touched by the thread that created it. Telling the observers
     * straight away was the crash
     * {@code ViewRootImpl$CalledFromWrongThreadException} that ended the app
     * when the screen was turned.</p>
     */
    @Override
    public void notifyObservers() {
        uiDelivery.deliver(super::notifyObservers);
    }

    /**
     * The preferences that hold the lists of the stations.
     *
     * <p>The decision which file that is lives in
     * {@link net.programmierecke.radiodroid2.database.DatabaseSelection}, so
     * that it can be checked in a unit test and so that the marker of the
     * checks is read in one place only.</p>
     *
     * @param context the context of the app.
     * @return the preferences that hold the lists.
     */
    private static SharedPreferences openThePreferencesOfTheLists(Context context) {
        final boolean theChecksAreRunning = DatabaseSelection.theChecksAreRunning(
                context.getFilesDir());
        final String name = DatabaseSelection.preferencesOfTheLists(theChecksAreRunning);
        if (name == null) {
            return AppPreferences.of(context);
        }
        return context.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    /**
     * The key the list is stored under in the default preferences.
     *
     * <p>Public so that the station database can find the favourites of the
     * user when it migrates them into the local database.</p>
     */
    public String getSaveId() {
        return "default";
    }

    protected void setStationStatusListener(StationStatusListener stationStatusListener) {
        this.stationStatusListener = stationStatusListener;
    }

    public void add(DataRadioStation station) {
        if (station.queue == null)
            station.queue = this;
        stationList.add(station);
        Save();

        notifyObservers();

        if (stationStatusListener != null) {
            stationStatusListener.onStationStatusChanged(station, true);
        }
    }

    public void addMultiple(List<DataRadioStation> stations) {
        stationList.addAll(stations);
        Save();

        notifyObservers();
    }

    public void replaceList(List<DataRadioStation> stations_new) {
        stationList.replaceMatching(stations_new);
        Save();

        notifyObservers();
    }

    public void addFront(DataRadioStation station) {
        if (station.queue == null)
            station.queue = this;
        stationList.addFirst(station);
        Save();

        notifyObservers();

        if (stationStatusListener != null) {
            stationStatusListener.onStationStatusChanged(station, true);
        }
    }

    public void addAll(List<DataRadioStation> stations) {
        if (stations == null)
            return;
        for (DataRadioStation station : stations) {
            station.queue = this;
        }
        stationList.addAll(stations);
    }

    /**
     * Puts a new list in place of the old one and writes it.
     *
     * <p>Unlike {@link #clear()} followed by {@link #addAll(List)}, the list
     * that was there stays in the file of the preferences until the new list
     * is complete. The copy of the directory of the radio browser is used
     * when the network is not there, and it must not be empty in the file
     * while the new list is being put in place.</p>
     */
    public void replaceTheList(List<DataRadioStation> stations) {
        List<DataRadioStation> oldStation = stationList.replaceAll(stations);
        for (DataRadioStation station : stationList.snapshot()) {
            station.queue = this;
        }
        Save();
        notifyObservers();
        if (stationStatusListener != null) {
            for (DataRadioStation station : oldStation) {
                stationStatusListener.onStationStatusChanged(station, false);
            }
        }
    }

    /**
     * Puts a new list in place of the old one and writes it before returning.
     *
     * <p>The ordinary replacement writes in the background, which is right
     * for the screen. A backup restore is different: it must not report that
     * the restore is complete while the lists are still only waiting to reach
     * the disk.</p>
     */
    public void replaceTheListAndWriteNow(List<DataRadioStation> stations) {
        List<DataRadioStation> oldStation = stationList.replaceAll(stations);
        for (DataRadioStation station : stationList.snapshot()) {
            station.queue = this;
        }
        SaveNow();
        notifyObservers();
        if (stationStatusListener != null) {
            for (DataRadioStation station : oldStation) {
                stationStatusListener.onStationStatusChanged(station, false);
            }
        }
    }
    
    public DataRadioStation getLast() {
        return stationList.getLast();
    }

    public DataRadioStation getFirst() {
        return stationList.getFirst();
    }

    public DataRadioStation getById(String id) {
        return stationList.getById(id);
    }

    public DataRadioStation getNextById(String id) {
        return stationList.getNextById(id);
    }

    public DataRadioStation getPreviousById(String id) {
        return stationList.getPreviousById(id);
    }

    public void moveWithoutNotify(int fromPos, int toPos) {
        stationList.moveWithoutNotify(fromPos, toPos);
    }

    public void move(int fromPos, int toPos) {
        moveWithoutNotify(fromPos, toPos);
        notifyObservers();
    }

    public @Nullable
    DataRadioStation getBestNameMatch(String query) {
        return getBestNameMatch(query, Double.MAX_VALUE);
    }

    /**
     * The station whose name is the closest to the query.
     *
     * <p>The rule that decides how close two names have to be lives in
     * {@link net.programmierecke.radiodroid2.station.StationNameMatcher}, so
     * that the phone and the car name a station the same way.</p>
     *
     * @param maxDistance the largest distance that is still a match
     * @return the station, or null when no name is close enough.
     */
    public @Nullable
    DataRadioStation getBestNameMatch(String query, double maxDistance) {
        return StationNameMatcher.bestMatch(stationList.snapshot(), query, maxDistance);
    }

    public int remove(String id) {
        final DataRadioStation station = stationList.getById(id);
        if (station == null) {
            return -1;
        }
        final int index = stationList.removeById(id);
        if (index < 0) {
            return -1;
        }
        Save();
        notifyObservers();

        if (stationStatusListener != null) {
            stationStatusListener.onStationStatusChanged(station, false);
        }

        return index;
    }

    public void restore(DataRadioStation station, int pos) {
        station.queue = this;
        stationList.insert(pos, station);
        Save();

        notifyObservers();

        if (stationStatusListener != null) {
            stationStatusListener.onStationStatusChanged(station, false);
        }
    }

    public void clear() {
        List<DataRadioStation> oldStation = stationList.clear();
        Save();

        notifyObservers();

        if (stationStatusListener != null) {
            for (DataRadioStation station : oldStation) {
                stationStatusListener.onStationStatusChanged(station, false);
            }
        }
    }

    @Override
    public boolean hasChanged() {
        return true;
    }

    public int size() {
        return stationList.size();
    }

    public boolean isEmpty() {
        return stationList.isEmpty();
    }

    public boolean has(String id) {
        DataRadioStation station = getById(id);
        return station != null;
    }

    /**
     * A copy of the list of the stations that nobody can change.
     *
     * <p>The caller does not get the list of the manager itself: the manager
     * changes its list in place, and a list that changes behind the back of
     * the caller is a list that is half old and half new.</p>
     */
    public List<DataRadioStation> getList() {
        return stationList.unmodifiableSnapshot();
    }

    /**
     * A copy of the list of the stations, safe to hand to a screen.
     *
     * @return the copy, never null.
     */
    public List<DataRadioStation> snapshot() {
        return stationList.snapshot();
    }

    void Load() {
        stationList.clear();

        SharedPreferences sharedPref = preferencesOfTheLists;
        String str = sharedPref.getString(getSaveId(), null);
        if (str != null) {
            List<DataRadioStation> arr = DataRadioStation.DecodeJson(str);
            for (DataRadioStation station : arr) {
                station.queue = this;
            }
            stationList.addAll(arr);
            repairSavedImports();
        } else {
            AppLog.w("SAVE", "Load() no stations to load");
        }
    }

    public void repairSavedImports() {
        final List<DataRadioStation> snapshot = stationList.snapshot();
        saveExecutor.execute(() -> {
            try {
                List<DataRadioStation> repaired = net.programmierecke.radiodroid2.station.SavedStationLoader
                        .load(context, null, snapshot, false);
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                    // Do not resurrect removed entries or overwrite a newer replacement.
                    List<DataRadioStation> current = new ArrayList<>();
                    for (int i = 0; i < snapshot.size(); i++) {
                        if (getById(snapshot.get(i).StationUuid) == snapshot.get(i)) current.add(repaired.get(i));
                    }
                    replaceList(current);
                });
            } catch (Exception e) {
                AppLog.w("SAVE", "Saved imports could not be resolved: " + e.getClass().getSimpleName());
            }
        });
    }

    void Save() {
        // The serialisation and the disk write are done on a background thread:
        // the previous implementation did both on the calling (UI) thread and
        // blocked the UI while the whole list was written to the disk.
        final List<DataRadioStation> snapshot = stationList.snapshot();
        saveExecutor.execute(() -> writeTheListNow(snapshot));
    }

    /**
     * Writes the list on the thread of the caller.
     *
     * <p>The method is only for work that is already away from the thread of
     * the screen, such as the restore of a backup.</p>
     */
    void SaveNow() {
        final List<DataRadioStation> snapshot = stationList.snapshot();
        if ("RadioDroidStationSave".equals(Thread.currentThread().getName())) {
            if (!writeTheListNow(snapshot)) {
                throw new IllegalStateException("The station list could not be written to the disk.");
            }
            return;
        }
        try {
            // The write goes through the same single thread as every other
            // write of the list. Waiting for it keeps the order intact: a
            // restore can never be overwritten by an older write that was
            // still waiting in the queue.
            boolean written = saveExecutor.submit(() -> writeTheListNow(snapshot)).get();
            if (!written) {
                throw new IllegalStateException("The station list could not be written to the disk.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("The write of the station list was interrupted.", e);
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException("The station list could not be written.", e);
        }
    }

    private boolean writeTheListNow(List<DataRadioStation> snapshot) {
        JSONArray arr = new JSONArray();
        for (DataRadioStation station : snapshot) {
            arr.put(station.toJson());
        }

        SharedPreferences sharedPref = preferencesOfTheLists;
        SharedPreferences.Editor editor = sharedPref.edit();
        String str = arr.toString();
        if (BuildConfig.DEBUG) {
            AppLog.d("SAVE", "Saved station count: " + snapshot.size());
        }
        editor.putString(getSaveId(), str);
        boolean written = editor.commit();
        if (!written) {
            AppLog.w("SAVE", "The station list could not be written to the disk.");
        }
        return written;
    }

    public static String getSaveDir() {
        // For tests or modern Android versions, use app-specific storage
        if (BuildConfig.DEBUG || Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Return null in this case to let the caller handle selecting an appropriate directory
            return null;
        } else {
            // Legacy approach for older Android versions in production
            String path = String.valueOf(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS));
            File folder = new File(path);
            if (!folder.exists()) {
                if (!folder.mkdirs()) {
                    AppLog.e("SAVE", "could not create dir:" + path);
                }
            }
            return path;
        }
    }

    public void SaveM3U(final String filePath, final String fileName) {
        Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_save_playlist_now, filePath, fileName), Toast.LENGTH_LONG);
        toast.show();

        new AsyncTask<Void, Void, Boolean>() {
            @Override
            protected Boolean doInBackground(Void... params) {
                return SaveM3UInternal(filePath, fileName);
            }

            @Override
            protected void onPostExecute(Boolean result) {
                if (result.booleanValue()) {
                    AppLog.i("SAVE", "OK");
                    Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_save_playlist_ok, filePath, fileName), Toast.LENGTH_LONG);
                    toast.show();
                } else {
                    AppLog.i("SAVE", "NOK");
                    Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_save_playlist_nok, filePath, fileName), Toast.LENGTH_LONG);
                    toast.show();
                }
                super.onPostExecute(result);
            }
        }.execute();
    }

    public void SaveM3USimple(final String filePath, final String fileName) {
        Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_save_playlist_now, filePath, fileName), Toast.LENGTH_LONG);
        toast.show();

        new AsyncTask<Void, Void, Boolean>() {
            @Override
            protected Boolean doInBackground(Void... params) {
                return SaveM3UInternal(filePath, fileName);
            }

            @Override
            protected void onPostExecute(Boolean result) {
                if (result.booleanValue()) {
                    AppLog.i("SAVE", "OK");
                    Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_save_playlist_ok, filePath, fileName), Toast.LENGTH_LONG);
                    toast.show();
                } else {
                    AppLog.i("SAVE", "NOK");
                    Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_save_playlist_nok, filePath, fileName), Toast.LENGTH_LONG);
                    toast.show();
                }
                super.onPostExecute(result);
            }
        }.execute();
    }

    public void LoadM3U(final String filePath, final String fileName) {
        Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_load_playlist_now, filePath, fileName), Toast.LENGTH_LONG);
        toast.show();

        new AsyncTask<Void, Void, List<DataRadioStation>>() {
            @Override
            protected List<DataRadioStation> doInBackground(Void... params) {
                return LoadM3UInternal(filePath, fileName);
            }

            @Override
            protected void onPostExecute(List<DataRadioStation> result) {
                if (result != null) {
                    AppLog.i("LOAD", "Loaded " + result.size() + "stations");
                    addMultiple(result);
                    Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_load_playlist_ok, result.size(), filePath, fileName), Toast.LENGTH_LONG);
                    toast.show();
                } else {
                    AppLog.e("LOAD", "Load failed");
                    Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_load_playlist_nok, filePath, fileName), Toast.LENGTH_LONG);
                    toast.show();
                }

                notifyObservers();

                super.onPostExecute(result);
            }
        }.execute();
    }

    public void LoadM3USimple(final Reader reader, final String displayName) {
        // Use SAF-specific string resource for import notification
        Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_load_playlist_now_saf, displayName), Toast.LENGTH_LONG);
        toast.show();

        new AsyncTask<Void, Void, List<DataRadioStation>>() {
            @Override
            protected List<DataRadioStation> doInBackground(Void... params) {
                return LoadM3UReader(reader);
            }

            @Override
            protected void onPostExecute(List<DataRadioStation> result) {
                if (result != null) {
                    AppLog.i("LOAD", "Loaded " + result.size() + "stations");
                    Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_load_playlist_ok_nf, result.size()), Toast.LENGTH_LONG);
                    addMultiple(result);
                    toast.show();
                } else {
                    AppLog.e("LOAD", "Load failed");
                    Toast toast = Toast.makeText(context, context.getResources().getString(R.string.notify_load_playlist_nok, displayName, ""), Toast.LENGTH_LONG);
                    toast.show();
                }

                notifyObservers();

                super.onPostExecute(result);
            }
        }.execute();
    }

    protected final String M3U_PREFIX = "#RADIOBROWSERUUID:";

    public boolean SaveM3UInternal(String filePath, String fileName) {
        try {
            // For tests, save to app-specific directory
            if (BuildConfig.DEBUG) {
                File privateFile = new File(context.getExternalFilesDir(null), fileName);
                BufferedWriter bw = new BufferedWriter(new FileWriter(privateFile, false));
                boolean result = SaveM3UWriter(bw);
                AppLog.d("SAVE", "Saved to app-specific directory: " + privateFile.getAbsolutePath());
                return result;
            }

            // For Android 10+ use MediaStore API
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                return saveM3UUsingMediaStore(fileName);
            }

            // Legacy approach for older Android versions
            File f = new File(filePath, fileName);
            BufferedWriter bw = new BufferedWriter(new FileWriter(f, false));
            boolean result = SaveM3UWriter(bw);
            MediaScannerConnection.scanFile(context, new String[]{f.getAbsolutePath()}, null, null);
            return result;
        } catch (Exception e) {
            AppLog.e("SAVE", "File write failed: " + e);
            return false;
        }
    }

    private boolean saveM3UUsingMediaStore(String fileName) {
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            values.put(MediaStore.Downloads.MIME_TYPE, "audio/x-mpegurl");
            values.put(MediaStore.Downloads.IS_PENDING, 1);

            Uri contentUri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentUri = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            } else {
                // Fallback for older versions - this shouldn't be reached since we check Q earlier
                return false;
            }
            Uri fileUri = context.getContentResolver().insert(contentUri, values);

            if (fileUri != null) {
                try (OutputStream os = context.getContentResolver().openOutputStream(fileUri)) {
                    if (os != null) {
                        OutputStreamWriter writer = new OutputStreamWriter(os);
                        boolean result = SaveM3UWriter(writer);

                        // Mark the file as no longer pending
                        values.clear();
                        values.put(MediaStore.Downloads.IS_PENDING, 0);
                        context.getContentResolver().update(fileUri, values, null, null);

                        return result;
                    }
                }
            }
            return false;
        } catch (Exception e) {
            AppLog.e("SAVE", "MediaStore save failed: " + e);
            return false;
        }
    }

    public boolean SaveM3UWriter(Writer bw) {
        final RadioDroidApp radioDroidApp = (RadioDroidApp) context.getApplicationContext();
        final OkHttpClient httpClient = radioDroidApp.getHttpClient();

        try {
            bw.write("#EXTM3U\n");
            for (DataRadioStation station : stationList.snapshot()) {
                bw.write(M3U_PREFIX + station.StationUuid + "\n");
                bw.write("#EXTINF:-1," + station.Name + "\n");
                bw.write(station.StreamUrl + "\n\n");
            }
            bw.flush();
            bw.close();

            return true;
        } catch (Exception e) {
            AppLog.e("Exception", "File write failed: " + e);
            return false;
        }
    }

    public List<DataRadioStation> LoadM3UInternal(String filePath, String fileName) {
        try {
            // Try app-specific directory first for tests
            if (BuildConfig.DEBUG) {
                File privateFile = new File(context.getExternalFilesDir(null), fileName);
                if (privateFile.exists() && privateFile.canRead()) {
                    AppLog.d("LOAD", "Loading from app-specific directory: " + privateFile.getAbsolutePath());
                    FileReader fr = new FileReader(privateFile);
                    return LoadM3UReader(fr);
                } else {
                    // Copy test file to app-specific directory for tests if we're in debug mode
                    File externalFile = new File(filePath, fileName);
                    if (externalFile.exists()) {
                        try {
                            // Copy the file to our app-specific directory
                            java.io.FileInputStream inStream = new java.io.FileInputStream(externalFile);
                            java.io.FileOutputStream outStream = new java.io.FileOutputStream(privateFile);
                            byte[] buffer = new byte[1024];
                            int length;
                            while ((length = inStream.read(buffer)) > 0) {
                                outStream.write(buffer, 0, length);
                            }
                            inStream.close();
                            outStream.close();
                            AppLog.d("LOAD", "Copied test file to app-specific directory: " + privateFile.getAbsolutePath());

                            // Now read from the copied file
                            FileReader fr = new FileReader(privateFile);
                            return LoadM3UReader(fr);
                        } catch (Exception e) {
                            AppLog.w("LOAD", "Failed to copy file: " + e.getMessage());
                        }
                    }
                }
            }

            File f = new File(filePath, fileName);

            // Check if file exists
            if (!f.exists()) {
                AppLog.e("LOAD", "File does not exist: " + f.getAbsolutePath());
                return null;
            }

            // For Android 10+ ensure we have proper access
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    // Try to access through MediaStore for downloads on Android 10+
                    Uri contentUri = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL);
                    String selection = MediaStore.Downloads.DISPLAY_NAME + "=?";
                    String[] selectionArgs = new String[] { fileName };
                    Cursor cursor = context.getContentResolver().query(contentUri, null, selection, selectionArgs, null);

                    if (cursor != null && cursor.moveToFirst()) {
                        int idColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID);
                        long id = cursor.getLong(idColumn);
                        Uri fileUri = ContentUris.withAppendedId(contentUri, id);

                        InputStreamReader reader = new InputStreamReader(context.getContentResolver().openInputStream(fileUri));
                        cursor.close();
                        return LoadM3UReader(reader);
                    }

                    if (cursor != null) {
                        cursor.close();
                    }
                } catch (Exception e) {
                    AppLog.w("LOAD", "MediaStore approach failed: " + e + ", falling back to direct file access");
                }
            }

            // Try direct file access as last resort
            try {
                FileReader fr = new FileReader(f);
                return LoadM3UReader(fr);
            } catch (Exception e) {
                AppLog.e("LOAD", "Direct file access failed: " + e);
                return null;
            }
        } catch (Exception e) {
            AppLog.e("LOAD", "File read failed: " + e);
            return null;
        }
    }

    List<DataRadioStation> LoadM3UReader(Reader reader) {
        try {
            String line;

            final RadioDroidApp radioDroidApp = (RadioDroidApp) context.getApplicationContext();
            final OkHttpClient httpClient = radioDroidApp.getHttpClient();
            ArrayList<String> listUuids = new ArrayList<String>();
            ArraySet<DataRadioStation> loadedItems = null;

            BufferedReader br = new BufferedReader(reader);
            while ((line = br.readLine()) != null) {
                AppLog.v("LOAD", "line: "+line);
                if (line.startsWith(M3U_PREFIX)) {
                    try {
                        String uuid = line.substring(M3U_PREFIX.length()).trim();
                        listUuids.add(uuid);
                        // The station is not asked for here. The list of the
                        // identifiers is asked for as a whole further down, in
                        // batches. One question for every station of the list
                        // would be a question for every station of the list
                        // again, and the answer of the single question was
                        // thrown away anyway.
                    } catch (Exception e) {
                        AppLog.e("LOAD", e.toString());
                    }
                }
            }
            br.close();

            List<DataRadioStation> listStationsNew = Utils.getStationsByUuid(httpClient, context, listUuids);

            // sort list to have the same order as the initial save file
            List<DataRadioStation> listStationsSorted = new ArrayList<DataRadioStation>();
            for (String uuid: listUuids)
            {
                if (listStationsNew == null) {
                    AppLog.w("LOAD", "Failed to load stations from server");
                    return new ArrayList<>();
                }
                for (DataRadioStation s: listStationsNew){
                    if (uuid.equals(s.StationUuid)){
                        listStationsSorted.add(s);
                        break;
                    }
                }
            }
            if (listStationsSorted.isEmpty()) {
                AppLog.w("LOAD", "No stations loaded from M3U file");
                return listStationsNew;
            }
            return listStationsSorted;
        } catch (Exception e) {
            AppLog.e("LOAD", "File read failed: " + e);
            return null;
        }
    }
}

