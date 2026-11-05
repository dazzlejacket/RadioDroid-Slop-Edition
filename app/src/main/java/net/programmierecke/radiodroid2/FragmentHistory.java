package net.programmierecke.radiodroid2;

import android.content.Intent;
import android.graphics.Color;
import android.os.AsyncTask;
import android.os.Bundle;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.snackbar.Snackbar;

import net.programmierecke.radiodroid2.station.ItemAdapterStation;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.interfaces.IAdapterRefreshable;
import net.programmierecke.radiodroid2.station.StationActions;
import net.programmierecke.radiodroid2.station.StationsFilter;
import net.programmierecke.radiodroid2.station.SavedStationLoader;
import net.programmierecke.radiodroid2.utils.ListStateHelper;

import java.util.ArrayList;
import java.util.List;

import okhttp3.OkHttpClient;

public class FragmentHistory extends Fragment implements IAdapterRefreshable, java.util.Observer {
    private static final String TAG = "FragmentHistory";

    private RecyclerView rvStations;
    private SwipeRefreshLayout swipeRefreshLayout;
    private AsyncTask task = null;
    private ListStateHelper listState;

    private HistoryManager historyManager;

    void onStationClick(DataRadioStation theStation) {
        RadioDroidApp radioDroidApp = (RadioDroidApp) getActivity().getApplication();
        Utils.showPlaySelection(radioDroidApp, theStation, getActivity().getSupportFragmentManager());

        RefreshListGui();
        if (rvStations != null) {
            rvStations.smoothScrollToPosition(0);
        }
    }

    @Override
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

        final List<DataRadioStation> stations = historyManager.snapshot();

        if (BuildConfig.DEBUG) AppLog.d(TAG, "stations count:" + stations.size());

        if( adapter != null )
            adapter.updateList(null, stations);

        updateListState(stations.isEmpty());
    }

    /**
     * Shows that the list of the history is empty, when it is empty.
     *
     * <p>An empty list without a word looks like a broken screen, so the user
     * is told what to do to get a station into the list.</p>
     */
    private void updateListState(boolean empty) {
        if (listState == null) {
            return;
        }
        if (empty) {
            listState.showEmpty(getString(R.string.history_empty));
        } else {
            listState.showList();
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        RadioDroidApp radioDroidApp = (RadioDroidApp) getActivity().getApplication();
        historyManager = radioDroidApp.getHistoryManager();

        ItemAdapterStation adapter = new ItemAdapterStation(getActivity(), R.layout.list_item_station, StationsFilter.FilterType.LOCAL);
        adapter.setStationActionsListener(new ItemAdapterStation.StationActionsListener() {
            @Override
            public void onStationClick(DataRadioStation station, int pos) {
                FragmentHistory.this.onStationClick(station);
            }

            @Override
            public void onStationSwiped(final DataRadioStation station) {
                final int removedIdx = historyManager.remove(station.StationUuid);

                RefreshListGui();

                final View rootView = getView() == null ? null : getView().getRootView();
                if (rvStations == null || rootView == null) {
                    return;
                }

                Snackbar snackbar = Snackbar
                        .make(rvStations, R.string.notify_station_removed_from_list, 6000);
                snackbar.setAnchorView(rootView.findViewById(R.id.bottom_sheet));
                snackbar.setAction(R.string.action_station_removed_from_list_undo, new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        historyManager.restore(station, removedIdx);
                        RefreshListGui();
                    }
                });
                snackbar.show();
            }

            @Override
            public void onStationMoved(int from, int to) {
            }

            @Override
            public void onStationMoveFinished() {
            }
        });

        // Inflate the layout for this fragment
        View view = inflater.inflate(R.layout.fragment_stations, container, false);

        LinearLayoutManager llm = new LinearLayoutManager(getContext());
        llm.setOrientation(LinearLayoutManager.VERTICAL);

        rvStations = view.findViewById(R.id.recyclerViewStations);
        listState = new ListStateHelper(view);
        rvStations.setAdapter(adapter);
        rvStations.setLayoutManager(llm);
        DividerItemDecoration dividerItemDecoration = new DividerItemDecoration(rvStations.getContext(),
                llm.getOrientation());
        rvStations.addItemDecoration(dividerItemDecoration);

        adapter.enableItemRemoval(rvStations);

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
        historyManager.addObserver(this);

        return view;
    }

    void RefreshDownloadList(){
        RadioDroidApp radioDroidApp = (RadioDroidApp) getActivity().getApplication();
        final OkHttpClient httpClient = radioDroidApp.getHttpClient();
        final android.content.Context refreshContext = requireContext().getApplicationContext();
        final List<DataRadioStation> saved = historyManager.snapshot();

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
        historyManager.replaceList(list_new);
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
        if (historyManager != null) {
            historyManager.deleteObserver(this);
        }
        if (rvStations != null) {
            rvStations.setAdapter(null);
            rvStations = null;
        }
        listState = null;
        super.onDestroyView();
    }

    @Override
    public void update(java.util.Observable source, Object value) {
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
