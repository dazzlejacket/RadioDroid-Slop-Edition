package net.programmierecke.radiodroid2;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.text.format.DateUtils;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AnimationUtils;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProviders;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.paging.PagedList;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.google.android.material.tabs.TabLayout;

import net.programmierecke.radiodroid2.utils.ImageLoader;

import net.programmierecke.radiodroid2.history.TrackHistoryAdapter;
import net.programmierecke.radiodroid2.history.TrackHistoryEntry;
import net.programmierecke.radiodroid2.history.TrackHistoryRepository;
import net.programmierecke.radiodroid2.history.TrackHistoryViewModel;
import net.programmierecke.radiodroid2.lyrics.LyricsSheet;
import net.programmierecke.radiodroid2.players.PlayState;
import net.programmierecke.radiodroid2.recording.Recordable;
import net.programmierecke.radiodroid2.recording.RecordingsAdapter;
import net.programmierecke.radiodroid2.recording.RecordingsManager;
import net.programmierecke.radiodroid2.recording.RecordingProgress;
import net.programmierecke.radiodroid2.recording.RunningRecordingInfo;
import net.programmierecke.radiodroid2.service.PauseReason;
import net.programmierecke.radiodroid2.service.PlayerService;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.StationActions;
import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataCallback;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataSearcher;
import net.programmierecke.radiodroid2.utils.RefreshHandler;
import net.programmierecke.radiodroid2.views.RecyclerAwareNestedScrollView;
import net.programmierecke.radiodroid2.views.TagsView;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Observable;

public class FragmentPlayerFull extends Fragment {
    private final String TAG = "FragmentPlayerFull";

    private final static int PERM_REQ_STORAGE_RECORD = 1001;

    /**
     * Fragment may be a part of another view which could be dragged/scrolled
     * and certain hacks may require the fragment to request them to stop
     * intercepting touch events to not end up confused.
     */
    public interface TouchInterceptListener {
        void requestDisallowInterceptTouchEvent(boolean disallow);
    }

    private TouchInterceptListener touchInterceptListener;

    private BroadcastReceiver updateUIReceiver;

    private boolean initialized = false;

    private final RefreshHandler refreshHandler = new RefreshHandler();
    private final TimedUpdateTask timedUpdateTask = new TimedUpdateTask(this);
    private static final int TIMED_UPDATE_INTERVAL = 1000; // 1 second

    private PlayerTrackMetadataCallback trackMetadataCallback;
    private TrackMetadataCallback.FailureType trackMetadataLastFailureType = null;
    private StreamLiveInfo lastLiveInfoForTrackMetadata = null;

    private RecordingsManager recordingsManager;
    private java.util.Observer recordingsObserver;

