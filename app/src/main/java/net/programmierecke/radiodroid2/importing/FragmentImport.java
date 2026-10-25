package net.programmierecke.radiodroid2.importing;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import net.programmierecke.radiodroid2.logging.AppLog;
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
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistSettings;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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

    private ImportStationAdapter adapter;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /** All the stations that were read, without the filter. */
    private final List<ImportStation> allStations = new ArrayList<>();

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

        view.findViewById(R.id.importButtonSelectAll).setOnClickListener(v -> adapter.selectAll());
        view.findViewById(R.id.importButtonSelectNone).setOnClickListener(v -> adapter.selectNone());
        importButton.setOnClickListener(v -> importSelected());

        // The streams of the SiriusXM channels do not report the track that is
        // played, so it is looked up at the xmplaylist service. The switch
        // belongs here, where the channels come from, and not somewhere in
        // the settings.
        SwitchCompat xmPlaylist = view.findViewById(R.id.importXmPlaylist);
        xmPlaylist.setChecked(
                PreferenceManager.getDefaultSharedPreferences(requireContext())
                        .getBoolean(XmPlaylistSettings.PREF_ENABLED, false));
        xmPlaylist.setOnCheckedChangeListener((button, checked) ->
                PreferenceManager.getDefaultSharedPreferences(requireContext())
                        .edit()
                        .putBoolean(XmPlaylistSettings.PREF_ENABLED, checked)
                        .apply());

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
            mainHandler.post(() -> {
                showProgress(false);
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                }
                showStations(result);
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
            mainHandler.post(() -> {
                showProgress(false);
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                }
                showStations(result);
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
                    stations = client.getLiveStreams(null);
                }
            } catch (Exception e) {
                AppLog.w(TAG, "The server could not be read: " + e.getMessage());
                error = context.getString(R.string.import_error_xtream);
            }

            final List<ImportStation> result = stations;
            final String message = error;
            mainHandler.post(() -> {
                showProgress(false);
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                }
                showStations(result);
            });
        });
    }

    // ------------------------------------------------------------------
    // The list
    // ------------------------------------------------------------------

    /**
     * Shows the stations that were read.
     */
    private void showStations(@NonNull List<ImportStation> stations) {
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
        updateSummary(selectedCount, totalCount);
        if (importButton != null) {
            importButton.setEnabled(selectedCount > 0);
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
     * Brings the picked stations into the favourites and into the local
     * database.
     */
    private void importSelected() {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        final List<ImportStation> selected = adapter.getSelectedStations();
        if (selected.isEmpty()) {
            return;
        }

        showProgress(true);
        executor.execute(() -> {
            RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
            FavouriteManager favouriteManager = app.getFavouriteManager();
            StationRepository repository = new StationRepository(context);

            int added = 0;
            List<StationEntity> entities = new ArrayList<>();

            for (ImportStation station : selected) {
                DataRadioStation dataStation = toDataStation(station);

                boolean known = false;
                for (DataRadioStation existing : favouriteManager.getList()) {
                    if (existing.StationUuid != null && existing.StationUuid.equals(dataStation.StationUuid)) {
                        known = true;
                        break;
                    }
                }

                if (!known) {
                    favouriteManager.add(dataStation);
                    added++;
                }

                StationEntity entity = StationEntity.from(dataStation);
                entity.favourite = true;
                entity.addedAt = System.currentTimeMillis();
                entities.add(entity);
            }

            if (!entities.isEmpty()) {
                repository.upsertAll(entities);
            }

            final int addedCount = added;
            mainHandler.post(() -> {
                showProgress(false);
                Toast.makeText(context,
                        String.format(Locale.getDefault(), context.getString(R.string.import_done), addedCount),
                        Toast.LENGTH_LONG).show();
                importButton.setEnabled(false);
            });
        });
    }

    /**
     * Turns an imported station into a station of the app.
     */
    @NonNull
    private DataRadioStation toDataStation(@NonNull ImportStation station) {
        DataRadioStation dataStation = new DataRadioStation();
        dataStation.Name = station.getDisplayName();
        dataStation.StationUuid = station.stationUuid;
        dataStation.StreamUrl = station.streamUrl;
        dataStation.HomePageUrl = "";
        dataStation.IconUrl = station.logoUrl == null ? "" : station.logoUrl;
        dataStation.Country = station.country == null ? "" : station.country;
        dataStation.CountryCode = "";
        dataStation.State = "";
        dataStation.TagsAll = station.tags == null ? "" : station.tags;
        dataStation.Language = station.language == null ? "" : station.language;
        dataStation.ClickCount = 0;
        dataStation.ClickTrend = 0;
        dataStation.Votes = 0;
        dataStation.RefreshRetryCount = 0;
        dataStation.Bitrate = station.bitrate;
        dataStation.Codec = station.codec == null ? "" : station.codec;
        dataStation.Working = true;
        dataStation.Hls = station.hls;
        dataStation.StationId = station.channelId == null ? "" : station.channelId;
        // The station was not taken from the radio browser, so the radio
        // browser must not be asked for its address.
        dataStation.setImported(true);
        return dataStation;
    }
}
