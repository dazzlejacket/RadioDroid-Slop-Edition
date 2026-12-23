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
import net.programmierecke.radiodroid2.archives.ia.InternetArchiveJson;
import net.programmierecke.radiodroid2.logging.AppLog;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * The browse over the broadcasts of the Internet Archive: one station, one
 * collection, one genre or the search of the user.
 *
 * <p>The list is read page by page, and a chip row narrows the browse to one
 * year once the first page has named the years that it holds. The oldest
 * broadcast can stand first, so that a station with years of captures can
 * be walked from the beginning.</p>
 */
public class FragmentArchiveIa extends Fragment {

    private static final String TAG = "ArchiveIa";

    private static final String ARG_ENTRY_ID = "entryId";
    private static final String ARG_ENTRY_NAME = "entryName";
    private static final String ARG_QUERY = "query";

    private String entryId;
    private String entryName;
    private String query;

    private ArchiveEpisodeAdapter adapter;
    private InternetArchiveClient client;
    private ProgressBar progress;
    private TextView emptyView;
    private Button moreButton;
    private MaterialSwitch oldestFirst;

    private int page = 0;
    private long numFound = 0L;
    @Nullable
    private Integer yearFrom = null;
    @Nullable
    private Integer yearTo = null;

    /** The browse of one station, collection, genre or search. */
    @NonNull
    public static FragmentArchiveIa forEntry(@NonNull String entryId, @NonNull String name,
                                              @NonNull String query) {
        FragmentArchiveIa fragment = new FragmentArchiveIa();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_ENTRY_ID, entryId);
        arguments.putString(ARG_ENTRY_NAME, name);
        arguments.putString(ARG_QUERY, query);
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle arguments = getArguments();
        entryId = arguments != null ? arguments.getString(ARG_ENTRY_ID, "") : "";
        entryName = arguments != null ? arguments.getString(ARG_ENTRY_NAME, "") : "";
        query = arguments != null ? arguments.getString(ARG_QUERY, "") : "";
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_archive_browse, container, false);

        TextView title = view.findViewById(R.id.textViewBrowseTitle);
        title.setText(entryName);
        progress = view.findViewById(R.id.progressBrowse);
        emptyView = view.findViewById(R.id.textViewBrowseEmpty);
        moreButton = view.findViewById(R.id.buttonBrowseMore);
        oldestFirst = view.findViewById(R.id.switchBrowseOldest);

        adapter = new ArchiveEpisodeAdapter(this::openEpisode);
        RecyclerView list = view.findViewById(R.id.recyclerViewBrowse);
        list.setAdapter(adapter);

        android.widget.EditText filterField = view.findViewById(R.id.editBrowseFilter);
        filterField.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (adapter != null) {
                    adapter.filter(s.toString());
                }
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });

        oldestFirst.setOnCheckedChangeListener((button, checked) -> {
            page = 0;
            adapter.submit(new ArrayList<>());
            readTheFirstPage();
        });

        moreButton.setOnClickListener(ignored -> readTheNextPage());

        readTheFirstPage();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        ArchiveNavigation.title(this, getString(R.string.archives_title));
    }

    /** Reads the first page of the browse, and the years that it holds. */
    private void readTheFirstPage() {
        page = 1;
        progress.setVisibility(View.VISIBLE);
        emptyView.setVisibility(View.GONE);
        moreButton.setVisibility(View.GONE);
        new Thread(() -> {
            InternetArchiveClient.Outcome<InternetArchiveJson.SearchAnswer> answer =
                    client().search(query, yearFrom, yearTo, 1, theSort(), entryName);
            if (getActivity() == null) {
                return;
            }
            requireActivity().runOnUiThread(() -> {
                progress.setVisibility(View.GONE);
                if (!answer.successful || answer.value == null) {
                    emptyView.setText(answer.errorMessage != null
                            ? answer.errorMessage : getString(R.string.archives_load_failed));
                    emptyView.setVisibility(View.VISIBLE);
                    return;
                }
                numFound = answer.value.numFound;
                adapter.submit(answer.value.episodes);
                if (answer.value.episodes.isEmpty()) {
                    emptyView.setText(R.string.archives_no_results);
                    emptyView.setVisibility(View.VISIBLE);
                } else {
                    offerTheYears(answer.value.episodes);
                }
                moreButton.setVisibility(hasAnotherPage() ? View.VISIBLE : View.GONE);
            });
        }, "ArchiveIaBrowse").start();
    }

    /** Reads the next page of the browse. */
    private void readTheNextPage() {
        page++;
        moreButton.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        new Thread(() -> {
            InternetArchiveClient.Outcome<InternetArchiveJson.SearchAnswer> answer =
                    client().search(query, yearFrom, yearTo, page, theSort(), entryName);
            if (getActivity() == null) {
                return;
            }
            requireActivity().runOnUiThread(() -> {
                progress.setVisibility(View.GONE);
                if (answer.successful && answer.value != null) {
                    adapter.add(answer.value.episodes);
                }
                moreButton.setVisibility(hasAnotherPage() ? View.VISIBLE : View.GONE);
            });
        }, "ArchiveIaBrowseNext").start();
    }

    /** Puts the years of the broadcasts of the page into the chip row. */
    private void offerTheYears(@NonNull List<net.programmierecke.radiodroid2.archives.ArchiveEpisode> episodes) {
        ChipGroup years = requireView().findViewById(R.id.chipGroupBrowseYears);
        TreeSet<Integer> found = new TreeSet<>();
        for (net.programmierecke.radiodroid2.archives.ArchiveEpisode episode : episodes) {
            if (episode.broadcastDateMs > 0L) {
                found.add(theYear(episode.broadcastDateMs));
            }
        }
        if (found.size() < 2 && years.getChildCount() > 0) {
            return;
        }
        years.removeAllViews();
        Chip all = new Chip(requireContext());
        all.setText(R.string.archives_year_all);
        all.setCheckable(true);
        all.setChecked(yearFrom == null);
        all.setOnClickListener(ignored -> {
            yearFrom = null;
            yearTo = null;
            readTheFirstPage();
        });
        years.addView(all);
        for (Integer year : found) {
            Chip chip = new Chip(requireContext());
            chip.setText(String.valueOf(year));
            chip.setCheckable(true);
            chip.setChecked(yearFrom != null && yearFrom.equals(year));
            chip.setOnClickListener(ignored -> {
                yearFrom = year;
                yearTo = year;
                readTheFirstPage();
            });
            years.addView(chip);
        }
    }

    /** The year of a moment, in UTC, where the identifiers of the captures keep their dates. */
    private static int theYear(long timestampMs) {
        java.util.Calendar calendar =
                java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"), java.util.Locale.US);
        calendar.clear();
        calendar.setTimeInMillis(timestampMs);
        return calendar.get(java.util.Calendar.YEAR);
    }

    /** Opens one broadcast of the list: the item itself names the audio. */
    private void openEpisode(@NonNull net.programmierecke.radiodroid2.archives.ArchiveEpisode episode) {
        progress.setVisibility(View.VISIBLE);
        new Thread(() -> {
            InternetArchiveClient.Outcome<net.programmierecke.radiodroid2.archives.ArchiveEpisode> item =
                    client().item(episode.id, episode.station);
            if (getActivity() == null) {
                return;
            }
            requireActivity().runOnUiThread(() -> {
                progress.setVisibility(View.GONE);
                if (item.successful && item.value != null) {
                    ArchiveNavigation.show(requireContext(), item.value, 0L);
                } else {
                    android.widget.Toast.makeText(requireContext(),
                            R.string.archives_cannot_play, android.widget.Toast.LENGTH_LONG).show();
                }
            });
        }, "ArchiveIaOpen").start();
    }

    private boolean hasAnotherPage() {
        return numFound > (long) page * InternetArchiveClient.ROWS_PER_PAGE;
    }

    @Nullable
    private String theSort() {
        return oldestFirst != null && oldestFirst.isChecked()
                ? "year asc" : "year desc";
    }

    private InternetArchiveClient client() {
        if (client == null) {
            RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
            client = new InternetArchiveClient(app.getHttpClient());
        }
        return client;
    }
}