    /**
     * Launcher for the runtime permissions that are needed to record a stream.
     */
    private final ActivityResultLauncher<String[]> recordingPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> onRecordingPermissionResult());

    private FavouriteManager favouriteManager;
    private final FavouritesObserver favouritesObserver = new FavouritesObserver();

    private TrackHistoryRepository trackHistoryRepository;
    private TrackHistoryAdapter trackHistoryAdapter;

    private RecordingsAdapter recordingsAdapter;

    private boolean storagePermissionsDenied = false;
    private boolean forceAlbumArtRefresh = false;

    private RecyclerAwareNestedScrollView scrollViewContent;

    private ViewPager pagerArtAndInfo;
    private ArtAndInfoPagerAdapter artAndInfoPagerAdapter;

    private TextView textViewGeneralInfo;
    private TextView textViewGeneralInfoArtist;
    private TextView textViewStreamStatus;
    private TextView textViewTimePlayed;
    private TextView textViewNetworkUsageInfo;
    private TextView textViewTimeCached;

    /**
     * The row that shows the state of the recording that runs.
     *
     * <p>The row lies outside of the area of the player that scrolls, so that
     * the user sees it while the recording runs.</p>
     */
    private View layoutRecordingInfo;
    private ImageView imgRecordingIcon;
    private TextView textViewRecordingSize;
    private TextView textViewRecordingTime;
    private TextView textViewRecordingName;

    private ViewPager pagerHistoryAndRecordings;
    private HistoryAndRecordsPagerAdapter historyAndRecordsPagerAdapter;

    private TrackHistoryViewModel trackHistoryViewModel;

    private ImageButton btnPlay;
    private ImageButton btnPrev;
    private ImageButton btnNext;
    private ImageButton btnRewind;

    // Rewind feature: how far back one tap jumps. Will become configurable (15-120s).
    private static final long REWIND_STEP_MS = 15000;
    private ImageButton btnRecord;
    private ImageButton btnFavourite;
    private ImageButton btnLyrics;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();

        recordingsManager = radioDroidApp.getRecordingsManager();
        recordingsObserver = (observable, o) -> updateRecordings();

        favouriteManager = radioDroidApp.getFavouriteManager();

        trackHistoryAdapter = new TrackHistoryAdapter(requireActivity());
        trackHistoryAdapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            public void onItemRangeInserted(int positionStart, int itemCount) {
                final LinearLayoutManager lm = (LinearLayoutManager) historyAndRecordsPagerAdapter.recyclerViewSongHistory.getLayoutManager();
                if (lm.findFirstVisibleItemPosition() < 2) {
                    historyAndRecordsPagerAdapter.recyclerViewSongHistory.scrollToPosition(0);
                }
            }
        });

        trackHistoryRepository = radioDroidApp.getTrackHistoryRepository();

        updateUIReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                switch (intent.getAction()) {
//                    case PlayerService.PLAYER_SERVICE_TIMER_UPDATE: {
//                        timerUpdate();
//                    }
                    case PlayerService.PLAYER_SERVICE_STATE_CHANGE: {

                    }
                    case PlayerService.PLAYER_SERVICE_META_UPDATE: {
                        fullUpdate();
                    }
                }
            }
        };

        View view = inflater.inflate(R.layout.layout_player_full, container, false);

        // The player is shown in a bottom sheet that can cover the app bar, so
        // the system bars have to be kept off the player itself.
        applySystemBarInsets(view);

        scrollViewContent = view.findViewById(R.id.scrollViewContent);

        pagerArtAndInfo = view.findViewById(R.id.pagerArtAndInfo);
        artAndInfoPagerAdapter = new ArtAndInfoPagerAdapter(requireContext(), pagerArtAndInfo);
        pagerArtAndInfo.setAdapter(artAndInfoPagerAdapter);

        // The tabs of the pager are a TabLayout, so that they can scroll
        // instead of being cut off when they do not fit on the screen.
        bindTabsToPager(view.findViewById(R.id.tabLayoutArtAndInfo), pagerArtAndInfo);

        /* A hack to make horizontal ViewPager play nice with vertical ScrollView
         * Credits to https://stackoverflow.com/a/16224484/1741638
         */
        pagerArtAndInfo.setOnTouchListener(new View.OnTouchListener() {
            private static final int DRAG_THRESHOLD = 30;
            private int downX;
            private int downY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = (int) event.getRawX();
                        downY = (int) event.getRawY();
                        break;
                    case MotionEvent.ACTION_MOVE:
                        int distanceX = Math.abs((int) event.getRawX() - downX);
                        int distanceY = Math.abs((int) event.getRawY() - downY);

                        if (distanceX > distanceY && distanceX > DRAG_THRESHOLD) {
                            pagerArtAndInfo.getParent().requestDisallowInterceptTouchEvent(true);
                            scrollViewContent.getParent().requestDisallowInterceptTouchEvent(false);
                            if (touchInterceptListener != null) {
                                touchInterceptListener.requestDisallowInterceptTouchEvent(true);
                            }
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                        scrollViewContent.getParent().requestDisallowInterceptTouchEvent(false);
                        pagerArtAndInfo.getParent().requestDisallowInterceptTouchEvent(false);
                        if (touchInterceptListener != null) {
                            touchInterceptListener.requestDisallowInterceptTouchEvent(false);
                        }
                        break;
                }
                return false;
            }
        });

        textViewGeneralInfo = view.findViewById(R.id.textViewGeneralInfo);
        textViewGeneralInfoArtist = view.findViewById(R.id.textViewGeneralInfoArtist);
        textViewStreamStatus = view.findViewById(R.id.textViewStreamStatus);
        textViewTimePlayed = view.findViewById(R.id.textViewTimePlayed);
        textViewNetworkUsageInfo = view.findViewById(R.id.textViewNetworkUsageInfo);
        textViewTimeCached = view.findViewById(R.id.textViewTimeCached);

        layoutRecordingInfo = view.findViewById(R.id.layoutRecordingInfo);
        imgRecordingIcon = view.findViewById(R.id.imgRecordingIcon);
        textViewRecordingSize = view.findViewById(R.id.textViewRecordingSize);
        textViewRecordingTime = view.findViewById(R.id.textViewRecordingTime);
        textViewRecordingName = view.findViewById(R.id.textViewRecordingName);

        pagerHistoryAndRecordings = view.findViewById(R.id.pagerHistoryAndRecordings);
        historyAndRecordsPagerAdapter = new HistoryAndRecordsPagerAdapter(requireContext(), pagerHistoryAndRecordings);
        pagerHistoryAndRecordings.setAdapter(historyAndRecordsPagerAdapter);

        bindTabsToPager(view.findViewById(R.id.tabLayoutHistoryAndRecordings), pagerHistoryAndRecordings);

        btnPlay = view.findViewById(R.id.buttonPlay);
        btnPrev = view.findViewById(R.id.buttonPrev);
        btnNext = view.findViewById(R.id.buttonNext);
        btnRewind = view.findViewById(R.id.buttonRewind);
        btnRecord = view.findViewById(R.id.buttonRecord);
        btnFavourite = view.findViewById(R.id.buttonFavorite);
        btnLyrics = view.findViewById(R.id.buttonLyrics);

        historyAndRecordsPagerAdapter.recyclerViewSongHistory.setAdapter(trackHistoryAdapter);

        LinearLayoutManager llmHistory = new LinearLayoutManager(getContext());
        llmHistory.setOrientation(RecyclerView.VERTICAL);
        historyAndRecordsPagerAdapter.recyclerViewSongHistory.setLayoutManager(llmHistory);

        DividerItemDecoration dividerItemDecoration = new DividerItemDecoration(historyAndRecordsPagerAdapter.recyclerViewSongHistory.getContext(), llmHistory.getOrientation());
        historyAndRecordsPagerAdapter.recyclerViewSongHistory.addItemDecoration(dividerItemDecoration);

        trackHistoryViewModel = ViewModelProviders.of(this).get(TrackHistoryViewModel.class);
        trackHistoryViewModel.getAllHistoryPaged().observe(getViewLifecycleOwner(), new Observer<PagedList<TrackHistoryEntry>>() {
            @Override
            public void onChanged(@Nullable PagedList<TrackHistoryEntry> songHistoryEntries) {
                trackHistoryAdapter.submitList(songHistoryEntries);
            }
        });

        recordingsAdapter = new RecordingsAdapter(requireContext());
        recordingsAdapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            public void onItemRangeInserted(int positionStart, int itemCount) {
                final LinearLayoutManager lm = (LinearLayoutManager) historyAndRecordsPagerAdapter.recyclerViewRecordings.getLayoutManager();
                if (lm.findFirstVisibleItemPosition() < 2) {
                    historyAndRecordsPagerAdapter.recyclerViewRecordings.scrollToPosition(0);
                }
            }
        });

        historyAndRecordsPagerAdapter.recyclerViewRecordings.setAdapter(recordingsAdapter);

        LinearLayoutManager llmRecordings = new LinearLayoutManager(getContext());
        llmRecordings.setOrientation(RecyclerView.VERTICAL);
        historyAndRecordsPagerAdapter.recyclerViewRecordings.setLayoutManager(llmRecordings);

        historyAndRecordsPagerAdapter.recyclerViewRecordings.addItemDecoration(dividerItemDecoration);

        return view;
    }

    /**
     * Binds a tab layout to a pager.
     *
     * <p>The tabs of the player are a Material TabLayout, so that they scroll
     * instead of being cut off when they do not fit on the screen. The
     * TabLayoutMediator of the Material library only works with the ViewPager2,
     * and this player uses the older ViewPager, so the two are connected by
     * hand. The titles of the tabs are the titles of the pages.</p>
     *
     * @param tabLayout the tabs
     * @param viewPager the pager with the pages
     */
    private void bindTabsToPager(@NonNull TabLayout tabLayout, @NonNull ViewPager viewPager) {
        final PagerAdapter adapter = viewPager.getAdapter();
        if (adapter == null) {
            return;
        }

        for (int position = 0; position < adapter.getCount(); position++) {
            TabLayout.Tab tab = tabLayout.newTab();
            tab.setText(adapter.getPageTitle(position));
            tabLayout.addTab(tab);
        }

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                final int position = tab.getPosition();
                if (viewPager.getCurrentItem() != position) {
                    viewPager.setCurrentItem(position, true);
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        viewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                final TabLayout.Tab tab = tabLayout.getTabAt(position);
                if (tab != null && !tab.isSelected()) {
                    tab.select();
                }
            }
        });

        // The pager can already show a page when the tabs are added.
        final TabLayout.Tab currentTab = tabLayout.getTabAt(viewPager.getCurrentItem());
        if (currentTab != null) {
            currentTab.select();
        }
    }

    /**
     * Keeps the player clear of the system bars.
     *
     * <p>The player is shown in a bottom sheet that can cover the app bar, so
     * the insets of the window have to be applied to the player itself and not
     * to the window of the activity. The insets are not consumed, so the rest
     * of the app keeps its own handling of them.</p>
     *
     * <p>Only the part of a system bar that really overlaps the player is
     * added as padding. The player moves when the bottom sheet is opened and
     * closed, so the padding is recalculated after every layout.</p>
     *
     * @param view the root view of the player
     */
    static void applySystemBarInsets(@NonNull final View view) {
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            updateSystemBarPadding(v);
            return windowInsets;
        });
        view.addOnLayoutChangeListener((v, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updateSystemBarPadding(v));
        ViewCompat.requestApplyInsets(view);
    }

    /**
     * Adds the part of the system bars that overlaps the given view to the
     * padding of the view, so that the content of the player is never hidden
     * behind the status bar or behind the navigation bar.
     *
     * @param view the view that has to stay clear of the system bars
     */
    private static void updateSystemBarPadding(@NonNull View view) {
        final WindowInsetsCompat windowInsets = ViewCompat.getRootWindowInsets(view);
        if (windowInsets == null) {
            return;
        }

        final Insets systemBars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());

        final int[] location = new int[2];
        view.getLocationInWindow(location);
        final int viewTop = location[1];
        final int viewBottom = viewTop + view.getHeight();
        final int windowHeight = view.getRootView().getHeight();

        int paddingTop = 0;
        int paddingBottom = 0;
        if (viewTop < windowHeight && viewBottom > 0) {
            // Only the part of the view that is on the screen is padded.
            final int visibleTop = Math.max(viewTop, 0);
            final int visibleBottom = Math.min(viewBottom, windowHeight);
            paddingTop = Math.max(0, systemBars.top - visibleTop);
            paddingBottom = Math.max(0, visibleBottom - (windowHeight - systemBars.bottom));
        }

        if (view.getPaddingTop() != paddingTop || view.getPaddingBottom() != paddingBottom) {
            view.setPadding(view.getPaddingLeft(), paddingTop, view.getPaddingRight(), paddingBottom);
        }
    }

    public void init() {
        if (!initialized) {
            fullUpdate();
        }
    }

    /**
     * Public method to refresh the view when it becomes visible
     * Call this when the expanded player view is shown
     */
    public void refreshOnVisible() {
        if (isVisible() && initialized) {
            // Force refresh of all content
            lastLiveInfoForTrackMetadata = null;
            trackMetadataLastFailureType = null;
            forceAlbumArtRefresh = true;
            
            // Clear current album art to show loading state
            if (artAndInfoPagerAdapter != null && artAndInfoPagerAdapter.imageViewArt != null) {
                artAndInfoPagerAdapter.imageViewArt.setImageDrawable(null);
            }
            
            fullUpdate();
        }
    }

    @Override
    public void onActivityCreated(@Nullable Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        btnPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (PlayerServiceUtil.isPlaying()) {
                    if (PlayerServiceUtil.isRecording()) {
                        PlayerServiceUtil.stopRecording();
                        updateRunningRecording();
                    }

                    PlayerServiceUtil.pause(PauseReason.USER);
                } else {
                    playLastFromHistory();
                }

                // Update button state immediately and again after delay to catch service state change
                updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording());
                new Handler().postDelayed(() -> {
                    updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording());
                    // Also update all station info and album art in case station changed
                    fullUpdate();
                }, 100);
            }
        });

        btnPrev.setOnClickListener(view -> {
            PlayerServiceUtil.skipToPrevious();
            // Force UI update after station change
            new Handler().postDelayed(this::fullUpdate, 100);
        });
        btnNext.setOnClickListener(view -> {
            PlayerServiceUtil.skipToNext();
            // Force UI update after station change
            new Handler().postDelayed(this::fullUpdate, 100);
        });
        // Rewind / back-to-live toggle: at the live edge, tap rewinds -15s (and the button
        // becomes "selected"/inverted); when rewound, tap jumps back to live.
        btnRewind.setOnClickListener(view -> {
            if (PlayerServiceUtil.isBehindLive()) {
                PlayerServiceUtil.seekToLive();
            } else {
                PlayerServiceUtil.seekBackward(REWIND_STEP_MS);
            }
            // Reflect the new rewound/live state promptly.
            new Handler().postDelayed(() ->
                    updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording()), 200);
        });

        btnRecord.setOnClickListener(view -> {
            if (PlayerServiceUtil.isPlaying()) {
                if (PlayerServiceUtil.isRecording()) {
                    PlayerServiceUtil.stopRecording();
                } else {
                    if (recordingsManager.hasRecordingPermission()) {
                        PlayerServiceUtil.startRecording();
                    } else {
                        recordingPermissionLauncher.launch(recordingsManager.getRequiredPermissions());
                    }
                }

                // Update UI immediately and schedule another update after brief delay
                updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording());
                updateRunningRecording();
                
                // Schedule another update after 500ms to catch async state changes
                new Handler().postDelayed(() -> {
                    updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording());
                    updateRunningRecording();
                }, 500);

                pagerHistoryAndRecordings.setCurrentItem(1, true);
            }
        });

        btnFavourite.setOnClickListener(v -> {
            DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());

            if (station == null) {
                return;
            }

            if (favouriteManager.has(station.StationUuid)) {
                StationActions.removeFromFavourites(requireContext(), null, station);
            } else {
                StationActions.markAsFavourite(requireContext(), station);
            }
        });

        btnLyrics.setOnClickListener(v -> showLyricsSheet());
    }

    /**
     * Shows the lyrics of the track that is playing.
     */
    private void showLyricsSheet() {
        final StreamLiveInfo liveInfo = PlayerServiceUtil.getMetadataLive();

        if (liveInfo == null) {
            return;
        }

        final String track = liveInfo.getTrack();
        if (TextUtils.isEmpty(track)) {
            return;
        }

        LyricsSheet lyricsSheet = LyricsSheet.newInstance(liveInfo.getArtist(), track, null);
        lyricsSheet.show(getParentFragmentManager(), LyricsSheet.FRAGMENT_TAG);
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);

        if (hidden) {
            stopUpdating();
        } else {
            startUpdating();
            new Handler().postDelayed(this::fullUpdate, 100);
        }

        if (touchInterceptListener != null) {
            touchInterceptListener.requestDisallowInterceptTouchEvent(false);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        // Ensure we update when fragment starts
        if (isVisible() && initialized) {
            refreshOnVisible();
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        startUpdating();
        new Handler().postDelayed(this::fullUpdate, 100);
    }

    @Override
    public void onPause() {
        super.onPause();
        stopUpdating();
    }

    public void setTouchInterceptListener(TouchInterceptListener touchInterceptListener) {
        this.touchInterceptListener = touchInterceptListener;
    }

    private void startUpdating() {
        if (!isVisible()) {
            return;
        }

        // Force album art refresh when view becomes visible
        lastLiveInfoForTrackMetadata = null;
        trackMetadataLastFailureType = null;
        forceAlbumArtRefresh = true;
        
        // Clear the current album art to force reload
        if (artAndInfoPagerAdapter != null && artAndInfoPagerAdapter.imageViewArt != null) {
            artAndInfoPagerAdapter.imageViewArt.setImageDrawable(null);
        }

        fullUpdate();

        refreshHandler.executePeriodically(timedUpdateTask, TIMED_UPDATE_INTERVAL);

        IntentFilter filter = new IntentFilter();

        filter.addAction(PlayerService.PLAYER_SERVICE_TIMER_UPDATE);
        filter.addAction(PlayerService.PLAYER_SERVICE_STATE_CHANGE);
        filter.addAction(PlayerService.PLAYER_SERVICE_META_UPDATE);

        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(updateUIReceiver, filter);

        recordingsManager.getSavedRecordingsObservable().addObserver(recordingsObserver);

        favouriteManager.addObserver(favouritesObserver);
    }

    private void stopUpdating() {
        if (getView() == null) {
            return;
        }

        refreshHandler.cancel();

        if (trackMetadataCallback != null) {
            trackMetadataCallback.cancel();
        }

        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(updateUIReceiver);

        recordingsManager.getSavedRecordingsObservable().deleteObserver(recordingsObserver);

        favouriteManager.deleteObserver(favouritesObserver);
    }

    public void resetScroll() {
        scrollViewContent.scrollTo(0, 0);
        historyAndRecordsPagerAdapter.recyclerViewSongHistory.scrollToPosition(0);
        historyAndRecordsPagerAdapter.recyclerViewRecordings.scrollToPosition(0);
    }

    public boolean isScrolled() {
        return scrollViewContent.getScrollY() > 0;
    }

    private void playLastFromHistory() {
        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        DataRadioStation station = PlayerServiceUtil.getCurrentStation();

        if (station == null) {
            HistoryManager historyManager = radioDroidApp.getHistoryManager();
            station = historyManager.getFirst();
        }

        if (station != null) {
            Utils.showPlaySelection(radioDroidApp, station, getActivity().getSupportFragmentManager());
        }
    }

    /**
     * The place the name of the song came from.
     *
     * <p>Only the xmplaylist service is named, because the streams of the
     * channels do not report the track that they play. Every other
     * source is the station itself, and that needs no explanation.</p>
     *
     * <p>The service says what it was told, and the audio of the stream is
     * not always in step with it. The app says how fresh the name is, so
     * that a name of a song that is over is not shown as the song that plays
     * now.</p>
     */
    @NonNull
    private String metadataSourceText(@Nullable StreamLiveInfo liveInfo) {
        if (liveInfo == null) {
            return "";
        }
        if (liveInfo.hasHint()) {
            // A track that was found, but that may not say that a song plays
            // now: a source outside of the station, or a list that is older
            // than the song that plays now. The hint is shown apart from the
            // song that plays now.
            String name = liveInfo.getHintArtist().isEmpty()
                    ? liveInfo.getHintTitle()
                    : liveInfo.getHintArtist() + " - " + liveInfo.getHintTitle();
            if ("third-party".equals(liveInfo.getHintReason())) {
                return getString(R.string.metadata_discovery_hint, name);
            }
            return getString(R.string.metadata_discovery_outdated, name);
        }
        MetadataSource source = liveInfo.getSource();
        if (source == MetadataSource.SRM) return getString(R.string.srm_confirmed);
        if (source == MetadataSource.CUSTOM_URL) return getString(R.string.station_metadata_custom_source);
        if (source == MetadataSource.DISCOVERY) {
            return getString(liveInfo.getFreshness() == TrackFreshness.VERIFIED
                    ? R.string.metadata_discovery_verified
                    : liveInfo.getFreshness() == TrackFreshness.UNKNOWN
                    ? R.string.metadata_discovery_unknown : R.string.metadata_discovery_recent);
        }
        if (source == MetadataSource.STELLARTUNER) {
            return metadataText(liveInfo.getFreshness(),
                    R.string.player_info_stellartuner_source,
                    R.string.player_info_stellartuner_recent,
                    R.string.player_info_stellartuner_stale);
        }
        if (source != MetadataSource.XMPLAYLIST) {
            return "";
        }
        return metadataText(liveInfo.getFreshness(),
                R.string.player_info_xmplaylist_source,
                R.string.player_info_xmplaylist_recent,
                R.string.player_info_xmplaylist_stale);
    }

    /**
     * The text that says where the name of the track came from and how fresh
     * it is.
     *
     * @param freshness how fresh the name of the track is.
     * @param sourceText the text for a name of unknown age.
     * @param recentText the text for a name of a song that plays now.
     * @param staleText the text for the last known song.
     * @return the text for the screen.
     */
    @NonNull
    private String metadataText(@NonNull TrackFreshness freshness, int sourceText,
                                int recentText, int staleText) {
        switch (freshness) {
            case RECENT:
                return getString(recentText);
            case STALE:
                return getString(staleText);
            default:
                return getString(sourceText);
        }
    }

    /**
     * Shows the state of the stream.
     *
     * <p>The user has to see that the app is opening the stream and that the
     * stream does not play yet. Without that line a silent screen looks
     * broken, and the user does not know whether to wait or to try
     * something else.</p>
     */
    private void updateStreamStatus() {
        if (textViewStreamStatus == null) {
            return;
        }

        final String text;
        switch (PlayerServiceUtil.getPlayerState()) {
            case Playing:
                text = getString(R.string.player_status_playing);
                break;
            case PrePlaying:
                text = getString(R.string.player_status_buffering);
                break;
            case Paused:
                text = getString(R.string.player_status_paused);
                break;
            default:
                text = "";
                break;
        }

        if (TextUtils.isEmpty(text)) {
            textViewStreamStatus.setVisibility(View.GONE);
        } else {
            textViewStreamStatus.setText(text);
            textViewStreamStatus.setVisibility(View.VISIBLE);
        }
    }

    private void fullUpdate() {
        if (!isAdded() || getContext() == null) {
            return;
        }
        DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());

        if (station != null) {
            final ShoutcastInfo shoutcastInfo = PlayerServiceUtil.getShoutcastInfo();
            // TODO: add some of shoutcast info

            final StreamLiveInfo liveInfo = PlayerServiceUtil.getMetadataLive();
            // The title that the station sent is not shown. It can hold the
            // name of the station and the artist of the song in one text. The
            // normalised title and the normalised artist are shown instead.
            String songTitle = liveInfo.getTrack();
            String songArtist = liveInfo.getArtist();

            if (!TextUtils.isEmpty(songTitle)) {
                textViewGeneralInfo.setText(songTitle);
            } else if (!TextUtils.isEmpty(songArtist)) {
                textViewGeneralInfo.setText(songArtist);
            } else {
                // Nothing is known about the song, so the station is the
                // strongest line of the player.
                textViewGeneralInfo.setText(station.Name);
            }

            // The artist has its own line, so that the user sees what plays
            // and who plays it.
            if (!TextUtils.isEmpty(songTitle) && !TextUtils.isEmpty(songArtist)) {
                textViewGeneralInfoArtist.setText(songArtist);
                textViewGeneralInfoArtist.setVisibility(View.VISIBLE);
            } else {
                textViewGeneralInfoArtist.setText("");
                textViewGeneralInfoArtist.setVisibility(View.GONE);
            }

            Drawable flag = CountryFlagsLoader.getInstance().getFlag(requireContext(), station.CountryCode);
            if (flag != null) {
                float k = flag.getMinimumWidth() / (float) flag.getMinimumHeight();
                float viewHeight = artAndInfoPagerAdapter.textViewStationDescription.getTextSize();
                flag.setBounds(0, 0, (int) (k * viewHeight), (int) viewHeight);
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                artAndInfoPagerAdapter.textViewStationDescription.setCompoundDrawablesRelative(flag, null, null, null);
            } else {
                artAndInfoPagerAdapter.textViewStationDescription.setCompoundDrawables(flag, null, null, null);
            }

            // TODO: add votes/clicks/trend

            artAndInfoPagerAdapter.textViewStationDescription.setText(station.getLongDetails(requireContext()));

            // The place the name of the song came from is shown, so that the
            // user knows that it was looked up and not sent by the station.
            String metadataSource = metadataSourceText(liveInfo);
            artAndInfoPagerAdapter.textViewMetadataSource.setText(metadataSource);
            artAndInfoPagerAdapter.textViewMetadataSource.setVisibility(
                    metadataSource.isEmpty() ? View.GONE : View.VISIBLE);

            String[] tags = station.TagsAll == null ? new String[0] : station.TagsAll.split(",");
            artAndInfoPagerAdapter.viewTags.setTags(Arrays.asList(tags));
            //artAndInfoPagerAdapter.viewTags.setTagSelectionCallback(tagSelectionCallback);
        }

        updateAlbumArt();
        updateRecordings();
        updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording());
        updateFavouriteButton();
        updateLyricsButton();
        updateStreamStatus();

        timedUpdateTask.run();

        initialized = true;
    }

    private void updatePlaybackButtons(boolean playing, boolean recording) {
        updatePlayButton(playing);
        updateRecordButton(playing, recording);
        updateRewindButton(playing);
    }

    // Rewind feature: phone-only single toggle button. Visible whenever there is buffered
    // audio; shows -15s normally and an inverted "selected" look when rewound (tap = live).
    private void updateRewindButton(boolean playing) {
        boolean feature = playing
                && !Utils.isRunningOnTV(requireContext())
                && PlayerServiceUtil.canSeekBackward();
        btnRewind.setVisibility(feature ? View.VISIBLE : View.GONE);
        if (feature) {
            boolean behindLive = PlayerServiceUtil.isBehindLive();
            btnRewind.setSelected(behindLive);
            btnRewind.setContentDescription(getString(behindLive
                    ? R.string.description_btn_go_live : R.string.description_btn_rewind));
        } else {
            btnRewind.setSelected(false);
        }
    }

    private void updatePlayButton(boolean playing) {
        if (playing) {
            btnPlay.setImageResource(R.drawable.ic_pause_circle);
            btnPlay.setContentDescription(getResources().getString(R.string.detail_pause));
        } else {
            btnPlay.setImageResource(R.drawable.ic_play_circle);
            btnPlay.setContentDescription(getResources().getString(R.string.detail_play));
        }
    }

    private void updateRecordButton(boolean playing, boolean recording) {
        btnRecord.setEnabled(playing);

        if (recording) {
            btnRecord.setImageResource(R.drawable.ic_stop_recording);
            btnRecord.setContentDescription(getResources().getString(R.string.detail_stop));
        } else {
            btnRecord.setImageResource(R.drawable.ic_start_recording);

            if (!storagePermissionsDenied) {
                btnRecord.setContentDescription(getResources().getString(R.string.image_button_record));
            } else {
                btnRecord.setContentDescription(getResources().getString(R.string.image_button_record_request_permission));
            }
        }
    }

    private void updateRecordings() {
        recordingsAdapter.setRecordings(recordingsManager.getSavedRecordings());
        updateRunningRecording();
    }

    private void updateRunningRecording() {
        final RunningRecordingInfo recordingInfo = getRunningRecordingInfo();

        if (recordingInfo != null) {
            layoutRecordingInfo.setVisibility(View.VISIBLE);
            imgRecordingIcon.startAnimation(AnimationUtils.loadAnimation(getContext(), R.anim.blink_recording));
            textViewRecordingSize.setText(Utils.getReadableBytes(recordingInfo.getBytesWritten()));
            textViewRecordingTime.setText(RecordingProgress.formatDuration(recordingInfo.getElapsedMillis()));
            textViewRecordingName.setText(recordingInfo.getFileName());
        } else {
            layoutRecordingInfo.setVisibility(View.GONE);
            imgRecordingIcon.clearAnimation();
        }
    }

    /**
     * The recording that runs at the moment.
     *
     * <p>The player says that a recording runs a moment before the manager of
     * the recordings knows of it, so the row is empty for that moment and
     * nothing is shown.</p>
     *
     * @return the recording, null when no recording runs.
     */
    @Nullable
    private RunningRecordingInfo getRunningRecordingInfo() {
        if (!PlayerServiceUtil.isRecording()) {
            return null;
        }

        final Map<Recordable, RunningRecordingInfo> runningRecordings =
                recordingsManager.getRunningRecordings();

        if (runningRecordings.isEmpty()) {
            return null;
        }

        return runningRecordings.values().iterator().next();
    }

    private void updateAlbumArt() {
        DataRadioStation station = PlayerServiceUtil.getCurrentStation();
        if (station == null) {
            return;
        }

        final StreamLiveInfo liveInfo = PlayerServiceUtil.getMetadataLive();

        if (lastLiveInfoForTrackMetadata != null &&
                TextUtils.equals(lastLiveInfoForTrackMetadata.getArtist(), liveInfo.getArtist()) &&
                TextUtils.equals(lastLiveInfoForTrackMetadata.getTrack(), liveInfo.getTrack()) &&
                !TrackMetadataCallback.FailureType.RECOVERABLE.equals(trackMetadataLastFailureType)) {
            return;
        }

        final RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        SharedPreferences sharedPref = AppPreferences.of(radioDroidApp);
        String LastFMApiKey = sharedPref.getString("last_fm_api_key", "");

        if (TextUtils.isEmpty(liveInfo.getArtist()) || TextUtils.isEmpty(liveInfo.getTrack()) ||
                LastFMApiKey.isEmpty()) {
            if (station.hasIcon()) {
                // Use fresh loading if forced refresh is needed
                if (forceAlbumArtRefresh) {
                    ImageLoader.loadImageFresh(requireContext(), station.IconUrl, artAndInfoPagerAdapter.imageViewArt);
                    forceAlbumArtRefresh = false;
                } else {
                    ImageLoader.loadImage(requireContext(), station.IconUrl, artAndInfoPagerAdapter.imageViewArt);
                }
            } else {
                artAndInfoPagerAdapter.imageViewArt.setImageResource(R.drawable.ic_launcher);
            }
            return;
        }

        trackMetadataLastFailureType = null;
        lastLiveInfoForTrackMetadata = liveInfo;

        if (trackMetadataCallback != null) {
            trackMetadataCallback.cancel();
        }

        TrackMetadataSearcher trackMetadataSearcher = radioDroidApp.getTrackMetadataSearcher();

        final WeakReference<FragmentPlayerFull> fragmentWeakReference = new WeakReference<>(this);
        trackHistoryRepository.getLastInsertedHistoryItem((trackHistoryEntry, dao) -> {
            if (trackHistoryEntry == null) {
                AppLog.e(TAG, "trackHistoryEntry is null in updateAlbumArt which should not happen.");
                return;
            }

            if (!TextUtils.isEmpty(trackHistoryEntry.artUrl)) {
                return;
            }

            FragmentPlayerFull fragment = fragmentWeakReference.get();
            if (fragment != null) {
                fragment.requireActivity().runOnUiThread(() -> {
                    if (fragment.isResumed()) {
                        fragment.trackMetadataCallback = new PlayerTrackMetadataCallback(fragmentWeakReference, trackHistoryEntry);
                        trackMetadataSearcher.fetchTrackMetadata(LastFMApiKey, liveInfo.getArtist(), liveInfo.getTrack(), fragment.trackMetadataCallback);
                    }
                });
            }
        });
    }

    private void updateFavouriteButton() {
        DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());

        if (station != null && favouriteManager.has(station.StationUuid)) {
            btnFavourite.setImageResource(R.drawable.ic_star_24dp);
            btnFavourite.setContentDescription(requireContext().getApplicationContext().getString(R.string.detail_unstar));
        } else {
            btnFavourite.setImageResource(R.drawable.ic_star_border_24dp);
            btnFavourite.setContentDescription(requireContext().getApplicationContext().getString(R.string.detail_star));
        }
    }

    /**
     * The lyrics can only be looked up when the station reported a track
     * title, so the button is only shown then.
     */
    private void updateLyricsButton() {
        if (btnLyrics == null) {
            return;
        }

        final StreamLiveInfo liveInfo = PlayerServiceUtil.getMetadataLive();
        final boolean hasTrack = liveInfo != null && !TextUtils.isEmpty(liveInfo.getTrack());

        btnLyrics.setVisibility(hasTrack ? View.VISIBLE : View.GONE);
        btnLyrics.setEnabled(hasTrack);
    }

    private class FavouritesObserver implements java.util.Observer {

        @Override
        public void update(Observable o, Object arg) {
            updateFavouriteButton();
        }
    }

    private static class PlayerTrackMetadataCallback implements TrackMetadataCallback {
        private boolean canceled = false;
        private final WeakReference<FragmentPlayerFull> fragmentWeakReference;
        private final TrackHistoryEntry trackHistoryEntry;

        private PlayerTrackMetadataCallback(@NonNull WeakReference<FragmentPlayerFull> fragmentWeakReference, TrackHistoryEntry trackHistoryEntry) {
            this.fragmentWeakReference = fragmentWeakReference;
            this.trackHistoryEntry = trackHistoryEntry;
        }

        public void cancel() {
            canceled = true;
        }

        @Override
        public void onFailure(@NonNull FailureType failureType) {
            FragmentPlayerFull fragment = fragmentWeakReference.get();
            if (fragment != null) {
                fragment.requireActivity().runOnUiThread(() -> {
                    if (canceled) {
                        return;
                    }

                    fragment.trackMetadataLastFailureType = failureType;

                    DataRadioStation station = Utils.getCurrentOrLastStation(fragment.requireContext());

                    if (station != null && station.hasIcon()) {
                        // Use fresh loading if forced refresh is needed
                        if (fragment.forceAlbumArtRefresh) {
                            ImageLoader.loadImageFresh(fragment.requireContext(), station.IconUrl, fragment.artAndInfoPagerAdapter.imageViewArt);
                            fragment.forceAlbumArtRefresh = false;
                        } else {
                            ImageLoader.loadImage(fragment.requireContext(), station.IconUrl, fragment.artAndInfoPagerAdapter.imageViewArt);
                        }
                    } else {
                        fragment.artAndInfoPagerAdapter.imageViewArt.setImageResource(R.drawable.ic_launcher);
                    }

                    fragment.trackMetadataCallback = null;
                });
            }
        }

        @Override
        public void onSuccess(@NonNull final TrackMetadata trackMetadata) {
            FragmentPlayerFull fragment = fragmentWeakReference.get();
            if (fragment != null) {
                fragment.requireActivity().runOnUiThread(() -> {
                    if (canceled) {
                        return;
                    }

                    final List<TrackMetadata.AlbumArt> albumArts = trackMetadata.getAlbumArts();
                    if (!albumArts.isEmpty()) {
                        final String albumArtUrl = albumArts.get(0).url;

                        if (!TextUtils.isEmpty(albumArtUrl)) {
                            // Use fresh loading if forced refresh is needed
                            if (fragment.forceAlbumArtRefresh) {
                                ImageLoader.loadImageFresh(fragment.requireContext(), albumArtUrl, fragment.artAndInfoPagerAdapter.imageViewArt);
                                fragment.forceAlbumArtRefresh = false;
                            } else {
                                ImageLoader.loadImage(fragment.requireContext(), albumArtUrl, fragment.artAndInfoPagerAdapter.imageViewArt);
                            }

                            if (!albumArtUrl.equals(trackHistoryEntry.stationIconUrl)) {
                                fragment.trackHistoryRepository.setTrackArtUrl(trackHistoryEntry.uid, albumArtUrl);
                            }

                            fragment.trackMetadataCallback = null;

                            return;
                        }
                    }

                    onFailure(FailureType.UNRECOVERABLE);
                });
            }
        }
    }

    private class ArtAndInfoPagerAdapter extends PagerAdapter {
        private final ViewGroup layoutAlbumArt;
        private final ViewGroup layoutStationInfo;

        private final String[] titles;

        ImageView imageViewArt;
        TextView textViewStationDescription;
        TextView textViewMetadataSource;
        TagsView viewTags;

        ArtAndInfoPagerAdapter(@NonNull Context context, @NonNull ViewGroup parent) {
            LayoutInflater inflater = LayoutInflater.from(context);

            layoutAlbumArt = (ViewGroup) inflater.inflate(R.layout.page_player_album_art, parent, false);
            layoutStationInfo = (ViewGroup) inflater.inflate(R.layout.page_player_station_info, parent, false);

            titles = new String[]{getResources().getString(R.string.tab_player_art), getResources().getString(R.string.tab_player_info)};

            imageViewArt = layoutAlbumArt.findViewById(R.id.imageViewArt);

            textViewStationDescription = layoutStationInfo.findViewById(R.id.textViewStationDescription);
            textViewMetadataSource = layoutStationInfo.findViewById(R.id.textViewMetadataSource);
            viewTags = layoutStationInfo.findViewById(R.id.viewTags);
        }

        @NonNull
        @Override
        public Object instantiateItem(@NonNull ViewGroup collection, int position) {
            if (position == 0) {
                collection.addView(layoutAlbumArt);
                return layoutAlbumArt;
            } else {
                collection.addView(layoutStationInfo);
                return layoutStationInfo;
            }
        }

        @Override
        public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object view) {
            container.removeView((View) view);
        }

        @Override
        public int getCount() {
            return 2;
        }

        @Override
        public boolean isViewFromObject(@NonNull View view, @NonNull Object object) {
            return view == object;
        }

        @Nullable
        @Override
        public CharSequence getPageTitle(int position) {
            return titles[position];
        }
    }

    private class HistoryAndRecordsPagerAdapter extends PagerAdapter {
        private final ViewGroup layoutSongHistory;
        private final ViewGroup layoutRecordings;

        private final String[] titles;

        RecyclerView recyclerViewSongHistory;
        RecyclerView recyclerViewRecordings;

        HistoryAndRecordsPagerAdapter(@NonNull Context context, @NonNull ViewGroup parent) {
            LayoutInflater inflater = LayoutInflater.from(context);

            layoutSongHistory = (ViewGroup) inflater.inflate(R.layout.page_player_history, parent, false);
            layoutRecordings = (ViewGroup) inflater.inflate(R.layout.page_player_recordings, parent, false);

            titles = new String[]{getResources().getString(R.string.tab_player_history), getResources().getString(R.string.tab_player_recordings)};

            recyclerViewSongHistory = layoutSongHistory.findViewById(R.id.recyclerViewSongHistory);
            recyclerViewRecordings = layoutRecordings.findViewById(R.id.recyclerViewRecordings);
        }

        @NonNull
        @Override
        public Object instantiateItem(@NonNull ViewGroup collection, int position) {
            if (position == 0) {
                collection.addView(layoutSongHistory);
                return layoutSongHistory;
            } else {
                collection.addView(layoutRecordings);
                return layoutRecordings;
            }
        }

        @Override
        public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object view) {
            container.removeView((View) view);
        }

        @Override
        public int getCount() {
            return 2;
        }

        @Override
        public boolean isViewFromObject(@NonNull View view, @NonNull Object object) {
            return view == object;
        }

        @Nullable
        @Override
        public CharSequence getPageTitle(int position) {
            return titles[position];
        }
    }

    private static class TimedUpdateTask extends RefreshHandler.ObjectBoundRunnable<FragmentPlayerFull> {
        TimedUpdateTask(FragmentPlayerFull obj) {
            super(obj);
        }

        @Override
        protected void run(FragmentPlayerFull fragmentPlayerFull) {
            final ShoutcastInfo shoutcastInfo = PlayerServiceUtil.getShoutcastInfo();

            if (PlayerServiceUtil.isPlaying()) {
                String networkUsageInfo = Utils.getReadableBytes(PlayerServiceUtil.getTransferredBytes());
                if (shoutcastInfo != null && shoutcastInfo.bitrate > 0) {
                    networkUsageInfo += " (" + shoutcastInfo.bitrate + " kbps)";
                }

                fragmentPlayerFull.textViewNetworkUsageInfo.setText(networkUsageInfo);

                final long now = System.currentTimeMillis();
                final long startTime = PlayerServiceUtil.getLastPlayStartTime();
                long deltaSeconds = startTime > 0 ? ((now - startTime) / 1000) : 0;
                deltaSeconds = Math.max(deltaSeconds, 0);
                fragmentPlayerFull.textViewTimePlayed.setText(DateUtils.formatElapsedTime(deltaSeconds));

                fragmentPlayerFull.textViewTimeCached.setText(DateUtils.formatElapsedTime(PlayerServiceUtil.getBufferedSeconds()));

                fragmentPlayerFull.updateRunningRecording();
            }
            
            // Update play/pause button state to ensure it stays in sync
            fragmentPlayerFull.updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording());

            // The state of the stream can change while the player is open, so
            // the line that shows it is refreshed with the rest.
            fragmentPlayerFull.updateStreamStatus();
        }
    }

    /**
     * Handles the result of the runtime permission request for the recording.
     */
    private void onRecordingPermissionResult() {
        if (recordingsManager.hasRecordingPermission()) {
            storagePermissionsDenied = false;
            PlayerServiceUtil.startRecording();
        } else {
            storagePermissionsDenied = true;
            Toast toast = Toast.makeText(getActivity(), getResources().getString(R.string.error_record_needs_write), Toast.LENGTH_SHORT);
            toast.show();
        }

        updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording());
        updateRecordings();
    }
}
