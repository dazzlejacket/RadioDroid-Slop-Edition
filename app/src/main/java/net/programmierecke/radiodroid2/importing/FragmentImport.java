package net.programmierecke.radiodroid2.importing;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.logging.Diagnostics;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistSettings;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The screen where the user brings stations into the app.
 *
 * <p>The stations can come from a playlist file, from a playlist on the web
 * or from an Xtream Codes server. Whatever the source is, the stations are
 * shown first and the user picks the ones that should be imported.</p>
 *
 * <p>The preview can be narrowed down by a text and by a category, so that
 * the user finds the stations of a playlist of many countries. The import
 * itself can be stopped, and it tells the user which stations could not be
 * written and why.</p>
 */
public class FragmentImport extends Fragment implements ImportStationAdapter.SelectionListener {

    private static final String TAG = "FragmentImport";

    /** The types of playlists that the file picker offers. */
    private static final String[] PLAYLIST_MIME_TYPES = {
            "audio/x-mpegurl",
            "application/x-mpegurl",
            "audio/mpegurl",
            "application/vnd.apple.mpegurl",
            "text/plain",
            "application/octet-stream",
            "*/*"
    };

    /** The most failures that the dialog of the failures shows. */
    private static final int MAX_SHOWN_FAILURES = 20;

    private RecyclerView list;
    private TextView summary;
    private TextView empty;
    private ProgressBar progress;
    private TextView progressText;
    private Button importButton;
    private Button cancelButton;
    private Button refreshButton;
    private EditText filter;
    private Spinner category;

    /** The switch of the lookup of the track of the channels. */
    private SwitchCompat xmPlaylistSwitch;

    private ImportStationAdapter adapter;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    /**
     * The thread that asks the radio browser.
     *
     * <p>It has a thread of its own, so that the import does not wait for
     * the questions to the radio browser. The radio browser is a service of
     * other people and may be slow; the user shall not stand in line behind
     * it.</p>
     */
    private final ExecutorService enrichExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /** All the stations that were read, without the filter. */
    private final List<ImportStation> allStations = new ArrayList<>();

    /** The stations that are shown at the moment. */
    private final List<ImportStation> visibleStations = new ArrayList<>();

    /** The source the stations came from, or {@code null} when there is none. */
    @Nullable
    private ImportSource source;

    /** The source that was used the last time, so that it can be read again. */
    @Nullable
    private LastSource lastSource;

    /** The format of the playlist that was read the last time. */
    private PlaylistFormat format = PlaylistFormat.UNKNOWN;

    /**
     * The message of the last failure of the import.
     *
     * <p>The message stays on the screen until a new playlist is read, so
     * that a user who did not watch the message of the system still knows
     * what happened.</p>
     */
    @Nullable
    private String lastError;

    /** The category that the user has chosen. */
    private String chosenCategory = ImportCategoryFilter.ALL_CATEGORIES;

    /** The import that runs at the moment, so that it can be stopped. */
    @Nullable
    private volatile StationImporter runningImporter;

    /** True when the user wants the import that runs to stop. */
    private volatile boolean cancelRequested;

    private ActivityResultLauncher<String[]> filePicker;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_import, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        list = view.findViewById(R.id.importList);
        summary = view.findViewById(R.id.importSummary);
        empty = view.findViewById(R.id.importEmpty);
        progress = view.findViewById(R.id.importProgress);
        progressText = view.findViewById(R.id.importProgressText);
        importButton = view.findViewById(R.id.importButtonImport);
        cancelButton = view.findViewById(R.id.importButtonCancel);
        refreshButton = view.findViewById(R.id.importButtonRefresh);
        filter = view.findViewById(R.id.importFilter);
        category = view.findViewById(R.id.importCategory);

