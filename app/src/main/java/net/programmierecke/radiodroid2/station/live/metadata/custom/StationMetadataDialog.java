package net.programmierecke.radiodroid2.station.live.metadata.custom;

import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.FragmentActivity;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.http.MetadataHttpClient;
import okhttp3.Call;

public final class StationMetadataDialog {
    private StationMetadataDialog() {}

    public static void show(FragmentActivity activity, String stationId) {
        if (stationId == null || stationId.isEmpty()) return;
        StationMetadataConfig saved = StationMetadataConfig.load(activity, stationId);
        LinearLayout fields = new LinearLayout(activity);
        fields.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(24 * activity.getResources().getDisplayMetrics().density);
        fields.setPadding(inset, 0, inset, 0);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(fields);
        Spinner mode = choice(fields, R.array.station_metadata_modes, saved.mode.ordinal());
        SwitchCompat scrobble = new SwitchCompat(activity);
        scrobble.setText(R.string.station_metadata_scrobble);
        scrobble.setChecked(saved.scrobbleEnabled);
        fields.addView(scrobble);
        TextView scrobbleHint = new TextView(activity);
        scrobbleHint.setText(R.string.station_metadata_scrobble_hint);
        fields.addView(scrobbleHint);
        Spinner format = choice(fields, R.array.station_metadata_formats, saved.format.ordinal());
        EditText url = field(fields, R.string.station_metadata_url, saved.url);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText artist = field(fields, R.string.station_metadata_artist, saved.artist);
        EditText title = field(fields, R.string.station_metadata_title, saved.title);
        EditText album = field(fields, R.string.station_metadata_album, saved.album);
        EditText artwork = field(fields, R.string.station_metadata_artwork, saved.artwork);
        EditText timestamp = field(fields, R.string.station_metadata_timestamp, saved.timestamp);
        EditText refresh = field(fields, R.string.station_metadata_refresh,
                String.valueOf(saved.refreshSeconds));
        refresh.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText maxAge = field(fields, R.string.station_metadata_max_age,
                String.valueOf(saved.maxAgeSeconds));
        maxAge.setInputType(InputType.TYPE_CLASS_NUMBER);
        TextView hint = new TextView(activity);
        hint.setText(R.string.station_metadata_regex_hint);
        fields.addView(hint);
        TextView status = new TextView(activity);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        fields.addView(status);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.station_metadata_config)
                .setView(scroll)
                .setPositiveButton(R.string.station_config_save, null)
                .setNeutralButton(R.string.station_metadata_preview, null)
                .setNegativeButton(android.R.string.cancel, null).show();
        Call[] preview = {null};
        dialog.setOnDismissListener(ignored -> {
            if (preview[0] != null) preview[0].cancel();
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            StationMetadataConfig config = read(mode, format, url, artist, title, album, artwork,
                    timestamp, refresh, maxAge, scrobble.isChecked());
            if (config.mode == StationMetadataConfig.Mode.CUSTOM
                    && CustomMetadataClient.url(config.url) == null) {
                url.setError(activity.getString(R.string.station_metadata_invalid_url));
                return;
            }
            config.save(activity, stationId);
            dialog.dismiss();
        });
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
            if (preview[0] != null) preview[0].cancel();
            StationMetadataConfig config = read(mode, format, url, artist, title, album, artwork,
                    timestamp, refresh, maxAge, scrobble.isChecked());
            if (CustomMetadataClient.url(config.url) == null) {
                url.setError(activity.getString(R.string.station_metadata_invalid_url));
                return;
            }
            status.setText(R.string.station_metadata_loading);
            RadioDroidApp app = (RadioDroidApp) activity.getApplication();
            preview[0] = CustomMetadataClient.fetch(MetadataHttpClient.build(app.getHttpClient()), config,
                    (track, error) -> activity.runOnUiThread(() -> {
                        if (!dialog.isShowing()) return;
                        if (error == null) {
                            status.setText(activity.getString(R.string.station_metadata_result_full,
                                    track.artist, track.title, track.album));
                        } else {
                            String[] messages = activity.getResources()
                                    .getStringArray(R.array.station_metadata_errors);
                            int index = Math.min(error.ordinal(), messages.length - 1);
                            status.setText(messages[index]);
                        }
                    }));
        });
    }

    private static StationMetadataConfig read(Spinner mode, Spinner format, EditText url,
                                               EditText artist, EditText title, EditText album,
                                               EditText artwork, EditText timestamp,
                                               EditText refresh, EditText maxAge,
                                               boolean scrobbleEnabled) {
        int refreshSeconds = parseInt(refresh.getText().toString(),
                StationMetadataConfig.DEFAULT_REFRESH_SECONDS);
        int maxAgeSeconds = parseInt(maxAge.getText().toString(),
                StationMetadataConfig.DEFAULT_MAX_AGE_SECONDS);
        return new StationMetadataConfig(StationMetadataConfig.Mode.values()[mode.getSelectedItemPosition()],
                StationMetadataConfig.Format.values()[format.getSelectedItemPosition()],
                url.getText().toString().trim(), artist.getText().toString(), title.getText().toString().trim(),
                album.getText().toString().trim(), artwork.getText().toString().trim(),
                timestamp.getText().toString().trim(), refreshSeconds, maxAgeSeconds, scrobbleEnabled);
    }

    private static int parseInt(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static EditText field(LinearLayout parent, int label, String current) {
        EditText field = new EditText(parent.getContext());
        field.setHint(label);
        field.setText(current);
        field.setSingleLine(true);
        parent.addView(field);
        return field;
    }

    private static Spinner choice(LinearLayout parent, int labels, int selected) {
        Spinner choice = new Spinner(parent.getContext());
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                parent.getContext(), labels, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        choice.setAdapter(adapter);
        choice.setSelection(selected);
        parent.addView(choice);
        return choice;
    }
}
