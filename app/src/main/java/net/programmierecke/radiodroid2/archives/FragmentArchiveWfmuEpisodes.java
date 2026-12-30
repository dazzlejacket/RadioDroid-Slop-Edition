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

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.archives.wfmu.WfmuClient;
import net.programmierecke.radiodroid2.database.archive.ArchiveShow;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeSet;

/**
 * All publicly listed broadcasts of one WFMU show, with year filtering,
 * oldest/newest sorting, local pagination, and live playback/progress badges.
 */
public class FragmentArchiveWfmuEpisodes extends Fragment {

    private static final String ARG_CODE = "code";
    private static final String ARG_NAME = "name";
    private static final String ARG_DJ = "dj";
    private static final int PAGE_SIZE = 40;

    private String showCode;
    private String showName;
    @Nullable
    private String showDj;

    private ArchiveEpisodeAdapter adapter;
    private ProgressBar progress;
    private TextView emptyView;
    private Button moreButton;
    private MaterialSwitch oldestFirst;
    private ChipGroup yearsGroup;

    private final List<ArchiveEpisode> allEpisodes = new ArrayList<>();
    private final List<ArchiveEpisode> filteredEpisodes = new ArrayList<>();
    @Nullable
    private Integer selectedYear = null;
    private int shownCount = PAGE_SIZE;

