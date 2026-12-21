/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.ui;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.recording.DataRecording;
import net.programmierecke.radiodroid2.recording.RecordingTimeline;
import net.programmierecke.radiodroid2.recording.RecordingTimelineStore;
import net.programmierecke.radiodroid2.service.MediaMetadataFactory;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmApiClient;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmScrobbler;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmSettings;
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzApiClient;
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzScrobbler;
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The screen of the songs of a recording.
 *
 * <p>A recording of a radio show is a long file, and the file itself says
 * nothing about the songs that are in it. The app writes the list of the
 * songs next to the recording, and this screen shows that list and plays the
 * recording.</p>
 *
 * <p>The moment of a song is the moment at which the song is really heard in
 * the recording: the times come from the frames of the file of the recording
 * and not from the clock of the phone. A tap on a song therefore goes to the
 * place where the song begins.</p>
 *
 * <p>The player is a plain one: the app plays the recording of the phone, and
 * the player of the app does not know about it. The recording is a file of
 * the device, and it is played without the network.</p>
 */
public class ActivityRecordingTimeline extends AppCompatActivity {

    private static final String TAG = "RecordingTimeline";

    /** The address of the recording. */
    public static final String EXTRA_URI = "recordingUri";

    /** The name of the file of the recording. */
    public static final String EXTRA_NAME = "recordingName";

    /** The kind of the file of the recording. */
    public static final String EXTRA_MIME_TYPE = "recordingMimeType";

    /** How often the bar of the time is told the time. */
    private static final long TICK_MILLIS = 500L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<RecordingTimeline.Entry> songs = new ArrayList<>();
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private final ExecutorService scrobbleExecutor = Executors.newSingleThreadExecutor();

    private ExoPlayer player;
    private MediaSessionCompat mediaSession;
    private LfmScrobbler lfmScrobbler;
    private ListenBrainzScrobbler listenBrainzScrobbler;
    private RecordingTimeline.Entry activeSong;
    private String recordingLabel = "";
    private SeekBar seekBar;
    private TextView positionView;
    private TextView emptyView;
    private SongAdapter adapter;
    private boolean seeking = false;

    /**
     * The intent that opens the screen.
     *
     * @param context the context of the app.
     * @param uri     the address of the recording.
     * @param name    the name of the file of the recording.
     * @param mimeType the kind of the file of the recording, may be null.
     * @return the intent.
     */
    @NonNull
    public static Intent theIntent(@NonNull Context context, @NonNull Uri uri,
                                   @Nullable String name, @Nullable String mimeType) {
        final Intent intent = new Intent(context, ActivityRecordingTimeline.class);
        intent.putExtra(EXTRA_URI, uri.toString());
        if (name != null) {
            intent.putExtra(EXTRA_NAME, name);
        }
        if (mimeType != null) {
            intent.putExtra(EXTRA_MIME_TYPE, mimeType);
        }
        return intent;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recording_timeline);

        final Toolbar toolbar = findViewById(R.id.toolbarRecording);
        toolbar.setTitle(R.string.recording_timeline_title);
        toolbar.setNavigationOnClickListener(view -> finish());
        setSupportActionBar(toolbar);

        final TextView nameView = findViewById(R.id.textViewRecordingName);
        final String name = getIntent().getStringExtra(EXTRA_NAME);
        recordingLabel = (name == null || name.isEmpty())
                ? getString(R.string.recording_timeline_title) : name;
        nameView.setText(recordingLabel);

        seekBar = findViewById(R.id.seekBarRecording);
        positionView = findViewById(R.id.textViewPosition);
        emptyView = findViewById(R.id.textViewEmpty);

