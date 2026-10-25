/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.lyrics;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.station.live.TrackTitleSplitter;

import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * The sheet that shows the lyrics of the track that is playing.
 *
 * <p>The lookup runs on a background thread, the result is applied on the
 * main thread. The sheet can be closed while the lookup is still running, so
 * every update of the views checks that the fragment is still attached.</p>
 */
public class LyricsSheet extends BottomSheetDialogFragment {

    public static final String FRAGMENT_TAG = "lyrics_sheet";

    private static final String TAG = "LyricsSheet";

    private static final String ARG_ARTIST = "lyrics_artist";
    private static final String ARG_TRACK = "lyrics_track";
    private static final String ARG_DURATION = "lyrics_duration";

    /** The one and only repository, so that its cache is shared. */
    private static LyricsRepository repository;

    /** The thread that does the network lookup. */
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(@NonNull Runnable runnable) {
            Thread thread = new Thread(runnable, "lyrics-lookup");
            thread.setDaemon(true);
            return thread;
        }
    });

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private TextView textViewLyricsTrack;
    private TextView textViewLyrics;
    private TextView textViewLyricsMessage;
    private ProgressBar progressBarLyrics;

    private String artist = "";
    private String track = "";
    private Integer durationSeconds;

    /**
     * Creates the sheet for a track.
     *
     * @param artist           the artist as reported by the station, may be empty.
     * @param track            the track title as reported by the station.
     * @param durationSeconds  the length of the track, when it is known.
     */
    @NonNull
    public static LyricsSheet newInstance(@Nullable String artist, @Nullable String track,
                                          @Nullable Integer durationSeconds) {
        LyricsSheet sheet = new LyricsSheet();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_ARTIST, artist == null ? "" : artist);
        arguments.putString(ARG_TRACK, track == null ? "" : track);
        if (durationSeconds != null && durationSeconds > 0) {
            arguments.putInt(ARG_DURATION, durationSeconds);
        }
        sheet.setArguments(arguments);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.dialog_lyrics, container, false);

        textViewLyricsTrack = view.findViewById(R.id.textViewLyricsTrack);
        textViewLyrics = view.findViewById(R.id.textViewLyrics);
        textViewLyricsMessage = view.findViewById(R.id.textViewLyricsMessage);
        progressBarLyrics = view.findViewById(R.id.progressBarLyrics);

        Bundle arguments = getArguments();
        artist = arguments == null ? "" : arguments.getString(ARG_ARTIST, "");
        track = arguments == null ? "" : arguments.getString(ARG_TRACK, "");
        int duration = arguments == null ? -1 : arguments.getInt(ARG_DURATION, -1);
        durationSeconds = duration > 0 ? duration : null;

        textViewLyricsTrack.setText(TrackTitleSplitter.formatTrackAndArtist(track, artist));

        startLookup();

        return view;
    }

    @Override
    public void onDestroyView() {
        textViewLyricsTrack = null;
        textViewLyrics = null;
        textViewLyricsMessage = null;
        progressBarLyrics = null;
        super.onDestroyView();
    }

    /**
     * Starts the lookup of the lyrics, unless the station did not report a
     * track at all.
     */
    private void startLookup() {
        if (LyricsSheetState.initialState(artist, track) == LyricsSheetState.State.NO_TRACK) {
            // Without an artist and a title there is nothing to look up.
            showMessage(getString(R.string.lyrics_not_found));
            return;
        }

        showLoading();

        final String requestedArtist = artist;
        final String requestedTrack = track;
        final Integer requestedDuration = durationSeconds;
        final WeakReference<LyricsSheet> sheetReference = new WeakReference<>(this);

        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                LyricsResult result = null;
                try {
                    result = getRepository().getLyrics(requestedArtist, requestedTrack, requestedDuration);
                } catch (Exception e) {
                    if (BuildConfig.DEBUG) {
                        AppLog.w(TAG, "the lyrics lookup failed", e);
                    }
                }

                final LyricsResult fetchedResult = result;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        LyricsSheet sheet = sheetReference.get();
                        if (sheet != null) {
                            sheet.showResult(requestedArtist, requestedTrack, fetchedResult);
                        }
                    }
                });
            }
        });
    }

    /**
     * Shows the result of the lookup.
     */
    private void showResult(@NonNull String requestedArtist, @NonNull String requestedTrack,
                            @Nullable LyricsResult result) {
        if (!isAdded() || getView() == null) {
            // The sheet was closed while the lookup was running.
            return;
        }

        LyricsSheetState.State state =
                LyricsSheetState.stateAfterLookup(requestedArtist, requestedTrack, result);
        if (state != LyricsSheetState.State.FOUND) {
            showMessage(getString(R.string.lyrics_not_found));
            return;
        }

        if (progressBarLyrics != null) {
            progressBarLyrics.setVisibility(View.GONE);
        }
        if (textViewLyricsMessage != null) {
            textViewLyricsMessage.setVisibility(View.GONE);
        }
        if (textViewLyrics != null) {
            if (result != null && result.instrumental) {
                textViewLyrics.setText(R.string.lyrics_instrumental);
            } else {
                textViewLyrics.setText(LyricsSheetState.lyricsText(result));
            }
            textViewLyrics.setVisibility(View.VISIBLE);
        }
    }

    private void showLoading() {
        if (textViewLyrics != null) {
            textViewLyrics.setVisibility(View.GONE);
        }
        if (textViewLyricsMessage != null) {
            textViewLyricsMessage.setText(R.string.lyrics_loading);
            textViewLyricsMessage.setVisibility(View.VISIBLE);
        }
        if (progressBarLyrics != null) {
            progressBarLyrics.setVisibility(View.VISIBLE);
        }
    }

    private void showMessage(@NonNull String message) {
        if (progressBarLyrics != null) {
            progressBarLyrics.setVisibility(View.GONE);
        }
        if (textViewLyrics != null) {
            textViewLyrics.setVisibility(View.GONE);
        }
        if (textViewLyricsMessage != null) {
            textViewLyricsMessage.setText(message);
            textViewLyricsMessage.setVisibility(View.VISIBLE);
        }
    }

    /**
     * The shared repository, so that the lyrics of a track are only looked up
     * once.
     */
    @NonNull
    private static synchronized LyricsRepository getRepository() {
        if (repository == null) {
            repository = LyricsRepository.createDefault();
        }
        return repository;
    }
}
