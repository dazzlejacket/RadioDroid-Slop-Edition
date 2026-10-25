package net.programmierecke.radiodroid2.logging;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;

import java.util.List;

/**
 * Shows the log of the app.
 *
 * <p>The screen is meant to be used on the phone itself, without a computer
 * with a cable attached. It shows the newest line at the top and keeps itself
 * up to date while it is open.</p>
 */
public class LogViewerFragment extends Fragment {

    private static final long REFRESH_INTERVAL_MS = 1000L;

    private RecyclerView recyclerView;
    private TextView emptyView;
    private LogEntryAdapter adapter;
    private Spinner levelSpinner;
    private EditText filterText;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTask = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, REFRESH_INTERVAL_MS);
        }
    };

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_log_viewer, container, false);

        recyclerView = view.findViewById(R.id.recyclerViewLog);
        emptyView = view.findViewById(R.id.textViewLogEmpty);
        levelSpinner = view.findViewById(R.id.spinnerLogLevel);
        filterText = view.findViewById(R.id.editTextLogFilter);

        adapter = new LogEntryAdapter();
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerView.addItemDecoration(new DividerItemDecoration(getContext(), DividerItemDecoration.VERTICAL));
        recyclerView.setAdapter(adapter);

        ArrayAdapter<CharSequence> levelAdapter = ArrayAdapter.createFromResource(getContext(),
                R.array.log_filter_level_entries, android.R.layout.simple_spinner_dropdown_item);
        levelSpinner.setAdapter(levelAdapter);

        levelSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                refresh();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                // Nothing to do, the log stays as it is.
            }
        });

        filterText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                // Nothing to do, the log is changed after the text.
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                // Nothing to do, the log is changed after the text.
            }

            @Override
            public void afterTextChanged(Editable s) {
                refresh();
            }
        });

        view.findViewById(R.id.btnLogRefresh).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refresh();
            }
        });
        view.findViewById(R.id.btnLogClear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppLog.clear();
                refresh();
                Toast.makeText(getContext(), R.string.log_cleared, Toast.LENGTH_SHORT).show();
            }
        });
        view.findViewById(R.id.btnLogCopy).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyToClipboard();
            }
        });
        view.findViewById(R.id.btnLogShare).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareLog();
            }
        });

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(refreshTask);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        recyclerView = null;
        emptyView = null;
        adapter = null;
    }

    /** Shows the lines of the log that pass the filter. */
    private void refresh() {
        if (adapter == null || !isAdded()) {
            return;
        }
        LogQuery query = LogQuery.all().withText(getFilterText());
        LogLevel level = getSelectedLevel();
        if (level != null) {
            query = query.withMinimumLevel(level);
        }
        List<LogEntry> entries = AppLog.getEntries(query);
        adapter.setEntries(entries);
        if (emptyView != null) {
            boolean isEmpty = entries.isEmpty();
            emptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
            if (isEmpty) {
                boolean hasFilter = level != null || !getFilterText().isEmpty();
                emptyView.setText(hasFilter ? R.string.log_empty_filtered : R.string.log_empty);
            }
        }
    }

    private String getFilterText() {
        if (filterText == null || filterText.getText() == null) {
            return "";
        }
        return filterText.getText().toString().trim();
    }

    /** The level the user picked, or null when every level is wanted. */
    private LogLevel getSelectedLevel() {
        if (levelSpinner == null) {
            return null;
        }
        int position = levelSpinner.getSelectedItemPosition();
        switch (position) {
            case 1:
                return LogLevel.VERBOSE;
            case 2:
                return LogLevel.DEBUG;
            case 3:
                return LogLevel.INFO;
            case 4:
                return LogLevel.WARN;
            case 5:
                return LogLevel.ERROR;
            case 0:
            default:
                return null;
        }
    }

    private void copyToClipboard() {
        List<LogEntry> entries = AppLog.getEntries();
        if (entries.isEmpty()) {
            Toast.makeText(getContext(), R.string.log_nothing_to_share, Toast.LENGTH_SHORT).show();
            return;
        }
        String text = AppLog.exportAsText(entries);
        Context context = getContext();
        if (context == null) {
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.log_screen_title), text));
        Toast.makeText(context, R.string.log_copied, Toast.LENGTH_SHORT).show();
    }

    private void shareLog() {
        Context context = getContext();
        if (context == null) {
            return;
        }
        List<LogEntry> entries = AppLog.getEntries();
        if (entries.isEmpty()) {
            Toast.makeText(context, R.string.log_nothing_to_share, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!LogSharer.share(context, entries)) {
            Toast.makeText(context, R.string.log_nothing_to_share, Toast.LENGTH_SHORT).show();
        }
    }
}