        final ImageButton playButton = findViewById(R.id.buttonPlay);
        playButton.setOnClickListener(view -> toggleThePlayback());

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    positionView.setText(thePosition(progress));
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
                    player.seekTo(bar.getProgress());
                }
            }
        });

        final RecyclerView list = findViewById(R.id.recyclerViewSongs);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SongAdapter();
        list.setAdapter(adapter);

        readTheSongs();
        setupPlaybackSessionAndScrobblers();
        makeThePlayer();
    }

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

    @Override
    protected void onStart() {
        super.onStart();
        handler.post(this::tick);
    }

    @Override
    protected void onStop() {
        handler.removeCallbacksAndMessages(null);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        reader.shutdownNow();
        scrobbleExecutor.shutdownNow();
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

    /**
     * Reads the list of the songs of the recording.
     *
     * <p>The list is in a file next to the recording, and the reading of it
     * takes its time. The work runs on a thread of its own, and the screen
     * is filled when it is done.</p>
     */
    private void readTheSongs() {
        final DataRecording recording = theRecordingFromTheIntent();
        reader.execute(() -> {
            final RecordingTimeline timeline =
                    RecordingTimelineStore.readTheSongs(this, recording);
            handler.post(() -> showTheSongs(timeline));
        });
    }

    /**
     * The recording that the screen is about.
     */
    @NonNull
    private DataRecording theRecordingFromTheIntent() {
        final DataRecording recording = new DataRecording();
        final String name = getIntent().getStringExtra(EXTRA_NAME);
        recording.Name = (name == null) ? "" : name;
        recording.MimeType = getIntent().getStringExtra(EXTRA_MIME_TYPE);
        return recording;
    }

    /**
     * Shows the songs of the recording.
     */
    private void showTheSongs(@NonNull RecordingTimeline timeline) {
        songs.clear();
        songs.addAll(timeline.getEntries());
        adapter.notifyDataSetChanged();
        if (songs.isEmpty()) {
            emptyView.setVisibility(View.VISIBLE);
        } else {
            emptyView.setVisibility(View.GONE);
        }
    }

    /**
     * Makes the player of the recording.
     */
    private void makeThePlayer() {
        final String address = getIntent().getStringExtra(EXTRA_URI);
        if (address == null || address.isEmpty()) {
            Toast.makeText(this, R.string.recording_timeline_cannot_play, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        try {
            player = new ExoPlayer.Builder(this).build();
            player.setMediaItem(MediaItem.fromUri(Uri.parse(address)));
            player.prepare();
            player.addListener(new Player.Listener() {
                @Override
                public void onIsPlayingChanged(boolean isPlaying) {
                    showTheButtonOfThePlayback();
                    onRecordingPlaybackStateChanged(isPlaying);
                }

                @Override
                public void onPlaybackStateChanged(int state) {
                    showTheButtonOfThePlayback();
                    if (state == Player.STATE_ENDED) {
                        onRecordingPlaybackStateChanged(false);
                    }
                }
            });
        } catch (Exception failure) {
            AppLog.w(TAG, "The recording cannot be played: " + failure.getMessage());
            Toast.makeText(this, R.string.recording_timeline_cannot_play, Toast.LENGTH_LONG).show();
            finish();
        }
    }

    /**
     * Starts the recording, or stops it when it plays.
     */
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

    /**
     * The button says what it will do.
     */
    private void showTheButtonOfThePlayback() {
        final ImageButton button = findViewById(R.id.buttonPlay);
        final boolean playing = (player != null) && player.isPlaying();
        button.setImageResource(playing ? R.drawable.ic_pause_24dp : R.drawable.ic_play_arrow_24dp);
        button.setContentDescription(getString(playing
                ? R.string.recording_timeline_pause : R.string.recording_timeline_play));
    }

    /**
     * Tells the time of the recording and the bar of the time where they are.
     */
    private void tick() {
        if (player != null && !seeking) {
            final long position = Math.max(0L, player.getCurrentPosition());
            final long duration = player.getDuration();
            if (duration > 0L) {
                seekBar.setMax((int) Math.min(Integer.MAX_VALUE, duration));
                seekBar.setProgress((int) Math.min(Integer.MAX_VALUE, position));
                positionView.setText(getString(R.string.recording_timeline_position,
                        RecordingTimeline.formatTheTime(position),
                        RecordingTimeline.formatTheTime(duration)));
            } else {
                positionView.setText(RecordingTimeline.formatTheTime(position));
            }
            if (player.isPlaying()) {
                publishActiveSong(position);
            }
        }
        handler.postDelayed(this::tick, TICK_MILLIS);
    }

    private void onRecordingPlaybackStateChanged(boolean playing) {
        final long now = System.currentTimeMillis();
        if (lfmScrobbler != null) {
            lfmScrobbler.onPlaybackChanged(playing, now);
        }
        if (listenBrainzScrobbler != null) {
            listenBrainzScrobbler.onPlaybackChanged(playing, now);
        }
        if (mediaSession != null) {
            final long pos = player != null ? Math.max(0L, player.getCurrentPosition()) : 0L;
            final int state = playing ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED;
            mediaSession.setPlaybackState(new PlaybackStateCompat.Builder()
                    .setState(state, pos, playing ? 1.0f : 0.0f)
                    .setActions(PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PAUSE)
                    .build());
            mediaSession.setActive(playing);
        }
        if (playing && player != null) {
            publishActiveSong(Math.max(0L, player.getCurrentPosition()));
        }
    }

    private void publishActiveSong(long positionMillis) {
        final RecordingTimeline.Entry entry = RecordingTimeline.entryAt(songs, positionMillis);
        final long now = System.currentTimeMillis();
        if (entry != activeSong) {
            activeSong = entry;
            if (entry != null) {
                if (mediaSession != null) {
                    final androidx.media3.common.MediaMetadata model =
                            MediaMetadataFactory.buildMediaMetadata(entry.title, entry.artist, recordingLabel);
                    mediaSession.setMetadata(MediaMetadataFactory.toMediaMetadataCompat(model, null));
                    mediaSession.setPlaybackState(new PlaybackStateCompat.Builder()
                            .setState(PlaybackStateCompat.STATE_PLAYING, positionMillis, 1.0f)
                            .setActions(PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PAUSE)
                            .build());
                    mediaSession.setActive(true);
                }
                final String broadcastId = recordingLabel + "#" + entry.offsetMillis;
                if (lfmScrobbler != null) {
                    lfmScrobbler.onTrackChanged(entry.artist, entry.title, recordingLabel, broadcastId, now, now);
                    lfmScrobbler.onPlaybackChanged(true, now);
                }
                if (listenBrainzScrobbler != null) {
                    listenBrainzScrobbler.onTrackChanged(entry.artist, entry.title, recordingLabel, broadcastId, now, now);
                    listenBrainzScrobbler.onPlaybackChanged(true, now);
                }
            }
        }
        if (activeSong != null) {
            if (lfmScrobbler != null) {
                lfmScrobbler.tick(now);
            }
            if (listenBrainzScrobbler != null) {
                listenBrainzScrobbler.tick(now);
            }
        }
    }

    /**
     * The time as the user reads it.
     */
    @NonNull
    private String thePosition(long millis) {
        return RecordingTimeline.formatTheTime(millis);
    }

    /**
     * The songs of the recording, one under the other.
     */
    private final class SongAdapter extends RecyclerView.Adapter<SongViewHolder> {

        @NonNull
        @Override
        public SongViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_recording_song, parent, false);
            return new SongViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull SongViewHolder holder, int position) {
            holder.bind(songs.get(position));
        }

        @Override
        public void onViewRecycled(@NonNull SongViewHolder holder) {
            holder.displayedSong = null;
            super.onViewRecycled(holder);
        }

        @Override
        public int getItemCount() {
            return songs.size();
        }
    }

    /**
     * One song of the recording.
     */
    private final class SongViewHolder extends RecyclerView.ViewHolder {

        private final android.widget.ImageView coverView;
        private RecordingTimeline.Entry displayedSong;
        private final TextView timeView;
        private final TextView titleView;
        private final TextView artistView;

        SongViewHolder(@NonNull View itemView) {
            super(itemView);
            coverView = itemView.findViewById(R.id.recordingSongArtwork);
            timeView = itemView.findViewById(R.id.textViewSongTime);
            titleView = itemView.findViewById(R.id.textViewSongTitle);
            artistView = itemView.findViewById(R.id.textViewSongArtist);
        }

        void bind(@NonNull RecordingTimeline.Entry entry) {
            displayedSong = entry;
            net.programmierecke.radiodroid2.utils.ImageLoader.loadTrackArtwork(coverView, null, null);
            if (!entry.artist.isEmpty()) {
                ((net.programmierecke.radiodroid2.RadioDroidApp) getApplication())
                        .getTrackHistoryRepository().findTrackCover(entry.artist, entry.title,
                                cover -> handler.post(() -> {
                                    if (!isDestroyed() && displayedSong == entry && cover != null) {
                                        net.programmierecke.radiodroid2.utils.ImageLoader.loadTrackArtwork(
                                                coverView, cover, null);
                                    }
                                }));
            }
            timeView.setText(RecordingTimeline.formatTheTime(entry.offsetMillis));
            titleView.setText(entry.title);
            if (entry.artist.isEmpty()) {
                artistView.setVisibility(View.GONE);
            } else {
                artistView.setVisibility(View.VISIBLE);
                artistView.setText(entry.artist);
            }
            itemView.setOnClickListener(view -> goToTheSong(entry));
        }
    }

    /**
     * Goes to the place at which the song begins.
     *
     * <p>The moment of the song is the moment at which the song is really
     * heard in the recording, so the player goes there and plays from
     * there.</p>
     */
    private void goToTheSong(@NonNull RecordingTimeline.Entry entry) {
        if (player == null) {
            return;
        }
        player.seekTo(entry.offsetMillis);
        player.play();
        showTheButtonOfThePlayback();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
