package net.programmierecke.radiodroid2.recording;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;

import java.util.List;
import java.util.Observer;

public class FragmentRecordings extends Fragment {
    private RecordingsManager manager;
    private RecordingsAdapter adapter;
    private RecyclerView list;
    private View empty;
    private final Observer recordingsObserver = (source, event) -> {
        View view = getView();
        if (view != null) {
            view.post(this::showRecordings);
        }
    };

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup parent,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_recordings, parent, false);
        RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        manager = app.getRecordingsManager();
        empty = view.findViewById(R.id.recordingsEmpty);
        list = view.findViewById(R.id.recyclerViewRecordings);
        adapter = new RecordingsAdapter(requireContext());
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        view.findViewById(R.id.openRecordingSchedule).setOnClickListener(
                button -> ((ActivityMain) requireActivity()).openScheduledRecordings());
        view.findViewById(R.id.openStationsFromRecordings).setOnClickListener(
                button -> ((ActivityMain) requireActivity()).openStations());
        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        manager.getSavedRecordingsObservable().addObserver(recordingsObserver);
        showRecordings();
    }

    @Override
    public void onStop() {
        manager.getSavedRecordingsObservable().deleteObserver(recordingsObserver);
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        list.setAdapter(null);
        list = null;
        adapter = null;
        empty = null;
        super.onDestroyView();
    }

    private void showRecordings() {
        if (adapter == null) {
            return;
        }
        List<DataRecording> saved = manager.getSavedRecordings();
        adapter.setRecordings(saved);
        empty.setVisibility(saved.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
