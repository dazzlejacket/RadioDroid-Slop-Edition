package net.programmierecke.radiodroid2.archives;

import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.archives.kexp.KexpArchiveClient;
import net.programmierecke.radiodroid2.archives.kexp.KexpArchiveJson;
import net.programmierecke.radiodroid2.archives.kexp.KexpArchiveSlotState;
import net.programmierecke.radiodroid2.logging.AppLog;

import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The streaming archive of KEXP: the shows of the last days, the DJs of the
 * station and its programs.
 *
 * <p>A tap on a show opens the hour in which it ran: the streaming archive
 * hands out the audio of that hour and the public playlist of the station
 * names every song with the moment at which it was played.</p>
 */
public class FragmentArchiveKexp extends Fragment {

    private static final String TAG = "ArchiveKexp";

    private static final int TAB_SHOWS = 0;
    private static final int TAB_DJS = 1;
    private static final int TAB_PROGRAMS = 2;

    private ArchiveEpisodeAdapter adapter;
    private ArchiveDirectoryAdapter directoryAdapter;
    private ProgressBar progress;
    private TextView emptyView;
    private KexpArchiveClient client;

    private List<KexpArchiveJson.ShowSlot> slots = new ArrayList<>();
    private List<KexpArchiveJson.Host> hosts = new ArrayList<>();
    private int tab = TAB_SHOWS;

    /** The streaming archive of KEXP. */
    @NonNull
    public static FragmentArchiveKexp forArchive() {
        return new FragmentArchiveKexp();
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_archive_kexp, container, false);

        progress = view.findViewById(R.id.progressKexp);
        emptyView = view.findViewById(R.id.textViewKexpEmpty);
        emptyView.setVisibility(View.GONE);

        adapter = new ArchiveEpisodeAdapter(this::openSlot);
        directoryAdapter = new ArchiveDirectoryAdapter(this::openDirectoryRow);
        RecyclerView list = view.findViewById(R.id.recyclerViewKexp);
        list.setAdapter(adapter);

