package net.programmierecke.radiodroid2;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.AsyncTask;
import android.os.Bundle;

import com.google.android.material.snackbar.BaseTransientBottomBar;
import com.google.android.material.snackbar.Snackbar;

import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import android.text.TextUtils;
import android.util.DisplayMetrics;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import net.programmierecke.radiodroid2.station.ItemAdapterStation;
import net.programmierecke.radiodroid2.station.FolderNameDialog;
import net.programmierecke.radiodroid2.database.station.FolderManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.ItemAdapterIconOnlyStation;
import net.programmierecke.radiodroid2.interfaces.IAdapterRefreshable;
import net.programmierecke.radiodroid2.station.StationActions;
import net.programmierecke.radiodroid2.station.StationsFilter;
import net.programmierecke.radiodroid2.station.SavedStationLoader;
import net.programmierecke.radiodroid2.utils.ListStateHelper;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Observable;
import java.util.Observer;

import okhttp3.OkHttpClient;

public class FragmentStarred extends Fragment implements IAdapterRefreshable, Observer {
    private static final String TAG = "FragmentStarred";

    private RecyclerView rvStations;
    private SwipeRefreshLayout swipeRefreshLayout;
    private AsyncTask task = null;
    private ListStateHelper listState;

    private FavouriteManager favouriteManager;
    private final ExecutorService folderWorker = Executors.newSingleThreadExecutor();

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
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                if (!(getActivity() instanceof ActivityMain) || getView() == null) {
                    return;
                }
                if (success) {
                    ((ActivityMain) requireActivity()).openFavoriteFolders();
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

    public void RefreshListGui() {
        if (BuildConfig.DEBUG) AppLog.d(TAG, "refreshing the stations list.");

        final RecyclerView recyclerView = rvStations;
        if (recyclerView == null) {
            // The view of the fragment is gone. A notification of the list
            // can arrive after the screen was turned, and a screen without a
            // view has nothing to draw.
            return;
        }

        ItemAdapterStation adapter = (ItemAdapterStation) recyclerView.getAdapter();

        final List<DataRadioStation> stations = favouriteManager.snapshot();

        if (BuildConfig.DEBUG) AppLog.d(TAG, "stations count:" + stations.size());

        if (adapter != null) {
            adapter.updateList(this, stations);
        }
        updateListState(stations.isEmpty());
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

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {

        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        favouriteManager = radioDroidApp.getFavouriteManager();

        // Inflate the layout for this fragment
        View view = inflater.inflate(R.layout.fragment_favorites, container, false);
        view.findViewById(R.id.createFavoriteFolder).setOnClickListener(
                v -> FolderNameDialog.show(requireContext(), null, this::createFolder));
        view.findViewById(R.id.browseFavoriteFolders).setOnClickListener(
                v -> ((ActivityMain) requireActivity()).openFavoriteFolders());
        rvStations = view.findViewById(R.id.recyclerViewStations);
        listState = new ListStateHelper(view);

        ItemAdapterStation adapter;
        SharedPreferences sharedPref = AppPreferences.of(getContext());
        if (sharedPref.getBoolean("load_icons", false) && sharedPref.getBoolean("icons_only_favorites_style", true)) {
            adapter = new ItemAdapterIconOnlyStation(getActivity(), R.layout.list_item_icon_only_station, StationsFilter.FilterType.LOCAL);
            Context ctx = getContext();
            DisplayMetrics displayMetrics = ctx.getResources().getDisplayMetrics();
            int itemWidth = (int) ctx.getResources().getDimension(R.dimen.regular_style_icon_container_width);
            int noOfColumns = displayMetrics.widthPixels / itemWidth;
            GridLayoutManager glm = new GridLayoutManager(ctx, noOfColumns);
            rvStations.setAdapter(adapter);
            rvStations.setLayoutManager(glm);
            ((ItemAdapterIconOnlyStation)adapter).enableItemMove(rvStations);
        } else {
            adapter = new ItemAdapterStation(getActivity(), R.layout.list_item_station, StationsFilter.FilterType.LOCAL);
            LinearLayoutManager llm = new LinearLayoutManager(getContext());
            llm.setOrientation(RecyclerView.VERTICAL);

            rvStations.setAdapter(adapter);
            rvStations.setLayoutManager(llm);
            adapter.enableItemMoveAndRemoval(rvStations);
        }

        adapter.setStationActionsListener(new ItemAdapterStation.StationActionsListener() {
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
                favouriteManager.moveWithoutNotify(from, to);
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
        if (favouriteManager != null) {
            favouriteManager.deleteObserver(this);
        }
        if (rvStations != null) {
            rvStations.setAdapter(null);
            rvStations = null;
        }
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
