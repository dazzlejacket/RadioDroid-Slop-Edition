package net.programmierecke.radiodroid2.station;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.importing.ImportEvents;
import net.programmierecke.radiodroid2.logging.AppLog;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * All the stations that the user imported into the app.
 *
 * <p>The stations of a playlist and of an Xtream account are kept in the local
 * database, so that they can be searched and browsed like every other
 * station. This screen shows all of them in one flat list - the user does not
 * have to walk through the tree of the folders to find the stations of a
 * playlist that was imported a long time ago.</p>
 *
 * <p>The playlists themselves are not read again. The screen asks the database
 * for the stations that the import has already put there, so that it is fast
 * and so that it cannot show anything else than what the app has really
 * imported.</p>
 *
 * <p>The database is read on a thread of its own, so that the list never
 * blocks the thread of the user. The screen listens to the broadcast of the
 * import, so that the new stations show up without a restart of the
 * app.</p>
 */
public class FragmentImported extends Fragment {

    private static final String TAG = "FragmentImported";

    private RecyclerView recyclerViewStations;
    private ProgressBar progressLoading;
    private TextView textViewEmpty;

    private ItemAdapterStation adapter;
    private StationRepository repository;

    private ExecutorService backgroundExecutor;
    private Handler mainHandler;

    /** Tells the screen that an import has brought new stations. */
    private final BroadcastReceiver importReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            loadStations();
        }
    };

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        backgroundExecutor = Executors.newSingleThreadExecutor(
                runnable -> new Thread(runnable, "RadioDroidImported"));
        mainHandler = new Handler(Looper.getMainLooper());
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_imported, container, false);

        recyclerViewStations = view.findViewById(R.id.recyclerViewStations);
        progressLoading = view.findViewById(R.id.progressLoading);
        textViewEmpty = view.findViewById(R.id.textViewEmpty);

        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        repository = new StationRepository(radioDroidApp);

        setupStationList();

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // The list is read here and not while the view is created: the view
        // of a fragment is not there yet while onCreateView runs, so the
        // reading would give up at once and the screen would stay empty
        // until an import tells it to read again.
        loadStations();
    }

    @Override
    public void onResume() {
        super.onResume();

        if (getActivity() instanceof ActivityMain) {
            Toolbar toolbar = ((ActivityMain) getActivity()).getToolbar();
            if (toolbar != null) {
                toolbar.setTitle(R.string.imported_title);
            }
        }

        // An import can have happened while the screen was away, so the list
        // is read again every time the screen comes back.
        loadStations();
    }

    @Override
    public void onStart() {
        super.onStart();

        // An import can bring new stations, so the list is read again when the
        // import tells the screen that it is done.
        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(
                importReceiver, new IntentFilter(ImportEvents.ACTION_IMPORT_FINISHED));
    }

    @Override
    public void onStop() {
        super.onStop();

        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(importReceiver);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        if (recyclerViewStations != null) {
            recyclerViewStations.setAdapter(null);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        if (backgroundExecutor != null) {
            backgroundExecutor.shutdownNow();
        }
    }

    /**
     * Fills the list with the stations that the user imported.
     */
    private void setupStationList() {
        adapter = new ItemAdapterStation(requireActivity(), R.layout.list_item_station,
                StationsFilter.FilterType.LOCAL);
        adapter.setStationActionsListener(new ItemAdapterStation.StationActionsListener() {
            @Override
            public void onStationClick(DataRadioStation station, int pos) {
                playStation(station);
            }

            @Override
            public void onStationSwiped(DataRadioStation station) {
                // The stations of the screen are not removed here - the
                // imported stations stay in the database.
            }

            @Override
            public void onStationMoved(int from, int to) {
                // The stations of the screen are not moved around.
            }

            @Override
            public void onStationMoveFinished() {
                // The stations of the screen are not moved around.
            }
        });

        LinearLayoutManager llm = new LinearLayoutManager(getContext());
        llm.setOrientation(RecyclerView.VERTICAL);

        recyclerViewStations.setLayoutManager(llm);
        recyclerViewStations.setAdapter(adapter);
        recyclerViewStations.addItemDecoration(
                new DividerItemDecoration(recyclerViewStations.getContext(), llm.getOrientation()));
    }

    /**
     * Reads the imported stations of the database and shows them.
     *
     * <p>The reading happens on a thread of its own, so that a big database
     * does not block the thread of the user.</p>
     */
    private void loadStations() {
        if (!isAdded() || getView() == null || repository == null) {
            return;
        }

        showLoading();

        backgroundExecutor.execute(() -> {
            List<DataRadioStation> stations;
            try {
                stations = repository.list(ImportedStationQuery.buildFilter(),
                        ImportedStationQuery.getSort(), ImportedStationQuery.LIMIT);
            } catch (Exception e) {
                AppLog.e(TAG, "Could not read the imported stations: " + e);
                stations = new ArrayList<>();
            }

            final List<DataRadioStation> readStations = stations;

            mainHandler.post(() -> {
                if (!isAdded() || getView() == null) {
                    return;
                }
                showStations(readStations);
                hideLoading();
            });
        });
    }

    /**
     * Shows the stations that were read.
     *
     * <p>When the user has not imported anything yet, the list stays empty and
     * a message tells the user what to do.</p>
     */
    private void showStations(@NonNull List<DataRadioStation> stations) {
        // The adapter does not use the first parameter, the screen refreshes
        // the list by itself.
        adapter.updateList(null, stations);

        if (stations.isEmpty()) {
            textViewEmpty.setVisibility(View.VISIBLE);
            textViewEmpty.setText(R.string.imported_empty);
            recyclerViewStations.setVisibility(View.GONE);
        } else {
            textViewEmpty.setVisibility(View.GONE);
            recyclerViewStations.setVisibility(View.VISIBLE);
        }
    }

    /**
     * A station was tapped: it is played the same way as in the other lists
     * of the app.
     */
    private void playStation(@NonNull DataRadioStation station) {
        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        Utils.showPlaySelection(radioDroidApp, station, requireActivity().getSupportFragmentManager());
    }

    private void showLoading() {
        if (progressLoading != null) {
            progressLoading.setVisibility(View.VISIBLE);
        }
        if (textViewEmpty != null) {
            textViewEmpty.setVisibility(View.GONE);
        }
    }

    private void hideLoading() {
        if (progressLoading != null) {
            progressLoading.setVisibility(View.GONE);
        }
    }
}
