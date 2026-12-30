package net.programmierecke.radiodroid2.archives.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.WindowCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveEpisodeJson;
import net.programmierecke.radiodroid2.archives.ArchiveShowRepository;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;
import net.programmierecke.radiodroid2.archives.ArchiveTrackAdapter;
import net.programmierecke.radiodroid2.archives.ArchiveTrackJson;
import net.programmierecke.radiodroid2.archives.ArchiveTracklist;
import net.programmierecke.radiodroid2.database.archive.ArchiveShow;
import net.programmierecke.radiodroid2.service.PauseReason;
import net.programmierecke.radiodroid2.service.PlayerService;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.utils.EdgeToEdgeHelper;
import net.programmierecke.radiodroid2.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The screen for playing a historical broadcast.
 *
 * <p>Audio playback lives centrally inside {@link PlayerService}, NOT inside
 * this activity: pressing Back leaves the broadcast playing with the bottom
 * mini-player, lock screen, notification, Bluetooth and Android Auto controls
 * active. Tapping the mini-player returns directly to this screen and its
 * tracklist.</p>
 */
public class ActivityArchiveShow extends AppCompatActivity {

    public static final String EXTRA_EPISODE = "archiveEpisode";
    public static final String EXTRA_POSITION = "archivePosition";

    private static final int MENU_RESTART = 1001;
    private static final int MENU_TOGGLE_PLAYED = 1002;
    private static final long TICK_MILLIS = 500L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<ArchiveTrack> tracks = new ArrayList<>();
    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor();

    private ArchiveEpisode episode;
    private ArchiveShowRepository repository;
    private ArchiveTrackAdapter trackAdapter;

    private SeekBar seekBar;
    private TextView positionView;
    private TextView remainingView;
    private ImageButton playButton;
    private ImageButton favoriteButton;
    private boolean favorite;
    private boolean played;
    private boolean seeking;
    private String lastTracksJson = "";
    private int lastActiveIndex = -2;
    private long requestedResumeMs;
    private boolean startDispatched;

