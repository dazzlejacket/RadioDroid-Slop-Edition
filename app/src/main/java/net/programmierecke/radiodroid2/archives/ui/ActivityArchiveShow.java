package net.programmierecke.radiodroid2.archives.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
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
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveEpisodeJson;
import net.programmierecke.radiodroid2.archives.ArchiveNavigation;
import net.programmierecke.radiodroid2.archives.ArchiveShowRepository;
import net.programmierecke.radiodroid2.archives.ArchiveSource;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;
import net.programmierecke.radiodroid2.archives.ArchiveTrackAdapter;
import net.programmierecke.radiodroid2.archives.ArchiveTracklist;
import net.programmierecke.radiodroid2.archives.ArchiveHttp;
import net.programmierecke.radiodroid2.archives.ia.InternetArchiveClient;
import net.programmierecke.radiodroid2.archives.ia.InternetArchiveJson;
import net.programmierecke.radiodroid2.archives.kexp.KexpArchiveClient;
import net.programmierecke.radiodroid2.archives.koop.KoopArchiveClient;
import net.programmierecke.radiodroid2.archives.wfmu.WfmuClient;
import net.programmierecke.radiodroid2.archives.wfmu.WfmuHtml;
import net.programmierecke.radiodroid2.http.MetadataHttpClient;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.players.exoplayer.SrmRenderersFactory;
import net.programmierecke.radiodroid2.service.MediaMetadataFactory;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzApiClient;
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzScrobbler;
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzSettings;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmApiClient;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmScrobbler;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmSettings;
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmAudioTap;
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmConfirmation;
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmProvider;
import net.programmierecke.radiodroid2.utils.EdgeToEdgeHelper;
import net.programmierecke.radiodroid2.utils.ImageLoader;

import com.google.android.material.imageview.ShapeableImageView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The screen that plays one historical broadcast.
 *
 * <p>A broadcast of the archives is a finite piece of audio with a
 * beginning and an end, unlike the live streams of the app: the player seeks
 * in it, the place of the listener is remembered, and the songs of the
 * broadcast are listed next to it — a tap on a song with a timestamp goes
 * to the place where it was really on the air. The songs of a broadcast
 * without timestamps are read, never jumped to, and the audio recognition
 * of the app names the song that plays when the source documents none.</p>
 */
public class ActivityArchiveShow extends AppCompatActivity {

    public static final String EXTRA_EPISODE = "archiveEpisode";
    public static final String EXTRA_POSITION = "archivePosition";

    private static final String TAG = "ArchiveShow";

    /** How often the bar of the time is told the time. */
    private static final long TICK_MILLIS = 500L;

    /** How often the place of the listener is written down. */
    private static final long SAVE_EVERY_TICKS = 10;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<ArchiveTrack> tracks = new ArrayList<>();
    private final ExecutorService readers = Executors.newSingleThreadExecutor();
    private final ExecutorService scrobbleExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService srmExecutor = Executors.newSingleThreadExecutor();

    private ArchiveEpisode episode;
    private ArchiveShowRepository repository;
    private ExoPlayer player;
    private MediaSessionCompat mediaSession;
    private LfmScrobbler lfmScrobbler;
    private ListenBrainzScrobbler listenBrainzScrobbler;
    private ArchiveTrackAdapter trackAdapter;
    private SrmAudioTap srmTap;
    private SrmProvider srmProvider;
    private SrmConfirmation srmConfirmation = new SrmConfirmation();
    private long nextSrmWindow;
    private long srmGeneration;
    private long srmWindowId;
    private int srmFailures;
    private boolean srmAvailable;

