package net.programmierecke.radiodroid2;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import net.programmierecke.radiodroid2.utils.ImageLoader;

import android.app.Activity;
import android.app.Application;
import android.content.*;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.*;
import android.widget.*;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import net.programmierecke.radiodroid2.history.TrackHistoryRepository;
import net.programmierecke.radiodroid2.players.mpd.MPDClient;
import net.programmierecke.radiodroid2.service.PauseReason;
import net.programmierecke.radiodroid2.service.PlayerService;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.StationActions;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.utils.PlayerSheetInsets;

public class FragmentPlayerSmall extends Fragment {
    private TrackHistoryRepository trackHistoryRepository;

    public enum Role {
        HEADER,
        PLAYER
    }

    public interface Callback {
        void onToggle();
    }

    /**
     * Reports the height that the row of the mini player needs.
     *
     * <p>The row grows with the font of the system, and the bottom sheet shows
     * the row only as far as the peek height of the sheet reaches. The
     * activity owns the sheet, so the row hands its height over to it.</p>
     */
    public interface HeightListener {
        void onMiniPlayerHeightChanged(int heightPx);
    }

    private MPDClient mpdClient;

    private BroadcastReceiver updateUIReceiver;

    private Callback callback;

    private HeightListener heightListener;

    private Role role = Role.PLAYER;

    /**
     * The height of the row, in pixels. It is the height that the row needs,
     * not the height that the sheet shows: the sheet is only as high as the
     * part of the row that is visible.
     */
    private int rowHeightPx = 0;

    private TextView textViewStationName;
    private TextView textViewLiveInfo;

    private TextView textViewLiveInfoBig;

    private ImageView imageViewIcon;

    private ImageButton buttonPlay;
    private ImageButton buttonMore;
    private ImageButton buttonRewind;

    private static final long REWIND_STEP_MS = 15000;

    private boolean firstPlayAttempted = false;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        // Inflate the layout for this fragment
        View view = inflater.inflate(R.layout.layout_player_small, container, false);

        // The mini player becomes the header of the full player, so it can end
        // up at the top of the screen. The system bars are kept off it - but
        // only when it really is the header. See applyMiniPlayerInsets().
        applyMiniPlayerInsets(view);

