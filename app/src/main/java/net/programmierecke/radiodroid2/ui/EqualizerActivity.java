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
import net.programmierecke.radiodroid2.utils.AppEqualizer;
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

    private static final String TAG = "EqualizerActivity";

    /**
     * The equalizer of the app.
     *
     * <p>The effect belongs to the app and not to the screen, so that it stays
     * in place when the screen is closed.</p>
     */
    private AppEqualizer appEqualizer;

    private final List<SeekBar> bandSliders = new ArrayList<>();

    private int minLevel = -1500;
    private int maxLevel = 1500;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        appEqualizer = AppEqualizer.getInstance();

        if (!appEqualizer.isSupported() || appEqualizer.attach() == null) {
            Toast.makeText(this, R.string.error_no_equalizer_found, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        int[] range = appEqualizer.readBandLevelRange();
        this.minLevel = range[0];
        this.maxLevel = range[1];

        setContentView(buildContentView());
        applyStoredLevels();
        applyEnabledState();
    }

    @Override
    protected void onDestroy() {
        // The effect is not released here: it belongs to the app, so the
        // equalizer keeps working when the screen is closed.
        super.onDestroy();
    }

    /**
     * True when the device has a usable equalizer.
     *
     * <p>The check asks the platform for the effect instead of looking at the
     * list of the installed effects, because the list is not available on
     * every device and the effect itself is the thing that matters.</p>
     */
    public static boolean isDeviceSupported() {
        return AppEqualizer.getInstance().isSupported();
    }

    /** The level range of the device as {min, max}. */
    @NonNull
    private int[] readBandLevelRange() {
        if (appEqualizer == null) {
            return new int[]{-1500, 1500};
        }
        return appEqualizer.readBandLevelRange();
    }

    /** The number of bands the device offers. */
    private int getBandCount() {
        if (appEqualizer == null) {
            return 0;
        }
        return appEqualizer.getBandCount();
    }

    /** The centre frequency of a band, or an empty string. */
    @NonNull
    private String getBandLabel(int band) {
        if (appEqualizer == null) {
            return "";
        }
        return appEqualizer.getBandLabel(band);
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
        if (appEqualizer == null) {
            return;
        }
        int bandCount = getBandCount();
        int[] stored = appEqualizer.getStoredLevels(this);
        int[] levels = EqualizerBandLevels.fitToBands(stored, bandCount, minLevel, maxLevel);

        for (int band = 0; band < bandCount; band++) {
            int level = levels[band];
            appEqualizer.setBandLevel(band, level);
            if (band < bandSliders.size()) {
                bandSliders.get(band).setProgress(
                        EqualizerBandLevels.toPercent(level, minLevel, maxLevel));
            }
        }
    }

    /** Applies the enabled state to the device. */
    private void applyEnabledState() {
        if (appEqualizer == null) {
            return;
        }
        appEqualizer.setEnabled(this, isEqualizerEnabled());
    }

    private void applyBandLevel(int band, int level) {
        if (appEqualizer == null) {
            return;
        }
        appEqualizer.setBandLevel(band, level);
    }

    /** Stores the current band levels in the preferences. */
    private void saveCurrentLevels() {
        if (appEqualizer == null) {
            return;
        }
        int bandCount = getBandCount();
        int[] levels = new int[bandCount];
        for (int band = 0; band < bandCount; band++) {
            levels[band] = appEqualizer.getBandLevel(band);
        }
        // The levels are stored by the equalizer of the app, so that they
        // are put back on the device the next time the app starts.
        appEqualizer.setLevels(this, levels);
    }

    private boolean isEqualizerEnabled() {
        return appEqualizer != null && appEqualizer.isEnabled(this);
    }

    private void setEqualizerEnabled(boolean enabled) {
        if (appEqualizer != null) {
            appEqualizer.setEnabled(this, enabled);
        }
    }
}
