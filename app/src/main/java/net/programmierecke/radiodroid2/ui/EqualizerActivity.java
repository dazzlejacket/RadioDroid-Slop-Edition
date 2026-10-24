/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.ui;

import android.media.audiofx.Equalizer;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.utils.EqualizerBandLevels;

import java.util.ArrayList;
import java.util.List;

/**
 * The in-app equalizer.
 *
 * <p>RadioDroid already offers a link to the system audio effect panel, but
 * many devices ship no such panel at all. This activity talks to the equalizer
 * of the platform directly and therefore works on every device that has an
 * equalizer effect.</p>
 *
 * <p>The number of bands and the level range are properties of the device, so
 * the sliders are created at runtime. The activity refuses to open when the
 * device has no usable equalizer, and it never claims a capability it does
 * not have.</p>
 */
public class EqualizerActivity extends AppCompatActivity {

    /** The session id 0 attaches the effect to the global output mix. */
    private static final int GLOBAL_SESSION = 0;

    private static final String PREF_ENABLED = "settings_equalizer_enabled";
    private static final String PREF_LEVELS = "settings_equalizer_levels";

    private Equalizer equalizer;
    private final List<SeekBar> bandSliders = new ArrayList<>();

    private int minLevel = -1500;
    private int maxLevel = 1500;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Equalizer probe = createEqualizer();
        if (probe == null) {
            Toast.makeText(this, R.string.error_no_equalizer_found, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        this.equalizer = probe;

        int[] range = readBandLevelRange();
        this.minLevel = range[0];
        this.maxLevel = range[1];

        setContentView(buildContentView());
        applyStoredLevels();
        applyEnabledState();
    }

    @Override
    protected void onDestroy() {
        if (equalizer != null) {
            try {
                equalizer.release();
            } catch (Exception e) {
                // Releasing an effect that is already gone must not crash.
            }
            equalizer = null;
        }
        super.onDestroy();
    }

    /**
     * Creates the equalizer effect.
     *
     * @return the effect, or {@code null} when the device has none.
     */
    @Nullable
    private Equalizer createEqualizer() {
        try {
            Equalizer effect = new Equalizer(0, GLOBAL_SESSION);
            if (effect.getNumberOfBands() <= 0) {
                effect.release();
                return null;
            }
            return effect;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * True when the device has a usable equalizer.
     *
     * <p>The check asks the platform for the effect instead of looking at the
     * list of the installed effects, because the list is not available on
     * every device and the effect itself is the thing that matters.</p>
     */
    public static boolean isDeviceSupported() {
        Equalizer effect = null;
        try {
            effect = new Equalizer(0, GLOBAL_SESSION);
            return effect.getNumberOfBands() > 0;
        } catch (Exception e) {
            return false;
        } finally {
            if (effect != null) {
                try {
                    effect.release();
                } catch (Exception e) {
                    // Releasing an effect that is already gone is harmless.
                }
            }
        }
    }

    /** The level range of the device as {min, max}. */
    @NonNull
    private int[] readBandLevelRange() {
        if (equalizer == null) {
            return new int[]{-1500, 1500};
        }
        try {
            short[] range = equalizer.getBandLevelRange();
            if (range != null && range.length == 2 && range[0] <= range[1]) {
                return new int[]{range[0], range[1]};
            }
        } catch (Exception e) {
            // Fall through to the default range.
        }
        return new int[]{-1500, 1500};
    }

    /** The number of bands the device offers. */
    private int getBandCount() {
        if (equalizer == null) {
            return 0;
        }
        try {
            return equalizer.getNumberOfBands();
        } catch (Exception e) {
            return 0;
        }
    }

    /** The centre frequency of a band, or an empty string. */
    @NonNull
    private String getBandLabel(int band) {
        try {
            int millibel = equalizer.getCenterFreq((short) band) / 100;
            return millibel > 0 ? millibel + " Hz" : "";
        } catch (Exception e) {
            return "";
        }
    }

    @NonNull
    private View buildContentView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int padding = getResources().getDimensionPixelSize(R.dimen.equalizer_padding);
        root.setPadding(padding, padding, padding, padding);

        TextView title = new TextView(this);
        title.setText(R.string.settings_equalizer);
        title.setTextAppearance(android.R.style.TextAppearance_Material_Title);
        root.addView(title);

        View switchRow = buildEnabledRow();
        root.addView(switchRow);

        int bandCount = getBandCount();
        for (int band = 0; band < bandCount; band++) {
            root.addView(buildBandRow(band));
        }
        return root;
    }

    @NonNull
    private View buildEnabledRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        android.widget.Switch enabled = new android.widget.Switch(this);
        enabled.setText(R.string.settings_equalizer_enabled);
        enabled.setChecked(isEqualizerEnabled());
        enabled.setOnCheckedChangeListener((buttonView, isChecked) -> {
            setEqualizerEnabled(isChecked);
            applyEnabledState();
        });
        row.addView(enabled);
        return row;
    }

    @NonNull
    private View buildBandRow(int band) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);

        TextView label = new TextView(this);
        String frequency = getBandLabel(band);
        label.setText(frequency.isEmpty()
                ? getString(R.string.settings_equalizer_band, band + 1)
                : frequency);
        row.addView(label);

        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(100);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    int level = EqualizerBandLevels.fromPercent(progress, minLevel, maxLevel);
                    applyBandLevel(band, level);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveCurrentLevels();
            }
        });
        bandSliders.add(seekBar);
        row.addView(seekBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    /** Writes the band levels of the device into the sliders. */
    private void applyStoredLevels() {
        if (equalizer == null) {
            return;
        }
        int bandCount = getBandCount();
        int[] stored = EqualizerBandLevels.decode(
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREF_LEVELS, null));
        int[] levels = EqualizerBandLevels.fitToBands(stored, bandCount, minLevel, maxLevel);

        for (int band = 0; band < bandCount; band++) {
            int level = levels[band];
            try {
                equalizer.setBandLevel((short) band, (short) level);
            } catch (Exception e) {
                // A band the device refuses is simply left alone.
            }
            if (band < bandSliders.size()) {
                bandSliders.get(band).setProgress(
                        EqualizerBandLevels.toPercent(level, minLevel, maxLevel));
            }
        }
    }

    /** Applies the enabled state to the device. */
    private void applyEnabledState() {
        if (equalizer == null) {
            return;
        }
        try {
            equalizer.setEnabled(isEqualizerEnabled());
        } catch (Exception e) {
            // Some devices refuse to toggle the effect while it is attached.
        }
    }

    private void applyBandLevel(int band, int level) {
        if (equalizer == null) {
            return;
        }
        try {
            equalizer.setBandLevel((short) band, (short) level);
        } catch (Exception e) {
            // Ignore a band the device refuses.
        }
    }

    /** Stores the current band levels in the preferences. */
    private void saveCurrentLevels() {
        if (equalizer == null) {
            return;
        }
        int bandCount = getBandCount();
        int[] levels = new int[bandCount];
        for (int band = 0; band < bandCount; band++) {
            try {
                levels[band] = equalizer.getBandLevel((short) band);
            } catch (Exception e) {
                levels[band] = 0;
            }
        }
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putString(PREF_LEVELS, EqualizerBandLevels.encode(levels))
                .apply();
    }

    private boolean isEqualizerEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_ENABLED, false);
    }

    private void setEqualizerEnabled(boolean enabled) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean(PREF_ENABLED, enabled)
                .apply();
    }

    /** The name of the preferences file the equalizer stores its state in. */
    private static final String PREFS_NAME = "radiodroid_equalizer";
}
