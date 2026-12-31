package net.programmierecke.radiodroid2.station.live.metadata.custom;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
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

/**
 * Clean, approachable per-station Song Information dialog.
 *
 * <p>Normal users see only four uncluttered controls (Track format, live
 * preview when customized, Scrobble toggle, and Song source). Power-user
 * options (custom separator / remove text and custom JSON/XML/text URL) live
 * inside collapsible sections so the dialog stays clean and easy to use.</p>
 */
public final class StationMetadataDialog {
    private StationMetadataDialog() {}

    public static void show(FragmentActivity activity, String stationId) {
        if (stationId == null || stationId.isEmpty()) return;
        StationMetadataConfig saved = StationMetadataConfig.load(activity, stationId);
        LinearLayout fields = new LinearLayout(activity);
        fields.setOrientation(LinearLayout.VERTICAL);
        float density = activity.getResources().getDisplayMetrics().density;
        int inset = Math.round(24 * density);
        int gap = Math.round(10 * density);
        fields.setPadding(inset, gap, inset, 0);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(fields);

        // 1. Track format (the #1 simple fix for stations like "Track-Artist")
        TextView formatLabel = sectionLabel(activity, R.string.station_metadata_quick_format_header);
        fields.addView(formatLabel);
        Spinner trackFormat = choice(fields, R.array.station_metadata_track_formats,
                saved.trackFormat.ordinal());

        TextView livePreview = new TextView(activity);
        livePreview.setPadding(0, gap / 2, 0, gap / 2);
        fields.addView(livePreview);

        // Collapsible: Separator & text to remove (hidden by default unless already set)
        boolean moreInitiallyOpen = !saved.trackSeparator.isEmpty() || !saved.stripText.isEmpty();
        TextView moreToggle = toggleRow(activity,
                moreInitiallyOpen
                        ? R.string.station_metadata_more_format_expanded
                        : R.string.station_metadata_more_format_collapsed,
                gap);
        fields.addView(moreToggle);

        LinearLayout moreContainer = new LinearLayout(activity);
        moreContainer.setOrientation(LinearLayout.VERTICAL);
        moreContainer.setVisibility(moreInitiallyOpen ? View.VISIBLE : View.GONE);
        fields.addView(moreContainer);

        EditText trackSeparator = field(moreContainer, R.string.station_metadata_track_separator,
                saved.trackSeparator);
        EditText stripText = field(moreContainer, R.string.station_metadata_strip_text,
                saved.stripText);

        moreToggle.setOnClickListener(v -> {
            boolean show = moreContainer.getVisibility() != View.VISIBLE;
            moreContainer.setVisibility(show ? View.VISIBLE : View.GONE);
            moreToggle.setText(show
                    ? R.string.station_metadata_more_format_expanded
                    : R.string.station_metadata_more_format_collapsed);
        });

        // 2. Scrobble toggle
        SwitchCompat scrobble = new SwitchCompat(activity);
        scrobble.setText(R.string.station_metadata_scrobble);
        scrobble.setChecked(saved.scrobbleEnabled);
        scrobble.setPadding(0, gap, 0, gap / 2);
        fields.addView(scrobble);

        // 3. Song source (Automatic / Custom link / Identify from audio)
        TextView sourceLabel = sectionLabel(activity, R.string.station_metadata_source_header);
        sourceLabel.setPadding(0, gap / 2, 0, 0);
        fields.addView(sourceLabel);
        Spinner mode = choice(fields, R.array.station_metadata_modes, saved.mode.ordinal());

        // 4. Collapsible Advanced section (Custom JSON/XML/text URL — hidden by default!)
        boolean advancedInitiallyOpen = saved.mode == StationMetadataConfig.Mode.CUSTOM
                || !saved.url.isEmpty();
        TextView advancedToggle = toggleRow(activity,
                advancedInitiallyOpen
                        ? R.string.station_metadata_advanced_expanded
                        : R.string.station_metadata_advanced_collapsed,
                gap);
        fields.addView(advancedToggle);

        LinearLayout advancedContainer = new LinearLayout(activity);
        advancedContainer.setOrientation(LinearLayout.VERTICAL);
        advancedContainer.setVisibility(advancedInitiallyOpen ? View.VISIBLE : View.GONE);
        fields.addView(advancedContainer);

        Spinner format = choice(advancedContainer, R.array.station_metadata_formats, saved.format.ordinal());
        EditText url = field(advancedContainer, R.string.station_metadata_url, saved.url);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText artist = field(advancedContainer, R.string.station_metadata_artist, saved.artist);
        EditText title = field(advancedContainer, R.string.station_metadata_title, saved.title);
        EditText album = field(advancedContainer, R.string.station_metadata_album, saved.album);
        EditText artwork = field(advancedContainer, R.string.station_metadata_artwork, saved.artwork);
        EditText timestamp = field(advancedContainer, R.string.station_metadata_timestamp, saved.timestamp);
        EditText refresh = field(advancedContainer, R.string.station_metadata_refresh,
                String.valueOf(saved.refreshSeconds));
        refresh.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText maxAge = field(advancedContainer, R.string.station_metadata_max_age,
                String.valueOf(saved.maxAgeSeconds));
        maxAge.setInputType(InputType.TYPE_CLASS_NUMBER);
        TextView hint = new TextView(activity);
        hint.setText(R.string.station_metadata_regex_hint);
        advancedContainer.addView(hint);
        TextView status = new TextView(activity);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        advancedContainer.addView(status);

        // Live preview updates cleanly and only shows when user customizes format/separator/strip
        final String sampleRawTitle = currentRawTitleForStation(stationId);
        final Runnable updatePreview = () -> {
            TrackFormatRule.Format fmt = TrackFormatRule.Format.values()[trackFormat.getSelectedItemPosition()];
            String sep = trackSeparator.getText().toString();
            String strip = stripText.getText().toString();
            boolean customized = fmt != TrackFormatRule.Format.AUTO
                    || !sep.isEmpty() || !strip.trim().isEmpty();
            if (!customized) {
                livePreview.setVisibility(View.GONE);
                return;
            }
            livePreview.setVisibility(View.VISIBLE);
            TrackFormatRule.Parsed parsed = TrackFormatRule.apply(fmt, sep, strip, sampleRawTitle, "");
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

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.station_metadata_config)
                .setView(scroll)
                .setPositiveButton(R.string.station_config_save, null)
                .setNeutralButton(R.string.station_metadata_preview, null)
                .setNegativeButton(android.R.string.cancel, null).show();

        Button testButton = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        final Runnable syncAdvancedVisibility = () -> {
            boolean open = advancedContainer.getVisibility() == View.VISIBLE;
            advancedToggle.setText(open
                    ? R.string.station_metadata_advanced_expanded
                    : R.string.station_metadata_advanced_collapsed);
            if (testButton != null) {
                testButton.setVisibility(open ? View.VISIBLE : View.GONE);
            }
        };
        syncAdvancedVisibility.run();

        advancedToggle.setOnClickListener(v -> {
            boolean show = advancedContainer.getVisibility() != View.VISIBLE;
            advancedContainer.setVisibility(show ? View.VISIBLE : View.GONE);
            syncAdvancedVisibility.run();
        });
        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (StationMetadataConfig.Mode.values()[pos] == StationMetadataConfig.Mode.CUSTOM) {
                    advancedContainer.setVisibility(View.VISIBLE);
                    syncAdvancedVisibility.run();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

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
                advancedContainer.setVisibility(View.VISIBLE);
                syncAdvancedVisibility.run();
                url.setError(activity.getString(R.string.station_metadata_invalid_url));
                return;
            }
            config.save(activity, stationId);
            dialog.dismiss();
        });
        if (testButton != null) {
            testButton.setOnClickListener(view -> {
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
    }

    private static TextView sectionLabel(FragmentActivity activity, int textRes) {
        TextView tv = new TextView(activity);
        tv.setText(textRes);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    private static TextView toggleRow(FragmentActivity activity, int textRes, int pad) {
        TextView tv = new TextView(activity);
        tv.setText(textRes);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, pad, 0, pad / 2);
        return tv;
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