    private final BroadcastReceiver serviceReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (PlayerService.PLAYER_SERVICE_BOUND.equals(action) && !startDispatched) {
                dispatchPlaybackIfNeeded();
            }
            syncFromService();
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_archive_show);

        episode = ArchiveEpisodeJson.unpack(getIntent().getStringExtra(EXTRA_EPISODE));
        requestedResumeMs = getIntent().getLongExtra(EXTRA_POSITION, -1L);
        if (episode == null) {
            Toast.makeText(this, R.string.archives_cannot_play, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        repository = ((RadioDroidApp) getApplication()).getArchiveShowRepository();
        PlayerServiceUtil.startService(getApplicationContext());

        final Toolbar toolbar = findViewById(R.id.toolbarArchive);
        EdgeToEdgeHelper.installSimple(findViewById(R.id.archiveShowRoot), toolbar,
                findViewById(R.id.archiveShowContent));
        toolbar.setTitle(episode.station);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationContentDescription(R.string.archives_back);
        toolbar.setNavigationOnClickListener(view -> finish());
        setSupportActionBar(toolbar);

        TextView titleView = findViewById(R.id.textViewArchiveShowTitle);
        titleView.setText(episode.showTitle);
        TextView stationView = findViewById(R.id.textViewArchiveStation);
        StringBuilder sub = new StringBuilder();
        if (episode.broadcastDateMs > 0L) {
            sub.append(android.text.format.DateFormat.getMediumDateFormat(this)
                    .format(new java.util.Date(episode.broadcastDateMs)));
        }
        if (episode.dj != null && !episode.dj.isEmpty()) {
            if (sub.length() > 0) sub.append(" · ");
            sub.append(episode.dj);
        }
        if (sub.length() == 0) sub.append(episode.station);
        stationView.setText(sub.toString());

        TextView descriptionView = findViewById(R.id.textViewArchiveDescription);
        if (episode.description != null && !episode.description.isEmpty()) {
            descriptionView.setVisibility(View.VISIBLE);
            descriptionView.setText(episode.description);
        }
        TextView streamNote = findViewById(R.id.textViewArchiveStreamNote);
        streamNote.setVisibility(episode.streamOnly ? View.VISIBLE : View.GONE);
        ShapeableImageView artwork = findViewById(R.id.imageArchiveArtwork);
        ImageLoader.loadImage(this, episode.artworkUrl, artwork);
        findViewById(R.id.textViewArchiveRecognized).setVisibility(View.GONE);

        seekBar = findViewById(R.id.seekBarArchive);
        positionView = findViewById(R.id.textViewArchivePosition);
        remainingView = findViewById(R.id.textViewArchiveRemaining);
        playButton = findViewById(R.id.buttonArchivePlay);
        favoriteButton = findViewById(R.id.buttonArchiveFavorite);
        MaterialButton back30 = findViewById(R.id.buttonArchiveBack30);
        MaterialButton forward30 = findViewById(R.id.buttonArchiveForward30);

        if (episode.source != null && episode.source.isPodcast()) {
            playButton.setContentDescription(getString(R.string.archives_play_episode));
            ((TextView) findViewById(R.id.textViewArchiveTracklistTitle)).setText(
                    R.string.archives_episode_playlist_title);
            ((TextView) findViewById(R.id.textViewArchiveNoTracks)).setText(
                    R.string.archives_episode_playlist_empty);
        }

        playButton.setOnClickListener(view -> togglePlayback());
        favoriteButton.setOnClickListener(view -> toggleFavorite());
        back30.setOnClickListener(view -> {
            if (isThisEpisodeActive()) {
                PlayerServiceUtil.seekArchiveBy(-30_000L);
            }
        });
        forward30.setOnClickListener(view -> {
            if (isThisEpisodeActive()) {
                PlayerServiceUtil.seekArchiveBy(30_000L);
            }
        });

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    long posMs = progress * 1000L;
                    positionView.setText(ArchiveTracklist.formatTheTime(posMs));
                    long maxMs = bar.getMax() * 1000L;
                    if (maxMs > 0L) {
                        remainingView.setText(getString(R.string.archives_time_remaining,
                                ArchiveTracklist.formatTheTime(Math.max(0L, maxMs - posMs))));
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                seeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                seeking = false;
                if (isThisEpisodeActive()) {
                    PlayerServiceUtil.seekArchive(bar.getProgress() * 1000L);
                }
            }
        });

        RecyclerView trackList = findViewById(R.id.recyclerViewArchiveTracks);
        trackList.setLayoutManager(new LinearLayoutManager(this));
        trackAdapter = new ArchiveTrackAdapter(this::selectTrack);
        trackList.setAdapter(trackAdapter);

        dbExecutor.execute(() -> {
            ArchiveShow row = repository.bySavedId(episode.savedId());
            boolean isFav = row != null && row.favorite;
            boolean isPlayed = row != null && row.played;
            runOnUiThread(() -> {
                showFavoriteMark(isFav);
                played = isPlayed;
                invalidateOptionsMenu();
            });
        });

        dispatchPlaybackIfNeeded();
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter();
        filter.addAction(PlayerService.PLAYER_SERVICE_STATE_CHANGE);
        filter.addAction(PlayerService.PLAYER_SERVICE_META_UPDATE);
        filter.addAction(PlayerService.PLAYER_SERVICE_BOUND);
        LocalBroadcastManager.getInstance(this).registerReceiver(serviceReceiver, filter);
        if (!startDispatched) {
            dispatchPlaybackIfNeeded();
        }
        handler.post(this::tick);
    }

    @Override
    protected void onStop() {
        handler.removeCallbacksAndMessages(null);
        LocalBroadcastManager.getInstance(this).unregisterReceiver(serviceReceiver);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        dbExecutor.shutdownNow();
        super.onDestroy();
    }

    private void dispatchPlaybackIfNeeded() {
        if (!PlayerServiceUtil.isServiceBound()) {
            return;
        }
        startDispatched = true;
        if (isThisEpisodeActive()) {
            syncFromService();
            return;
        }
        PlayerServiceUtil.playArchive(ArchiveEpisodeJson.pack(episode), requestedResumeMs);
        syncFromService();
    }

    private boolean isThisEpisodeActive() {
        if (!PlayerServiceUtil.isArchivePlayback()) {
            return false;
        }
        ArchiveEpisode active = ArchiveEpisodeJson.unpack(PlayerServiceUtil.getArchiveEpisodeJson());
        return active != null && active.savedId().equals(episode.savedId());
    }

    private void togglePlayback() {
        if (!isThisEpisodeActive()) {
            PlayerServiceUtil.playArchive(ArchiveEpisodeJson.pack(episode), -1L);
            return;
        }
        if (PlayerServiceUtil.isPlaying()) {
            PlayerServiceUtil.pause(PauseReason.USER);
        } else {
            PlayerServiceUtil.resume();
        }
        syncFromService();
    }

    private void selectTrack(@NonNull ArchiveTrack track) {
        int index = tracks.indexOf(track);
        if (index < 0 || !track.isSelectable()) {
            return;
        }
        if (!isThisEpisodeActive()) {
            PlayerServiceUtil.playArchive(ArchiveEpisodeJson.pack(episode),
                    track.hasOffset() ? track.offsetSeconds * 1000L : 0L);
            return;
        }
        PlayerServiceUtil.seekArchiveTrack(index);
        syncFromService();
    }

    private void tick() {
        if (!startDispatched && PlayerServiceUtil.isServiceBound()) {
            dispatchPlaybackIfNeeded();
        }
        syncFromService();
        handler.postDelayed(this::tick, TICK_MILLIS);
    }

    private void syncFromService() {
        boolean active = isThisEpisodeActive();
        boolean playing = active && PlayerServiceUtil.isPlaying();
        playButton.setImageResource(playing ? R.drawable.ic_pause_24dp : R.drawable.ic_play_arrow_24dp);
        int playLabel = episode.source != null && episode.source.isPodcast()
                ? R.string.archives_play_episode : R.string.archives_play;
        playButton.setContentDescription(getString(playing ? R.string.archives_pause : playLabel));

        if (!active) {
            return;
        }

        if (!seeking) {
            long posMs = Math.max(0L, PlayerServiceUtil.getArchivePositionMs());
            long durMs = Math.max(0L, PlayerServiceUtil.getArchiveDurationMs());
            if (durMs > 0L) {
                int maxSec = (int) Math.min(Integer.MAX_VALUE, durMs / 1000L);
                int posSec = (int) Math.min(maxSec, posMs / 1000L);
                if (seekBar.getMax() != maxSec) seekBar.setMax(maxSec);
                if (seekBar.getProgress() != posSec) seekBar.setProgress(posSec);
                String posText = ArchiveTracklist.formatTheTime(posMs);
                if (!posText.contentEquals(positionView.getText())) {
                    positionView.setText(posText);
                }
                String remText = getString(R.string.archives_time_remaining,
                        ArchiveTracklist.formatTheTime(Math.max(0L, durMs - posMs)));
                if (!remText.contentEquals(remainingView.getText())) {
                    remainingView.setText(remText);
                }
            } else {
                String posText = ArchiveTracklist.formatTheTime(posMs);
                if (!posText.contentEquals(positionView.getText())) {
                    positionView.setText(posText);
                }
                remainingView.setText("");
            }
        }

        String tracksJson = PlayerServiceUtil.getArchiveTracksJson();
        if (tracksJson != null && !tracksJson.equals(lastTracksJson)) {
            lastTracksJson = tracksJson;
            List<ArchiveTrack> loaded = ArchiveTrackJson.unpack(tracksJson);
            tracks.clear();
            tracks.addAll(loaded);
            trackAdapter.submit(tracks);
            findViewById(R.id.textViewArchiveNoTracks).setVisibility(
                    tracks.isEmpty() ? View.VISIBLE : View.GONE);
            findViewById(R.id.textViewArchiveTracklistNote).setVisibility(
                    !tracks.isEmpty() && !ArchiveTracklist.allEntriesSelectable(tracks)
                            ? View.VISIBLE : View.GONE);
        }

        int activeIdx = PlayerServiceUtil.getArchiveActiveTrackIndex();
        if (activeIdx != lastActiveIndex) {
            lastActiveIndex = activeIdx;
            ArchiveTrack activeTrack = (activeIdx >= 0 && activeIdx < tracks.size())
                    ? tracks.get(activeIdx) : null;
            trackAdapter.setActive(activeTrack);
        }
    }

    private void showFavoriteMark(boolean isFavorite) {
        favorite = isFavorite;
        favoriteButton.setImageResource(favorite
                ? R.drawable.ic_star_black_24dp : R.drawable.ic_star_border_24dp);
        favoriteButton.setContentDescription(getString(favorite
                ? R.string.archives_favorite_remove : R.string.archives_favorite_add));
    }

    private void toggleFavorite() {
        boolean next = !favorite;
        repository.setFavorite(episode, next);
        showFavoriteMark(next);
        Toast.makeText(this, next
                ? R.string.archives_favorite_added : R.string.archives_favorite_removed,
                Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_RESTART, 0, R.string.archives_restart);
        menu.add(0, MENU_TOGGLE_PLAYED, 1,
                played ? R.string.archives_mark_unplayed : R.string.archives_mark_played);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem item = menu.findItem(MENU_TOGGLE_PLAYED);
        if (item != null) {
            item.setTitle(played ? R.string.archives_mark_unplayed : R.string.archives_mark_played);
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            finish();
            return true;
        } else if (id == MENU_RESTART) {
            played = false;
            invalidateOptionsMenu();
            if (isThisEpisodeActive()) {
                PlayerServiceUtil.restartArchive();
            } else {
                repository.resetPosition(episode.savedId());
                PlayerServiceUtil.playArchive(ArchiveEpisodeJson.pack(episode), 0L);
            }
            Toast.makeText(this, R.string.archives_restarted, Toast.LENGTH_SHORT).show();
            return true;
        } else if (id == MENU_TOGGLE_PLAYED) {
            played = !played;
            repository.setPlayed(episode, played);
            invalidateOptionsMenu();
            Toast.makeText(this, played
                    ? R.string.archives_marked_played : R.string.archives_marked_unplayed,
                    Toast.LENGTH_SHORT).show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