        android.widget.EditText filterField = view.findViewById(R.id.editKexpFilter);
        filterField.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                // The filter follows the list that stands on top: the shows
                // of the station, the DJs or the programs.
                if (adapter != null) {
                    adapter.filter(s.toString());
                }
                if (directoryAdapter != null) {
                    directoryAdapter.filter(s.toString());
                }
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });

        TabLayout tabs = view.findViewById(R.id.tabLayoutKexp);
        tabs.addTab(tabs.newTab().setText(R.string.archives_shows));
        tabs.addTab(tabs.newTab().setText(R.string.archives_djs));
        tabs.addTab(tabs.newTab().setText(R.string.archives_genres_tab));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab selected) {
                tab = selected.getPosition();
                showTheTab();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        readTheArchive();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        ArchiveNavigation.title(this, "KEXP 90.3");
    }

    /** Reads the shows of the last days and the hosts of the station. */
    private void readTheArchive() {
        progress.setVisibility(View.VISIBLE);
        RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        final KexpArchiveClient theClient = client();
        final long since = System.currentTimeMillis() - KexpArchiveClient.ARCHIVE_SPAN_MS
                + 24L * 60L * 60L * 1000L;
        new Thread(() -> {
            KexpArchiveClient.Outcome<List<KexpArchiveJson.ShowSlot>> slotsAnswer =
                    theClient.recentShows(since);
            KexpArchiveClient.Outcome<List<KexpArchiveJson.Host>> hostsAnswer = theClient.hosts();
            if (getActivity() == null) {
                return;
            }
            requireActivity().runOnUiThread(() -> {
                progress.setVisibility(View.GONE);
                if (slotsAnswer.successful && slotsAnswer.value != null) {
                    slots = slotsAnswer.value;
                }
                if (hostsAnswer.successful && hostsAnswer.value != null) {
                    hosts = hostsAnswer.value;
                }
                if (slots.isEmpty()) {
                    emptyView.setVisibility(View.VISIBLE);
                    return;
                }
                showTheTab();
            });
        }, "ArchiveKexpRead").start();
    }

    /** Shows the rows of the tab that stands on top. */
    private void showTheTab() {
        if (tab == TAB_SHOWS) {
            showTheSlots(slots);
        } else if (tab == TAB_DJS) {
            List<ArchiveDirectory.Entry> rows = new ArrayList<>();
            for (KexpArchiveJson.Host host : hosts) {
                rows.add(new ArchiveDirectory.Entry("kexp-host:" + host.id,
                        ArchiveDirectory.Kind.KEXP, host.name,
                        theNumberOfSlotsOf(host.name), host.name));
            }
            if (rows.isEmpty()) {
                showTheSlots(slotsOfHost(""));
            } else {
                RecyclerView list = requireView().findViewById(R.id.recyclerViewKexp);
                list.setAdapter(directoryAdapter);
                directoryAdapter.submit(rows);
            }
        } else {
            Map<String, List<KexpArchiveJson.ShowSlot>> byProgram = new LinkedHashMap<>();
            for (KexpArchiveJson.ShowSlot slot : slots) {
                List<KexpArchiveJson.ShowSlot> ofProgram = byProgram.get(slot.programName);
                if (ofProgram == null) {
                    ofProgram = new ArrayList<>();
                    byProgram.put(slot.programName, ofProgram);
                }
                ofProgram.add(slot);
            }
            List<ArchiveDirectory.Entry> rows = new ArrayList<>();
            for (Map.Entry<String, List<KexpArchiveJson.ShowSlot>> program : byProgram.entrySet()) {
                rows.add(new ArchiveDirectory.Entry("kexp-program:" + program.getKey(),
                        ArchiveDirectory.Kind.KEXP, program.getKey(),
                        getString(R.string.archives_open_show) + " · " + program.getValue().size(),
                        program.getKey()));
            }
            RecyclerView list = requireView().findViewById(R.id.recyclerViewKexp);
            list.setAdapter(directoryAdapter);
            directoryAdapter.submit(rows);
        }
    }

    /** The slots of the archive as rows of broadcasts. */
    private void showTheSlots(@NonNull List<KexpArchiveJson.ShowSlot> theSlots) {
        RecyclerView list = requireView().findViewById(R.id.recyclerViewKexp);
        list.setAdapter(adapter);
        List<ArchiveEpisode> episodes = new ArrayList<>();
        long nowMs = System.currentTimeMillis();
        long newestStartMs = slots.isEmpty() ? 0L : slots.get(0).startMs;
        for (KexpArchiveJson.ShowSlot slot : theSlots) {
            boolean inProgress = KexpArchiveSlotState.newestSlotIsInProgress(
                    slot.startMs, nowMs, slot.startMs == newestStartMs);
            episodes.add(new ArchiveEpisode("hour-" + hourOf(slot.startMs),
                    net.programmierecke.radiodroid2.archives.ArchiveSource.KEXP, "KEXP 90.3",
                    slot.programName, slot.hostNames.isEmpty() ? null : slot.hostNames,
                    slot.tagline, "", slot.imageUri,
                    0L, hourOf(slot.startMs), 0L, null, false, inProgress));
        }
        adapter.submit(episodes);
        if (episodes.isEmpty()) {
            emptyView.setVisibility(View.VISIBLE);
        } else {
            emptyView.setVisibility(View.GONE);
        }
    }

    /** Opens the hour in which a show slot ran. */
    private void openSlot(@NonNull ArchiveEpisode episode) {
        progress.setVisibility(View.VISIBLE);
        final long hourMs = episode.broadcastDateMs;
        new Thread(() -> {
            KexpArchiveClient.Outcome<KexpArchiveClient.Hour> answer = client().hour(hourMs);
            if (getActivity() == null) {
                return;
            }
            requireActivity().runOnUiThread(() -> {
                progress.setVisibility(View.GONE);
                if (answer.successful && answer.value != null) {
                    ArchiveNavigation.show(requireContext(), answer.value.episode, 0L);
                } else {
                    android.widget.Toast.makeText(requireContext(),
                            answer.errorMessage != null ? answer.errorMessage
                                    : getString(R.string.archives_kexp_out_of_range),
                            android.widget.Toast.LENGTH_LONG).show();
                }
            });
        }, "ArchiveKexpHour").start();
    }

    /** Opens the slots of one DJ or of one program. */
    private void openDirectoryRow(@NonNull ArchiveDirectory.Entry entry) {
        if (entry.id.startsWith("kexp-host:")) {
            showTheSlots(slotsOfHost(entry.query));
        } else {
            showTheSlots(slotsOfProgram(entry.query));
        }
    }

    @NonNull
    private List<KexpArchiveJson.ShowSlot> slotsOfHost(@NonNull String host) {
        List<KexpArchiveJson.ShowSlot> ofHost = new ArrayList<>();
        for (KexpArchiveJson.ShowSlot slot : slots) {
            if (slot.hostNames.toLowerCase(java.util.Locale.US)
                    .contains(host.toLowerCase(java.util.Locale.US))) {
                ofHost.add(slot);
            }
        }
        return ofHost;
    }

    @NonNull
    private List<KexpArchiveJson.ShowSlot> slotsOfProgram(@NonNull String program) {
        List<KexpArchiveJson.ShowSlot> ofProgram = new ArrayList<>();
        for (KexpArchiveJson.ShowSlot slot : slots) {
            if (slot.programName.equals(program)) {
                ofProgram.add(slot);
            }
        }
        return ofProgram;
    }

    @NonNull
    private String theNumberOfSlotsOf(@NonNull String host) {
        int count = slotsOfHost(host).size();
        return count == 1 ? "1 show" : count + " shows";
    }

    /** The hour in which a moment falls, as a moment itself. */
    private static long hourOf(long timestampMs) {
        return timestampMs - timestampMs % 3_600_000L;
    }

    private KexpArchiveClient client() {
        if (client == null) {
            RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
            client = new KexpArchiveClient(app.getHttpClient());
        }
        return client;
    }
}