    private ArchiveTrack activeTrack;
    private boolean multiFileTracklist;
    private boolean recognizedTrackActive;
    private SeekBar seekBar;
    private TextView positionView;
    private TextView recognizedView;
    private ImageButton playButton;
    private ImageButton favoriteButton;
    private boolean favorite;
    private boolean seeking;
    private long savedTicks;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_archive_show);

        episode = ArchiveEpisodeJson.unpack(getIntent().getStringExtra(EXTRA_EPISODE));
        long resumePositionMs = getIntent().getLongExtra(EXTRA_POSITION, 0L);
        if (episode == null) {
            Toast.makeText(this, R.string.archives_cannot_play, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        repository = ((RadioDroidApp) getApplication()).getArchiveShowRepository();

        final Toolbar toolbar = findViewById(R.id.toolbarArchive);
        EdgeToEdgeHelper.installSimple(findViewById(R.id.archiveShowRoot), toolbar,
                findViewById(R.id.archiveShowContent));
        toolbar.setTitle(R.string.archives_title);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationContentDescription(R.string.archives_back);
        toolbar.setNavigationOnClickListener(view -> finish());
        setSupportActionBar(toolbar);

        TextView titleView = findViewById(R.id.textViewArchiveShowTitle);
        titleView.setText(episode.showTitle);
        TextView stationView = findViewById(R.id.textViewArchiveStation);
        stationView.setText(episode.dj == null || episode.dj.isEmpty()
                ? episode.station : episode.station + " · " + episode.dj);
        TextView descriptionView = findViewById(R.id.textViewArchiveDescription);
        if (episode.description != null && !episode.description.isEmpty()) {
            descriptionView.setVisibility(View.VISIBLE);
            descriptionView.setText(episode.description);
        }
        TextView streamNote = findViewById(R.id.textViewArchiveStreamNote);
        streamNote.setVisibility(episode.streamOnly ? View.VISIBLE : View.GONE);
        ShapeableImageView artwork = findViewById(R.id.imageArchiveArtwork);
        ImageLoader.loadImage(this, episode.artworkUrl, artwork);
        recognizedView = findViewById(R.id.textViewArchiveRecognized);

        seekBar = findViewById(R.id.seekBarArchive);
        positionView = findViewById(R.id.textViewArchivePosition);
        playButton = findViewById(R.id.buttonArchivePlay);
        favoriteButton = findViewById(R.id.buttonArchiveFavorite);

        if (episode.source != null && episode.source.isPodcast()) {
            playButton.setContentDescription(getString(R.string.archives_play_episode));
            ((TextView) findViewById(R.id.textViewArchiveTracklistTitle)).setText(
                    R.string.archives_episode_playlist_title);
            ((TextView) findViewById(R.id.textViewArchiveNoTracks)).setText(
                    R.string.archives_episode_playlist_empty);
        }

        playButton.setOnClickListener(view -> toggleThePlayback());
        favoriteButton.setOnClickListener(view -> toggleTheFavorite());
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    positionView.setText(thePositionText(progress * 1000L));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                seeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                seeking = false;
                if (player != null) {
                    player.seekTo(bar.getProgress() * 1000L);
                }
            }
        });

        RecyclerView trackList = findViewById(R.id.recyclerViewArchiveTracks);
        trackList.setLayoutManager(new LinearLayoutManager(this));
        trackAdapter = new ArchiveTrackAdapter(this::goToTheTrack);
        trackList.setAdapter(trackAdapter);

        readers.execute(() -> {
            final net.programmierecke.radiodroid2.database.archive.ArchiveShow row =
                    repository.bySavedId(episode.savedId());
            final boolean isFavorite = row != null && row.favorite;
            runOnUiThread(() -> showTheFavoriteMark(isFavorite));
        });

        setupPlaybackSessionAndScrobblers();
        readTheTracklist();
        rememberThatTheBroadcastWasOpened(resumePositionMs);
        makeThePlayer(resumePositionMs);
    }

    @Override
    protected void onStart() {
        super.onStart();
        handler.post(this::tick);
    }

    @Override
    protected void onStop() {
        handler.removeCallbacksAndMessages(null);
        saveThePlaceOfTheListener();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        readers.shutdownNow();
        scrobbleExecutor.shutdownNow();
        srmExecutor.shutdownNow();
        if (srmProvider != null) {
            srmProvider.cancel();
        }
        if (lfmScrobbler != null) {
            lfmScrobbler.reset();
        }
        if (listenBrainzScrobbler != null) {
            listenBrainzScrobbler.reset();
        }
        if (mediaSession != null) {
            mediaSession.setActive(false);
            mediaSession.release();
            mediaSession = null;
        }
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }

    /** Writes that the broadcast was opened, with the place at which it goes on. */
    private void rememberThatTheBroadcastWasOpened(final long positionMs) {
        repository.opened(episode, positionMs);
    }

    /** Makes the session for the keys of the media and the two scrobblers. */
    private void setupPlaybackSessionAndScrobblers() {
        mediaSession = new MediaSessionCompat(this, TAG);
        mediaSession.setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS
                | MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS);

        final RadioDroidApp app = (RadioDroidApp) getApplication();
        lfmScrobbler = new LfmScrobbler(scrobbleExecutor,
                LfmSettings.getMinimumListeningSeconds(this));
        if (LfmSettings.hasApiKey(this)) {
            lfmScrobbler.setClient(new LfmApiClient(app.getHttpClient(),
                    LfmSettings.getApiKey(this), LfmSettings.getApiSecret(this),
                    LfmSettings.getApiBase(this)));
        }
        lfmScrobbler.setSessionKey(LfmSettings.getSessionKey(this));
        lfmScrobbler.setEnabled(LfmSettings.isEnabled(this));

        listenBrainzScrobbler = new ListenBrainzScrobbler(scrobbleExecutor,
                LfmSettings.getMinimumListeningSeconds(this));
        final String lbToken = ListenBrainzSettings.getToken(this);
        if (!lbToken.isEmpty()) {
            listenBrainzScrobbler.setClient(new ListenBrainzApiClient(
                    app.getHttpClient(), lbToken, ListenBrainzSettings.getApiBase(this)));
        }
        listenBrainzScrobbler.setToken(lbToken);
        listenBrainzScrobbler.setEnabled(ListenBrainzSettings.isEnabled(this));
    }

    /** Reads the playlist of the broadcast, out of its own source. */
    private void readTheTracklist() {
        if (episode.source == ArchiveSource.WFMU) {
            readTheWfmuPlaylist();
        } else if (episode.source == ArchiveSource.KEXP) {
            readTheKexpPlays();
        } else if (episode.source == ArchiveSource.KOOP) {
            readTheKoopTracks();
        } else if (episode.source == ArchiveSource.INTERNET_ARCHIVE) {
            readTheInternetArchiveTracks();
        } else {
            findViewById(R.id.textViewArchiveNoTracks).setVisibility(View.VISIBLE);
        }
    }

    /** Reads the tracks of a multi-file Internet Archive item (e.g. Live Music Archive concert). */
    private void readTheInternetArchiveTracks() {
        final InternetArchiveClient client =
                new InternetArchiveClient(((RadioDroidApp) getApplication()).getHttpClient());
        readers.execute(() -> {
            InternetArchiveClient.Outcome<InternetArchiveJson.ItemWithTracks> answer =
                    client.itemWithTracks(episode.id, episode.station);
            runOnUiThread(() -> {
                if (answer.successful && answer.value != null && !answer.value.tracks.isEmpty()) {
                    showTheTracks(answer.value.tracks);
                    attachMultiFilePlaylistToPlayer();
                } else {
                    findViewById(R.id.textViewArchiveNoTracks).setVisibility(View.VISIBLE);
                }
            });
        });
    }

    /** The songs of a broadcast of WFMU, out of the playlist page of the station. */
    private void readTheWfmuPlaylist() {
        final String showId = episode.id.contains("@")
                ? episode.id.substring(0, episode.id.indexOf('@')) : episode.id;
        final WfmuClient client = new WfmuClient(((RadioDroidApp) getApplication()).getHttpClient());
        readers.execute(() -> {
            WfmuClient.Outcome<WfmuHtml.Playlist> answer = client.playlist(showId);
            runOnUiThread(() -> showTheTracks(answer.successful && answer.value != null
                    ? answer.value.tracks : null));
        });
    }

    /** The songs of an hour of KEXP, with the moment at which each one was played. */
    private void readTheKexpPlays() {
        final KexpArchiveClient client =
                new KexpArchiveClient(((RadioDroidApp) getApplication()).getHttpClient());
        final long hourMs = episode.broadcastDateMs;
        // The places of the songs are counted from where the audio file
        // begins — the hour minus the place of the hour inside the file.
        final long chunkStartMs = episode.broadcastDateMs - episode.offsetSeconds * 1000L;
        readers.execute(() -> {
            KexpArchiveClient.Outcome<List<ArchiveTrack>> answer =
                    client.playsBetween(hourMs, hourMs + 3_600_000L, chunkStartMs);
            runOnUiThread(() -> {
                if (answer.successful && answer.value != null) {
                    showTheTracks(answer.value);
                } else {
                    findViewById(R.id.textViewArchiveNoTracks).setVisibility(View.VISIBLE);
                }
            });
        });
    }

    /** The songs that KOOP published during the broadcast. */
    private void readTheKoopTracks() {
        final KoopArchiveClient client =
                new KoopArchiveClient(((RadioDroidApp) getApplication()).getHttpClient());
        // The recording begins a little before the scheduled start of the
        // show; offsetSeconds is exactly that published difference.
        final long audioStartMs = episode.broadcastDateMs - episode.offsetSeconds * 1000L;
        readers.execute(() -> {
            ArchiveHttp.Outcome<List<ArchiveTrack>> answer = client.tracks(episode.id, audioStartMs);
            runOnUiThread(() -> {
                if (answer.successful && answer.value != null) {
                    showTheTracks(answer.value);
                } else {
                    findViewById(R.id.textViewArchiveNoTracks).setVisibility(View.VISIBLE);
                }
            });
        });
    }

    /** Shows the songs of the broadcast. */
    private void showTheTracks(@Nullable List<ArchiveTrack> loaded) {
        tracks.clear();
        multiFileTracklist = false;
        if (loaded != null) {
            tracks.addAll(loaded);
            for (ArchiveTrack t : tracks) {
                if (t.hasAudioUrl()) {
                    multiFileTracklist = true;
                    break;
                }
            }
        }
        trackAdapter.submit(tracks);
        findViewById(R.id.textViewArchiveNoTracks).setVisibility(
                tracks.isEmpty() ? View.VISIBLE : View.GONE);
        findViewById(R.id.textViewArchiveTracklistNote).setVisibility(
                !tracks.isEmpty() && !ArchiveTracklist.allEntriesSelectable(tracks)
                        ? View.VISIBLE : View.GONE);
    }

    /** Loads all files of a multi-track Internet Archive item into ExoPlayer without restarting track 0. */
    private void attachMultiFilePlaylistToPlayer() {
        if (!multiFileTracklist || player == null || tracks.size() <= 1) {
            return;
        }
        List<MediaItem> extras = new ArrayList<>();
        for (int i = 1; i < tracks.size(); i++) {
            ArchiveTrack t = tracks.get(i);
            if (t.hasAudioUrl()) {
                extras.add(MediaItem.fromUri(android.net.Uri.parse(t.audioUrl)));
            }
        }
        if (!extras.isEmpty() && player.getMediaItemCount() == 1) {
            player.addMediaItems(extras);
        }
    }

    /** Makes the player of the broadcast. */
    private void makeThePlayer(final long resumePositionMs) {
        srmAvailable = androidx.preference.PreferenceManager
                .getDefaultSharedPreferences(this).getBoolean("settings_srm_enabled", false)
                && SrmProvider.supported(this);
        if (srmAvailable) {
            srmTap = new SrmAudioTap();
        }
        readers.execute(() -> {
            final String audio = theAudioAddress();
            runOnUiThread(() -> buildThePlayer(audio, resumePositionMs));
        });
    }

    /**
     * The address that the player plays. WFMU hands out a small playlist
     * file that holds one address, and KOOP receives a fresh short-lived
     * playback session. No access token is written into the episode or the log.
     */
    @Nullable
    private String theAudioAddress() {
        if (episode.source == ArchiveSource.KOOP) {
            return theKoopAudioAddress();
        }
        if (episode.source != ArchiveSource.WFMU || !episode.audioUrl.contains("listen.m3u")) {
            return episode.audioUrl;
        }
        WfmuClient client = new WfmuClient(((RadioDroidApp) getApplication()).getHttpClient());
        WfmuClient.Outcome<String> resolved = client.resolveAudio(episode.audioUrl);
        if (resolved.successful && resolved.value != null) {
            return resolved.value;
        }
        AppLog.w(TAG, "The archive entry of WFMU could not be resolved.");
        return episode.audioUrl;
    }

    /** Reads a fresh playback session of KOOP and prepares the address for the player. */
    @Nullable
    private String theKoopAudioAddress() {
        KoopArchiveClient client = new KoopArchiveClient(((RadioDroidApp) getApplication()).getHttpClient());
        ArchiveHttp.Outcome<String> playback = client.authorizedPlaybackUrl(episode.audioUrl);
        if (playback.successful && playback.value != null) {
            return playback.value;
        }
        AppLog.w(TAG, "The archive entry of KOOP could not be resolved.");
        return null;
    }

    /** Builds the player and starts it at the remembered place. */
    private void buildThePlayer(@Nullable String audioAddress, long resumePositionMs) {
        if (audioAddress == null || audioAddress.isEmpty()) {
            Toast.makeText(this, R.string.archives_cannot_play, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        // Stop any live radio stream so it does not play in parallel with the archive.
        PlayerServiceUtil.stop();
        ExoPlayer.Builder builder = new ExoPlayer.Builder(this);
        if (srmTap != null) {
            builder.setRenderersFactory(new SrmRenderersFactory(this, srmTap));
        }
        player = builder.build();
        if (multiFileTracklist && !tracks.isEmpty()) {
            List<MediaItem> items = new ArrayList<>(tracks.size());
            for (ArchiveTrack t : tracks) {
                String uri = t.hasAudioUrl() ? t.audioUrl : audioAddress;
                items.add(MediaItem.fromUri(android.net.Uri.parse(uri)));
            }
            player.setMediaItems(items);
        } else {
            player.setMediaItem(MediaItem.fromUri(android.net.Uri.parse(audioAddress)));
        }
        player.prepare();
        AppLog.i(TAG, "DIAG what=archive_playback source=" + episode.source.key
                + " station=" + episode.station + " resumeMs=" + resumePositionMs
                + " offsetSeconds=" + episode.offsetSeconds
                + " windowMs=" + episode.broadcastDateMs
                + " address=" + android.net.Uri.parse(audioAddress).getHost());
        player.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                showTheButtonOfThePlayback();
                onArchivePlaybackStateChanged(isPlaying);
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                showTheButtonOfThePlayback();
                if (state == Player.STATE_ENDED) {
                    onArchivePlaybackStateChanged(false);
                }
            }
        });
        // The broadcast begins at the remembered place; without one the
        // hour of KEXP begins where its chunk starts the requested hour,
        // not at the first second of the chunk.
        long startMs = resumePositionMs > 0L ? resumePositionMs : episode.offsetSeconds * 1000L;
        if (startMs > 0L) {
            player.seekTo(startMs);
        }
        if (resumePositionMs > 0L) {
            Toast.makeText(this, getString(R.string.archives_resumed,
                    ArchiveTracklist.formatTheTime(resumePositionMs)), Toast.LENGTH_SHORT).show();
        }
        player.play();
        showTheButtonOfThePlayback();
    }

    /** Starts the playback, or stops it when it plays. */
    private void toggleThePlayback() {
        if (player == null) {
            return;
        }
        if (player.isPlaying()) {
            player.pause();
        } else {
            player.play();
        }
        showTheButtonOfThePlayback();
    }

    /** The button says what it will do. */
    private void showTheButtonOfThePlayback() {
        boolean playing = player != null && player.isPlaying();
        playButton.setImageResource(playing ? R.drawable.ic_pause_24dp : R.drawable.ic_play_arrow_24dp);
        int playLabel = episode.source != null && episode.source.isPodcast()
                ? R.string.archives_play_episode : R.string.archives_play;
        playButton.setContentDescription(getString(playing
                ? R.string.archives_pause : playLabel));
    }

    /** Tells the time and the bar where they are, and remembers the place. */
    private void tick() {
        if (player != null && !seeking) {
            long position = Math.max(0L, player.getCurrentPosition());
            long duration = player.getDuration();
            // The values are written only when the user sees a change: a
            // text or a bar that is set again with the same value still
            // sends a window-content event, and a screen that sends them
            // twice a second can neither be read by the checks of the
            // workspace nor be spoken quietly by a screen reader.
            if (duration > 0L) {
                // The bar moves in whole seconds: a bar that changes every
                // half second sends an event every half second, and the
                // checks of the workspace can then never read the window.
                long maxSeconds = Math.min(Integer.MAX_VALUE, duration / 1000L);
                long progressSeconds = Math.min(Integer.MAX_VALUE, position / 1000L);
                if (seekBar.getMax() != maxSeconds) {
                    seekBar.setMax((int) maxSeconds);
                }
                if (seekBar.getProgress() != progressSeconds) {
                    seekBar.setProgress((int) progressSeconds);
                }
                String text = getString(R.string.recording_timeline_position,
                        ArchiveTracklist.formatTheTime(position),
                        ArchiveTracklist.formatTheTime(duration));
                if (!text.contentEquals(positionView.getText())) {
                    positionView.setText(text);
                }
            } else {
                String text = ArchiveTracklist.formatTheTime(position);
                if (!text.contentEquals(positionView.getText())) {
                    positionView.setText(text);
                }
            }
            publishTheSongAt(position);
            if (++savedTicks >= SAVE_EVERY_TICKS) {
                savedTicks = 0;
                saveThePlaceOfTheListener();
            }
            if (player.isPlaying()) {
                pollTheRecognition();
            }
        }
        handler.postDelayed(this::tick, TICK_MILLIS);
    }

    /** Writes the place of the listener into the row of the broadcast. */
    private void saveThePlaceOfTheListener() {
        if (player != null && episode != null) {
            repository.savePosition(episode.savedId(), Math.max(0L, player.getCurrentPosition()));
        }
    }

    /** The song that is heard now, out of the tracklist or out of the audio. */
    private void publishTheSongAt(long positionMs) {
        ArchiveTrack heard;
        if (multiFileTracklist && player != null) {
            int idx = player.getCurrentMediaItemIndex();
            heard = (idx >= 0 && idx < tracks.size()) ? tracks.get(idx) : null;
        } else {
            heard = ArchiveTracklist.entryAt(tracks, positionMs);
        }
        if (heard != activeTrack) {
            activeTrack = heard;
            trackAdapter.setActive(heard);
            if (heard != null) {
                recognizedTrackActive = false;
                recognizedView.setVisibility(View.GONE);
                String key = heard.hasOffset()
                        ? episode.savedId() + "#" + heard.offsetSeconds
                        : episode.savedId() + "#track" + tracks.indexOf(heard);
                scrobbleTheSong(heard.artist, heard.title, key, heard.artworkUrl);
                if (mediaSession != null) {
                    String album = heard.album != null && !heard.album.isEmpty()
                            ? heard.album : episode.showTitle;
                    androidx.media3.common.MediaMetadata model =
                            MediaMetadataFactory.buildMediaMetadata(heard.title, heard.artist, album);
                    mediaSession.setMetadata(MediaMetadataFactory.toMediaMetadataCompat(model, null));
                }
            }
        }
        if (activeTrack != null) {
            tickTheScrobblers();
        }
    }

    /** Goes to the place at which a song begins, or switches to that song in a multi-file archive. */
    private void goToTheTrack(@NonNull ArchiveTrack track) {
        if (player == null || !track.isSelectable()) {
            return;
        }
        srmConfirmation = new SrmConfirmation();
        if (track.hasAudioUrl()) {
            int index = tracks.indexOf(track);
            if (index < 0) {
                return;
            }
            attachMultiFilePlaylistToPlayer();
            if (index < player.getMediaItemCount()) {
                AppLog.i(TAG, "DIAG what=archive_track_select index=" + index
                        + " title=" + track.title);
                player.seekTo(index, 0L);
                player.play();
                showTheButtonOfThePlayback();
                publishTheSongAt(0L);
            }
            return;
        }
        long targetMs = track.offsetSeconds * 1000L;
        AppLog.i(TAG, "DIAG what=archive_seek targetMs=" + targetMs
                + " beforeMs=" + player.getCurrentPosition());
        player.seekTo(targetMs);
        player.play();
        showTheButtonOfThePlayback();
    }

    /** The recognition of the song that plays when the source documents none. */
    private void pollTheRecognition() {
        if (!srmAvailable || srmTap == null) {
            return;
        }
        if (activeTrack != null) {
            // The playlist of the broadcast documents the song that plays;
            // the recognition has nothing to add to it.
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (srmProvider != null || now < nextSrmWindow) {
            return;
        }
        SrmAudioTap.Window window = srmTap.take();
        if (window == null) {
            srmTap.arm();
            return;
        }
        srmTap.arm();
        long windowPower = 0L;
        for (short sample : window.pcm) {
            windowPower += (long) sample * sample;
        }
        int windowRms = (int) Math.sqrt(windowPower / Math.max(1, window.pcm.length));
        AppLog.i(TAG, "DIAG what=archive_srm window=ready samples=" + window.pcm.length
                + " rate=" + window.rate + " rms=" + windowRms);
        SrmProvider provider = new SrmProvider(
                MetadataHttpClient.build(((RadioDroidApp) getApplication()).getHttpClient()));
        srmProvider = provider;
        final long generation = srmGeneration;
        final long id = ++srmWindowId;
        final SrmAudioTap.Window theWindow = window;
        srmExecutor.execute(() -> {
            SrmConfirmation.Match answer = null;
            boolean unavailable = false;
            try {
                answer = provider.recognize(theWindow);
            } catch (Exception | LinkageError failure) {
                unavailable = true;
                AppLog.w(TAG, "DIAG what=archive_srm provider_exception="
                        + failure.getClass().getSimpleName());
            }
            final SrmConfirmation.Match result = answer;
            final boolean failed = unavailable;
            runOnUiThread(() -> {
                if (generation != srmGeneration || isDestroyed()) {
                    return;
                }
                srmProvider = null;
                srmFailures = failed ? Math.min(4, srmFailures + 1) : 0;
                nextSrmWindow = android.os.SystemClock.elapsedRealtime()
                        + Math.max(10_000L << srmFailures, provider.retryAfterMs);
                AppLog.i(TAG, "DIAG what=archive_srm result=" + (failed ? "provider_error"
                        : result == null ? "no_match" : "match")
                        + " id=" + id + " rms=" + windowRms);
                if (player == null || !player.isPlaying()) {
                    return;
                }
                SrmConfirmation.Match confirmed = srmConfirmation.observe(
                        id, theWindow.start, theWindow.end, result);
                if (confirmed == null) {
                    if (result != null) {
                        AppLog.i(TAG, "DIAG what=archive_srm candidate_waiting id=" + id);
                    }
                    return;
                }
                AppLog.i(TAG, "DIAG what=archive_srm confirmed id=" + id
                        + " title=" + confirmed.title + " artist=" + confirmed.artist);
                publishTheRecognizedSong(confirmed);
            });
        });
    }

    /** Shows a twice-confirmed song and scrobbles it like a song of the tracklist. */
    private void publishTheRecognizedSong(@NonNull SrmConfirmation.Match confirmed) {
        recognizedTrackActive = true;
        recognizedView.setVisibility(View.VISIBLE);
        recognizedView.setText(getString(R.string.archives_recognized,
                confirmed.artist, confirmed.title));
        scrobbleTheSong(confirmed.artist, confirmed.title,
                episode.savedId() + "#srm-" + confirmed.id + "-" + (long) confirmed.offsetSeconds,
                null);
        if (mediaSession != null) {
            androidx.media3.common.MediaMetadata model =
                    MediaMetadataFactory.buildMediaMetadata(confirmed.title, confirmed.artist,
                            episode.showTitle);
            mediaSession.setMetadata(MediaMetadataFactory.toMediaMetadataCompat(model, null));
        }
    }

    /** Tells the scrobblers that a song of the broadcast has begun. */
    private void scrobbleTheSong(@NonNull String artist, @NonNull String title,
                                 @NonNull String broadcastId, @Nullable String artworkUrl) {
        long now = System.currentTimeMillis();
        if (lfmScrobbler != null) {
            lfmScrobbler.onTrackChanged(artist, title, episode.showTitle, broadcastId, now, now);
            lfmScrobbler.onPlaybackChanged(true, now);
        }
        if (listenBrainzScrobbler != null) {
            listenBrainzScrobbler.onTrackChanged(artist, title, episode.showTitle, broadcastId, now, now);
            listenBrainzScrobbler.onPlaybackChanged(true, now);
        }
    }

    /** Keeps the scrobblers up to date while a song plays. */
    private void tickTheScrobblers() {
        long now = System.currentTimeMillis();
        if (lfmScrobbler != null) {
            lfmScrobbler.tick(now);
        }
        if (listenBrainzScrobbler != null) {
            listenBrainzScrobbler.tick(now);
        }
    }

    /** The state of the playback, told to the session and the scrobblers. */
    private void onArchivePlaybackStateChanged(boolean playing) {
        long now = System.currentTimeMillis();
        AppLog.i(TAG, "DIAG what=archive_state playing=" + playing
                + " positionMs=" + (player != null ? player.getCurrentPosition() : 0L));
        if (lfmScrobbler != null) {
            lfmScrobbler.onPlaybackChanged(playing, now);
        }
        if (listenBrainzScrobbler != null) {
            listenBrainzScrobbler.onPlaybackChanged(playing, now);
        }
        if (mediaSession != null) {
            long pos = player != null ? Math.max(0L, player.getCurrentPosition()) : 0L;
            int state = playing ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED;
            mediaSession.setPlaybackState(new PlaybackStateCompat.Builder()
                    .setState(state, pos, playing ? 1.0f : 0.0f)
                    .setActions(PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PAUSE)
                    .build());
            mediaSession.setActive(playing);
        }
        if (playing) {
            saveThePlaceOfTheListener();
        } else if (recognizedTrackActive) {
            recognizedTrackActive = false;
        }
    }

    /** The favourite mark of the broadcast. */
    private void showTheFavoriteMark(boolean isFavorite) {
        favorite = isFavorite;
        favoriteButton.setImageResource(favorite
                ? R.drawable.ic_star_black_24dp : R.drawable.ic_star_border_24dp);
        favoriteButton.setContentDescription(getString(favorite
                ? R.string.archives_favorite_remove : R.string.archives_favorite_add));
    }

    /** The favourite button marks the broadcast or takes the mark away. */
    private void toggleTheFavorite() {
        boolean next = !favorite;
        repository.setFavorite(episode, next);
        showTheFavoriteMark(next);
        Toast.makeText(this, next
                ? R.string.archives_favorite_added : R.string.archives_favorite_removed,
                Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @NonNull
    private String thePositionText(long millis) {
        return ArchiveTracklist.formatTheTime(millis);
    }
}
