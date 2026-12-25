package net.programmierecke.radiodroid2;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import net.programmierecke.radiodroid2.database.station.FolderManager;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.interfaces.IAdapterRefreshable;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.FavoriteRootPlan;
import net.programmierecke.radiodroid2.station.FolderAdapter;
import net.programmierecke.radiodroid2.station.FolderNameDialog;
import net.programmierecke.radiodroid2.station.FolderTilePlanner;
import net.programmierecke.radiodroid2.station.FolderTreeBuilder;
import net.programmierecke.radiodroid2.station.ItemAdapterIconOnlyStation;
import net.programmierecke.radiodroid2.station.ItemAdapterStation;
import net.programmierecke.radiodroid2.station.SavedStationLoader;
import net.programmierecke.radiodroid2.station.StationActions;
import net.programmierecke.radiodroid2.station.StationsFilter;
import net.programmierecke.radiodroid2.utils.AppPreferences;
import net.programmierecke.radiodroid2.utils.ListStateHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Observable;
import java.util.Observer;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;

public class FragmentStarred extends Fragment implements IAdapterRefreshable, Observer {
    private static final String TAG = "FragmentStarred";

    private RecyclerView rvStations;
    private SwipeRefreshLayout swipeRefreshLayout;
    private AsyncTask task = null;
    private ListStateHelper listState;

    private FavouriteManager favouriteManager;
    private FolderManager folderManager;
    private StationRepository stationRepository;
    private FolderAdapter folderAdapter;
    private ItemAdapterStation stationAdapter;
    private final FolderTreeBuilder folderTreeBuilder = new FolderTreeBuilder();
    private final List<String> rootStationIds = new ArrayList<>();
    private final ExecutorService folderWorker = Executors.newSingleThreadExecutor();
    private int rootLoadGeneration;

    @Override
    public void onDestroy() {
        folderWorker.shutdown();
        super.onDestroy();
    }

