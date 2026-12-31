package net.programmierecke.radiodroid2.station.live.metadata.custom;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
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
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import okhttp3.Call;

public final class StationMetadataDialog {
    private StationMetadataDialog() {}

    public static void show(FragmentActivity activity, String stationId) {
        if (stationId == null || stationId.isEmpty()) return;
        StationMetadataConfig saved = StationMetadataConfig.load(activity, stationId);
        LinearLayout fields = new LinearLayout(activity);
        fields.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(24 * activity.getResources().getDisplayMetrics().density);
        int topPad = Math.round(8 * activity.getResources().getDisplayMetrics().density);
        fields.setPadding(inset, topPad, inset, 0);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(fields);

        // --- Simple, zero-regex per-station Track Format section ---
        TextView quickHeader = new TextView(activity);
        quickHeader.setText(R.string.station_metadata_quick_format_header);
        quickHeader.setTypeface(null, Typeface.BOLD);
        fields.addView(quickHeader);

        Spinner trackFormat = choice(fields, R.array.station_metadata_track_formats,
                saved.trackFormat.ordinal());
        EditText trackSeparator = field(fields, R.string.station_metadata_track_separator,
                saved.trackSeparator);
        EditText stripText = field(fields, R.string.station_metadata_strip_text,
                saved.stripText);
        TextView livePreview = new TextView(activity);
        livePreview.setPadding(0, topPad, 0, topPad);
        fields.addView(livePreview);

        final String sampleRawTitle = currentRawTitleForStation(stationId);
        final Runnable updatePreview = () -> {
            TrackFormatRule.Format fmt = TrackFormatRule.Format.values()[trackFormat.getSelectedItemPosition()];
            String sep = trackSeparator.getText().toString();
            String strip = stripText.getText().toString();
            TrackFormatRule.Parsed parsed = TrackFormatRule.apply(fmt, sep, strip, sampleRawTitle, "");
            if (parsed == null) {
                parsed = TrackFormatRule.apply(TrackFormatRule.Format.ARTIST_THEN_TRACK, "", "", sampleRawTitle, "");
            }
            String t = parsed == null ? sampleRawTitle : parsed.title;
            String a = parsed == null ? "" : parsed.artist;
            livePreview.setText(activity.getString(R.string.station_metadata_live_preview,
                    sampleRawTitle, t, a.isEmpty() ? "-" : a));
        };
        trackFormat.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { updatePreview.run(); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        TextWatcher previewWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { updatePreview.run(); }
        };
        trackSeparator.addTextChangedListener(previewWatcher);
        stripText.addTextChangedListener(previewWatcher);
        updatePreview.run();

        // --- Mode, Scrobble & Advanced custom link section ---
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
                    timestamp, refresh, maxAge, scrobble.isChecked(),
                    trackFormat, trackSeparator, stripText);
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
                    timestamp, refresh, maxAge, scrobble.isChecked(),
                    trackFormat, trackSeparator, stripText);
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

    private static String currentRawTitleForStation(String stationId) {
        try {
            DataRadioStation playing = PlayerServiceUtil.getCurrentStation();
            StreamLiveInfo live = PlayerServiceUtil.getMetadataLive();
            if (playing != null && stationId.equals(playing.StationUuid) && live != null) {
                String raw = live.getRawTitle();
                if (raw != null && !raw.trim().isEmpty()) {
                    return raw.trim();
                }
            }
        } catch (Exception ignored) {
        }
        return "Rock Me-Sister Rosetta Tharpe";
    }

    private static StationMetadataConfig read(Spinner mode, Spinner format, EditText url,
                                              EditText artist, EditText title, EditText album,
                                              EditText artwork, EditText timestamp,
                                              EditText refresh, EditText maxAge,
                                              boolean scrobbleEnabled,
                                              Spinner trackFormat, EditText trackSeparator,
                                              EditText stripText) {
        int refreshSeconds = parseInt(refresh.getText().toString(),
                StationMetadataConfig.DEFAULT_REFRESH_SECONDS);
        int maxAgeSeconds = parseInt(maxAge.getText().toString(),
                StationMetadataConfig.DEFAULT_MAX_AGE_SECONDS);
        TrackFormatRule.Format tf = TrackFormatRule.Format.values()[trackFormat.getSelectedItemPosition()];
        return new StationMetadataConfig(StationMetadataConfig.Mode.values()[mode.getSelectedItemPosition()],
                StationMetadataConfig.Format.values()[format.getSelectedItemPosition()],
                url.getText().toString().trim(), artist.getText().toString(), title.getText().toString().trim(),
                album.getText().toString().trim(), artwork.getText().toString().trim(),
                timestamp.getText().toString().trim(), refreshSeconds, maxAgeSeconds, scrobbleEnabled,
                tf, trackSeparator.getText().toString(), stripText.getText().toString().trim());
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
