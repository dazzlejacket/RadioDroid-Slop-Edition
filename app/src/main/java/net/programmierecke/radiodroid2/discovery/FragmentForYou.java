package net.programmierecke.radiodroid2.discovery;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.interfaces.IFragmentRefreshable;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.ItemAdapterStation;
import net.programmierecke.radiodroid2.station.StationsFilter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;

/**
 * Personalized, 100% on-device station discovery tab ("For You").
 *
 * <p>Builds a {@link TasteProfile} from local favorites, listening history, and
 * dismissed stations, fetches matching candidates from Radio Browser, and ranks
 * them via {@link DiscoveryRecommender}. Swipe a row away to hide it.</p>
 */
public class FragmentForYou extends Fragment implements IFragmentRefreshable {
    private static final String TAG = "FragmentForYou";
    private static final int MAX_QUERY_TAGS = 4;
    private static final int MAX_RESULTS = 60;

    private RecyclerView rvStations;
    private SwipeRefreshLayout swipeRefreshLayout;
    private ViewGroup layoutError;
    private TextView textError;
    private MaterialButton btnRetry;
    private TextView textDiscoverySummary;
    private MaterialButton btnResetHidden;
    private ItemAdapterStation adapter;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile int loadGeneration = 0;

    private List<DataRadioStation> currentStations = new ArrayList<>();
    private Map<String, String> currentReasons = new HashMap<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_for_you, container, false);
        rvStations = view.findViewById(R.id.recyclerViewStations);
        swipeRefreshLayout = view.findViewById(R.id.swiperefresh);
        layoutError = view.findViewById(R.id.layoutError);
        textError = view.findViewById(R.id.textError);
        btnRetry = view.findViewById(R.id.btnRefresh);
        textDiscoverySummary = view.findViewById(R.id.textDiscoverySummary);
        btnResetHidden = view.findViewById(R.id.btnResetHidden);

        adapter = new ItemAdapterStation(getActivity(), R.layout.list_item_station, StationsFilter.FilterType.GLOBAL);
        adapter.setStationActionsListener(new ItemAdapterStation.StationActionsListener() {
            @Override
            public void onStationClick(DataRadioStation station, int pos) {
                if (getActivity() == null) {
                    return;
                }
                RadioDroidApp app = (RadioDroidApp) getActivity().getApplication();
                Utils.showPlaySelection(app, station, getActivity().getSupportFragmentManager());
            }

            @Override
            public void onStationSwiped(DataRadioStation station) {
                dismissStation(station);
            }

            @Override
            public void onStationMoved(int from, int to) {
            }

            @Override
            public void onStationMoveFinished() {
            }
        });

        LinearLayoutManager llm = new LinearLayoutManager(getContext());
        llm.setOrientation(LinearLayoutManager.VERTICAL);
        rvStations.setLayoutManager(llm);
        rvStations.setAdapter(adapter);
        adapter.enableItemRemoval(rvStations);

        swipeRefreshLayout.setOnRefreshListener(() -> loadRecommendations(true, false));
        btnRetry.setOnClickListener(v -> loadRecommendations(true, true));
        btnResetHidden.setOnClickListener(v -> {
            Context ctx = getContext();
            if (ctx != null) {
                DiscoveryPreferences.clearDismissed(ctx);
                updateResetHiddenButton(ctx);
                loadRecommendations(false, true);
            }
        });

        updateResetHiddenButton(getContext());
        loadRecommendations(false, true);
        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        loadGeneration++;
        if (rvStations != null) {
            rvStations.setAdapter(null);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    @Override
    public void Refresh() {
        loadRecommendations(true, true);
    }

    private void dismissStation(@NonNull DataRadioStation station) {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        DiscoveryPreferences.dismissStation(ctx, station.StationUuid);
        List<DataRadioStation> updated = new ArrayList<>();
        for (DataRadioStation s : currentStations) {
            if (!station.StationUuid.equals(s.StationUuid)) {
                updated.add(s);
            }
        }
        currentStations = updated;
        adapter.updateList(null, currentStations);
        updateResetHiddenButton(ctx);

        View root = getView();
        if (root != null) {
            String message = getString(R.string.discovery_dismissed_snackbar, station.Name);
            Snackbar.make(root, message, Snackbar.LENGTH_LONG)
                    .setAction(R.string.discovery_undo, v -> {
                        Context innerCtx = getContext();
                        if (innerCtx != null) {
                            DiscoveryPreferences.restoreStation(innerCtx, station.StationUuid);
                            updateResetHiddenButton(innerCtx);
                            loadRecommendations(false, false);
                        }
                    })
                    .show();
        }
    }

    private void updateResetHiddenButton(@Nullable Context ctx) {
        if (btnResetHidden == null || ctx == null) {
            return;
        }
        int hiddenCount = DiscoveryPreferences.getDismissedStationIds(ctx).size();
        if (hiddenCount > 0) {
            btnResetHidden.setText(getString(R.string.discovery_reset_hidden, hiddenCount));
            btnResetHidden.setVisibility(View.VISIBLE);
        } else {
            btnResetHidden.setVisibility(View.GONE);
        }
    }

    private void loadRecommendations(final boolean forceUpdate, final boolean showGlobalLoading) {
        final Context ctx = getContext();
        if (ctx == null || getActivity() == null) {
            return;
        }
        final Context appCtx = ctx.getApplicationContext();
        final RadioDroidApp app = (RadioDroidApp) getActivity().getApplication();
        final int generation = ++loadGeneration;

        if (showGlobalLoading) {
            LocalBroadcastManager.getInstance(appCtx).sendBroadcast(new Intent(ActivityMain.ACTION_SHOW_LOADING));
        }

        // Snapshot local signals on the calling thread before going off-thread.
        final List<DiscoveryStation> favs = toDiscoveryList(app.getFavouriteManager().getList());
        final List<DiscoveryStation> history = toDiscoveryList(app.getHistoryManager().getList());
        final Set<String> dismissed = DiscoveryPreferences.getDismissedStationIds(appCtx);
        final Set<String> mutedTags = DiscoveryPreferences.getMutedTags(appCtx);
        final OkHttpClient httpClient = app.getHttpClient();

        executor.execute(() -> {
            final TasteProfile profile = TasteProfile.build(favs, history, Collections.<String>emptyList(), dismissed, mutedTags);
            final List<String> tagsToQuery = DiscoveryRecommender.queryTagsFor(profile, MAX_QUERY_TAGS);

            final Map<String, DataRadioStation> byUuid = new LinkedHashMap<>();
            final List<DiscoveryStation> candidateModels = new ArrayList<>();
            boolean anySuccess = false;

            Map<String, String> params = new HashMap<>();
            params.put("hidebroken", "true");
            params.put("order", "votes");
            params.put("reverse", "true");
            params.put("limit", "40");

            for (String tag : tagsToQuery) {
                if (generation != loadGeneration) {
                    return;
                }
                String encoded = Uri.encode(tag);
                String relUrl = "json/stations/bytagexact/" + encoded;
                String json = Utils.downloadFeedRelative(httpClient, appCtx, relUrl, forceUpdate, params);
                if (json != null) {
                    anySuccess = true;
                    List<DataRadioStation> decoded = DataRadioStation.DecodeJson(json);
                    for (DataRadioStation st : decoded) {
                        if (st.StationUuid != null && !st.StationUuid.isEmpty() && !byUuid.containsKey(st.StationUuid)) {
                            byUuid.put(st.StationUuid, st);
                            candidateModels.add(toDiscovery(st));
                        }
                    }
                }
            }

            // Always blend a small top-voted pool when candidates are sparse so the feed is never barren.
            if (candidateModels.size() < 20 && generation == loadGeneration) {
                Map<String, String> fallbackParams = new HashMap<>();
                fallbackParams.put("hidebroken", "true");
                String json = Utils.downloadFeedRelative(httpClient, appCtx, "json/stations/topvote/60", forceUpdate, fallbackParams);
                if (json != null) {
                    anySuccess = true;
                    List<DataRadioStation> decoded = DataRadioStation.DecodeJson(json);
                    for (DataRadioStation st : decoded) {
                        if (st.StationUuid != null && !st.StationUuid.isEmpty() && !byUuid.containsKey(st.StationUuid)) {
                            byUuid.put(st.StationUuid, st);
                            candidateModels.add(toDiscovery(st));
                        }
                    }
                }
            }

            final List<DiscoveryRecommender.Recommendation> ranked = DiscoveryRecommender.rank(profile, candidateModels, MAX_RESULTS);
            final List<DataRadioStation> resultStations = new ArrayList<>(ranked.size());
            final Map<String, String> reasons = new HashMap<>();
            for (DiscoveryRecommender.Recommendation rec : ranked) {
                DataRadioStation st = byUuid.get(rec.station.id);
                if (st != null) {
                    resultStations.add(st);
                    reasons.put(st.StationUuid, rec.reason);
                }
            }

            final boolean networkOk = anySuccess;
            mainHandler.post(() -> {
                if (generation != loadGeneration || !isAdded()) {
                    return;
                }
                LocalBroadcastManager.getInstance(appCtx).sendBroadcast(new Intent(ActivityMain.ACTION_HIDE_LOADING));
                if (swipeRefreshLayout != null) {
                    swipeRefreshLayout.setRefreshing(false);
                }

                updateHeaderSummary(profile);
                updateResetHiddenButton(getContext());

                currentStations = resultStations;
                currentReasons = reasons;

                if (adapter != null) {
                    adapter.setRecommendationReasons(currentReasons);
                    adapter.updateList(null, currentStations);
                }

                if (layoutError != null) {
                    if (currentStations.isEmpty()) {
                        textError.setText(networkOk ? R.string.discovery_empty : R.string.error_list_update);
                        layoutError.setVisibility(View.VISIBLE);
                    } else {
                        layoutError.setVisibility(View.GONE);
                    }
                }
            });
        });
    }

    private void updateHeaderSummary(@NonNull TasteProfile profile) {
        if (textDiscoverySummary == null) {
            return;
        }
        if (profile.isColdStart()) {
            textDiscoverySummary.setText(R.string.discovery_subtitle_cold_start);
            return;
        }
        List<TasteProfile.WeightedTerm> top = profile.topTags(4);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < top.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(DiscoveryRecommender.capitalizeTag(top.get(i).term));
        }
        textDiscoverySummary.setText(getString(R.string.discovery_subtitle_personalized, sb.toString()));
    }

    @NonNull
    private static List<DiscoveryStation> toDiscoveryList(@Nullable List<DataRadioStation> stations) {
        if (stations == null || stations.isEmpty()) {
            return Collections.emptyList();
        }
        List<DiscoveryStation> out = new ArrayList<>(stations.size());
        for (DataRadioStation st : stations) {
            if (st != null) {
                out.add(toDiscovery(st));
            }
        }
        return out;
    }

    @NonNull
    private static DiscoveryStation toDiscovery(@NonNull DataRadioStation st) {
        return new DiscoveryStation(
                st.StationUuid,
                st.Name,
                st.TagsAll,
                st.Language,
                st.CountryCode,
                st.Codec,
                st.Bitrate,
                st.Votes,
                st.ClickCount,
                st.ClickTrend,
                st.Working,
                st.HomePageUrl
        );
    }
}