    /** The episodes of one show. */
    @NonNull
    public static FragmentArchiveWfmuEpisodes forShow(@NonNull String code, @NonNull String name,
                                                      @Nullable String dj) {
        FragmentArchiveWfmuEpisodes fragment = new FragmentArchiveWfmuEpisodes();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_CODE, code);
        arguments.putString(ARG_NAME, name);
        if (dj != null) {
            arguments.putString(ARG_DJ, dj);
        }
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle arguments = getArguments();
        showCode = arguments != null ? arguments.getString(ARG_CODE, "") : "";
        showName = arguments != null ? arguments.getString(ARG_NAME, "") : "";
        showDj = arguments != null ? arguments.getString(ARG_DJ) : null;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_archive_browse, container, false);

        TextView title = view.findViewById(R.id.textViewBrowseTitle);
        title.setText(showDj != null && !showDj.isEmpty()
                ? showName + " · " + showDj : showName);
        progress = view.findViewById(R.id.progressBrowse);
        emptyView = view.findViewById(R.id.textViewBrowseEmpty);
        moreButton = view.findViewById(R.id.buttonBrowseMore);
        oldestFirst = view.findViewById(R.id.switchBrowseOldest);
        yearsGroup = view.findViewById(R.id.chipGroupBrowseYears);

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
                    // When searching, expose the full year-filtered list so search finds older shows.
                    if (s != null && s.length() > 0 && shownCount < filteredEpisodes.size()) {
                        shownCount = filteredEpisodes.size();
                        submitCurrentPage();
                    }
                    adapter.filter(s == null ? "" : s.toString());
                }
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });

        oldestFirst.setOnCheckedChangeListener((button, checked) -> {
            shownCount = PAGE_SIZE;
            rebuildFilteredList();
        });

        moreButton.setOnClickListener(ignored -> {
            shownCount += PAGE_SIZE;
            submitCurrentPage();
        });

        if (allEpisodes.isEmpty()) {
            readTheEpisodes();
        } else {
            populateYearChips();
            rebuildFilteredList();
        }
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        ArchiveNavigation.title(this, showName);
        refreshProgressIndicators();
    }

    private void refreshProgressIndicators() {
        if (getActivity() == null || adapter == null) return;
        RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        new Thread(() -> {
            Map<String, ArchiveShow> saved = app.getArchiveShowRepository().allSavedMap();
            ArchiveEpisode active = PlayerServiceUtil.isArchivePlayback()
                    ? ArchiveEpisodeJson.unpack(PlayerServiceUtil.getArchiveEpisodeJson()) : null;
            String activeId = active != null ? active.savedId() : null;
            boolean activePlaying = active != null && PlayerServiceUtil.isPlaying();
            if (getActivity() == null) return;
            requireActivity().runOnUiThread(() -> {
                if (adapter != null) {
                    adapter.setProgressMap(saved, activeId, activePlaying);
                }
            });
        }, "ArchiveWfmuProgress").start();
    }

    /** Reads the complete show archive page (cached in WfmuClient). */
    private void readTheEpisodes() {
        progress.setVisibility(View.VISIBLE);
        emptyView.setVisibility(View.GONE);
        moreButton.setVisibility(View.GONE);
        RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        final WfmuClient client = new WfmuClient(app.getHttpClient());
        new Thread(() -> {
            WfmuClient.Outcome<List<ArchiveEpisode>> answer =
                    client.episodes(showCode, showName, showDj);
            if (getActivity() == null) {
                return;
            }
            requireActivity().runOnUiThread(() -> {
                progress.setVisibility(View.GONE);
                if (!answer.successful || answer.value == null || answer.value.isEmpty()) {
                    emptyView.setText(answer.errorMessage != null
                            ? answer.errorMessage : getString(R.string.archives_no_results));
                    emptyView.setVisibility(View.VISIBLE);
                    return;
                }
                allEpisodes.clear();
                allEpisodes.addAll(answer.value);
                shownCount = PAGE_SIZE;
                populateYearChips();
                rebuildFilteredList();
                refreshProgressIndicators();
            });
        }, "ArchiveWfmuEpisodes").start();
    }

    private void populateYearChips() {
        if (yearsGroup == null || getContext() == null) return;
        TreeSet<Integer> years = new TreeSet<>(Collections.reverseOrder());
        for (ArchiveEpisode ep : allEpisodes) {
            int y = yearOf(ep.broadcastDateMs);
            if (y > 0) years.add(y);
        }
        yearsGroup.removeAllViews();
        if (years.size() < 2) {
            yearsGroup.setVisibility(View.GONE);
            return;
        }
        yearsGroup.setVisibility(View.VISIBLE);
        Chip allChip = new Chip(requireContext());
        allChip.setText(R.string.archives_year_all);
        allChip.setCheckable(true);
        allChip.setChecked(selectedYear == null);
        allChip.setOnClickListener(v -> {
            selectedYear = null;
            shownCount = PAGE_SIZE;
            populateYearChips();
            rebuildFilteredList();
        });
        yearsGroup.addView(allChip);
        for (Integer year : years) {
            Chip chip = new Chip(requireContext());
            chip.setText(String.valueOf(year));
            chip.setCheckable(true);
            chip.setChecked(selectedYear != null && selectedYear.equals(year));
            chip.setOnClickListener(v -> {
                selectedYear = year;
                shownCount = PAGE_SIZE;
                populateYearChips();
                rebuildFilteredList();
            });
            yearsGroup.addView(chip);
        }
    }

    private void rebuildFilteredList() {
        filteredEpisodes.clear();
        for (ArchiveEpisode ep : allEpisodes) {
            if (selectedYear == null || yearOf(ep.broadcastDateMs) == selectedYear) {
                filteredEpisodes.add(ep);
            }
        }
        if (oldestFirst != null && oldestFirst.isChecked()) {
            Collections.reverse(filteredEpisodes);
        }
        submitCurrentPage();
    }

    private void submitCurrentPage() {
        if (filteredEpisodes.isEmpty()) {
            adapter.submit(Collections.emptyList());
            emptyView.setText(R.string.archives_no_results);
            emptyView.setVisibility(View.VISIBLE);
            moreButton.setVisibility(View.GONE);
            return;
        }
        emptyView.setVisibility(View.GONE);
        int end = Math.min(shownCount, filteredEpisodes.size());
        adapter.submit(new ArrayList<>(filteredEpisodes.subList(0, end)));
        moreButton.setVisibility(end < filteredEpisodes.size() ? View.VISIBLE : View.GONE);
    }

    private static int yearOf(long timestampMs) {
        if (timestampMs <= 0L) return 0;
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"), Locale.US);
        cal.setTimeInMillis(timestampMs);
        return cal.get(Calendar.YEAR);
    }

    /** Opens one episode, resuming automatically from saved listening position. */
    private void openEpisode(@NonNull ArchiveEpisode episode) {
        ArchiveNavigation.show(requireContext(), episode, -1L);
    }
}
