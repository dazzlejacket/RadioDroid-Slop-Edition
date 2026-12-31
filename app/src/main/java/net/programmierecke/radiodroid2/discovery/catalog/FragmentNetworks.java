package net.programmierecke.radiodroid2.discovery.catalog;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.interfaces.IFragmentRefreshable;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.ItemAdapterStation;
import net.programmierecke.radiodroid2.station.StationsFilter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;

/**
 * Browsable Radio Networks discovery screen.
 *
 * <p>Lists all available radio network collections (YouRadio / Exclusive Radio,
 * YouRadio Music Vault 1950-2026, RADIO BOB!, Miled Music, SomaFM, Radio
 * Paradise, NTS Radio, laut.fm) and supports instant filtering/search by
 * artist, decade, year, genre, network, or country.</p>
 */
public final class FragmentNetworks extends Fragment implements IFragmentRefreshable {

    private RecyclerView recyclerView;
    private SwipeRefreshLayout swipeRefresh;
    private ProgressBar progressBar;
    private TextView textSummary;
    private TextView textEmpty;
    private MaterialButton buttonBack;
    private TextInputEditText editSearch;

    private CollectionAdapter collectionAdapter;
    private ItemAdapterStation stationAdapter;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile int loadGeneration = 0;

    private List<NetworkCollection> collections = Collections.emptyList();
    private List<CatalogStation> allStations = Collections.emptyList();
    @Nullable
    private NetworkCollection selectedCollection;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_networks, container, false);
        recyclerView = view.findViewById(R.id.recyclerViewNetworks);
        swipeRefresh = view.findViewById(R.id.swipeRefreshNetworks);
        progressBar = view.findViewById(R.id.progressNetworks);
        textSummary = view.findViewById(R.id.textNetworksSummary);
        textEmpty = view.findViewById(R.id.textNetworksEmpty);
        buttonBack = view.findViewById(R.id.buttonBackCollections);
        editSearch = view.findViewById(R.id.editNetworksSearch);

        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        collectionAdapter = new CollectionAdapter(collection -> {
            selectedCollection = collection;
            renderCurrentState();
        });

        stationAdapter = new ItemAdapterStation(requireActivity(), R.layout.list_item_station,
                StationsFilter.FilterType.LOCAL);
        stationAdapter.setStationActionsListener(new ItemAdapterStation.StationActionsListener() {
            @Override
            public void onStationClick(DataRadioStation station, int pos) {
                if (getActivity() == null) return;
                RadioDroidApp app = (RadioDroidApp) getActivity().getApplication();
                Utils.showPlaySelection(app, station, getActivity().getSupportFragmentManager());
            }

            @Override
            public void onStationSwiped(DataRadioStation station) {
            }

            @Override
            public void onStationMoved(int from, int to) {
            }

            @Override
            public void onStationMoveFinished() {
            }
        });

        buttonBack.setOnClickListener(v -> {
            selectedCollection = null;
            if (editSearch != null) {
                editSearch.setText("");
            }
            renderCurrentState();
        });

        editSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                renderCurrentState();
            }
        });

        swipeRefresh.setOnRefreshListener(() -> loadCatalogs(true));

        loadCatalogs(false);
        return view;
    }

    @Override
    public void Refresh() {
        loadCatalogs(true);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        loadGeneration++;
        if (recyclerView != null) {
            recyclerView.setAdapter(null);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private void loadCatalogs(boolean forceRefresh) {
        Context ctx = getContext();
        if (ctx == null || getActivity() == null) return;
        final RadioDroidApp app = (RadioDroidApp) getActivity().getApplication();
        final OkHttpClient httpClient = app.getHttpClient();
        final StationCatalogManager manager = StationCatalogManager.getShared(ctx.getCacheDir());
        final int gen = ++loadGeneration;

        if (!forceRefresh && collections.isEmpty() && progressBar != null) {
            progressBar.setVisibility(View.VISIBLE);
        }

        executor.execute(() -> {
            StationCatalogManager.CatalogReport report = manager.loadAll(httpClient, forceRefresh);
            mainHandler.post(() -> {
                if (gen != loadGeneration || !isAdded()) return;
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
                collections = report.collections;
                allStations = report.allStations;
                if (selectedCollection != null) {
                    NetworkCollection refreshed = null;
                    for (NetworkCollection c : collections) {
                        if (c.id.equals(selectedCollection.id)) {
                            refreshed = c;
                            break;
                        }
                    }
                    selectedCollection = refreshed;
                }
                renderCurrentState();
            });
        });
    }

    private void renderCurrentState() {
        if (!isAdded() || recyclerView == null) return;
        String queryText = editSearch != null && editSearch.getText() != null
                ? editSearch.getText().toString().trim() : "";

        if (selectedCollection != null) {
            buttonBack.setVisibility(View.VISIBLE);
            textSummary.setText(selectedCollection.name + " · "
                    + getString(R.string.networks_station_count, selectedCollection.size()));
            List<CatalogStation> pool = selectedCollection.stations;
            List<CatalogStation> filtered = queryText.isEmpty()
                    ? pool
                    : StationCatalogManager.rankMatches(pool, CatalogSearchQuery.freeText(queryText, 2000));
            showStations(filtered);
            return;
        }

        if (!queryText.isEmpty()) {
            buttonBack.setVisibility(View.GONE);
            List<CatalogStation> matches = StationCatalogManager.rankMatches(
                    allStations, CatalogSearchQuery.freeText(queryText, 2000));
            textSummary.setText(getString(R.string.networks_station_count, matches.size()));
            showStations(matches);
            return;
        }

        buttonBack.setVisibility(View.GONE);
        textSummary.setText(getString(R.string.networks_summary_loaded,
                collections.size(), allStations.size()));
        recyclerView.setAdapter(collectionAdapter);
        collectionAdapter.submit(collections);
        textEmpty.setVisibility(collections.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showStations(@NonNull List<CatalogStation> stations) {
        List<DataRadioStation> converted = new ArrayList<>(stations.size());
        for (CatalogStation st : stations) {
            converted.add(st.toDataRadioStation());
        }
        recyclerView.setAdapter(stationAdapter);
        stationAdapter.updateList(null, converted);
        textEmpty.setVisibility(converted.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private interface OnCollectionClickListener {
        void onClick(@NonNull NetworkCollection collection);
    }

    private static final class CollectionAdapter extends RecyclerView.Adapter<CollectionAdapter.Holder> {
        private final OnCollectionClickListener listener;
        private List<NetworkCollection> items = Collections.emptyList();

        CollectionAdapter(@NonNull OnCollectionClickListener listener) {
            this.listener = listener;
        }

        void submit(@NonNull List<NetworkCollection> list) {
            this.items = list;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.list_item_network_collection, parent, false);
            return new Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            NetworkCollection col = items.get(position);
            holder.name.setText(col.name);
            holder.subtitle.setText(col.subtitle);
            holder.count.setText(holder.itemView.getContext()
                    .getString(R.string.networks_station_count, col.size()));
            holder.itemView.setOnClickListener(v -> listener.onClick(col));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final TextView name;
            final TextView subtitle;
            final TextView count;

            Holder(@NonNull View itemView) {
                super(itemView);
                name = itemView.findViewById(R.id.textCollectionName);
                subtitle = itemView.findViewById(R.id.textCollectionSubtitle);
                count = itemView.findViewById(R.id.textCollectionCount);
            }
        }
    }
}
