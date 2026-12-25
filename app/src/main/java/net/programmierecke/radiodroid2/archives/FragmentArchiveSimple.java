package net.programmierecke.radiodroid2.archives;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.archives.koop.KoopArchiveClient;
import net.programmierecke.radiodroid2.archives.podcast.PodcastClient;
import net.programmierecke.radiodroid2.archives.podcast.PodcastFeed;
import net.programmierecke.radiodroid2.archives.wwoz.WwozArchiveClient;

import java.util.List;

/**
 * The browse of an archive that is already a list of playable broadcasts.
 *
 * <p>Unlike the Internet Archive, these sources do not have pages or years in
 * the browse: WWOZ publishes the segments of its two-week archive, KOOP
 * publishes its recent rewind airings, and a podcast feed publishes its
 * episodes. The screen therefore reads one list and filters it locally.</p>
 */
public class FragmentArchiveSimple extends Fragment {

    private static final String ARG_ENTRY_ID = "entryId";
    private static final String ARG_ENTRY_NAME = "entryName";

    private String entryId;
    private String entryName;
    private ArchiveEpisodeAdapter adapter;
    private ProgressBar progress;
    private TextView emptyView;

    /** The browse of one simple archive entry. */
    @NonNull
    public static FragmentArchiveSimple forEntry(@NonNull ArchiveDirectory.Entry entry) {
        FragmentArchiveSimple fragment = new FragmentArchiveSimple();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_ENTRY_ID, entry.id);
        arguments.putString(ARG_ENTRY_NAME, entry.name);
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle arguments = getArguments();
        entryId = arguments != null ? arguments.getString(ARG_ENTRY_ID, "") : "";
        entryName = arguments != null ? arguments.getString(ARG_ENTRY_NAME, "") : "";
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_archive_browse, container, false);
        TextView title = view.findViewById(R.id.textViewBrowseTitle);
        title.setText(entryName);
        progress = view.findViewById(R.id.progressBrowse);
        emptyView = view.findViewById(R.id.textViewBrowseEmpty);

        // These browses are one finite list, not the paged and dated search of
        // the Internet Archive.
        view.findViewById(R.id.switchBrowseOldest).setVisibility(View.GONE);
        view.findViewById(R.id.buttonBrowseMore).setVisibility(View.GONE);
        View years = view.findViewById(R.id.chipGroupBrowseYears);
        if (years != null && years.getParent() instanceof View) {
            ((View) years.getParent()).setVisibility(View.GONE);
        }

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

        readTheEpisodes();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        ArchiveNavigation.title(this, getString(R.string.archives_title));
    }

    /** Reads the one list of the source in the background. */
    private void readTheEpisodes() {
        progress.setVisibility(View.VISIBLE);
        emptyView.setVisibility(View.GONE);
        final RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        new Thread(() -> {
            ArchiveHttp.Outcome<List<ArchiveEpisode>> answer = loadEpisodes(app);
            if (getActivity() == null) {
                return;
            }
            requireActivity().runOnUiThread(() -> {
                progress.setVisibility(View.GONE);
                if (!answer.successful || answer.value == null) {
                    emptyView.setText(R.string.archives_load_failed);
                    emptyView.setVisibility(View.VISIBLE);
                    return;
                }
                adapter.submit(answer.value);
                if (answer.value.isEmpty()) {
                    emptyView.setText(R.string.archives_no_results);
                    emptyView.setVisibility(View.VISIBLE);
                }
            });
        }, "ArchiveSimpleBrowse").start();
    }

    /** Asks the source named by the directory entry for its broadcasts. */
    @NonNull
    private ArchiveHttp.Outcome<List<ArchiveEpisode>> loadEpisodes(@NonNull RadioDroidApp app) {
        if ("koop".equals(entryId)) {
            return new KoopArchiveClient(app.getHttpClient()).recentEpisodes();
        }
        if ("wwoz".equals(entryId)) {
            return new WwozArchiveClient(app.getHttpClient()).recentEpisodes();
        }
        PodcastFeed.Definition definition = PodcastFeed.byId(entryId);
        if (definition != null) {
            return new PodcastClient(app.getHttpClient()).episodes(definition);
        }
        return ArchiveHttp.failure(null);
    }

    /** Opens one broadcast; the row already carries its playable audio address. */
    private void openEpisode(@NonNull ArchiveEpisode episode) {
        if (episode.audioUrl == null || episode.audioUrl.isEmpty()) {
            Toast.makeText(requireContext(), R.string.archives_cannot_play, Toast.LENGTH_LONG).show();
            return;
        }
        ArchiveNavigation.show(requireContext(), episode, 0L);
    }
}