        // The row grows with the font of the system. The sheet has to know how
        // high the row is, otherwise the row is cut off at the bottom.
        view.addOnLayoutChangeListener((v, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> reportRowHeight());

        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        mpdClient = radioDroidApp.getMpdClient();

        trackHistoryRepository = radioDroidApp.getTrackHistoryRepository();

        updateUIReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                switch (intent.getAction()) {
//                    case PlayerService.PLAYER_SERVICE_TIMER_UPDATE: {
//                        timerUpdate();
//                    }
                    case PlayerService.PLAYER_SERVICE_STATE_CHANGE: {
                        fullUpdate();
                    }
                    case PlayerService.PLAYER_SERVICE_META_UPDATE: {
                        fullUpdate();
                    }
                    case PlayerService.PLAYER_SERVICE_BOUND: {
                        tryPlayAtStart();
                    }
                }
            }
        };

        textViewStationName = view.findViewById(R.id.textViewStationName);
        textViewLiveInfo = view.findViewById(R.id.textViewLiveInfo);
        textViewLiveInfoBig = view.findViewById(R.id.textViewLiveInfoBig);
        imageViewIcon = view.findViewById(R.id.playerRadioImage);

        buttonPlay = view.findViewById(R.id.buttonPlay);
        buttonMore = view.findViewById(R.id.buttonMore);
        buttonRewind = view.findViewById(R.id.buttonRewind);

        return view;
    }

    @Override
    public void onActivityCreated(@Nullable Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        requireActivity().getApplication().registerActivityLifecycleCallbacks(new LifecycleCallbacks());

        buttonPlay.setOnClickListener(v -> {
            if (PlayerServiceUtil.isPlaying()) {
                if (PlayerServiceUtil.isRecording()) {
                    PlayerServiceUtil.stopRecording();
                }

                PlayerServiceUtil.pause(PauseReason.USER);
            } else if (PlayerServiceUtil.isArchivePlayback()) {
                PlayerServiceUtil.resume();
            } else {
                playLastFromHistory();
            }
        });

        // Rewind / back-to-live toggle (opt-in, mini player). Same behaviour as the full
        // player: -15s at the live edge, back-to-live when rewound.
        buttonRewind.setOnClickListener(v -> {
            if (PlayerServiceUtil.isBehindLive()) {
                PlayerServiceUtil.seekToLive();
            } else {
                PlayerServiceUtil.seekBackward(REWIND_STEP_MS);
            }
            new Handler().postDelayed(this::fullUpdate, 200);
        });

        buttonMore.setOnClickListener(view -> {
            DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());
            if (station == null) {
                return;
            }

            RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
            FavouriteManager favouriteManager = radioDroidApp.getFavouriteManager();
            boolean isInFavorites = favouriteManager.has(station.StationUuid);

            showPlayerMenu(station, isInFavorites);
        });

        requireView().setOnClickListener(view -> {
            if (callback != null) {
                callback.onToggle();
            }
        });

        tryPlayAtStart();
        fullUpdate();
        setupStationIcon();
    }

    @Override
    public void onResume() {
        super.onResume();

        IntentFilter filter = new IntentFilter();

        filter.addAction(PlayerService.PLAYER_SERVICE_STATE_CHANGE);
        filter.addAction(PlayerService.PLAYER_SERVICE_META_UPDATE);
        filter.addAction(PlayerService.PLAYER_SERVICE_BOUND);

        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(updateUIReceiver, filter);

        fullUpdate();
    }

    @Override
    public void onPause() {
        super.onPause();

        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(updateUIReceiver);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    public void setHeightListener(HeightListener heightListener) {
        this.heightListener = heightListener;
        reportRowHeight();
    }

    /**
     * Tells the activity how high the row of the mini player is.
     *
     * <p>Only the collapsed row is measured. The row of the header of the full
     * player has the height of the status bar as its padding, and that height
     * is of no use for the collapsed sheet.</p>
     */
    private void reportRowHeight() {
        if (role != Role.PLAYER || heightListener == null) {
            return;
        }

        View view = getView();
        if (view == null) {
            return;
        }

        int height = view.getHeight();
        if (height > 0 && height != rowHeightPx) {
            rowHeightPx = height;
            heightListener.onMiniPlayerHeightChanged(height);
        }
    }

    public void setRole(Role role) {
        this.role = role;
        // The padding of the mini player depends on the role: the collapsed
        // row is not under the status bar, the header of the full player is.
        // The row has to be padded again whenever the role changes.
        if (getView() != null) {
            applyMiniPlayerInsets(getView());
        }
        // The padding of the header makes the row higher, so the height of
        // the collapsed row has to be measured again when the row becomes the
        // collapsed row again.
        View view = getView();
        if (view != null) {
            view.post(this::reportRowHeight);
        }
        fullUpdate();
    }

    /**
     * Keeps the mini player clear of the system bars.
     *
     * <p>The decision is taken from the role of the mini player and not from
     * the position of the view on the screen: the view lives inside the
     * bottom sheet, and the sheet is moved by the behaviour of the sheet, so
     * the position at the moment the insets arrive says nothing about the
     * state of the player. The collapsed row used to keep the height of the
     * status bar as its padding, which pushed its content out of the 56 dp
     * that the sheet shows.</p>
     *
     * @param view the view of the mini player
     */
    private void applyMiniPlayerInsets(@NonNull View view) {
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            updateMiniPlayerPadding(v);
            return windowInsets;
        });
        view.addOnLayoutChangeListener((v, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updateMiniPlayerPadding(v));
        ViewCompat.requestApplyInsets(view);
        updateMiniPlayerPadding(view);
    }

    /**
     * Applies the padding that belongs to the role of the mini player.
     *
     * @param view the view of the mini player
     */
    private void updateMiniPlayerPadding(@NonNull View view) {
        final WindowInsetsCompat windowInsets = ViewCompat.getRootWindowInsets(view);
        if (windowInsets == null) {
            return;
        }

        final Insets systemBars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());

        final boolean sheetExpanded = role == Role.HEADER;

        final PlayerSheetInsets.Padding padding = PlayerSheetInsets.forMiniPlayer(
                sheetExpanded, systemBars.top, systemBars.bottom);

        if (view.getPaddingTop() != padding.top || view.getPaddingBottom() != padding.bottom) {
            view.setPadding(view.getPaddingLeft(), padding.top, view.getPaddingRight(), padding.bottom);
        }
    }

    private void playLastFromHistory() {
        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        DataRadioStation station = PlayerServiceUtil.getCurrentStation();

        if (station == null) {
            HistoryManager historyManager = radioDroidApp.getHistoryManager();
            station = historyManager.getFirst();
        }

        if (station != null && !PlayerServiceUtil.isPlaying()) {
            Utils.showPlaySelection(radioDroidApp, station, getActivity().getSupportFragmentManager());
        }
    }

    private void tryPlayAtStart() {
        boolean play = false;
	boolean auto_off = false;

        SharedPreferences sharedPreferences = AppPreferences.of(requireContext().getApplicationContext());
        if (!firstPlayAttempted && PlayerServiceUtil.isServiceBound()) {
            firstPlayAttempted = true;

            if (!PlayerServiceUtil.isPlaying()) {
                play = sharedPreferences.getBoolean("auto_play_on_startup", false);
            }
        }

        if (play) {
            auto_off = sharedPreferences.getBoolean("auto_off_on_startup", false);
            if (auto_off) {
                int timeout;
                try {
                    timeout = Integer.parseInt(sharedPreferences.getString("auto_off_timeout", "10"));
                } catch(Exception e) {
                    timeout=10;
                }
                PlayerServiceUtil.addTimer(timeout * 60);
            }
            playLastFromHistory();
        }
    }

    private void setupStationIcon() {
        boolean useCircularIcons = AppPreferences.of(requireContext().getApplicationContext()).getBoolean("circular_icons", false);
        if (useCircularIcons) {
            imageViewIcon.setBackgroundColor(requireContext().getResources().getColor(android.R.color.black));
        }

        ImageView transparentCircle = requireView().findViewById(R.id.transparentCircle);
        transparentCircle.setVisibility(useCircularIcons ? View.VISIBLE : View.GONE);
    }

    // Rewind feature: opt-in mini-player toggle. Shown only when the preference is enabled,
    // playing, not on TV, and there is buffered audio. Selected/inverted look when rewound.
    private void updateRewindButton() {
        boolean prefEnabled = AppPreferences.of(requireContext())
                .getBoolean("show_rewind_in_mini_player", false);
        boolean feature = prefEnabled
                && !PlayerServiceUtil.isArchivePlayback()
                && PlayerServiceUtil.isPlaying()
                && !Utils.isRunningOnTV(requireContext())
                && PlayerServiceUtil.canSeekBackward();
        buttonRewind.setVisibility(feature ? View.VISIBLE : View.GONE);
        if (feature) {
            boolean behindLive = PlayerServiceUtil.isBehindLive();
            buttonRewind.setSelected(behindLive);
            buttonRewind.setContentDescription(getString(behindLive
                    ? R.string.description_btn_go_live : R.string.description_btn_rewind));
        } else {
            buttonRewind.setSelected(false);
        }
    }

    private void fullUpdate() {
        if (PlayerServiceUtil.isPlaying()) {
            buttonPlay.setImageResource(R.drawable.ic_pause_24dp);
            buttonPlay.setContentDescription(getResources().getString(R.string.detail_pause));
        } else {
            buttonPlay.setImageResource(R.drawable.ic_play_arrow_24dp);
            buttonPlay.setContentDescription(getResources().getString(R.string.detail_play));
        }

        updateRewindButton();

        if (PlayerServiceUtil.isArchivePlayback()) {
            net.programmierecke.radiodroid2.archives.ArchiveEpisode archive =
                    net.programmierecke.radiodroid2.archives.ArchiveEpisodeJson.unpack(
                            PlayerServiceUtil.getArchiveEpisodeJson());
            if (archive != null) {
                String titleText = archive.showTitle;
                String songText = PlayerServiceUtil.getArchiveActiveSongText();
                String subText = !TextUtils.isEmpty(songText)
                        ? songText
                        : (archive.dj != null && !archive.dj.isEmpty()
                                ? archive.station + " · " + archive.dj : archive.station);
                textViewStationName.setText(titleText);
                textViewLiveInfoBig.setText(titleText);
                if (!TextUtils.isEmpty(subText)) {
                    textViewLiveInfo.setVisibility(View.VISIBLE);
                    textViewLiveInfo.setText(subText);
                    textViewStationName.setGravity(Gravity.BOTTOM);
                } else {
                    textViewLiveInfo.setVisibility(View.GONE);
                    textViewStationName.setGravity(Gravity.CENTER_VERTICAL);
                }
                View rootView = getView();
                if (rootView != null) {
                    rootView.setContentDescription(getString(
                            R.string.mini_player_content_description_with_song, titleText, subText));
                }
                imageViewIcon.setVisibility(Utils.shouldLoadIcons(getContext()) ? View.VISIBLE : View.GONE);
                View circle = requireView().findViewById(R.id.transparentCircle);
                circle.setVisibility(View.GONE);
                if (imageViewIcon.getVisibility() == View.VISIBLE) {
                    ImageLoader.loadTrackArtwork(imageViewIcon, archive.artworkUrl, null);
                }
                buttonPlay.setVisibility(View.VISIBLE);
                buttonMore.setVisibility(View.GONE);
                textViewStationName.setVisibility(View.VISIBLE);
                textViewLiveInfoBig.setVisibility(View.GONE);
                return;
            }
        }

        DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());

        final String stationName = station != null ? station.Name : "";

        textViewStationName.setText(stationName);

        StreamLiveInfo liveInfo = PlayerServiceUtil.getMetadataLive();
        // The normalised title and the normalised artist of the song, not the
        // text that the station sent.
        String songText = liveInfo.getTrackAndArtist();
        if (!TextUtils.isEmpty(songText)) {
            textViewLiveInfo.setVisibility(View.VISIBLE);
            textViewLiveInfo.setText(songText);
            textViewStationName.setGravity(Gravity.BOTTOM);
        } else {
            textViewLiveInfo.setVisibility(View.GONE);
            textViewStationName.setGravity(Gravity.CENTER_VERTICAL);
        }

        textViewLiveInfoBig.setText(stationName);

        // The row is one thing for the screen reader: which station it is,
        // what the station plays and the fact that a tap opens the full
        // player.
        View rootView = getView();
        if (rootView != null) {
            if (TextUtils.isEmpty(songText)) {
                rootView.setContentDescription(getString(
                        R.string.mini_player_content_description_station, stationName));
            } else {
                rootView.setContentDescription(getString(
                        R.string.mini_player_content_description_with_song, stationName, songText));
            }
        }

        boolean hasCover = role == Role.PLAYER && !liveInfo.getArtworkUrl().isEmpty();
        imageViewIcon.setVisibility(hasCover || Utils.shouldLoadIcons(getContext()) ? View.VISIBLE : View.GONE);
        View circle = requireView().findViewById(R.id.transparentCircle);
        circle.setVisibility(!hasCover && Utils.useCircularIcons(requireContext())
                && imageViewIcon.getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);
        if (imageViewIcon.getVisibility() == View.VISIBLE) {
            ImageLoader.loadTrackArtwork(imageViewIcon, hasCover ? liveInfo.getArtworkUrl() : null,
                    station == null ? null : station.IconUrl);
        }

        if (role == Role.PLAYER) {
            buttonPlay.setVisibility(View.VISIBLE);
            buttonMore.setVisibility(View.GONE);

            textViewStationName.setVisibility(View.VISIBLE);
            textViewLiveInfoBig.setVisibility(View.GONE);
        } else if (role == Role.HEADER) {
            buttonPlay.setVisibility(View.GONE);
            buttonMore.setVisibility(View.VISIBLE);

            textViewLiveInfo.setVisibility(View.GONE);
            textViewStationName.setVisibility(View.GONE);
            textViewLiveInfoBig.setVisibility(View.VISIBLE);
        }
    }

    private void showPlayerMenu(@NonNull final DataRadioStation currentStation, final boolean stationIsInFavourites) {
        final PopupMenu dropDownMenu = new PopupMenu(getContext(), buttonMore);
        dropDownMenu.getMenuInflater().inflate(R.menu.menu_player, dropDownMenu.getMenu());
        dropDownMenu.setOnMenuItemClickListener(menuItem -> {
            int itemId = menuItem.getItemId();
            if (itemId == R.id.action_homepage) {
                StationActions.showWebLinks(requireActivity(), currentStation);
            } else if (itemId == R.id.action_share) {
                StationActions.share(requireContext(), currentStation);
            } else if (itemId == R.id.action_set_alarm) {
                StationActions.setAsAlarm(requireActivity(), currentStation);
            } else if (itemId == R.id.action_delete_stream_history) {
                trackHistoryRepository.deleteHistory();
            }

            return true;
        });

        dropDownMenu.show();
    }

    class LifecycleCallbacks implements Application.ActivityLifecycleCallbacks {
        @Override
        public void onActivityCreated(Activity activity, Bundle savedInstanceState) {

        }

        @Override
        public void onActivityStarted(Activity activity) {
            Context ctx = getContext();
            if (ctx == null) {
                return;
            }

            tryPlayAtStart();
        }

        @Override
        public void onActivityResumed(Activity activity) {

        }

        @Override
        public void onActivityPaused(Activity activity) {

        }

        @Override
        public void onActivityStopped(Activity activity) {

        }

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle outState) {

        }

        @Override
        public void onActivityDestroyed(Activity activity) {

        }
    }
}
