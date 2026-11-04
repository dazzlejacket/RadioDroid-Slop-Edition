package net.programmierecke.radiodroid2;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.NotificationManagerCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.recording.schedule.ScheduleKind;
import net.programmierecke.radiodroid2.recording.schedule.ScheduleOccurrence;
import net.programmierecke.radiodroid2.recording.schedule.ScheduleResult;
import net.programmierecke.radiodroid2.recording.schedule.ScheduleText;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecordingRepository;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecordingService;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The screen of the scheduled recordings.
 *
 * <p>The screen shows the recordings that the app makes by itself, when they
 * happen next and what happened the last time. A new schedule is made with
 * the button in the corner, and a schedule is changed by touching it.</p>
 */
public class FragmentScheduledRecordings extends Fragment {

    private static final String TAG = "FragmentScheduledRecordings";

    private RecyclerView recyclerView;
    private TextView emptyView;
    private TextView warningView;
    private ScheduledRecordingRepository repository;
    private ScheduleAdapter adapter;
    private final List<ScheduledRecording> schedules = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        final RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        repository = app.getScheduledRecordingRepository();

        final View view = inflater.inflate(R.layout.fragment_scheduled_recordings, container, false);
        recyclerView = view.findViewById(R.id.recyclerViewSchedules);
        emptyView = view.findViewById(R.id.textViewEmpty);
        warningView = view.findViewById(R.id.textViewWarning);

        adapter = new ScheduleAdapter();
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerView.setAdapter(adapter);

        final FloatingActionButton add = view.findViewById(R.id.buttonAddSchedule);
        add.setOnClickListener(v -> showTheEditor(null));

