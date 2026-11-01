package net.programmierecke.radiodroid2.station.add;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The screen that adds a station to the app.
 *
 * <p>The user writes the address of a stream or the address of the page of a
 * station and the app finds the sound of the station. The steps of the search
 * are shown while the app works, so that the user sees that the app is busy
 * and how far it has come.</p>
 *
 * <p>When the search finds more than one stream, the user is asked which one
 * is meant. The app never chooses on its own, because the branches of one
 * network publish the same page of their brand and a guess could easily be a
 * station of another country.</p>
 */
public class FragmentAddStation extends Fragment {

    private static final String TAG = "FragmentAddStation";

    /** The name of the argument that holds an address that was shared. */
    public static final String ARG_URL = "url";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService executor;

    private com.google.android.material.textfield.TextInputEditText urlInput;
    private com.google.android.material.textfield.TextInputEditText nameInput;
    private Button addButton;
    private ProgressBar progress;
    private TextView status;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_add_station, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        urlInput = view.findViewById(R.id.addStationUrl);
        nameInput = view.findViewById(R.id.addStationName);
        addButton = view.findViewById(R.id.addStationButton);
        progress = view.findViewById(R.id.addStationProgress);
        status = view.findViewById(R.id.addStationStatus);

        executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "RadioDroidAddStation");
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        });

        addButton.setOnClickListener(v -> startSearch());

        // An address that was shared by another app comes into the field, so
        // that the user only has to press the button.
        String shared = getArguments() == null ? null : getArguments().getString(ARG_URL);
        if (shared != null && !shared.trim().isEmpty()) {
            urlInput.setText(shared.trim());
        }
    }

    @Override
    public void onDestroyView() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        super.onDestroyView();
    }

    /**
     * Looks for the stream of the station that the user wrote down.
     */
    private void startSearch() {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final String typed = urlInput.getText().toString().trim();
        if (typed.isEmpty()) {
            urlInput.setError(getString(R.string.add_station_error_no_address));
            return;
        }
        final String givenName = nameInput.getText().toString().trim();

        setBusy(true);
        setStatus(getString(R.string.add_station_step_checking_url));

        final ExecutorService runner = executor;
        if (runner == null) {
            return;
        }
        runner.execute(() -> {
            Resolution resolution;
            try {
                RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
                AndroidResolverEnvironment environment =
                        new AndroidResolverEnvironment(context, app.getHttpClient());
                StationUrlResolver resolver = new StationUrlResolver(environment);
                resolution = resolver.resolve(typed, stage -> mainHandler.post(() -> {
                    if (isAdded()) {
                        setStatus(textOfStage(stage));
                    }
                }));
            } catch (Exception e) {
                AppLog.w(TAG, "the search for the stream failed: " + e.getMessage());
                resolution = Resolution.notFound("error", false);
            }

            final Resolution result = resolution;
            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                setBusy(false);
                showResult(result, givenName);
            });
        });
    }

    /**
     * Shows what the search found.
     *
     * @param resolution what the search found.
     * @param givenName  the name that the user gave.
     */
    private void showResult(@NonNull Resolution resolution, @NonNull String givenName) {
        switch (resolution.outcome) {
            case FOUND: {
                StreamCandidate candidate = resolution.candidates.get(0);
                DataRadioStation station = ManualStationWriter.stationOf(candidate, givenName);
                if (station == null) {
                    setStatus(getString(R.string.add_station_error_no_stream));
                    return;
                }
                Context context = getContext();
                if (context == null) {
                    return;
                }
                ManualStationWriter.add(context, station, (added, name) -> {
                    setStatus(getString(added
                            ? R.string.add_station_added
                            : R.string.add_station_already_there, name));
                    if (added) {
                        if (urlInput != null) {
                            urlInput.setText("");
                        }
                        if (nameInput != null) {
                            nameInput.setText("");
                        }
                    }
                });
                break;
            }
            case AMBIGUOUS:
                askWhichStream(resolution.candidates, givenName);
                break;
            case NOT_FOUND:
            default:
                if (resolution.tlsBlocked) {
                    setStatus(getString(R.string.add_station_error_tls));
                } else {
                    setStatus(getString(R.string.add_station_error_no_stream));
                }
                break;
        }
    }

    /**
     * Asks the user which of the streams that were found is meant.
     *
     * @param candidates the streams that were found.
     * @param givenName  the name that the user gave.
     */
    private void askWhichStream(@NonNull List<StreamCandidate> candidates, @NonNull String givenName) {
        final Context context = getContext();
        if (context == null || candidates.isEmpty()) {
            return;
        }
        String[] labels = new String[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            labels[i] = candidates.get(i).getDisplayName() + "\n" + originTextOf(candidates.get(i));
        }
        new AlertDialog.Builder(context)
                .setTitle(R.string.add_station_choose_title)
                .setMessage(R.string.add_station_choose_message)
                .setItems(labels, (dialog, which) -> {
                    StreamCandidate candidate = candidates.get(which);
                    DataRadioStation station = ManualStationWriter.stationOf(candidate, givenName);
                    if (station == null) {
                        setStatus(getString(R.string.add_station_error_no_stream));
                        return;
                    }
                    ManualStationWriter.add(context, station, (added, name) -> {
                        setStatus(getString(added
                                ? R.string.add_station_added
                                : R.string.add_station_already_there, name));
                        if (added) {
                            if (urlInput != null) {
                                urlInput.setText("");
                            }
                            if (nameInput != null) {
                                nameInput.setText("");
                            }
                        }
                    });
                })
                .setNegativeButton(R.string.no, null)
                .show();
    }

    /**
     * The text that says where a stream was found.
     */
    @NonNull
    private String originTextOf(@NonNull StreamCandidate candidate) {
        int text;
        switch (candidate.origin) {
            case PAGE: text = R.string.add_station_candidate_from_page; break;
            case SCRIPT: text = R.string.add_station_candidate_from_script; break;
            case PANEL: text = R.string.add_station_candidate_from_panel; break;
            case EMBED: text = R.string.add_station_candidate_from_embed; break;
            case DIRECTORY: text = R.string.add_station_candidate_from_directory; break;
            case TYPED:
            default: return candidate.streamUrl;
        }
        return getString(text);
    }

    /**
     * The text of a step of the search.
     */
    @NonNull
    private String textOfStage(@NonNull ResolverStage stage) {
        switch (stage) {
            case CHECKING_URL: return getString(R.string.add_station_step_checking_url);
            case FINDING_STATION: return getString(R.string.add_station_step_finding_station);
            case TESTING_STREAMS: return getString(R.string.add_station_step_testing_streams);
            case READY: return getString(R.string.add_station_step_ready);
            case FAILED:
            default: return getString(R.string.add_station_step_failed);
        }
    }

    /**
     * Shows the button as busy, so that the app is not asked twice at once.
     */
    private void setBusy(boolean busy) {
        if (addButton != null) {
            addButton.setEnabled(!busy);
        }
        if (progress != null) {
            progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        }
    }

    /**
     * Shows the step that the app is at.
     */
    private void setStatus(@NonNull String text) {
        if (status != null) {
            status.setVisibility(View.VISIBLE);
            status.setText(text);
        }
    }

    /**
     * Makes a screen that adds a station.
     *
     * @param url the address that was shared, may be null.
     * @return the screen.
     */
    @NonNull
    public static FragmentAddStation forUrl(@Nullable String url) {
        FragmentAddStation fragment = new FragmentAddStation();
        Bundle arguments = new Bundle();
        if (!TextUtils.isEmpty(url)) {
            arguments.putString(ARG_URL, url);
        }
        fragment.setArguments(arguments);
        return fragment;
    }
}
