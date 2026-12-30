package net.programmierecke.radiodroid2.archives;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.archives.ia.InternetArchiveClient;
import net.programmierecke.radiodroid2.database.archive.ArchiveShow;
import net.programmierecke.radiodroid2.logging.AppLog;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;
import java.util.Random;

/**
 * The hub of the Archives.
 *
 * <p>The broadcasts that the app remembers stand at the top, then the
 * stations with an archive, then the other ways into the Internet Archive
 * and the genres. The search goes over the audio of the Internet Archive,
 * and the random button opens a vintage broadcast out of the collections of
 * the archive.</p>
 */
public class FragmentArchives extends Fragment {

    private static final String TAG = "Archives";

    private ArchiveSavedAdapter continueAdapter;
    private ArchiveSavedAdapter favoritesAdapter;
    private ProgressBar randomProgress;
    private InternetArchiveClient archiveClient;
    private final Random random = new Random();

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_archives, container, false);

        continueAdapter = new ArchiveSavedAdapter(this::openSaved);
        favoritesAdapter = new ArchiveSavedAdapter(this::openSaved);

        RecyclerView continueList = view.findViewById(R.id.recyclerViewContinue);
        continueList.setAdapter(continueAdapter);
        RecyclerView favoritesList = view.findViewById(R.id.recyclerViewFavorites);
        favoritesList.setAdapter(favoritesAdapter);

        randomProgress = view.findViewById(R.id.progressArchiveRandom);

        ArchiveDirectoryAdapter stations =
                new ArchiveDirectoryAdapter(entry -> openStation(entry));
        RecyclerView stationsList = view.findViewById(R.id.recyclerViewArchiveStations);
        stationsList.setAdapter(stations);
        stations.submit(ArchiveDirectory.stations());

        ArchiveDirectoryAdapter collections =
                new ArchiveDirectoryAdapter(entry -> openStation(entry));
        RecyclerView collectionsList = view.findViewById(R.id.recyclerViewArchiveCollections);
        collectionsList.setAdapter(collections);
        collections.submit(ArchiveDirectory.collections());

        ChipGroup genres = view.findViewById(R.id.chipGroupArchiveGenres);
        for (String genre : ArchiveDirectory.genres()) {
            Chip chip = new Chip(requireContext());
            chip.setText(genre);
            chip.setCheckable(false);
            chip.setOnClickListener(ignored -> openGenre(genre));
            genres.addView(chip);
        }

        final TextInputEditText searchField = view.findViewById(R.id.editArchiveSearch);
        Button searchButton = view.findViewById(R.id.buttonArchiveSearch);
        searchButton.setOnClickListener(ignored -> openSearch(searchField.getText()));
        searchField.setOnEditorActionListener((field, actionId, event) -> {
            openSearch(field.getText());
            return true;
        });

        Button randomButton = view.findViewById(R.id.buttonArchiveRandom);
        randomButton.setOnClickListener(ignored -> openARandomBroadcast());

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        ArchiveNavigation.title(this, getString(R.string.archives_title));
        readTheRememberedBroadcasts();
    }

    /** Reads the broadcasts of the last plays and the favourites. */
    private void readTheRememberedBroadcasts() {
        final RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        final TextView continueEmpty = requireView().findViewById(R.id.textViewContinueEmpty);
        final TextView favoritesEmpty = requireView().findViewById(R.id.textViewFavoritesEmpty);
        final TextView continueTitle = requireView().findViewById(R.id.textViewContinueTitle);
        final TextView favoritesTitle = requireView().findViewById(R.id.textViewFavoritesTitle);
        final View continueList = requireView().findViewById(R.id.recyclerViewContinue);
        final View favoritesList = requireView().findViewById(R.id.recyclerViewFavorites);
        app.getArchiveShowRepository();
        new Thread(() -> {
            try {
                final List<ArchiveShow> continueRows =
                        app.getArchiveShowRepository().continueListening(8);
                final List<ArchiveShow> favoriteRows = app.getArchiveShowRepository().favorites();
                if (getActivity() == null) {
                    return;
                }
                requireActivity().runOnUiThread(() -> {
                    continueAdapter.submit(continueRows);
                    favoritesAdapter.submit(favoriteRows);
                    int continueVis = continueRows.isEmpty() ? View.GONE : View.VISIBLE;
                    int favoritesVis = favoriteRows.isEmpty() ? View.GONE : View.VISIBLE;
                    continueEmpty.setVisibility(View.GONE);
                    favoritesEmpty.setVisibility(View.GONE);
                    continueTitle.setVisibility(continueVis);
                    continueList.setVisibility(continueVis);
                    favoritesTitle.setVisibility(favoritesVis);
                    favoritesList.setVisibility(favoritesVis);
                });
            } catch (Exception e) {
                AppLog.w(TAG, "The remembered broadcasts could not be read: " + e);
            }
        }, "ArchiveSavedRead").start();
    }

    /** Opens one of the broadcasts that the app remembers. */
    private void openSaved(@NonNull ArchiveShow show) {
        ArchiveNavigation.show(requireContext(), show.toEpisode(), show.lastPositionMs);
    }

    /** Opens the browse of one station or collection. */
    private void openStation(@NonNull ArchiveDirectory.Entry entry) {
        if (entry.kind == ArchiveDirectory.Kind.WFMU) {
            ArchiveNavigation.open(this, new FragmentArchiveWfmuShows());
        } else if (entry.kind == ArchiveDirectory.Kind.KEXP) {
            ArchiveNavigation.open(this, FragmentArchiveKexp.forArchive());
        } else if (entry.kind == ArchiveDirectory.Kind.KOOP
                || entry.kind == ArchiveDirectory.Kind.WWOZ
                || entry.kind == ArchiveDirectory.Kind.PODCAST) {
            ArchiveNavigation.open(this, FragmentArchiveSimple.forEntry(entry));
        } else {
            ArchiveNavigation.open(this, FragmentArchiveIa.forEntry(entry.id, entry.name, entry.query));
        }
    }

    /** Opens the browse of a genre. */
    private void openGenre(@NonNull String genre) {
        ArchiveNavigation.open(this, FragmentArchiveIa.forEntry("genre:" + genre.toLowerCase(java.util.Locale.US),
                genre, ArchiveDirectory.genreQuery(genre)));
    }

    /** Opens the search over the audio of the Internet Archive. */
    private void openSearch(@Nullable CharSequence text) {
        String query = text == null ? "" : text.toString().trim();
        if (query.isEmpty()) {
            return;
        }
        ArchiveNavigation.open(this, FragmentArchiveIa.forEntry("search:" + query, query, query));
    }

    /** Opens a random vintage broadcast out of the collections of the archive. */
    private void openARandomBroadcast() {
        if (archiveClient == null) {
            final RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
            archiveClient = new InternetArchiveClient(app.getHttpClient());
        }
        randomProgress.setVisibility(View.VISIBLE);
        final long seed = random.nextLong();
        final String chosen = ArchiveRandomPick.query(seed);
        new Thread(() -> {
            InternetArchiveClient.Outcome<net.programmierecke.radiodroid2.archives.ia.InternetArchiveJson.SearchAnswer> answer =
                    archiveClient.random(chosen, "Internet Archive", seed);
            if (!answer.successful || answer.value == null || answer.value.episodes.isEmpty()) {
                tellTheUserThatTheRandomPickFailed();
                return;
            }
            final int count = answer.value.episodes.size();
            ArchiveEpisode playable = null;
            int attempts = ArchiveRandomPick.attempts(count);
            for (int step = 0; step < attempts; step++) {
                ArchiveEpisode pick = answer.value.episodes.get(
                        ArchiveRandomPick.indexAt(seed, count, step));
                InternetArchiveClient.Outcome<ArchiveEpisode> item =
                        archiveClient.item(pick.id, pick.station);
                if (item.successful && item.value != null) {
                    playable = item.value;
                    break;
                }
            }
            if (playable == null) {
                tellTheUserThatTheRandomPickFailed();
                return;
            }
            final ArchiveEpisode episode = playable;
            if (getActivity() == null) {
                return;
            }
            requireActivity().runOnUiThread(() -> {
                randomProgress.setVisibility(View.GONE);
                ArchiveNavigation.show(requireContext(), episode, 0L);
            });
        }, "ArchiveRandomPick").start();
    }

    private void tellTheUserThatTheRandomPickFailed() {
        if (getActivity() == null) {
            return;
        }
        requireActivity().runOnUiThread(() -> {
            randomProgress.setVisibility(View.GONE);
            android.widget.Toast.makeText(requireContext(),
                    R.string.archives_load_failed, android.widget.Toast.LENGTH_LONG).show();
        });
    }
}