        showTheWarnings();
        load();
        return view;
    }

    /**
     * Shows what the app cannot do, when it cannot do it.
     *
     * <p>An app that may not set exact alarms begins the recording a few
     * minutes late, and an app whose notifications are switched off cannot
     * show that a recording runs. The user is told of both, instead of the
     * app quietly doing something else than what was promised.</p>
     */
    private void showTheWarnings() {
        final RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        final StringBuilder text = new StringBuilder();
        if (!app.getRecordingScheduleManager().canScheduleExactly()) {
            text.append(getString(R.string.schedule_inexact_warning));
        }
        if (!NotificationManagerCompat.from(requireContext()).areNotificationsEnabled()) {
            if (text.length() > 0) {
                text.append(' ');
            }
            text.append(getString(R.string.schedule_notifications_off));
        }
        if (text.length() > 0) {
            warningView.setText(text.toString());
            warningView.setVisibility(View.VISIBLE);
        } else {
            warningView.setVisibility(View.GONE);
        }
    }

    /**
     * Reads the schedules of the user and shows them.
     */
    private void load() {
        final RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        repository.getExecutor().execute(() -> {
            final List<ScheduledRecording> found = repository.getAll();
            requireActivity().runOnUiThread(() -> {
                schedules.clear();
                schedules.addAll(found);
                adapter.notifyDataSetChanged();
                emptyView.setVisibility(schedules.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    /**
     * Shows the editor of a schedule, or of a new one.
     *
     * @param schedule the schedule that is changed, or {@code null} for a new one.
     */
    private void showTheEditor(@Nullable ScheduledRecording schedule) {
        final RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        final List<DataRadioStation> favourites = app.getFavouriteManager().getList();
        if (favourites.isEmpty()) {
            Toast.makeText(getContext(), R.string.schedule_no_station, Toast.LENGTH_LONG).show();
            return;
        }

        final View view = LayoutInflater.from(getContext())
                .inflate(R.layout.dialog_schedule_edit, null, false);
        final Spinner stationSpinner = view.findViewById(R.id.spinnerStation);
        final Button timeButton = view.findViewById(R.id.buttonTime);
        final Button dateButton = view.findViewById(R.id.buttonDate);
        final TextView dateLabel = view.findViewById(R.id.textViewDateLabel);
        final EditText title = view.findViewById(R.id.editTextTitle);
        final EditText duration = view.findViewById(R.id.editTextDuration);
        final EditText paddingBefore = view.findViewById(R.id.editTextPaddingBefore);
        final EditText paddingAfter = view.findViewById(R.id.editTextPaddingAfter);
        final Button recordNow = view.findViewById(R.id.buttonRecordNow);
        final Spinner repeatSpinner = view.findViewById(R.id.spinnerRepeat);
        final CheckBox[] days = new CheckBox[]{
                view.findViewById(R.id.checkDay1), view.findViewById(R.id.checkDay2),
                view.findViewById(R.id.checkDay3), view.findViewById(R.id.checkDay4),
                view.findViewById(R.id.checkDay5), view.findViewById(R.id.checkDay6),
                view.findViewById(R.id.checkDay7)};
        final androidx.appcompat.widget.SwitchCompat enabled =
                view.findViewById(R.id.switchEnabled);
        final TextView hlsNotice = view.findViewById(R.id.textViewHlsNotice);

        // The names of the days come from the calendar of the phone, so that
        // they are written in the language of the user.
        final Locale locale = Locale.getDefault();
        for (int index = 0; index < days.length; index++) {
            days[index].setText(ScheduleText.dayShortName(1 << index, locale));
        }

        final List<String> stationNames = new ArrayList<>();
        int selectedStation = 0;
        for (int index = 0; index < favourites.size(); index++) {
            final DataRadioStation station = favourites.get(index);
            stationNames.add(station.Name);
            if (schedule != null && station.StationUuid != null
                    && station.StationUuid.equals(schedule.stationUuid)) {
                selectedStation = index;
            }
        }
        final ArrayAdapter<String> stationAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, stationNames);
        stationAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        stationSpinner.setAdapter(stationAdapter);
        stationSpinner.setSelection(selectedStation);
        stationSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                showThePlaylistNotice(favourites, position, hlsNotice);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                hlsNotice.setVisibility(View.GONE);
            }
        });

        final ArrayAdapter<String> repeatAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, new String[]{
                getString(R.string.schedule_repeat_once),
                getString(R.string.schedule_repeat_daily),
                getString(R.string.schedule_repeat_weekly)});
        repeatAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        repeatSpinner.setAdapter(repeatAdapter);

        final int[] minuteOfDay = new int[]{
                (schedule != null) ? schedule.startMinuteOfDay : 8 * 60};
        final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
        timeButton.setText(timeFormat.format(minutesToDate(minuteOfDay[0])));
        timeButton.setOnClickListener(v -> new TimePickerDialog(requireContext(),
                (viewOfPicker, hour, minute) -> {
                    minuteOfDay[0] = hour * 60 + minute;
                    timeButton.setText(timeFormat.format(minutesToDate(minuteOfDay[0])));
                }, minuteOfDay[0] / 60, minuteOfDay[0] % 60, true).show());

        // The day of a recording that happens only once.
        final Calendar[] day = new Calendar[]{Calendar.getInstance()};
        if (schedule != null && schedule.oneTimeAt > 0L) {
            day[0].setTimeInMillis(schedule.oneTimeAt);
        }
        final SimpleDateFormat dateFormat =
                new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        dateButton.setText(dateFormat.format(day[0].getTime()));
        dateButton.setOnClickListener(v -> new DatePickerDialog(requireContext(),
                (viewOfPicker, year, month, dayOfMonth) -> {
                    final Calendar chosen = Calendar.getInstance();
                    chosen.set(year, month, dayOfMonth, 0, 0, 0);
                    chosen.set(Calendar.MILLISECOND, 0);
                    day[0] = chosen;
                    dateButton.setText(dateFormat.format(day[0].getTime()));
                }, day[0].get(Calendar.YEAR), day[0].get(Calendar.MONTH),
                day[0].get(Calendar.DAY_OF_MONTH)).show());

        // The day of the week is only asked for when the recording repeats on
        // the days of the week, and the day of the month only when it
        // happens once.
        repeatSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View viewOfSpinner, int position,
                                       long id) {
                final boolean once = (position == 0);
                final boolean weekly = (position == 2);
                dateButton.setVisibility(once ? View.VISIBLE : View.GONE);
                dateLabel.setVisibility(once ? View.VISIBLE : View.GONE);
                for (CheckBox checkBox : days) {
                    checkBox.setVisibility(weekly ? View.VISIBLE : View.GONE);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                // The spinner always has a choice.
            }
        });

        // A recording that begins at once, without a schedule.
        recordNow.setOnClickListener(v -> {
            final int position = stationSpinner.getSelectedItemPosition();
            if (position < 0 || position >= favourites.size()) {
                return;
            }
            final DataRadioStation station = favourites.get(position);
            if (station.Hls) {
                Toast.makeText(getContext(), R.string.schedule_error_hls, Toast.LENGTH_LONG).show();
                return;
            }
            int minutes = 60;
            try {
                minutes = Integer.parseInt(duration.getText().toString().trim());
            } catch (NumberFormatException notANumber) {
                minutes = 60;
            }
            if (minutes <= 0) {
                minutes = 60;
            }
            ScheduledRecordingService.startRecording(requireContext(),
                    ScheduledRecordingService.NO_SCHEDULE,
                    station.Name == null ? "" : station.Name,
                    station.StreamUrl == null ? "" : station.StreamUrl,
                    minutes * 60L * 1000L,
                    title.getText().toString().trim());
            Toast.makeText(getContext(), R.string.schedule_record_now_started,
                    Toast.LENGTH_SHORT).show();
        });

        if (schedule != null) {
            duration.setText(String.format(Locale.getDefault(), "%d", schedule.durationMinutes));
            title.setText(schedule.title);
            paddingBefore.setText(String.format(Locale.getDefault(), "%d",
                    schedule.paddingBeforeSeconds));
            paddingAfter.setText(String.format(Locale.getDefault(), "%d",
                    schedule.paddingAfterSeconds));
            repeatSpinner.setSelection(schedule.getKind() == ScheduleKind.ONE_TIME ? 0
                    : (schedule.getKind() == ScheduleKind.DAILY ? 1 : 2));
            enabled.setChecked(schedule.enabled);
            final int mask = schedule.daysOfWeek;
            for (int index = 0; index < days.length; index++) {
                days[index].setChecked((mask & (1 << index)) != 0);
            }
        } else {
            duration.setText(String.format(Locale.getDefault(), "%d", 60));
            paddingBefore.setText("0");
            paddingAfter.setText("0");
            repeatSpinner.setSelection(1);
            enabled.setChecked(true);
        }

        final AlertDialog.Builder builder = new AlertDialog.Builder(requireContext())
                .setTitle(schedule != null ? schedule.stationName
                        : getString(R.string.schedule_add))
                .setView(view)
                .setPositiveButton(R.string.schedule_save, (dialog, which) -> {
                    final DataRadioStation station = favourites.get(stationSpinner.getSelectedItemPosition());
                    if (station.Hls) {
                        // The station sends a playlist and not a stream of
                        // audio. A schedule of it could only fail.
                        Toast.makeText(getContext(), R.string.schedule_error_hls,
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    int length = 0;
                    try {
                        length = Integer.parseInt(duration.getText().toString().trim());
                    } catch (NumberFormatException notANumber) {
                        length = 0;
                    }
                    int mask = 0;
                    for (int index = 0; index < days.length; index++) {
                        if (days[index].isChecked()) {
                            mask |= (1 << index);
                        }
                    }
                    final int kind = repeatSpinner.getSelectedItemPosition();
                    long oneTimeAt = 0L;
                    if (kind == 0) {
                        final Calendar when = Calendar.getInstance();
                        when.setTimeInMillis(day[0].getTimeInMillis());
                        when.set(Calendar.HOUR_OF_DAY, minuteOfDay[0] / 60);
                        when.set(Calendar.MINUTE, minuteOfDay[0] % 60);
                        when.set(Calendar.SECOND, 0);
                        when.set(Calendar.MILLISECOND, 0);
                        oneTimeAt = when.getTimeInMillis();
                        if (oneTimeAt <= System.currentTimeMillis()) {
                            Toast.makeText(getContext(), R.string.schedule_error_past,
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                    }
                    int before = 0;
                    int after = 0;
                    try {
                        before = Integer.parseInt(paddingBefore.getText().toString().trim());
                    } catch (NumberFormatException notANumber) {
                        before = 0;
                    }
                    try {
                        after = Integer.parseInt(paddingAfter.getText().toString().trim());
                    } catch (NumberFormatException notANumber) {
                        after = 0;
                    }
                    save(schedule, station, minuteOfDay[0], length, kind, mask,
                            enabled.isChecked(), title.getText().toString().trim(),
                            before, after, oneTimeAt);
                })
                .setNegativeButton(R.string.schedule_cancel, null);
        if (schedule != null) {
            builder.setNeutralButton(R.string.schedule_delete, (dialog, which) -> delete(schedule));
        }
        builder.show();
    }

    /**
     * Warns the user when the station that is chosen cannot be recorded.
     *
     * @param favourites the stations of the user.
     * @param position   the station that is chosen.
     * @param notice     the line that tells it.
     */
    private void showThePlaylistNotice(@NonNull List<DataRadioStation> favourites,
                                       int position, @NonNull TextView notice) {
        if (position >= 0 && position < favourites.size() && favourites.get(position).Hls) {
            notice.setVisibility(View.VISIBLE);
        } else {
            notice.setVisibility(View.GONE);
        }
    }

    /**
     * Writes a schedule and arms its alarm.
     */
    private void save(@Nullable ScheduledRecording schedule, @NonNull DataRadioStation station,
                      int minuteOfDay, int length, int kind, int daysMask, boolean isEnabled,
                      @NonNull String title, int paddingBefore, int paddingAfter, long oneTimeAt) {
        if (length <= 0) {
            Toast.makeText(getContext(), R.string.schedule_error_no_duration,
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (kind == 2 && daysMask == 0) {
            Toast.makeText(getContext(), R.string.schedule_error_no_day, Toast.LENGTH_LONG).show();
            return;
        }

        final RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        repository.getExecutor().execute(() -> {
            final ScheduledRecording target = (schedule != null) ? schedule : new ScheduledRecording();
            target.stationUuid = station.StationUuid == null ? "" : station.StationUuid;
            target.stationName = station.Name == null ? "" : station.Name;
            target.streamUrl = station.StreamUrl == null ? "" : station.StreamUrl;
            target.title = title;
            target.startMinuteOfDay = minuteOfDay;
            target.durationMinutes = length;
            target.daysOfWeek = daysMask;
            target.enabled = isEnabled;
            target.paddingBeforeSeconds = Math.max(0, paddingBefore);
            target.paddingAfterSeconds = Math.max(0, paddingAfter);
            if (kind == 0) {
                target.setKind(ScheduleKind.ONE_TIME);
                target.oneTimeAt = (oneTimeAt > 0L) ? oneTimeAt
                        : ScheduleOccurrence.nextTimeOfDay(minuteOfDay,
                                System.currentTimeMillis(), TimeZone.getDefault());
            } else if (kind == 1) {
                target.setKind(ScheduleKind.DAILY);
                target.oneTimeAt = 0L;
            } else {
                target.setKind(ScheduleKind.WEEKLY);
                target.oneTimeAt = 0L;
            }
            if (target.createdAt == 0L) {
                target.createdAt = System.currentTimeMillis();
            }

            if (schedule == null) {
                target.uid = (int) repository.insert(target);
            } else {
                repository.update(target);
            }

            final long next = app.getRecordingScheduleManager()
                    .nextFireAt(target, System.currentTimeMillis());
            if (isEnabled && next > 0L) {
                app.getRecordingScheduleManager().arm(target, next);
            } else {
                app.getRecordingScheduleManager().cancel(target);
            }
            requireActivity().runOnUiThread(() -> {
                Toast.makeText(getContext(), R.string.schedule_saved, Toast.LENGTH_SHORT).show();
                load();
            });
        });
    }

    /**
     * Throws a schedule away and its alarm with it.
     */
    private void delete(@NonNull ScheduledRecording schedule) {
        final RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        repository.getExecutor().execute(() -> {
            app.getRecordingScheduleManager().cancel(schedule);
            repository.delete(schedule);
            requireActivity().runOnUiThread(() -> {
                Toast.makeText(getContext(), R.string.schedule_deleted, Toast.LENGTH_SHORT).show();
                load();
            });
        });
    }

    /**
     * The date of a number of minutes of the day.
     */
    private static Date minutesToDate(int minuteOfDay) {
        final Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, (minuteOfDay / 60) % 24);
        calendar.set(Calendar.MINUTE, minuteOfDay % 60);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTime();
    }

    /**
     * The list of the schedules.
     */
    private class ScheduleAdapter extends RecyclerView.Adapter<ScheduleHolder> {

        @NonNull
        @Override
        public ScheduleHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_scheduled_recording, parent, false);
            return new ScheduleHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ScheduleHolder holder, int position) {
            holder.bind(schedules.get(position));
        }

        @Override
        public int getItemCount() {
            return schedules.size();
        }
    }

    /**
     * One schedule of the list.
     */
    private class ScheduleHolder extends RecyclerView.ViewHolder {

        private final TextView station;
        private final TextView when;
        private final TextView state;
        private final TextView next;

        ScheduleHolder(@NonNull View itemView) {
            super(itemView);
            station = itemView.findViewById(R.id.textViewStation);
            when = itemView.findViewById(R.id.textViewWhen);
            state = itemView.findViewById(R.id.textViewState);
            next = itemView.findViewById(R.id.textViewNext);
            itemView.setOnClickListener(v -> {
                final int position = getBindingAdapterPosition();
                if (position >= 0 && position < schedules.size()) {
                    showTheEditor(schedules.get(position));
                }
            });
        }

        void bind(@NonNull ScheduledRecording schedule) {
            // The name that the user gave to the recording stands above the
            // name of the station, when there is one.
            final boolean named = schedule.title != null && !schedule.title.isEmpty();
            station.setText(named ? schedule.title : schedule.stationName);
            when.setText(named ? schedule.stationName + " · " + describe(schedule)
                    : describe(schedule));

            // A recording that runs at the moment is the first thing that
            // the user wants to see, so it stands where the result of the
            // last recording stands.
            if (schedule.inProgress) {
                state.setText(R.string.schedule_recording_now);
            } else {
                state.setText(describeTheResult(schedule));
                if (!schedule.enabled) {
                    state.setText(getString(R.string.schedule_inactive));
                }
            }

            next.setText(describeTheNextFiring(schedule));

            // The file of the last recording, so that the user can find the
            // show of a schedule again.
            if (schedule.lastRecordingName != null && !schedule.lastRecordingName.isEmpty()) {
                next.setText(next.getText() + "\n"
                        + getString(R.string.schedule_last_file, schedule.lastRecordingName));
            }
        }
    }

    /**
     * The text of the moment at which the schedule fires next.
     */
    @NonNull
    private String describeTheNextFiring(@NonNull ScheduledRecording schedule) {
        final long moment = ScheduleText.nextFiring(schedule, System.currentTimeMillis(),
                TimeZone.getDefault());
        if (moment <= 0L) {
            return getString(R.string.schedule_never);
        }
        return getString(R.string.schedule_next,
                ScheduleText.dateTime(moment, Locale.getDefault()));
    }

    /**
     * The text of a schedule: when it happens and how long it runs.
     */
    @NonNull
    private String describe(@NonNull ScheduledRecording schedule) {
        final Locale locale = Locale.getDefault();
        final String time = ScheduleText.timeOfDay(schedule.startMinuteOfDay, locale);
        final String length = getResources().getQuantityString(R.plurals.schedule_length,
                schedule.durationMinutes, schedule.durationMinutes);
        switch (schedule.getKind()) {
            case ONE_TIME:
                return getString(R.string.schedule_once_at,
                        ScheduleText.date(schedule.oneTimeAt, locale), time)
                        + " · " + length;
            case WEEKLY:
                return getString(R.string.schedule_weekly_at,
                        ScheduleText.daysOfWeek(schedule.daysOfWeek, locale), time)
                        + " · " + length;
            case DAILY:
            default:
                return getString(R.string.schedule_daily_at, time) + " · " + length;
        }
    }

    /**
     * The text of what happened the last time.
     */
    @NonNull
    private String describeTheResult(@NonNull ScheduledRecording schedule) {
        switch (schedule.getLastResult()) {
            case RECORDED:
                return getString(R.string.schedule_result_recorded);
            case SKIPPED_TOO_LATE:
                return getString(R.string.schedule_result_skipped);
            case DEFERRED:
                return getString(R.string.schedule_result_deferred);
            case INCOMPLETE:
                return getString(R.string.schedule_result_incomplete);
            case FAILED:
                return getString(R.string.schedule_result_failed);
            case CANCELLED:
                return getString(R.string.schedule_result_cancelled);
            case NONE:
            default:
                return getString(R.string.schedule_result_none);
        }
    }
}