    private void createFolder(String name) {
        Context app = requireContext().getApplicationContext();
        folderWorker.execute(() -> {
            boolean created;
            try {
                new FolderManager(app).createFolder(name, null);
                created = true;
            } catch (RuntimeException error) {
                AppLog.e(TAG, "Could not create favorite folder: " + error);
                created = false;
            }
            final boolean success = created;
            new Handler(Looper.getMainLooper()).post(() -> {
                if (!(getActivity() instanceof ActivityMain) || getView() == null) {
                    return;
                }
                if (success) {
                    RefreshListGui();
                } else {
                    Toast.makeText(app, R.string.folders_failed, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    void onStationClick(DataRadioStation theStation) {
        RadioDroidApp radioDroidApp = (RadioDroidApp) getActivity().getApplication();
        Utils.showPlaySelection(radioDroidApp, theStation, getActivity().getSupportFragmentManager());
    }

    private static final class RootData {
        final List<FolderTreeBuilder.FolderItem> folderItems = new ArrayList<>();
        final Map<String, FolderAdapter.Tile> tiles = new HashMap<>();
        final List<DataRadioStation> stations = new ArrayList<>();
        final List<String> stationIds = new ArrayList<>();
    }

    private FolderAdapter.Tile readTile(String folderId, List<FolderTreeBuilder.FolderItem> items,
                                        Map<String, List<StationEntity>> stationsByFolder) {
        FolderTilePlanner.Summary summary = FolderTilePlanner.summarize(folderId, items, stationsByFolder);
        return new FolderAdapter.Tile(summary.stationCount, summary.artworkUrl);
    }

    /**
     * Reads the folder tree and the unfiled favourites of the root in one
     * background pass. The database is the owner of the folder assignment;
     * the preference list is the owner of the favourite order and of the
     * richer station data.
     */
    private RootData readRootData(List<DataRadioStation> favourites) {
        RootData data = new RootData();
        try {
            stationRepository.ensureFavoriteRows(favourites);
            List<StationFolder> folders = folderManager.getFolders();
            Set<String> existingFolderIds = new HashSet<>();
            Map<String, List<StationEntity>> stationsByFolder = new HashMap<>();
            for (StationFolder folder : folders) {
                existingFolderIds.add(folder.id);
                data.folderItems.add(new FolderTreeBuilder.FolderItem(folder.id, folder.name,
                        folder.parentId, folder.sortOrder));
                stationsByFolder.put(folder.id, folderManager.getStations(folder.id));
            }
            for (StationFolder folder : folders) {
                data.tiles.put(folder.id, readTile(folder.id, data.folderItems, stationsByFolder));
            }

            Map<String, String> folderAssignments = new HashMap<>();
            for (StationEntity entity : folderManager.getFavouriteEntities()) {
                if (entity.stationUuid != null) {
                    folderAssignments.put(entity.stationUuid, entity.folderId);
                }
            }

            for (DataRadioStation station : favourites) {
                String folderId = station.StationUuid == null ? null : folderAssignments.get(station.StationUuid);
                if (FavoriteRootPlan.showsAtRoot(folderId, existingFolderIds)) {
                    data.stations.add(station);
                    data.stationIds.add(station.StationUuid == null ? "" : station.StationUuid);
                }
            }
        } catch (Exception error) {
            AppLog.e(TAG, "Could not read the favorite folders: " + error);
            data.folderItems.clear();
            data.tiles.clear();
            data.stations.clear();
            data.stationIds.clear();
            for (DataRadioStation station : favourites) {
                data.stations.add(station);
                data.stationIds.add(station.StationUuid == null ? "" : station.StationUuid);
            }
        }
        return data;
    }

    private void applyRootData(RootData data) {
        folderAdapter.setTiles(data.tiles);
        folderTreeBuilder.build(data.folderItems);
        folderAdapter.updateList(folderTreeBuilder.getVisibleRows());

        rootStationIds.clear();
        rootStationIds.addAll(data.stationIds);
        stationAdapter.updateList(this, data.stations);
        updateListState(data.stations.isEmpty() && data.folderItems.isEmpty());
    }

    public void RefreshListGui() {
        if (BuildConfig.DEBUG) AppLog.d(TAG, "refreshing the stations list.");

        if (rvStations == null || favouriteManager == null || folderManager == null) {
            // The view of the fragment is gone. A notification of the list
            // can arrive after the screen was turned, and a screen without a
            // view has nothing to draw.
            return;
        }

        final List<DataRadioStation> favourites = favouriteManager.snapshot();
        final int generation = ++rootLoadGeneration;
        if (BuildConfig.DEBUG) AppLog.d(TAG, "stations count:" + favourites.size());

        try {
            folderWorker.execute(() -> {
                final RootData data = readRootData(favourites);
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (generation != rootLoadGeneration || getView() == null) {
                        return;
                    }
                    applyRootData(data);
                });
            });
        } catch (RuntimeException rejected) {
            AppLog.w(TAG, "Could not refresh the favorites folders: " + rejected);
        }
    }

    /**
     * Shows that the list of the favourites is empty, when it is empty.
     *
     * <p>An empty list without a word looks like a broken screen, so the user
     * is told what to do to get a station into the list.</p>
     */
    private void updateListState(boolean empty) {
        if (listState == null) {
            return;
        }
        if (empty) {
            listState.showEmpty(getString(R.string.favorites_empty));
        } else {
            listState.showList();
        }
    }

    private void openFolder(String folderId) {
        if (getActivity() instanceof ActivityMain) {
            ((ActivityMain) requireActivity()).openFavoriteFolders(folderId);
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {

        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        favouriteManager = radioDroidApp.getFavouriteManager();
        folderManager = new FolderManager(radioDroidApp);
        stationRepository = new StationRepository(radioDroidApp);

        // Inflate the layout for this fragment
        View view = inflater.inflate(R.layout.fragment_favorites, container, false);
        view.findViewById(R.id.createFavoriteFolder).setOnClickListener(
                v -> FolderNameDialog.show(requireContext(), null, this::createFolder));
        view.findViewById(R.id.browseFavoriteFolders).setOnClickListener(
                v -> ((ActivityMain) requireActivity()).openFavoriteFolders());
        rvStations = view.findViewById(R.id.recyclerViewStations);
        listState = new ListStateHelper(view);

        folderAdapter = new FolderAdapter(requireContext());
        folderAdapter.setFolderActionsListener(new FolderAdapter.FolderActionsListener() {
            @Override
            public void onFolderClick(FolderTreeBuilder.Node node, int position) {
                openFolder(node.getId());
            }

            @Override
            public void onFolderToggle(FolderTreeBuilder.Node node, int position) {
                folderTreeBuilder.toggleExpanded(node.getId());
                folderAdapter.updateList(folderTreeBuilder.getVisibleRows());
            }

            @Override
            public void onFolderMore(FolderTreeBuilder.Node node, int position, View anchor) {
                openFolder(node.getId());
            }

            @Override
            public void onFolderLongClick(FolderTreeBuilder.Node node, int position, View anchor) {
                openFolder(node.getId());
            }
        });

        SharedPreferences sharedPref = AppPreferences.of(getContext());
        if (sharedPref.getBoolean("load_icons", false) && sharedPref.getBoolean("icons_only_favorites_style", true)) {
            stationAdapter = new ItemAdapterIconOnlyStation(getActivity(), R.layout.list_item_icon_only_station, StationsFilter.FilterType.LOCAL);
        } else {
            stationAdapter = new ItemAdapterStation(getActivity(), R.layout.list_item_station, StationsFilter.FilterType.LOCAL);
        }

        ConcatAdapter.Config concatConfig = new ConcatAdapter.Config.Builder()
                .setIsolateViewTypes(false)
                .build();
        final ConcatAdapter rootAdapter = new ConcatAdapter(concatConfig, folderAdapter, stationAdapter);

        if (stationAdapter instanceof ItemAdapterIconOnlyStation) {
            Context ctx = getContext();
            DisplayMetrics displayMetrics = ctx.getResources().getDisplayMetrics();
            int itemWidth = (int) ctx.getResources().getDimension(R.dimen.regular_style_icon_container_width);
            int noOfColumns = Math.max(1, displayMetrics.widthPixels / itemWidth);
            GridLayoutManager glm = new GridLayoutManager(ctx, noOfColumns);
            final int columns = noOfColumns;
            glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
                @Override
                public int getSpanSize(int position) {
                    return position < folderAdapter.getItemCount() ? columns : 1;
                }
            });
            rvStations.setLayoutManager(glm);
            ((ItemAdapterIconOnlyStation) stationAdapter).enableItemMove(rvStations);
        } else {
            LinearLayoutManager llm = new LinearLayoutManager(getContext());
            llm.setOrientation(RecyclerView.VERTICAL);
            rvStations.setLayoutManager(llm);
            stationAdapter.enableItemMoveAndRemoval(rvStations);
        }
        rvStations.setAdapter(rootAdapter);
        stationAdapter.setStationDragStateListener(dragging -> {
            if (swipeRefreshLayout != null) {
                swipeRefreshLayout.setEnabled(!dragging);
            }
        });

        stationAdapter.setStationActionsListener(new ItemAdapterStation.StationActionsListener() {
            @Override
            public void onStationClick(DataRadioStation station, int pos) {
                FragmentStarred.this.onStationClick(station);
            }

            @Override
            public void onStationSwiped(final DataRadioStation station) {
                StationActions.removeFromFavourites(requireContext(), getView(), station);
            }

            @Override
            public void onStationMoved(int from, int to) {
                moveRootStation(from, to);
            }

            @Override
            public void onStationMoveFinished() {
                // We don't want to update RecyclerView during its layout process
                requireView().post(() -> {
                    favouriteManager.Save();
                    favouriteManager.notifyObservers();
                });
            }
        });

        swipeRefreshLayout = view.findViewById(R.id.swiperefresh);
        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setOnRefreshListener(
                    new SwipeRefreshLayout.OnRefreshListener() {
                        @Override
                        public void onRefresh() {
                            if (BuildConfig.DEBUG) {
                                AppLog.d(TAG, "onRefresh called from SwipeRefreshLayout");
                            }
                            RefreshDownloadList();
                        }
                    }
            );
        }

        RefreshListGui();

        // The observer is added at the end, when the view is there. A
        // notification that arrives before the view exists would find
        // nothing to draw, and a notification that arrives after the view is
        // gone would draw into a view that is no longer on the screen.
        favouriteManager.addObserver(this);

        return view;
    }

    /**
     * Moves a station of the visible root list. Stations inside folders are
     * not part of that list, so the index of the row is not the index of the
     * complete favourites list: the hidden stations keep their places while
     * the visible stations change places among themselves.
     */
    private void moveRootStation(int from, int to) {
        if (from < 0 || from >= rootStationIds.size() || to < 0 || to >= rootStationIds.size()) {
            return;
        }
        List<String> visibleBefore = new ArrayList<>(rootStationIds);
        List<String> visibleAfter = new ArrayList<>(rootStationIds);
        String moved = visibleAfter.remove(from);
        visibleAfter.add(to, moved);

        List<DataRadioStation> favourites = favouriteManager.snapshot();
        List<String> allIds = new ArrayList<>();
        Map<String, DataRadioStation> byId = new HashMap<>();
        for (DataRadioStation station : favourites) {
            String uuid = station.StationUuid == null ? "" : station.StationUuid;
            allIds.add(uuid);
            byId.put(uuid, station);
        }
        List<String> reorderedIds = FavoriteRootPlan.replaceVisibleOrder(allIds, visibleBefore, visibleAfter);
        List<DataRadioStation> reordered = new ArrayList<>();
        for (String uuid : reorderedIds) {
            DataRadioStation station = byId.get(uuid);
            if (station == null) {
                return;
            }
            reordered.add(station);
        }
        favouriteManager.replaceOrderWithoutNotify(reordered);
        rootStationIds.clear();
        rootStationIds.addAll(visibleAfter);
    }

    void RefreshDownloadList(){
        RadioDroidApp radioDroidApp = (RadioDroidApp) getActivity().getApplication();
        final OkHttpClient httpClient = radioDroidApp.getHttpClient();
        final Context refreshContext = requireContext().getApplicationContext();
        final List<DataRadioStation> saved = favouriteManager.snapshot();

        task = new AsyncTask<Void, Void, List<DataRadioStation>>() {
            @Override
            protected List<DataRadioStation> doInBackground(Void... params) {
                return SavedStationLoader.load(refreshContext, httpClient, saved, true);
            }

            @Override
            protected void onPostExecute(List<DataRadioStation> result) {
                DownloadFinished();
                if(getContext() != null)
                    LocalBroadcastManager.getInstance(getContext()).sendBroadcast(new Intent(ActivityMain.ACTION_HIDE_LOADING));
                if (BuildConfig.DEBUG) {
                    AppLog.d(TAG, "Download relativeUrl finished");
                }
                if (result != null) {
                    if (BuildConfig.DEBUG) {
                        AppLog.d(TAG, "Download relativeUrl OK");
                    }
                    AppLog.d(TAG, "Found items: "+result.size());
                    SyncList(result);
                    RefreshListGui();
                } else {
                    try {
                        Toast toast = Toast.makeText(getContext(), getResources().getText(R.string.error_list_update), Toast.LENGTH_SHORT);
                        toast.show();
                    }
                    catch(Exception e){
                        AppLog.e("ERR",e.toString());
                    }
                }
                super.onPostExecute(result);
            }
        }.execute();
    }

    private void SyncList(List<DataRadioStation> list_new) {
        favouriteManager.replaceList(list_new);
    }

    protected void DownloadFinished() {
        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setRefreshing(false);
        }
    }

    @Override
    public void onDestroyView() {
        // The observer is removed first: a notification that is on its way
        // must not find a view that is being torn down.
        rootLoadGeneration++;
        if (favouriteManager != null) {
            favouriteManager.deleteObserver(this);
        }
        if (rvStations != null) {
            rvStations.setAdapter(null);
            rvStations = null;
        }
        folderAdapter = null;
        stationAdapter = null;
        listState = null;
        super.onDestroyView();
    }

    @Override
    public void update(Observable o, Object arg) {
        // The manager calls its observers on the thread of the user
        // interface, so the view may be touched here.
        RefreshListGui();
    }

    /**
     * Get the RecyclerView for TV remote navigation
     * @return the RecyclerView containing the stations list
     */
    public RecyclerView getRecyclerView() {
        return rvStations;
    }
}
