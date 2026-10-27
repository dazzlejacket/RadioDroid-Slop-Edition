package net.programmierecke.radiodroid2.importing;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.logging.Diagnostics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistSettings;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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

    private RecyclerView list;
    private TextView summary;
    private TextView empty;
    private ProgressBar progress;
    private Button importButton;
    private EditText filter;

    /** The switch of the lookup of the track of the channels. */
    private SwitchCompat xmPlaylistSwitch;

    private ImportStationAdapter adapter;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /** All the stations that were read, without the filter. */
    private final List<ImportStation> allStations = new ArrayList<>();

    /** The source the stations came from, or {@code null} when there is none. */
    @Nullable
    private ImportSource source;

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
        importButton = view.findViewById(R.id.importButtonImport);
        filter = view.findViewById(R.id.importFilter);

        adapter = new ImportStationAdapter(this);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        filePicker = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onFilePicked);

        view.findViewById(R.id.importButtonFile).setOnClickListener(v -> filePicker.launch(PLAYLIST_MIME_TYPES));
        view.findViewById(R.id.importButtonUrl).setOnClickListener(v -> askForUrl());
        view.findViewById(R.id.importButtonXtream).setOnClickListener(v -> askForXtream());
        view.findViewById(R.id.importButtonTopCategories).setOnClickListener(v -> loadTopCategories());

        view.findViewById(R.id.importButtonSelectAll).setOnClickListener(v -> adapter.selectAll());
        view.findViewById(R.id.importButtonSelectNone).setOnClickListener(v -> adapter.selectNone());
        importButton.setOnClickListener(v -> importSelected());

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
                applyFilter(s.toString());
            }
        });

        updateSummary(0, 0);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        executor.shutdownNow();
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

        Context context = getContext();
        if (context == null) {
            return;
        }

        showProgress(true);
        executor.execute(() -> {
            List<ImportStation> stations = new ArrayList<>();
            String error = null;
            try {
                try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                    if (input == null) {
                        error = context.getString(R.string.import_error_file);
                    } else {
                        try (BufferedReader reader = new BufferedReader(
                                new InputStreamReader(input, StandardCharsets.UTF_8))) {
                            stations = M3uImportParser.parse(reader, uri.toString());
                        }
                    }
                }
            } catch (IOException e) {
                AppLog.w(TAG, "The playlist could not be read: " + e.getMessage());
                stations = new ArrayList<>();
                error = context.getString(R.string.import_error_file);
            }

            final List<ImportStation> result = stations;
            final String message = error;
            final ImportSource fileSource = ImportSource.ofFile(uri.toString());
            mainHandler.post(() -> {
                showProgress(false);
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                }
                showStations(result, fileSource);
            });
        });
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
                .setPositiveButton(R.string.yes, (dialog, which) -> loadFromUrl(input.getText().toString().trim()))
                .setNegativeButton(R.string.no, null)
                .show();
    }

    /**
     * Reads a playlist from the web.
     */
    private void loadFromUrl(final String url) {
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

            try {
                RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
                OkHttpClient httpClient = app.getHttpClient();

                Request request = new Request.Builder().url(url).build();
                try (Response response = httpClient.newCall(request).execute()) {
                    ResponseBody body = response.body();
                    if (!response.isSuccessful() || body == null) {
                        error = context.getString(R.string.import_error_url);
                    } else {
                        String content = body.string();
                        stations = M3uImportParser.parse(content, url);
                    }
                }
            } catch (Exception e) {
                AppLog.w(TAG, "The playlist could not be read: " + e.getMessage());
                error = context.getString(R.string.import_error_url);
            }

            final List<ImportStation> result = stations;
            final String message = error;
            final ImportSource urlSource = ImportSource.ofUrl(url);
            mainHandler.post(() -> {
                showProgress(false);
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                }
                showStations(result, urlSource);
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
     */
    private void loadTopCategories() {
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
                AppLog.w(TAG, "The top categories could not be read: " + e.getMessage());
                error = context.getString(R.string.import_error_top_categories);
            }

            final List<ImportStation> result = stations;
            final String message = error;
            final ImportSource categorySource = ImportSource.ofRadioBrowserCategories();
            mainHandler.post(() -> {
                showProgress(false);
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                }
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
                                passwordInput.getText().toString()))
                .setNegativeButton(R.string.no, null)
                .show();
    }

    /**
     * Reads the channels of an Xtream Codes server.
     */
    private void loadFromXtream(final String url, final String user, final String password) {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        XtreamCredentials credentials = new XtreamCredentials(url, user, password);
        if (!credentials.isComplete()) {
            Toast.makeText(context, R.string.import_error_xtream, Toast.LENGTH_LONG).show();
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
                    error = context.getString(R.string.import_error_xtream);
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
            final ImportSource xtreamSource = ImportSource.ofXtream(url, user);
            mainHandler.post(() -> {
                showProgress(false);
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                    return;
                }
                showStations(result, xtreamSource);
            });
        });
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
        this.source = source;
        allStations.clear();
        allStations.addAll(stations);
        applyFilter(filter.getText().toString());

        Context context = getContext();
        if (context != null) {
            Toast.makeText(context,
                    String.format(Locale.getDefault(), context.getString(R.string.import_found), stations.size()),
                    Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Shows the stations that match the text of the filter.
     */
    private void applyFilter(@NonNull String text) {
        String needle = text.trim().toLowerCase(Locale.US);

        List<ImportStation> visible = new ArrayList<>();
        for (ImportStation station : allStations) {
            if (needle.isEmpty()
                    || station.getDisplayName().toLowerCase(Locale.US).contains(needle)
                    || station.group.toLowerCase(Locale.US).contains(needle)
                    || station.streamUrl.toLowerCase(Locale.US).contains(needle)) {
                visible.add(station);
            }
        }

        adapter.setStations(visible);
        empty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        list.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void showProgress(boolean show) {
        if (progress != null) {
            progress.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    public void onSelectionChanged(@NonNull List<ImportStation> selectedStations, int selectedCount, int totalCount) {
        updateSummary(ImportSelection.selected(allStations).size(), allStations.size());
        if (importButton != null) {
            importButton.setEnabled(!ImportSelection.selected(allStations).isEmpty());
        }
    }

    private void updateSummary(int selectedCount, int totalCount) {
        if (summary == null) {
            return;
        }
        Context context = getContext();
        if (context == null) {
            return;
        }
        summary.setText(context.getString(R.string.import_selection, selectedCount, totalCount));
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

        showProgress(true);
        executor.execute(() -> {
            StationImporter importer = new StationImporter(context);
            ImportSummary summary = importer.importStations(selected, importSource, parsed);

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
            values.put("destination", importSource == null ? "" : importSource.getName());
            Diagnostics.summary(TAG, "import", values);

            mainHandler.post(() -> {
                showProgress(false);
                showResult(context, summary);
                if (importButton != null) {
                    importButton.setEnabled(false);
                }
            });
        });
    }

    /**
     * Shows what the import did and tells the other screens about it.
     */
    private void showResult(@NonNull Context context, @NonNull ImportSummary summary) {
        String template = context.getString(R.string.import_result_counts);
        Toast.makeText(context, summary.format(template), Toast.LENGTH_LONG).show();

        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        app.getFavouriteManager().repairSavedImports();
        app.getHistoryManager().repairSavedImports();

        // The other screens show the new state without a restart of the app.
        LocalBroadcastManager.getInstance(context)
                .sendBroadcast(new Intent(ImportEvents.ACTION_IMPORT_FINISHED));
    }
}