        adapter = new ImportStationAdapter(this);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        filePicker = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onFilePicked);

        view.findViewById(R.id.importButtonFile).setOnClickListener(v -> filePicker.launch(PLAYLIST_MIME_TYPES));
        view.findViewById(R.id.importButtonUrl).setOnClickListener(v -> askForUrl());
        view.findViewById(R.id.importButtonXtream).setOnClickListener(v -> askForXtream());
        view.findViewById(R.id.importButtonTopCategories).setOnClickListener(v -> loadTopCategories(null));
        refreshButton.setOnClickListener(v -> refreshLastSource());

        // The buttons pick the stations of the category that is chosen, so
        // that a whole category can be taken at once.
        view.findViewById(R.id.importButtonSelectAll).setOnClickListener(v -> selectCategory(true));
        view.findViewById(R.id.importButtonSelectNone).setOnClickListener(v -> selectCategory(false));
        importButton.setOnClickListener(v -> importSelected());
        cancelButton.setOnClickListener(v -> cancelImport());

        // The chooser of the categories narrows the preview down to one of
        // them. The first entry stands for all the categories.
        category.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                chooseCategory(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        // The streams of the channels do not report the track that is
        // played, so it is looked up at the xmplaylist service. The switch
        // stands here, where the channels come from, and it stands in the
        // settings of the app as well. Both of them write into the same
        // preference, so that there is only one decision.
        xmPlaylistSwitch = view.findViewById(R.id.importXmPlaylist);
        xmPlaylistSwitch.setChecked(XmPlaylistSettings.isEnabled(requireContext()));
        xmPlaylistSwitch.setOnCheckedChangeListener((button, checked) ->
                XmPlaylistSettings.setEnabled(requireContext(), checked));

        filter.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                applyFilter();
            }
        });

        updateSummary();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        executor.shutdownNow();
        enrichExecutor.shutdownNow();
    }

    @Override
    public void onResume() {
        super.onResume();
        // The same switch stands in the settings of the app. The switch has
        // to show the value that is stored now, not the one of the moment
        // that the screen was built.
        if (xmPlaylistSwitch != null && getContext() != null) {
            boolean enabled = XmPlaylistSettings.isEnabled(getContext());
            if (xmPlaylistSwitch.isChecked() != enabled) {
                xmPlaylistSwitch.setChecked(enabled);
            }
        }
    }

    // ------------------------------------------------------------------
    // The sources
    // ------------------------------------------------------------------

    /**
     * A file was picked.
     */
    private void onFilePicked(@Nullable Uri uri) {
        if (uri == null) {
            return;
        }
        loadFile(uri, null);
    }

    /**
     * Reads a playlist of a file.
     *
     * @param uri   the address of the file, as the picker gave it.
     * @param reuse the source of an earlier import of the same file, or null
     *              when the file is read for the first time. The source
     *              decides in which folder the stations go, so the same file
     *              always goes into the same folder.
     */
    private void loadFile(@NonNull final Uri uri, @Nullable final ImportSource reuse) {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        showProgress(true);
        executor.execute(() -> {
            List<ImportStation> stations = new ArrayList<>();
            String error = null;
            PlaylistFormat fileFormat = PlaylistFormat.UNKNOWN;
            try {
                try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                    if (input == null) {
                        error = context.getString(R.string.import_error_file);
                    } else {
                        try (BufferedReader reader = new BufferedReader(
                                new InputStreamReader(input, StandardCharsets.UTF_8))) {
                            // The format of the playlist is found by its
                            // content. A file that is called "stations" may
                            // hold an M3U, a PLS, an OPML or a list of the
                            // stations in JSON.
                            String text = readAll(reader);
                            String fileName = nameOfFile(context, uri);
                            stations = PlaylistParser.parse(text, uri.toString(), fileName);
                            fileFormat = PlaylistFormatDetector.detect(text, fileName);
                        }
                    }
                }
            } catch (Exception e) {
                AppLog.w(TAG, "The playlist file could not be read: "
                        + e.getClass().getSimpleName());
                stations = new ArrayList<>();
                error = context.getString(R.string.import_error_file_reason,
                        e.getClass().getSimpleName());
            }

            final List<ImportStation> result = stations;
            final String message = error;
            final ImportSource fileSource = reuse != null ? reuse : ImportSource.ofFile(uri.toString());
            final PlaylistFormat detected = fileFormat;
            mainHandler.post(() -> {
                showProgress(false);
                showOutcome(message);
                remember(new LastSource(LastSource.FILE, uri.toString(), "", ""));
                showStations(result, fileSource, detected);
            });
        });
    }

    /**
     * Reads the whole text of a reader.
     *
     * @param reader the reader of the playlist.
     * @return the text of the playlist.
     * @throws IOException when the playlist cannot be read.
     */
    @NonNull
    private static String readAll(@NonNull Reader reader) throws IOException {
        StringBuilder text = new StringBuilder();
        char[] buffer = new char[8192];
        int read;
        while ((read = reader.read(buffer)) != -1) {
            text.append(buffer, 0, read);
        }
        return text.toString();
    }

    /**
     * The name of the file that was picked.
     *
     * <p>The name of the file is only used to break a tie when the content
     * of the playlist does not name its format. It may be empty.</p>
     *
     * @param context the context of the app.
     * @param uri     the address of the file.
     * @return the name of the file, or an empty string.
     */
    @NonNull
    private static String nameOfFile(@NonNull Context context, @NonNull Uri uri) {
        try {
            String last = uri.getLastPathSegment();
            return last == null ? "" : last;
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Asks for the address of a playlist on the web.
     */
    private void askForUrl() {
        Context context = getContext();
        if (context == null) {
            return;
        }

        final EditText input = new EditText(context);
        input.setHint(R.string.import_url_hint);
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);

        new androidx.appcompat.app.AlertDialog.Builder(context)
                .setTitle(R.string.import_source_url)
                .setMessage(R.string.import_url_message)
                .setView(input)
                .setCancelable(true)
                .setPositiveButton(R.string.yes, (dialog, which) -> loadFromUrl(input.getText().toString().trim(), null))
                .setNegativeButton(R.string.no, null)
                .show();
    }

    /**
     * Reads a playlist from the web.
     *
     * @param url   the address of the playlist.
     * @param reuse the source of an earlier import of the same playlist, or
     *              null when the playlist is read for the first time. The
     *              source decides in which folder the stations go, so the
     *              same playlist always goes into the same folder.
     */
    private void loadFromUrl(@NonNull final String url, @Nullable final ImportSource reuse) {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        if (url.isEmpty()) {
            Toast.makeText(context, R.string.import_error_url, Toast.LENGTH_LONG).show();
            return;
        }

        showProgress(true);
        executor.execute(() -> {
            List<ImportStation> stations = new ArrayList<>();
            String error = null;
            PlaylistFormat urlFormat = PlaylistFormat.UNKNOWN;

            try {
                RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
                OkHttpClient httpClient = app.getHttpClient();

                Request request = new Request.Builder().url(url).build();
                try (Response response = httpClient.newCall(request).execute()) {
                    ResponseBody body = response.body();
                    if (!response.isSuccessful()) {
                        // The status of the server tells the user what is
                        // wrong with the address.
                        error = context.getString(R.string.import_error_url_http, response.code());
                    } else if (body == null) {
                        error = context.getString(R.string.import_error_url_empty);
                    } else {
                        // The format of the playlist is found by its content
                        // and not by the address it was read from.
                        String content = body.string();
                        urlFormat = PlaylistFormatDetector.detect(content);
                        stations = PlaylistParser.parseAs(urlFormat, content, url);
                    }
                }
            } catch (Exception e) {
                AppLog.w(TAG, "The playlist could not be read: "
                        + e.getClass().getSimpleName());
                error = context.getString(R.string.import_error_url_reason,
                        e.getClass().getSimpleName());
            }

            final List<ImportStation> result = stations;
            final String message = error;
            final ImportSource urlSource = reuse != null ? reuse : ImportSource.ofUrl(url);
            final PlaylistFormat detected = urlFormat;
            mainHandler.post(() -> {
                showProgress(false);
                showOutcome(message);
                remember(new LastSource(LastSource.URL, url, "", ""));
                showStations(result, urlSource, detected);
            });
        });
    }

    /**
     * Reads the top categories of the radio browser.
     *
     * <p>The categories are the stations with the most votes, the stations
     * that changed lately, the stations that are heard the most and the
     * stations that are heard right now. Every category becomes a folder of
     * its own, so that the stations are not put into the favourites of the
     * user, but into the category they belong to.</p>
     *
     * @param reuse the source of an earlier import of the same categories, or
     *              null when they are read for the first time.
     */
    private void loadTopCategories(@Nullable final ImportSource reuse) {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        showProgress(true);
        executor.execute(() -> {
            List<ImportStation> stations = new ArrayList<>();
            String error = null;

            try {
                RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
                OkHttpClient httpClient = app.getHttpClient();

                for (RadioBrowserCategories.Category category : RadioBrowserCategories.CATEGORIES) {
                    String json = Utils.downloadFeedRelative(httpClient, context, category.path, false, null);
                    if (json == null) {
                        continue;
                    }
                    List<DataRadioStation> found = DataRadioStation.DecodeJson(json);
                    stations.addAll(RadioBrowserCategories.toImportStations(found, category.name));
                }
                if (stations.isEmpty()) {
                    error = context.getString(R.string.import_error_top_categories);
                }
            } catch (Exception e) {
                AppLog.w(TAG, "The top categories could not be read: "
                        + e.getClass().getSimpleName());
                error = context.getString(R.string.import_error_top_categories);
            }

            final List<ImportStation> result = stations;
            final String message = error;
            final ImportSource categorySource = reuse != null
                    ? reuse : ImportSource.ofRadioBrowserCategories();
            mainHandler.post(() -> {
                showProgress(false);
                showOutcome(message);
                remember(new LastSource(LastSource.CATEGORIES, "", "", ""));
                showStations(result, categorySource);
            });
        });
    }

    /**
     * Asks for the address and the account of an Xtream Codes server.
     */
    private void askForXtream() {
        Context context = getContext();
        if (context == null) {
            return;
        }

        View view = LayoutInflater.from(context).inflate(R.layout.dialog_xtream_login, null);
        final EditText urlInput = view.findViewById(R.id.xtreamUrl);
        final EditText userInput = view.findViewById(R.id.xtreamUser);
        final EditText passwordInput = view.findViewById(R.id.xtreamPassword);

        new androidx.appcompat.app.AlertDialog.Builder(context)
                .setTitle(R.string.import_source_xtream)
                .setView(view)
                .setCancelable(true)
                .setPositiveButton(R.string.yes, (dialog, which) ->
                        loadFromXtream(urlInput.getText().toString(),
                                userInput.getText().toString(),
                                passwordInput.getText().toString(), null))
                .setNegativeButton(R.string.no, null)
                .show();
    }

    /**
     * Reads the channels of an Xtream Codes server.
     *
     * @param url      the address of the server.
     * @param user     the name of the account.
     * @param password the password of the account.
     * @param reuse    the source of an earlier import of the same server, or
     *                 null when the server is read for the first time. The
     *                 source decides in which folder the channels go, so the
     *                 same account always goes into the same folder.
     */
    private void loadFromXtream(@NonNull final String url, @NonNull final String user,
                                @NonNull final String password, @Nullable final ImportSource reuse) {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        XtreamCredentials credentials = new XtreamCredentials(url, user, password);
        if (!credentials.isComplete()) {
            Toast.makeText(context, R.string.import_error_xtream_account, Toast.LENGTH_LONG).show();
            return;
        }

        showProgress(true);
        executor.execute(() -> {
            List<ImportStation> stations = new ArrayList<>();
            String error = null;

            try {
                RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
                OkHttpClient httpClient = app.getHttpClient();
                XtreamClient client = new XtreamClient(XtreamClient.withTimeouts(httpClient), credentials);

                if (!client.authenticate()) {
                    error = context.getString(R.string.import_error_xtream_account);
                } else {
                    stations = client.getLiveCatalog();
                }
            } catch (XtreamException e) {
                AppLog.w(TAG, e.getMessage());
                switch (e.kind) {
                    case NETWORK: error = context.getString(R.string.import_xtream_network); break;
                    case HTTP: error = context.getString(R.string.import_xtream_http, e.httpStatus); break;
                    default: error = context.getString(R.string.import_xtream_response); break;
                }
            } catch (Exception e) {
                AppLog.w(TAG, "Xtream import failed: " + e.getClass().getSimpleName());
                error = context.getString(R.string.import_xtream_response);
            }

            final List<ImportStation> result = stations;
            final String message = error;
            final ImportSource xtreamSource = reuse != null
                    ? reuse : ImportSource.ofXtream(url, user);
            mainHandler.post(() -> {
                showProgress(false);
                showOutcome(message);
                if (message != null) {
                    return;
                }
                remember(new LastSource(LastSource.XTREAM, url, user, password));
                showStations(result, xtreamSource);
            });
        });
    }

    /**
     * Reads the source that was used the last time again.
     *
     * <p>The same source is used again, so that the stations go into the
     * folder they are already in and are not written twice.</p>
     */
    private void refreshLastSource() {
        LastSource last = lastSource;
        if (last == null) {
            return;
        }
        switch (last.kind) {
            case LastSource.FILE:
                loadFile(Uri.parse(last.address), source);
                break;
            case LastSource.URL:
                loadFromUrl(last.address, source);
                break;
            case LastSource.XTREAM:
                loadFromXtream(last.address, last.user, last.password, source);
                break;
            case LastSource.CATEGORIES:
                loadTopCategories(source);
                break;
            default:
                break;
        }
    }

    /**
     * Keeps the source that was used, so that it can be read again.
     */
    private void remember(@NonNull LastSource last) {
        lastSource = last;
        if (refreshButton != null) {
            refreshButton.setEnabled(true);
        }
    }

    // ------------------------------------------------------------------
    // The list
    // ------------------------------------------------------------------

    /**
     * Shows the stations that were read.
     *
     * @param stations the stations that the source gave.
     * @param source   the source the stations came from.
     */
    private void showStations(@NonNull List<ImportStation> stations, @NonNull ImportSource source) {
        showStations(stations, source, PlaylistFormat.UNKNOWN);
    }

    /**
     * Shows the stations that were read.
     *
     * @param stations the stations that the source gave.
     * @param source   the source the stations came from.
     * @param format   the format of the playlist that was read.
     */
    private void showStations(@NonNull List<ImportStation> stations, @NonNull ImportSource source,
                              @NonNull PlaylistFormat format) {
        this.source = source;
        this.format = format;
        allStations.clear();
        allStations.addAll(stations);
        fillCategories();
        applyFilter();

        Context context = getContext();
        if (context != null) {
            Toast.makeText(context, foundMessage(context, stations.size()),
                    Toast.LENGTH_SHORT).show();
        }

        // The words of the radio browser are asked for in the background, so
        // that the list is on the screen at once and the app does not freeze
        // while the radio browser is asked.
        enrichInBackground(stations);
    }

    /**
     * Asks the radio browser about the stations of the list.
     *
     * <p>A playlist knows a station often only by its name and by its
     * address. The radio browser knows the country, the language, the
     * genres and the logo of the station as well. The list is made better
     * with these words, and the stations that are in the list twice are
     * marked, so that they are not written twice.</p>
     */
    private void enrichInBackground(@NonNull List<ImportStation> stations) {
        Context context = getContext();
        ImportSource current = source;
        if (context == null || stations.isEmpty() || current == null
                || !current.needsEnrichment()) {
            return;
        }
        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        OkHttpClient httpClient = app.getHttpClient();
        enrichExecutor.execute(() -> {
            final RadioBrowserEnricher.Result result;
            try {
                result = RadioBrowserEnricher.enrich(stations,
                        new RadioBrowserLookup(context.getApplicationContext(), httpClient));
            } catch (Exception e) {
                AppLog.w(TAG, "the radio browser could not be asked: " + e.getClass().getSimpleName());
                return;
            }
            final int enriched = result.enriched;
            final int duplicates = result.duplicates.size();
            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                applyFilter();
                if (enriched > 0) {
                    Toast.makeText(context,
                            context.getString(R.string.import_enriched, enriched),
                            Toast.LENGTH_SHORT).show();
                }
                if (duplicates > 0) {
                    // The stations that are in the list twice are not chosen,
                    // so that they are not written twice.
                    for (RadioBrowserEnricher.Duplicate duplicate : result.duplicates) {
                        duplicate.station.selected = false;
                    }
                    applyFilter();
                    Toast.makeText(context,
                            context.getString(R.string.import_duplicates, duplicates),
                            Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    /**
     * The message that tells how many stations were found.
     */
    @NonNull
    private String foundMessage(@NonNull Context context, int count) {
        if (format == PlaylistFormat.UNKNOWN) {
            return context.getString(R.string.import_found, count);
        }
        return context.getString(R.string.import_found_format, count, format.getKey());
    }

    /**
     * Fills the chooser of the categories with the categories of the
     * stations that were read.
     *
     * <p>The entry for all the categories comes first, so that the preview
     * shows everything when a new playlist is read.</p>
     */
    private void fillCategories() {
        Context context = getContext();
        if (context == null || category == null) {
            return;
        }
        List<String> entries = ImportCategoryFilter.entries(allStations,
                context.getString(R.string.import_category_all));
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                android.R.layout.simple_spinner_item, entries);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        category.setAdapter(adapter);
        category.setSelection(0);
        chosenCategory = ImportCategoryFilter.ALL_CATEGORIES;
    }

    /**
     * Takes the category that the user has chosen.
     *
     * @param position the place of the entry in the chooser.
     */
    private void chooseCategory(int position) {
        if (position <= 0) {
            chosenCategory = ImportCategoryFilter.ALL_CATEGORIES;
        } else {
            Object entry = category == null ? null : category.getItemAtPosition(position);
            chosenCategory = entry == null
                    ? ImportCategoryFilter.ALL_CATEGORIES : entry.toString();
        }
        applyFilter();
    }

    /**
     * Shows the stations that match the text of the filter and the category
     * that is chosen.
     */
    private void applyFilter() {
        if (adapter == null) {
            return;
        }
        visibleStations.clear();
        visibleStations.addAll(ImportStationFilter.filter(allStations,
                filter.getText().toString(), chosenCategory));

        adapter.setStations(visibleStations);
        empty.setVisibility(visibleStations.isEmpty() ? View.VISIBLE : View.GONE);
        list.setVisibility(visibleStations.isEmpty() ? View.GONE : View.VISIBLE);
        updateSummary();
    }

    /**
     * Picks or unpicks every station of the category that is chosen.
     *
     * <p>When all the categories are chosen, the buttons pick or unpick every
     * station of the preview.</p>
     *
     * @param selected true to pick the stations, false to un-pick them.
     */
    private void selectCategory(boolean selected) {
        for (ImportStation station : ImportCategoryFilter.ofCategory(allStations, chosenCategory)) {
            station.selected = selected;
        }
        // The rows of the list show the state of the check boxes, so they
        // have to be told that the selection has changed.
        adapter.setStations(visibleStations);
        updateSummary();
    }

    private void showProgress(boolean show) {
        if (progress != null) {
            progress.setVisibility(show ? View.VISIBLE : View.GONE);
            progress.setIndeterminate(true);
            progress.setProgress(0);
        }
        if (progressText != null) {
            progressText.setVisibility(View.GONE);
        }
    }

    /**
     * Shows how far the import has come.
     *
     * @param done  the number of the stations that are done.
     * @param total the number of the stations of the import.
     */
    private void showImportProgress(int done, int total) {
        if (progress != null) {
            progress.setVisibility(View.VISIBLE);
            progress.setIndeterminate(false);
            progress.setMax(Math.max(total, 1));
            progress.setProgress(done);
        }
        if (progressText != null) {
            progressText.setVisibility(View.VISIBLE);
            progressText.setText(getString(R.string.import_progress_text, done, total));
        }
    }

    @Override
    public void onSelectionChanged(@NonNull List<ImportStation> selectedStations, int selectedCount, int totalCount) {
        updateSummary();
    }

    /**
     * Shows the message of a failure of the import.
     *
     * <p>The message floats away as a message of the system, and it stays on
     * the screen of the import until a new playlist is read. A user who did
     * not look at the message in the first seconds would otherwise not know
     * what happened.</p>
     *
     * @param message the message of the failure, or null when nothing
     *                failed.
     */
    private void showOutcome(@Nullable String message) {
        lastError = message;
        if (message == null) {
            updateSummary();
            return;
        }
        Context context = getContext();
        if (context != null) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        }
        updateSummary();
    }

    /**
     * Shows how many stations are picked.
     *
     * <p>The counts are the counts of the category that is chosen, so that
     * the user sees how many stations of it are picked. The number of the
     * stations that are picked in the whole preview is shown as well, because
     * that is the number of the stations that are imported.</p>
     */
    private void updateSummary() {
        if (summary == null) {
            return;
        }
        Context context = getContext();
        if (context == null) {
            return;
        }
        // The counts are the counts of the stations that the user sees, so
        // that a text of the filter is counted as well.
        List<ImportStation> scope = visibleStations;
        int picked = 0;
        for (ImportStation station : scope) {
            if (station.selected) {
                picked++;
            }
        }
        int pickedAll = ImportSelection.selected(allStations).size();
        boolean filtered = filter != null && !filter.getText().toString().trim().isEmpty();

        String selection;
        if (filtered) {
            // The text of the filter narrows the preview, so that the counts
            // have to name the stations that are shown.
            selection = context.getString(R.string.import_selection_filtered,
                    picked, scope.size(), pickedAll);
        } else if (ImportCategoryFilter.ALL_CATEGORIES.equals(chosenCategory)) {
            selection = context.getString(R.string.import_selection, pickedAll, scope.size());
        } else {
            selection = context.getString(R.string.import_selection_category,
                    picked, scope.size(), pickedAll);
        }
        if (lastError != null) {
            // The message of the failure stays on the screen until a new
            // playlist is read. A message that vanishes after a few seconds
            // is a message that the user has not read.
            summary.setText(lastError + "\n" + selection);
        } else {
            summary.setText(selection);
        }
        if (importButton != null) {
            importButton.setEnabled(pickedAll > 0);
        }
    }

    // ------------------------------------------------------------------
    // The import
    // ------------------------------------------------------------------

    /**
     * Brings the picked stations into the local database.
     *
     * <p>The stations go into the folder of their source, under the folder of
     * the imported playlists. They are not favourites of the user, so the
     * favourites of the user are not touched by the import.</p>
     */
    private void importSelected() {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        final List<ImportStation> selected = ImportSelection.selected(allStations);
        if (selected.isEmpty()) {
            return;
        }

        final ImportSource importSource = source;
        if (importSource == null) {
            return;
        }

        // The number of stations that the source gave, without the filter.
        final int parsed = allStations.size();

        cancelRequested = false;
        runningImporter = null;

        showImportProgress(0, selected.size());
        if (importButton != null) {
            importButton.setEnabled(false);
        }
        if (cancelButton != null) {
            cancelButton.setVisibility(View.VISIBLE);
        }
        if (refreshButton != null) {
            refreshButton.setEnabled(false);
        }

        executor.execute(() -> {
            StationImporter importer = new StationImporter(context);
            runningImporter = importer;
            // The user may have pressed the button of the cancel before the
            // importer was built.
            if (cancelRequested) {
                importer.cancel();
            }
            ImportSummary summary = importer.importStations(selected, importSource, parsed,
                    (done, total) -> mainHandler.post(() -> showImportProgress(done, total)));

            // One line about the import, so that the log shows what happened.
            // The name of the operation tells the lines of this import apart
            // from the lines of another one.
            Map<String, Object> values = new LinkedHashMap<>();
            values.put("id", summary.operationId);
            values.put("parsed", summary.parsed);
            values.put("selected", summary.selected);
            values.put("added", summary.added);
            values.put("updated", summary.updated);
            values.put("existing", summary.existing);
            values.put("skipped", summary.skipped);
            values.put("failed", summary.failed);
            values.put("cancelled", summary.cancelled);
            values.put("destination", importSource == null ? "" : destinationForLog(importSource));
            Diagnostics.summary(TAG, "import", values);

            mainHandler.post(() -> {
                runningImporter = null;
                showProgress(false);
                if (cancelButton != null) {
                    cancelButton.setVisibility(View.GONE);
                }
                if (refreshButton != null) {
                    refreshButton.setEnabled(lastSource != null);
                }
                showResult(context, summary);
                showFailures(context, summary);
                updateSummary();
            });
        });
    }

    /**
     * The name of the source for the log.
     *
     * <p>The name of an account is the address of the server of the user. The
     * log of the app may be given to somebody else, so the address of a paid
     * server does not go into it. Only the kind of the source is written
     * down, and the id of the operation tells the lines of this import apart
     * from the lines of another one.</p>
     *
     * @param source the source of the import.
     * @return the name of the source for the log.
     */
    @NonNull
    private static String destinationForLog(@NonNull ImportSource source) {
        if (source.getKey().startsWith("xtream:")) {
            return "xtream";
        }
        return source.getName();
    }

    /**
     * Stops the import that runs at the moment.
     *
     * <p>The import stops at the border of a station. The stations that were
     * written before stay in the database.</p>
     */
    private void cancelImport() {
        cancelRequested = true;
        StationImporter importer = runningImporter;
        if (importer != null) {
            importer.cancel();
        }
    }

    /**
     * Shows what the import did and tells the other screens about it.
     */
    private void showResult(@NonNull Context context, @NonNull ImportSummary summary) {
        if (summary.cancelled) {
            // The import was stopped by the user. The stations that were
            // written before stay in the database.
            Toast.makeText(context,
                    context.getString(R.string.import_cancelled, summary.getImported()),
                    Toast.LENGTH_LONG).show();
        } else {
            String template = context.getString(R.string.import_result_counts);
            Toast.makeText(context, summary.format(template), Toast.LENGTH_LONG).show();
        }

        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        app.getFavouriteManager().repairSavedImports();
        app.getHistoryManager().repairSavedImports();

        // The other screens show the new state without a restart of the app.
        LocalBroadcastManager.getInstance(context)
                .sendBroadcast(new Intent(ImportEvents.ACTION_IMPORT_FINISHED));
    }

    /**
     * Shows the stations that could not be imported and why.
     *
     * <p>Only the first failures are shown, so that the dialog stays
     * readable. The rest is counted.</p>
     */
    private void showFailures(@NonNull Context context, @NonNull ImportSummary summary) {
        List<ImportSummary.Failure> failures = summary.failures;
        if (failures.isEmpty()) {
            return;
        }
        int shown = Math.min(failures.size(), MAX_SHOWN_FAILURES);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < shown; i++) {
            ImportSummary.Failure failure = failures.get(i);
            text.append(context.getString(R.string.import_failure_line,
                    failure.name, failure.reason)).append('\n');
        }
        if (failures.size() > shown) {
            text.append(context.getString(R.string.import_failures_more, failures.size() - shown));
        }

        ScrollView scroll = new ScrollView(context);
        TextView view = new TextView(context);
        int padding = Math.round(context.getResources().getDisplayMetrics().density * 16);
        view.setPadding(padding, padding, padding, padding);
        view.setText(text.toString());
        scroll.addView(view);

        new androidx.appcompat.app.AlertDialog.Builder(context)
                .setTitle(R.string.import_failures_title)
                .setView(scroll)
                .setPositiveButton(R.string.yes, null)
                .show();
    }

    /**
     * The source that was used the last time.
     *
     * <p>The refresh of a playlist has to use the same source again, so that
     * the stations go into the folder that they are already in. The address
     * of the server and the account are kept in the memory of the screen
     * only, so that the server can be read again.</p>
     */
    private static final class LastSource {

        /** The playlist was read from a file. */
        static final int FILE = 0;

        /** The playlist was read from the web. */
        static final int URL = 1;

        /** The channels were read from an Xtream Codes server. */
        static final int XTREAM = 2;

        /** The stations were read from the radio browser. */
        static final int CATEGORIES = 3;

        /** What kind of source it is. */
        final int kind;

        /** The address of the file, of the playlist or of the server. */
        final String address;

        /** The name of the account of the server. */
        final String user;

        /** The password of the account of the server. */
        final String password;

        LastSource(int kind, @NonNull String address, @NonNull String user, @NonNull String password) {
            this.kind = kind;
            this.address = address;
            this.user = user;
            this.password = password;
        }
    }
}
