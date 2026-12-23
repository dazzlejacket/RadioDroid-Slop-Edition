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
import net.programmierecke.radiodroid2.archives.wfmu.WfmuHtml;
import net.programmierecke.radiodroid2.logging.AppLog;

import java.util.ArrayList;
import java.util.List;

/**
 * The shows of WFMU: the directory of the station, as it stands on its own
 * site, every show with its host.
 */
public class FragmentArchiveWfmuShows extends Fragment {

    private static final String TAG = "ArchiveWfmu";

    private ArchiveDirectoryAdapter adapter;
    private ProgressBar progress;
    private TextView emptyView;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_archive_wfmu_shows, container, false);

        progress = view.findViewById(R.id.progressWfmuShows);
        emptyView = view.findViewById(R.id.textViewWfmuShowsEmpty);
        emptyView.setVisibility(View.GONE);

        adapter = new ArchiveDirectoryAdapter(this::openShow);
        RecyclerView list = view.findViewById(R.id.recyclerViewWfmuShows);
        list.setAdapter(adapter);

        android.widget.EditText filterField = view.findViewById(R.id.editShowsFilter);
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

        readTheShows();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        ArchiveNavigation.title(this, getString(R.string.archives_wfmu_shows));
    }

    /** Reads the directory of the shows of the station. */
    private void readTheShows() {
        progress.setVisibility(View.VISIBLE);
        RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        final WfmuClient client = new WfmuClient(app.getHttpClient());
        new Thread(() -> {
            WfmuClient.Outcome<List<WfmuHtml.Show>> answer = client.showDirectory();
            if (getActivity() == null) {
                return;
            }
            requireActivity().runOnUiThread(() -> {
                progress.setVisibility(View.GONE);
                if (!answer.successful || answer.value == null) {
                    emptyView.setVisibility(View.VISIBLE);
                    return;
                }
                List<ArchiveDirectory.Entry> rows = new ArrayList<>();
                for (WfmuHtml.Show show : answer.value) {
                    rows.add(new ArchiveDirectory.Entry("wfmu:" + show.code,
                            ArchiveDirectory.Kind.WFMU, show.name,
                            show.dj != null ? getString(R.string.archives_unknown_dj, show.dj) : "",
                            show.code));
                }
                adapter.submit(rows);
            });
        }, "ArchiveWfmuDirectory").start();
    }

    /** Opens the episodes of one show. */
    private void openShow(@NonNull ArchiveDirectory.Entry entry) {
        String code = entry.query;
        String dj = entry.detail.startsWith("with ") ? entry.detail.substring(5) : null;
        ArchiveNavigation.open(this, FragmentArchiveWfmuEpisodes.forShow(code, entry.name, dj));
    }
}
