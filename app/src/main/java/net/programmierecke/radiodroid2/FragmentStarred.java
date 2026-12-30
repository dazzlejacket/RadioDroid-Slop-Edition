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
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import net.programmierecke.radiodroid2.database.station.FolderManager;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.interfaces.IAdapterRefreshable;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.FavoriteFolderPlan;
import net.programmierecke.radiodroid2.station.FavoriteFolderTileAdapter;
import net.programmierecke.radiodroid2.station.FavoriteGridPlan;
import net.programmierecke.radiodroid2.station.FavoriteRootPlan;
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
    private FavoriteFolderTileAdapter folderAdapter;
    private ItemAdapterStation stationAdapter;
    private TextView textViewFolderPath;
    private ImageButton buttonFolderBack;
    private OnBackPressedCallback folderBackCallback;

    private final List<String> visibleStationIds = new ArrayList<>();
    private final ExecutorService folderWorker = Executors.newSingleThreadExecutor();
    private int rootLoadGeneration;

    /** The folder that is open inside this screen, or null for the top level. */
    @Nullable
    private String openFolderId;

    /** The parent of the folder that is open, used by the back button. */
    @Nullable
    private String parentFolderId;

    @Override
    public void onDestroy() {
        folderWorker.shutdown();
        super.onDestroy();
    }

    private void createFolder(String name) {
        Context app = requireContext().getApplicationContext();
        final String parentId = openFolderId;
        folderWorker.execute(() -> {
            boolean created;
            try {
                new FolderManager(app).createFolder(name, parentId);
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

    private static final class BrowserData {
        final List<FolderTreeBuilder.Node> visibleFolders = new ArrayList<>();
        final Map<String, FolderTilePlanner.Summary> tiles = new HashMap<>();
        final List<DataRadioStation> stations = new ArrayList<>();
        final List<String> stationIds = new ArrayList<>();
        @Nullable
        String folderId;
        @Nullable
        String parentFolderId;
        @Nullable
        String folderName;
    }

    /**
     * Reads the folder tree and the stations of the level that is shown in
     * one background pass. The database is the owner of the folder assignment;
     * the preference list is the owner of the favourite order and of the
     * richer station data.
     */
    private BrowserData readBrowserData(List<DataRadioStation> favourites,
                                        @Nullable String requestedFolderId) {
        BrowserData data = new BrowserData();
        try {
            stationRepository.ensureFavoriteRows(favourites);
            List<StationFolder> folders = folderManager.getFolders();
            List<FolderTreeBuilder.FolderItem> allFolderItems = new ArrayList<>();
            Map<String, List<StationEntity>> stationsByFolder = new HashMap<>();
            for (StationFolder folder : folders) {
                allFolderItems.add(new FolderTreeBuilder.FolderItem(folder.id, folder.name,
                        folder.parentId, folder.sortOrder));
                stationsByFolder.put(folder.id, folderManager.getFavouriteStations(folder.id));
            }
            List<FolderTreeBuilder.FolderItem> folderItems = FavoriteFolderPlan.favoritesTree(allFolderItems);
            Set<String> existingFolderIds = new HashSet<>();
            for (FolderTreeBuilder.FolderItem folder : folderItems) {
                existingFolderIds.add(folder.id);
            }
            for (StationFolder folder : folders) {
                data.tiles.put(folder.id,
                        FolderTilePlanner.summarize(folder.id, folderItems, stationsByFolder));
            }

            FolderTreeBuilder tree = new FolderTreeBuilder();
            tree.build(folderItems);
            FolderTreeBuilder.Node current = requestedFolderId == null
                    ? null : tree.getNode(requestedFolderId);
            if (requestedFolderId != null && current == null) {
                // A folder that was deleted on another screen must not leave
                // the user on a blank level.
                requestedFolderId = null;
            }

            data.folderId = requestedFolderId;
            if (current == null) {
                data.visibleFolders.addAll(tree.getRoots());
            } else {
                data.visibleFolders.addAll(current.getChildren());
                data.folderName = current.getName();
                data.parentFolderId = current.getParentId();
            }

            Map<String, DataRadioStation> favouritesById = new HashMap<>();
            for (DataRadioStation station : favourites) {
                if (station.StationUuid != null) {
                    favouritesById.put(station.StationUuid, station);
                }
            }

            if (requestedFolderId == null) {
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
            } else {
                for (StationEntity entity : folderManager.getFavouriteStations(requestedFolderId)) {
                    DataRadioStation favourite = entity.stationUuid == null
                            ? null : favouritesById.get(entity.stationUuid);
                    data.stations.add(favourite != null ? favourite : entity.toStation());
                    data.stationIds.add(entity.stationUuid == null ? "" : entity.stationUuid);
                }
            }
        } catch (Exception error) {
            AppLog.e(TAG, "Could not read the favorite folders: " + error);
            data.visibleFolders.clear();
            data.tiles.clear();
            data.stations.clear();
            data.stationIds.clear();
            data.folderId = null;
            data.parentFolderId = null;
            data.folderName = null;
            for (DataRadioStation station : favourites) {
                data.stations.add(station);
                data.stationIds.add(station.StationUuid == null ? "" : station.StationUuid);
            }
        }
        return data;
    }

    private void applyBrowserData(BrowserData data) {
        openFolderId = data.folderId;
        parentFolderId = data.parentFolderId;

        folderAdapter.setShowCreateTile(openFolderId == null);
        folderAdapter.updateList(data.visibleFolders, data.tiles);

        visibleStationIds.clear();
        visibleStationIds.addAll(data.stationIds);
        stationAdapter.updateList(this, data.stations);

        boolean folderOpen = openFolderId != null;
        buttonFolderBack.setVisibility(folderOpen ? View.VISIBLE : View.GONE);
        textViewFolderPath.setText(folderOpen && data.folderName != null
                ? data.folderName : getString(R.string.folders_title));
        if (folderBackCallback != null) {
            folderBackCallback.setEnabled(folderOpen);
        }

        updateListState(data.stations.isEmpty() && data.visibleFolders.isEmpty(), folderOpen);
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
        final String requestedFolderId = openFolderId;
        final int generation = ++rootLoadGeneration;
        if (BuildConfig.DEBUG) AppLog.d(TAG, "stations count:" + favourites.size());

        try {
            folderWorker.execute(() -> {
                final BrowserData data = readBrowserData(favourites, requestedFolderId);
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (generation != rootLoadGeneration || getView() == null) {
                        return;
                    }
                    applyBrowserData(data);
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
    private void updateListState(boolean empty, boolean folderOpen) {
        if (listState == null) {
            return;
        }
        if (empty) {
            listState.showEmpty(getString(folderOpen ? R.string.folders_empty : R.string.favorites_empty));
        } else {
            listState.showList();
        }
    }

    private void openFolder(FolderTreeBuilder.Node node) {
        openFolderId = node.getId();
        parentFolderId = node.getParentId();
        RefreshListGui();
    }

    private void closeFolder() {
        if (openFolderId == null) {
            return;
        }
        openFolderId = parentFolderId;
        RefreshListGui();
    }

    private void openFolderInManager(@Nullable String folderId) {
        if (getActivity() instanceof ActivityMain) {
            if (folderId == null) {
                ((ActivityMain) requireActivity()).openFavoriteFolders();
            } else {
                ((ActivityMain) requireActivity()).openFavoriteFolders(folderId);
            }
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
        rvStations = view.findViewById(R.id.recyclerViewStations);
        listState = new ListStateHelper(view);
        textViewFolderPath = view.findViewById(R.id.textViewFavoriteFolderPath);
        buttonFolderBack = view.findViewById(R.id.buttonFavoriteFolderBack);
        buttonFolderBack.setOnClickListener(v -> closeFolder());
        view.findViewById(R.id.buttonOrganizeFavoriteFolders).setOnClickListener(
                v -> openFolderInManager(openFolderId));

        folderBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                closeFolder();
            }
        };
        folderAdapter = new FavoriteFolderTileAdapter(requireContext());
        folderAdapter.setFolderTileListener(new FavoriteFolderTileAdapter.FolderTileListener() {
            @Override
            public void onCreateFolder() {
                FolderNameDialog.show(requireContext(), null, FragmentStarred.this::createFolder);
            }

            @Override
            public void onFolderClick(FolderTreeBuilder.Node node) {
                openFolder(node);
            }

            @Override
            public void onFolderLongClick(FolderTreeBuilder.Node node, View anchor) {
                openFolderInManager(node.getId());
            }
        });

        SharedPreferences sharedPref = AppPreferences.of(getContext());
        final boolean iconStyle = sharedPref.getBoolean("load_icons", false)
                && sharedPref.getBoolean("icons_only_favorites_style", true);
        if (iconStyle) {
            stationAdapter = new ItemAdapterIconOnlyStation(getActivity(), R.layout.list_item_icon_only_station, StationsFilter.FilterType.LOCAL);
        } else {
            stationAdapter = new ItemAdapterStation(getActivity(), R.layout.list_item_station, StationsFilter.FilterType.LOCAL);
        }

        ConcatAdapter.Config concatConfig = new ConcatAdapter.Config.Builder()
                .setIsolateViewTypes(false)
                .build();
        final ConcatAdapter rootAdapter = new ConcatAdapter(concatConfig, folderAdapter, stationAdapter);

        Context ctx = requireContext();
        DisplayMetrics displayMetrics = ctx.getResources().getDisplayMetrics();
        float widthDp = displayMetrics.widthPixels / displayMetrics.density;
        int stationColumns = 1;
        if (iconStyle) {
            float itemWidthDp = ctx.getResources().getDimension(R.dimen.regular_style_icon_container_width)
                    / displayMetrics.density;
            stationColumns = Math.max(1, (int) (widthDp / Math.max(1f, itemWidthDp)));
        }
        final FavoriteGridPlan gridPlan = FavoriteGridPlan.create((int) widthDp, stationColumns, iconStyle);
        folderAdapter.setFolderColumns(gridPlan.folderColumns);
        GridLayoutManager glm = new GridLayoutManager(ctx, gridPlan.spanCount);
        glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return position < folderAdapter.getItemCount()
                        ? gridPlan.folderSpan : gridPlan.stationSpan;
            }
        });
        rvStations.setLayoutManager(glm);
        if (iconStyle) {
            ((ItemAdapterIconOnlyStation) stationAdapter).enableItemMove(rvStations);
        } else {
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
                if (station.StationUuid != null && favouriteManager.has(station.StationUuid)) {
                    StationActions.removeFromFavourites(requireContext(), getView(), station);
                }
            }

            @Override
            public void onStationMoved(int from, int to) {
                if (openFolderId == null) {
                    moveRootStation(from, to);
                } else {
                    moveVisibleStationId(from, to);
                }
            }

            @Override
            public void onStationMoveFinished() {
                if (openFolderId != null) {
                    saveFolderOrder();
                    return;
                }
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

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        requireActivity().getOnBackPressedDispatcher().addCallback(
                getViewLifecycleOwner(), folderBackCallback);
    }

    /** Moves one visible station identifier while its row is dragged. */
    private void moveVisibleStationId(int from, int to) {
        if (from < 0 || from >= visibleStationIds.size() || to < 0 || to >= visibleStationIds.size()) {
            return;
        }
        String moved = visibleStationIds.remove(from);
        visibleStationIds.add(to, moved);
    }

    /** Writes the dragged order of the folder that is open into the database. */
    private void saveFolderOrder() {
        final String folderId = openFolderId;
        if (folderId == null) {
            return;
        }
        final List<String> orderedIds = new ArrayList<>(visibleStationIds);
        folderWorker.execute(() -> folderManager.reorderStations(folderId, orderedIds));
    }

    /**
     * Moves a station of the visible root list. Stations inside folders are
     * not part of that list, so the index of the row is not the index of the
     * complete favourites list: the hidden stations keep their places while
     * the visible stations change places among themselves.
     */
    private void moveRootStation(int from, int to) {
        if (from < 0 || from >= visibleStationIds.size() || to < 0 || to >= visibleStationIds.size()) {
            return;
        }
        List<String> visibleBefore = new ArrayList<>(visibleStationIds);
        List<String> visibleAfter = new ArrayList<>(visibleStationIds);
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
        visibleStationIds.clear();
        visibleStationIds.addAll(visibleAfter);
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
        textViewFolderPath = null;
        buttonFolderBack = null;
        folderBackCallback = null;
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
