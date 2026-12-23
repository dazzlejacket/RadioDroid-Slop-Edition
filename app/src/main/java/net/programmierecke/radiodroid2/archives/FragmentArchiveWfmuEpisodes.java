package net.programmierecke.radiodroid2.archives;

import android.os.Bundle;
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
import net.programmierecke.radiodroid2.archives.wfmu.WfmuClient;
import net.programmierecke.radiodroid2.logging.AppLog;

import java.util.List;

/**
 * The episodes of one show of WFMU: the MP3 archives of that show, out of
 * the feed of the station, the newest first.
 */
public class FragmentArchiveWfmuEpisodes extends Fragment {

    private static final String TAG = "ArchiveWfmuEpisodes";

    private static final String ARG_CODE = "code";
    private static final String ARG_NAME = "name";
    private static final String ARG_DJ = "dj";

    private String showCode;
    private String showName;
    @Nullable
    private String showDj;

    private ArchiveEpisodeAdapter adapter;
    private ProgressBar progress;
    private TextView emptyView;
    private android.widget.Button moreButton;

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
        title.setText(getString(R.string.archives_wfmu_episodes, showName));
        progress = view.findViewById(R.id.progressBrowse);
        emptyView = view.findViewById(R.id.textViewBrowseEmpty);
        moreButton = view.findViewById(R.id.buttonBrowseMore);
        moreButton.setVisibility(View.GONE);
        view.findViewById(R.id.switchBrowseOldest).setVisibility(View.GONE);
        view.findViewById(R.id.chipGroupBrowseYears).setVisibility(View.GONE);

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
        ArchiveNavigation.title(this, showName);
    }

    /** Reads the feed of the MP3 archives of the show. */
    private void readTheEpisodes() {
        progress.setVisibility(View.VISIBLE);
        emptyView.setVisibility(View.GONE);
        RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        final WfmuClient client = new WfmuClient(app.getHttpClient());
        final String dj = showDj;
        new Thread(() -> {
            WfmuClient.Outcome<List<ArchiveEpisode>> answer = client.episodes(showCode, dj);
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
                adapter.submit(answer.value);
            });
        }, "ArchiveWfmuEpisodes").start();
    }

    /** Opens one episode: the player resolves the address of the MP3 itself. */
    private void openEpisode(@NonNull ArchiveEpisode episode) {
        ArchiveNavigation.show(requireContext(), episode, 0L);
    }
}
