package net.programmierecke.radiodroid2;


import net.programmierecke.radiodroid2.database.DatabaseSelection;
import android.app.UiModeManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.media.audiofx.AudioEffect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import net.programmierecke.radiodroid2.logging.AppLog;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.FragmentTransaction;
import androidx.core.content.FileProvider;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.Preference.OnPreferenceClickListener;
import androidx.preference.PreferenceScreen;
import androidx.preference.ListPreference;
import androidx.preference.SwitchPreferenceCompat;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

import android.os.PowerManager;
import android.text.InputType;
import android.provider.Settings;
import android.widget.Toast;

import com.mikepenz.iconics.typeface.library.community.material.CommunityMaterial;
import com.mikepenz.iconics.typeface.library.googlematerial.GoogleMaterial;
import com.bytehamster.lib.preferencesearch.SearchConfiguration;
import com.bytehamster.lib.preferencesearch.SearchPreference;

import net.programmierecke.radiodroid2.backup.portable.PortableBackupCrypto;
import net.programmierecke.radiodroid2.backup.portable.PortableBackupData;
import net.programmierecke.radiodroid2.backup.portable.PortableBackupException;
import net.programmierecke.radiodroid2.backup.portable.PortableBackupFormat;
import net.programmierecke.radiodroid2.backup.portable.PortableBackupManager;
import net.programmierecke.radiodroid2.backup.portable.PortableBackupResult;
import net.programmierecke.radiodroid2.backup.portable.PortableBackupSettings;
import net.programmierecke.radiodroid2.backup.portable.PortableBackupSharer;
import net.programmierecke.radiodroid2.backup.portable.PortableBackupStore;
import net.programmierecke.radiodroid2.backup.portable.PortableBackupZip;
import net.programmierecke.radiodroid2.interfaces.IApplicationSelected;
import net.programmierecke.radiodroid2.logging.LogEntry;
import net.programmierecke.radiodroid2.logging.LogSharer;
import net.programmierecke.radiodroid2.logging.LogViewerFragment;
import net.programmierecke.radiodroid2.proxy.ProxySettingsDialog;
import net.programmierecke.radiodroid2.service.PortableBackupWorker;
import net.programmierecke.radiodroid2.ui.EqualizerActivity;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataProviderSettings;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmApiClient;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmSettings;
import net.programmierecke.radiodroid2.station.live.metadata.stellartuner.StellarTunerSettings;
import net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistSettings;
import net.programmierecke.radiodroid2.updater.UpdateChecker;
import net.programmierecke.radiodroid2.updater.UpdateDownloader;
import net.programmierecke.radiodroid2.updater.UpdateInfo;
import net.programmierecke.radiodroid2.webdav.WebDavBackupManager;
import net.programmierecke.radiodroid2.webdav.WebDavException;
import net.programmierecke.radiodroid2.webdav.WebDavSettings;
import net.programmierecke.radiodroid2.webdav.WebDavSettingsStore;

import okhttp3.OkHttpClient;

import static net.programmierecke.radiodroid2.ActivityMain.FRAGMENT_FROM_BACKSTACK;

public class FragmentSettings extends PreferenceFragmentCompat implements SharedPreferences.OnSharedPreferenceChangeListener, IApplicationSelected, PreferenceFragmentCompat.OnPreferenceStartScreenCallback  {

    /**
     * The page that creates a free API account for Last.fm.
     *
     * <p>An API key belongs to an application and not to the user, so
     * RadioDroid cannot ship one of its own - every build would share it.
     * The account is free, the key and the secret are shown right after the
     * registration.</p>
     */
    private static final String LASTFM_API_KEY_SIGNUP_URL = "https://www.last.fm/api/account/create";

    /**
     * The page of the service of the tracks of the channels.
     *
     * <p>The key of that service belongs to the user, so RadioDroid cannot
     * ship one of its own. The page where the key is got, and where the terms
     * of the service stand, is one tap away.</p>
     */
    private static final String STELLARTUNER_URL = "https://stellartunerlog.com/";

    private final ActivityResultLauncher<String> portableBackupExportLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"), uri -> {
                if (uri == null) {
                    clearPendingExportPassphrase();
                } else {
                    startPortableBackupExport(uri);
                }
            });

    private final ActivityResultLauncher<String[]> portableBackupImportLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    inspectPortableBackup(uri);
                }
            });

    private char[] pendingExportPassphrase;
    private AlertDialog portableProgressDialog;

    public static FragmentSettings openNewSettingsSubFragment(ActivityMain activity, String key) {
        FragmentSettings f = new FragmentSettings();
        Bundle args = new Bundle();
        args.putString(PreferenceFragmentCompat.ARG_PREFERENCE_ROOT, key);
        f.setArguments(args);
        FragmentTransaction fragmentTransaction = activity.getSupportFragmentManager().beginTransaction();
        fragmentTransaction.replace(R.id.containerView, f).addToBackStack(String.valueOf(FRAGMENT_FROM_BACKSTACK)).commit();
        return f;
    }

    @Override
    public boolean onPreferenceStartScreen(PreferenceFragmentCompat preferenceFragmentCompat,
                                           PreferenceScreen preferenceScreen) {
        openNewSettingsSubFragment((ActivityMain) getActivity(), preferenceScreen.getKey());
        return true;
    }

    private boolean isToplevel() {
        return getPreferenceScreen() == null || getPreferenceScreen().getKey().equals("pref_toplevel");
    }

    private void refreshToplevelIcons() {
        findPreference("shareapp_package").setSummary(getPreferenceManager().getSharedPreferences().getString("shareapp_package", ""));
        Preference alarmsPref = findPreference("settings_open_alarms");
        if (alarmsPref != null) {
            alarmsPref.setIcon(R.drawable.ic_access_alarms_black_24dp);
            alarmsPref.setOnPreferenceClickListener(preference -> {
                if (getActivity() instanceof ActivityMain) {
                    ((ActivityMain) getActivity()).selectMenuItem(R.id.nav_item_alarm);
                }
                return true;
            });
        }
        findPreference("pref_category_playback").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon2.cmd_play));
        findPreference("pref_category_metadata").setIcon(Utils.IconicsIcon(getContext(), GoogleMaterial.Icon.gmd_music_note));
        findPreference("pref_category_imports").setIcon(Utils.IconicsIcon(getContext(), GoogleMaterial.Icon.gmd_import_export));
        findPreference("pref_category_recording_rewind").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon2.cmd_record_rec));
        findPreference("pref_category_android_auto").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon.cmd_car));
        findPreference("pref_category_ui").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon2.cmd_monitor));
        findPreference("pref_category_advanced").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon2.cmd_information_outline));
    }

    private void refreshToolbar() {
        ActivityMain activity = (ActivityMain) getActivity();
        final Toolbar myToolbar = activity.getToolbar(); //findViewById(R.id.my_awesome_toolbar);

        if (myToolbar == null || getPreferenceScreen() == null)
            return;

        myToolbar.setTitle(getPreferenceScreen().getTitle());

        // The button of the drawer belongs to every screen - the import, the
        // nearby stations, the folders and the search are only reachable with
        // it. The settings do not take it away, they are left with the back
        // button of the system.
        activity.showDrawerButton();
    }

    @Override
    public void onCreatePreferences(Bundle bundle, String s) {
        // While the checks of the workspace run, the settings of the screen
        // live in the file of the checks and not in the settings of the user.
        if (DatabaseSelection.theChecksAreRunning(requireContext().getFilesDir())) {
            getPreferenceManager().setSharedPreferencesName(DatabaseSelection.SETTINGS_OF_THE_CHECKS);
        }
        setPreferencesFromResource(R.xml.preferences, s);
        refreshToolbar();
        if (s == null) {
            refreshToplevelIcons();
            SearchPreference searchPreference = findPreference("searchPreference");
            SearchConfiguration config = searchPreference.getSearchConfiguration();
            config.setActivity((AppCompatActivity) getActivity());
            config.index(R.xml.preferences);
        } else if (s.equals("pref_category_playback")) {
            // The in-app equalizer talks to the equalizer of the platform
            // directly, so it works even on the devices that ship no system
            // audio effect panel.
            findPreference("equalizer").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    if (!EqualizerActivity.isDeviceSupported()) {
                        Toast.makeText(getContext(), R.string.error_no_equalizer_found, Toast.LENGTH_SHORT).show();
                        return true;
                    }
                    startActivity(new Intent(getContext(), EqualizerActivity.class));
                    return true;
                }
            });

            // The system panel stays available for the users who prefer it,
            // but only when the device really has one.
            Preference systemEqualizer = findPreference("equalizer_system");
            Intent systemIntent = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
            if (getContext().getPackageManager().resolveActivity(systemIntent, 0) == null) {
                systemEqualizer.setVisible(false);
            } else {
                systemEqualizer.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Intent intent = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
                        intent.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
                        // The result of the equalizer panel is not used, so the
                        // deprecated startActivityForResult is not needed.
                        startActivity(intent);
                        return true;
                    }
                });
            }
        } else if (s.equals("pref_category_metadata")) {
            setupLastFmPreferences();

            // The key of the Last.fm API is free, but it belongs to an
            // application and not to the user, so RadioDroid cannot ship one.
            // The page that creates it is one tap away.
            Preference apiKeyHelp = findPreference("lastfm_api_key_help");
            if (apiKeyHelp != null) {
                apiKeyHelp.setOnPreferenceClickListener(preference -> {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(LASTFM_API_KEY_SIGNUP_URL));
                    try {
                        startActivity(intent);
                    } catch (Exception e) {
                        Toast.makeText(getContext(), R.string.lastfm_api_key_signup_failed, Toast.LENGTH_LONG).show();
                    }
                    return true;
                });
            }

            // The key of the StellarTunerLog service belongs to the user, so
            // the app asks the service only when the user has entered one. The
            // page where the key is got is one tap away.
            Preference stellarTunerHelp = findPreference("stellartuner_api_key_help");
            if (stellarTunerHelp != null) {
                stellarTunerHelp.setOnPreferenceClickListener(preference -> {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(STELLARTUNER_URL));
                    try {
                        startActivity(intent);
                    } catch (Exception e) {
                        Toast.makeText(getContext(), R.string.stellartuner_link_failed, Toast.LENGTH_LONG).show();
                    }
                    return true;
                });
            }

            // The key is a credential, so it does not stand in the list of the
            // settings as the text of the entry.
            Preference stellarTunerKey = findPreference(StellarTunerSettings.PREF_API_KEY);
            if (stellarTunerKey != null) {
                stellarTunerKey.setSummary(R.string.settings_stellartuner_api_key_desc);
            }

            // The list of the services shows the one that is asked first in the
            // dialog, so the text of the entry explains what the other service
            // is for.
            Preference providerPriority = findPreference(MetadataProviderSettings.PREF_PRIORITY);
            if (providerPriority != null) {
                providerPriority.setSummary(R.string.settings_metadata_provider_priority_desc);
            }

            Preference clearArtworkCache = findPreference("settings_artwork_cache_clear");
            if (clearArtworkCache != null) {
                refreshArtworkCacheSummary(clearArtworkCache);
                clearArtworkCache.setOnPreferenceClickListener(pref -> {
                    clearArtworkCacheAndRefresh(clearArtworkCache);
                    return true;
                });
            }
        } else if (s.equals("pref_category_imports")) {
            setupPortableBackupPreferences();

            findPreference("settings_webdav_test").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    runWebDavTask(new WebDavTask() {
                        @Override
                        public String run(WebDavBackupManager manager) throws WebDavException {
                            manager.checkConnection();
                            return getString(R.string.settings_webdav_test_ok);
                        }
                    }, R.string.settings_webdav_test_failed);
                    return true;
                }
            });

            findPreference("settings_webdav_backup_now").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    runWebDavTask(new WebDavTask() {
                        @Override
                        public String run(WebDavBackupManager manager) throws WebDavException {
                            RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
                            int stations = manager.backupFavorites(app.getFavouriteManager());
                            manager.backupSettings();
                            return getString(R.string.settings_webdav_backup_ok)
                                    + " (" + stations + ")";
                        }
                    }, R.string.settings_webdav_backup_failed);
                    return true;
                }
            });

            findPreference("settings_webdav_restore_now").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    runWebDavTask(new WebDavTask() {
                        @Override
                        public String run(WebDavBackupManager manager) throws WebDavException {
                            RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
                            int stations = manager.restoreFavorites(app.getFavouriteManager());
                            return getString(R.string.settings_webdav_restore_ok, stations);
                        }
                    }, R.string.settings_webdav_restore_failed);
                    return true;
                }
            });

            findPreference("mpd_servers_viewer").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
                    Utils.showMpdServersDialog(radioDroidApp, requireActivity().getSupportFragmentManager(), null);
                    return false;
                }
            });
        } else if (s.equals("pref_category_android_auto")) {
            // The car browses the stations through the phone, so the proxy of
            // the phone is also the proxy of the car.
            findPreference("settings_proxy").setOnPreferenceClickListener(new OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    ProxySettingsDialog proxySettingsDialog = new ProxySettingsDialog();
                    proxySettingsDialog.setCancelable(true);
                    proxySettingsDialog.show(getFragmentManager(), "");
                    return false;
                }
            });

            // Hide Radio Browser server check preference on API <= 24
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.N) {
                findPreference("settings_check_radio_browser_server").setVisible(false);
            }
        } else if (s.equals("pref_category_ui")) {
          if (isRunningOnTV()) {
              // findPreference("theme_name").setVisible(false);
              findPreference("bottom_navigation").setVisible(false);
          }
        } else if (s.equals("pref_category_advanced")) {
            findPreference("show_statistics").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    ((ActivityMain) getActivity()).getToolbar().setTitle(R.string.settings_statistics);
                    FragmentServerInfo f = new FragmentServerInfo();
                    FragmentTransaction fragmentTransaction = getFragmentManager().beginTransaction();
                    fragmentTransaction.replace(R.id.containerView, f).addToBackStack(String.valueOf(FRAGMENT_FROM_BACKSTACK)).commit();
                    return false;
                }
            });

            findPreference("show_about").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    ((ActivityMain) getActivity()).getToolbar().setTitle(R.string.settings_about);
                    FragmentAbout f = new FragmentAbout();
                    FragmentTransaction fragmentTransaction = getFragmentManager().beginTransaction();
                    fragmentTransaction.replace(R.id.containerView, f).addToBackStack(String.valueOf(FRAGMENT_FROM_BACKSTACK)).commit();
                    return false;
                }
            });

            // The in-app updater must not be offered by a Play build: the
            // Play Store is the only update channel that is allowed for it.
            Preference updatePreference = findPreference("settings_check_update");
            if (updatePreference != null) {
                if (BuildConfig.ALLOWS_SELF_UPDATE) {
                    updatePreference.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                        @Override
                        public boolean onPreferenceClick(Preference preference) {
                            checkForUpdates();
                            return true;
                        }
                    });
                } else {
                    updatePreference.setVisible(false);
                }
            }

            setupDiagnosticsPreferences();

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN) {
                findPreference("settings_retry_timeout").setVisible(false);
                findPreference("settings_retry_delay").setVisible(false);
                findPreference("settings_retry_max_delay").setVisible(false);
            }
        }


        Preference batPref = getPreferenceScreen().findPreference(getString(R.string.key_ignore_battery_optimization));
        if (batPref != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                updateBatteryPrefDescription(batPref);
                batPref.setOnPreferenceClickListener(preference -> {
                    Intent intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                    startActivity(intent);
                    updateBatteryPrefDescription(batPref);
                    return true;
                });
            } else {
                batPref.getParent().removePreference(batPref);
            }
        }
    }

    /**
     * Wires the entries of the diagnostics category.
     *
     * <p>The log is kept on the phone, so a problem with the playback can be
     * looked at without a computer with a cable attached.</p>
     */
    private void setupDiagnosticsPreferences() {
        findPreference("show_log").setOnPreferenceClickListener(preference -> {
            ActivityMain activity = (ActivityMain) getActivity();
            if (activity == null) {
                return false;
            }
            activity.getToolbar().setTitle(R.string.log_screen_title);
            LogViewerFragment f = new LogViewerFragment();
            FragmentTransaction fragmentTransaction = getFragmentManager().beginTransaction();
            fragmentTransaction.replace(R.id.containerView, f)
                    .addToBackStack(String.valueOf(FRAGMENT_FROM_BACKSTACK)).commit();
            return false;
        });

        ListPreference logLevel = findPreference(AppLog.PREF_KEY_LOG_LEVEL);
        if (logLevel != null) {
            logLevel.setOnPreferenceChangeListener((preference, newValue) -> {
                AppLog.applySetting(newValue instanceof String ? (String) newValue : null);
                return true;
            });
        }

        findPreference("clear_log").setOnPreferenceClickListener(preference -> {
            AppLog.clear();
            Toast.makeText(getContext(), R.string.log_cleared, Toast.LENGTH_SHORT).show();
            return false;
        });

        findPreference("share_log").setOnPreferenceClickListener(preference -> {
            Context context = getContext();
            if (context == null) {
                return false;
            }
            List<LogEntry> entries = AppLog.getEntries();
            if (entries.isEmpty() || !LogSharer.share(context, entries)) {
                Toast.makeText(context, R.string.log_nothing_to_share, Toast.LENGTH_SHORT).show();
            }
            return false;
        });
    }

    private boolean isRunningOnTV() {
        UiModeManager uiModeManager = (UiModeManager) getSystemService();
        return uiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    /**
     * Wires the login and the logout of the Last.fm account.
     *
     * <p>The password is asked for in a dialog and is only used for the login
     * call. It is never written into the preferences.</p>
     */
    private void setupLastFmPreferences() {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        findPreference("lastfm_login").setOnPreferenceClickListener(preference -> {
            if (!LfmSettings.hasApiKey(context)) {
                Toast.makeText(context, R.string.lastfm_login_no_api_key, Toast.LENGTH_LONG).show();
                return true;
            }

            String username = LfmSettings.getUsername(context);
            if (username.isEmpty()) {
                Toast.makeText(context, R.string.settings_lastfm_username_summary, Toast.LENGTH_LONG).show();
                return true;
            }

            askForLastFmPassword(username);
            return true;
        });

        findPreference("lastfm_logout").setOnPreferenceClickListener(preference -> {
            LfmSettings.setSessionKey(context, null);
            Toast.makeText(context, R.string.lastfm_logged_out, Toast.LENGTH_SHORT).show();
            updateLastFmSummaries();
            return true;
        });

        updateLastFmSummaries();
    }

    /** Shows whether a session is stored, so the user can see the state. */
    private void updateLastFmSummaries() {
        Context context = getContext();
        if (context == null) {
            return;
        }

        Preference login = findPreference("lastfm_login");
        Preference logout = findPreference("lastfm_logout");
        if (login == null || logout == null) {
            return;
        }

        boolean hasSession = !LfmSettings.getSessionKey(context).isEmpty();
        logout.setVisible(hasSession);
        login.setSummary(hasSession
                ? getString(R.string.lastfm_logged_in_as, LfmSettings.getUsername(context))
                : getString(R.string.lastfm_not_logged_in));
    }

    /** Asks for the password and performs the login in the background. */
    private void askForLastFmPassword(final String username) {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        final EditText input = new EditText(context);
        input.setHint(R.string.lastfm_login_password);
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);

        new AlertDialog.Builder(context)
                .setTitle(R.string.lastfm_login_title)
                .setMessage(getString(R.string.lastfm_login_message, username))
                .setView(input)
                .setCancelable(true)
                .setPositiveButton(R.string.yes, (dialog, which) ->
                        performLastFmLogin(username, input.getText().toString()))
                .setNegativeButton(R.string.no, null)
                .show();
    }

    /**
     * Performs the login on a background thread.
     *
     * <p>The session key that comes back is stored, the password is dropped
     * right away.</p>
     */
    private void performLastFmLogin(final String username, final String password) {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        new Thread(() -> {
            String sessionKey = null;
            try {
                OkHttpClient httpClient = ((RadioDroidApp) context.getApplicationContext()).getHttpClient();
                LfmApiClient client = new LfmApiClient(httpClient,
                        LfmSettings.getApiKey(context), LfmSettings.getApiSecret(context));
                sessionKey = client.getMobileSession(username, password);
            } catch (Exception e) {
                AppLog.w("FragmentSettings", "The Last.fm login failed: " + e.getMessage());
            }

            final String key = sessionKey;
            new Handler(Looper.getMainLooper()).post(() -> {
                Context current = getContext();
                if (current == null) {
                    return;
                }
                if (key == null || key.isEmpty()) {
                    Toast.makeText(current, R.string.lastfm_login_failed, Toast.LENGTH_LONG).show();
                    return;
                }
                LfmSettings.setSessionKey(current, key);
                Toast.makeText(current, R.string.lastfm_login_success, Toast.LENGTH_SHORT).show();
                updateLastFmSummaries();
            });
        }).start();
    }

    /** A WebDAV action that runs on a background thread. */
    private interface WebDavTask {
        String run(WebDavBackupManager manager) throws WebDavException;
    }

    /**
     * Runs a WebDAV action on a background thread and reports the result.
     *
     * <p>The network call must not run on the UI thread, and the settings
     * fragment may be gone by the time it finishes - so the result is posted
     * back to the main thread only when the fragment is still attached.</p>
     */
    private void runWebDavTask(final WebDavTask task, final int failureText) {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final WebDavSettings settings = WebDavSettingsStore.load(context);
        if (settings == null) {
            Toast.makeText(context, R.string.settings_webdav_incomplete, Toast.LENGTH_LONG).show();
            return;
        }

        new Thread(() -> {
            String message;
            try {
                WebDavBackupManager manager = new WebDavBackupManager(context, settings);
                message = task.run(manager);
            } catch (WebDavException e) {
                AppLog.w("WebDavSettings", "The WebDAV action failed: " + e);
                message = getString(failureText);
            } catch (Exception e) {
                AppLog.w("WebDavSettings", "The WebDAV action failed unexpectedly: " + e);
                message = getString(failureText);
            }
            final String result = message;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                if (isAdded()) {
                    Toast.makeText(context, result, Toast.LENGTH_LONG).show();
                }
            });
        }, "RadioDroidWebDav").start();
    }

    /**
     * Checks whether a newer version of the app is published.
     *
     * <p>The in-app updater is only offered by the builds that are
     * distributed outside of the Play Store - a Play build must be updated
     * through the Play Store.</p>
     */
    private void checkForUpdates() {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final String manifestUrl = getPreferenceManager().getSharedPreferences()
                .getString("settings_update_manifest_url", "");
        if (manifestUrl.isEmpty()) {
            Toast.makeText(context, R.string.settings_update_failed, Toast.LENGTH_LONG).show();
            return;
        }
        final int versionCode = BuildConfig.VERSION_CODE;

        new Thread(() -> {
            UpdateInfo update = null;
            String message;
            try {
                RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
                UpdateChecker checker = new UpdateChecker(app.getHttpClient(), manifestUrl);
                update = checker.check(versionCode);
                message = update == null
                        ? getString(R.string.settings_update_none)
                        : getString(R.string.settings_update_available, update.versionName);
            } catch (Exception e) {
                message = getString(R.string.settings_update_failed);
            }
            final UpdateInfo found = update;
            final String result = message;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                if (!isAdded()) {
                    return;
                }
                if (found == null) {
                    Toast.makeText(context, result, Toast.LENGTH_LONG).show();
                    return;
                }
                // An update was found, so the user can download it and let
                // the system install it.
                askToInstallUpdate(found);
            });
        }, "RadioDroidUpdateCheck").start();
    }

    /**
     * Asks the user whether the update should be downloaded and installed.
     */
    private void askToInstallUpdate(final UpdateInfo update) {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        String message = update.releaseNotes == null || update.releaseNotes.trim().isEmpty()
                ? getString(R.string.settings_update_available, update.versionName)
                : getString(R.string.settings_update_available, update.versionName)
                + "\n\n" + update.releaseNotes.trim();

        new AlertDialog.Builder(context)
                .setTitle(R.string.settings_update_available_title)
                .setMessage(message)
                .setCancelable(true)
                .setPositiveButton(R.string.settings_update_install, (dialog, which) -> downloadAndInstallUpdate(update))
                .setNegativeButton(R.string.no, null)
                .show();
    }

    /**
     * Downloads the update and hands it to the system for the installation.
     */
    private void downloadAndInstallUpdate(final UpdateInfo update) {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        Toast.makeText(context, R.string.settings_update_downloading, Toast.LENGTH_SHORT).show();

        new Thread(() -> {
            RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
            UpdateDownloader downloader = new UpdateDownloader(app.getHttpClient());
            final File file = downloader.download(context, update);

            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                if (!isAdded()) {
                    return;
                }
                if (file == null) {
                    Toast.makeText(context, R.string.settings_update_failed, Toast.LENGTH_LONG).show();
                    return;
                }
                installUpdate(context, file);
            });
        }, "RadioDroidUpdateDownload").start();
    }

    /**
     * Lets the system install the downloaded file.
     */
    private void installUpdate(@NonNull Context context, @NonNull File file) {
        try {
            Uri apkUri = FileProvider.getUriForFile(context,
                    context.getPackageName() + ".fileprovider", file);

            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
        } catch (Exception e) {
            AppLog.w("FragmentSettings", "The update could not be installed: " + e.getMessage());
            Toast.makeText(context, R.string.settings_update_failed, Toast.LENGTH_LONG).show();
        }
    }

    private Object getSystemService() {
        return  getActivity().getSystemService(Context.UI_MODE_SERVICE);
    }

    /*
    private void setServersData(String[] list, ListPreference servers) {
        servers.setEntries(list);
        if (list.length > 0){
            servers.setDefaultValue(list[0]);
        }
        servers.setEntryValues(list);
    }

    void updateDnsList(final ListPreference lp){
        final AsyncTask<Void, Void, String[]> xxx = new AsyncTask<Void, Void, String[]>() {
            @Override
            protected String[] doInBackground(Void... params) {
                return RadioBrowserServerManager.getServerList(false, HttpClient.getInstance(), getContext());
            }

            @Override
            protected void onPostExecute(String[] result) {
                setServersData(result, lp);
                super.onPostExecute(result);
            }
        }.execute();
    }
    */

    @Override
    public void onResume() {
        super.onResume();
        getPreferenceManager().getSharedPreferences().registerOnSharedPreferenceChangeListener(this);

        refreshToolbar();

        if(isToplevel())
            refreshToplevelIcons();

        // The switch of the SiriusXM channels stands on the screen of the
        // import as well. Both of them write into the same preference, so the
        // switch of the settings has to show the value that is stored now.
        Preference xmPlaylist = findPreference(XmPlaylistSettings.PREF_ENABLED);
        if (xmPlaylist instanceof SwitchPreferenceCompat && getContext() != null) {
            ((SwitchPreferenceCompat) xmPlaylist)
                    .setChecked(XmPlaylistSettings.isEnabled(getContext()));
        }

        if(findPreference("shareapp_package") != null)
            findPreference("shareapp_package").setSummary(getPreferenceManager().getSharedPreferences().getString("shareapp_package", ""));

        Preference batPref = getPreferenceScreen().findPreference(getString(R.string.key_ignore_battery_optimization));
        if (batPref != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) { // the second condition should already follow from the first
            updateBatteryPrefDescription(batPref);
        }
    }

    @Override
    public void onPause() {
        getPreferenceManager().getSharedPreferences().unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @RequiresApi(23)
    private void updateBatteryPrefDescription(Preference batPref) {
        PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
        if (pm.isIgnoringBatteryOptimizations(getContext().getPackageName())) {
            batPref.setSummary(R.string.settings_ignore_battery_optimization_summary_on);
        } else {
            batPref.setSummary(R.string.settings_ignore_battery_optimization_summary_off);
        }
    }


    private void setupPortableBackupPreferences() {
        bindPortableBackupAction("settings_portable_backup_export", this::beginPortableBackupExport);
        bindPortableBackupAction("settings_portable_backup_share", this::beginPortableBackupShare);
        bindPortableBackupAction("settings_portable_backup_import", () ->
                confirmPortableBackupRestore(() ->
                        portableBackupImportLauncher.launch(new String[]{"*/*"})));
        bindPortableBackupAction("settings_portable_backup_restore_latest", () ->
                confirmPortableBackupRestore(this::restoreLatestAutomaticBackup));
    }

    private void bindPortableBackupAction(String key, Runnable action) {
        Preference preference = findPreference(key);
        if (preference != null) {
            preference.setOnPreferenceClickListener(clicked -> {
                action.run();
                return true;
            });
        }
    }

    private boolean portableBackupWantsCredentials() {
        SharedPreferences preferences = getPreferenceManager().getSharedPreferences();
        return preferences != null && preferences.getBoolean(
                PortableBackupSettings.PREF_INCLUDE_CREDENTIALS, false);
    }

    private boolean portableBackupWantsSongHistory() {
        SharedPreferences preferences = getPreferenceManager().getSharedPreferences();
        return preferences == null || preferences.getBoolean(
                PortableBackupSettings.PREF_INCLUDE_SONG_HISTORY, true);
    }

    private void beginPortableBackupExport() {
        if (portableBackupWantsCredentials()) {
            askForNewBackupPassphrase(passphrase -> {
                pendingExportPassphrase = passphrase;
                portableBackupExportLauncher.launch(getString(R.string.portable_backup_file_name));
            }, () -> {
                clearPendingExportPassphrase();
                portableBackupExportLauncher.launch(getString(R.string.portable_backup_file_name));
            });
        } else {
            clearPendingExportPassphrase();
            portableBackupExportLauncher.launch(getString(R.string.portable_backup_file_name));
        }
    }

    private void beginPortableBackupShare() {
        if (portableBackupWantsCredentials()) {
            askForNewBackupPassphrase(this::startPortableBackupShare,
                    () -> startPortableBackupShare(null));
        } else {
            startPortableBackupShare(null);
        }
    }

    private interface BackupPassphraseCallback {
        void onPassphrase(char[] passphrase);
    }

    private void askForNewBackupPassphrase(@NonNull BackupPassphraseCallback callback,
                                           @NonNull Runnable exportWithoutPassword) {
        if (!isAdded()) {
            return;
        }
        final EditText first = new EditText(requireContext());
        first.setHint(R.string.portable_backup_passphrase_hint);
        first.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText second = new EditText(requireContext());
        second.setHint(R.string.portable_backup_passphrase_confirm_hint);
        second.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int horizontal = (int) (24 * getResources().getDisplayMetrics().density);
        int top = (int) (12 * getResources().getDisplayMetrics().density);
        layout.setPadding(horizontal, top, horizontal, 0);
        layout.addView(first);
        layout.addView(second);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.portable_backup_passphrase_title)
                .setMessage(R.string.portable_backup_passphrase_message)
                .setView(layout)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.portable_backup_export_without_password,
                        (clicked, which) -> exportWithoutPassword.run())
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(shown -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    char[] one = charsOf(first);
                    char[] two = charsOf(second);
                    if (one.length < 8) {
                        PortableBackupCrypto.clear(one);
                        PortableBackupCrypto.clear(two);
                        Toast.makeText(getContext(), R.string.portable_backup_passphrase_too_short,
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (!java.util.Arrays.equals(one, two)) {
                        PortableBackupCrypto.clear(one);
                        PortableBackupCrypto.clear(two);
                        Toast.makeText(getContext(), R.string.portable_backup_passphrase_mismatch,
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    PortableBackupCrypto.clear(two);
                    dialog.dismiss();
                    callback.onPassphrase(one);
                }));
        dialog.show();
    }

    private static char[] charsOf(@NonNull EditText editText) {
        CharSequence text = editText.getText();
        char[] chars = new char[text.length()];
        for (int i = 0; i < text.length(); i++) {
            chars[i] = text.charAt(i);
        }
        return chars;
    }

    private void clearPendingExportPassphrase() {
        PortableBackupCrypto.clear(pendingExportPassphrase);
        pendingExportPassphrase = null;
    }

    private void startPortableBackupExport(@NonNull Uri uri) {
        if (!isAdded()) {
            clearPendingExportPassphrase();
            return;
        }
        final Context appContext = requireContext().getApplicationContext();
        final char[] passphrase = pendingExportPassphrase;
        pendingExportPassphrase = null;
        final boolean includeCredentials = passphrase != null && passphrase.length > 0;
        final boolean includeSongHistory = portableBackupWantsSongHistory();
        showPortableBackupProgress(R.string.portable_backup_working_export);
        new Thread(() -> {
            try {
                PortableBackupResult result;
                OutputStream output = appContext.getContentResolver().openOutputStream(uri, "wt");
                if (output == null) {
                    throw new java.io.IOException("The backup file could not be opened.");
                }
                try {
                    result = PortableBackupManager.exportBackup(appContext, output,
                            includeCredentials, passphrase, includeSongHistory);
                } finally {
                    output.close();
                }
                PortableBackupCrypto.clear(passphrase);
                final PortableBackupResult exported = result;
                final String doneMessage = appContext.getString(R.string.portable_backup_export_done,
                        exported.favouritesAdded, exported.stationsAdded, exported.foldersAdded,
                        exported.recordingSchedulesAdded);
                runOnUiThread(() -> {
                    hidePortableBackupProgress();
                    Toast.makeText(appContext, doneMessage, Toast.LENGTH_LONG).show();
                });
            } catch (Exception e) {
                PortableBackupCrypto.clear(passphrase);
                AppLog.w("PortableBackupUI", "The portable backup export failed: " + e);
                final String message = portableBackupErrorMessage(appContext, e);
                runOnUiThread(() -> {
                    hidePortableBackupProgress();
                    Toast.makeText(appContext, message, Toast.LENGTH_LONG).show();
                });
            }
        }, "PortableBackupExport").start();
    }

    private void startPortableBackupShare(final char[] passphrase) {
        if (!isAdded()) {
            PortableBackupCrypto.clear(passphrase);
            return;
        }
        final Context appContext = requireContext().getApplicationContext();
        final boolean includeCredentials = passphrase != null && passphrase.length > 0;
        final boolean includeSongHistory = portableBackupWantsSongHistory();
        showPortableBackupProgress(R.string.portable_backup_working_export);
        new Thread(() -> {
            try {
                final File file = PortableBackupSharer.writeShareFile(appContext,
                        includeCredentials, passphrase, includeSongHistory);
                PortableBackupCrypto.clear(passphrase);
                runOnUiThread(() -> {
                    hidePortableBackupProgress();
                    Context shareContext = getContext() != null ? getContext() : appContext;
                    if (!PortableBackupSharer.share(shareContext, file)) {
                        Toast.makeText(appContext, R.string.portable_backup_share_failed,
                                Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                PortableBackupCrypto.clear(passphrase);
                AppLog.w("PortableBackupUI", "The portable backup share failed: " + e);
                runOnUiThread(() -> {
                    hidePortableBackupProgress();
                    Toast.makeText(appContext, R.string.portable_backup_share_failed,
                            Toast.LENGTH_LONG).show();
                });
            }
        }, "PortableBackupShare").start();
    }

    private void confirmPortableBackupRestore(@NonNull Runnable action) {
        if (!isAdded()) {
            return;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.portable_backup_restore_confirm_title)
                .setMessage(R.string.portable_backup_restore_confirm_message)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> action.run())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void inspectPortableBackup(@NonNull Uri uri) {
        if (!isAdded()) {
            return;
        }
        final Context appContext = requireContext().getApplicationContext();
        new Thread(() -> {
            boolean hasCredentials = false;
            String errorMessage = null;
            try {
                InputStream input = appContext.getContentResolver().openInputStream(uri);
                if (input == null) {
                    throw new java.io.IOException("The backup file could not be opened.");
                }
                try {
                    String json = PortableBackupZip.readBackupJsonText(input);
                    PortableBackupData data = PortableBackupFormat.parse(json);
                    hasCredentials = data.hasEncryptedCredentials();
                } finally {
                    input.close();
                }
            } catch (Exception e) {
                errorMessage = portableBackupErrorMessage(appContext, e);
                AppLog.w("PortableBackupUI", "The portable backup could not be read: " + e);
            }
            final boolean credentials = hasCredentials;
            final String failure = errorMessage;
            runOnUiThread(() -> {
                if (failure != null) {
                    Toast.makeText(appContext, failure, Toast.LENGTH_LONG).show();
                } else if (credentials) {
                    askForImportBackupPassphrase(uri);
                } else {
                    startPortableBackupImport(uri, null);
                }
            });
        }, "PortableBackupInspect").start();
    }

    private void askForImportBackupPassphrase(@NonNull Uri uri) {
        if (!isAdded()) {
            return;
        }
        final EditText input = new EditText(requireContext());
        input.setHint(R.string.portable_backup_passphrase_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        int horizontal = (int) (24 * getResources().getDisplayMetrics().density);
        int top = (int) (12 * getResources().getDisplayMetrics().density);
        input.setPadding(horizontal, top, horizontal, 0);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.portable_backup_import_passphrase_title)
                .setMessage(R.string.portable_backup_import_passphrase_message)
                .setView(input)
                .setPositiveButton(R.string.portable_backup_restore_credentials, null)
                .setNegativeButton(R.string.portable_backup_skip_credentials,
                        (clicked, which) -> startPortableBackupImport(uri, null))
                .setNeutralButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(shown -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    char[] passphrase = charsOf(input);
                    if (passphrase.length == 0) {
                        PortableBackupCrypto.clear(passphrase);
                        Toast.makeText(getContext(), R.string.portable_backup_passphrase_required,
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    dialog.dismiss();
                    startPortableBackupImport(uri, passphrase);
                }));
        dialog.show();
    }

    private void startPortableBackupImport(@NonNull Uri uri, final char[] passphrase) {
        if (!isAdded()) {
            PortableBackupCrypto.clear(passphrase);
            return;
        }
        final Context appContext = requireContext().getApplicationContext();
        showPortableBackupProgress(R.string.portable_backup_working_import);
        new Thread(() -> {
            try {
                InputStream input = appContext.getContentResolver().openInputStream(uri);
                if (input == null) {
                    throw new java.io.IOException("The backup file could not be opened.");
                }
                finishPortableBackupImport(appContext, input, passphrase);
            } catch (Exception e) {
                failPortableBackupImport(appContext, passphrase, e);
            }
        }, "PortableBackupImport").start();
    }

    private void startPortableBackupImport(@NonNull File file, final char[] passphrase) {
        if (!isAdded()) {
            PortableBackupCrypto.clear(passphrase);
            return;
        }
        final Context appContext = requireContext().getApplicationContext();
        showPortableBackupProgress(R.string.portable_backup_working_import);
        new Thread(() -> {
            try {
                finishPortableBackupImport(appContext, new FileInputStream(file), passphrase);
            } catch (Exception e) {
                failPortableBackupImport(appContext, passphrase, e);
            }
        }, "PortableBackupImport").start();
    }

    private void finishPortableBackupImport(@NonNull Context appContext,
                                            @NonNull InputStream input,
                                            final char[] passphrase)
            throws Exception {
        PortableBackupResult result;
        try {
            result = PortableBackupManager.importBackup(appContext, input, passphrase);
        } finally {
            input.close();
            PortableBackupCrypto.clear(passphrase);
        }
        final PortableBackupResult imported = result;
        final String doneMessage = appContext.getString(R.string.portable_backup_import_done,
                imported.favouritesAdded, imported.stationsAdded, imported.foldersAdded,
                imported.recordingSchedulesAdded, imported.songHistoryAdded);
        runOnUiThread(() -> {
            hidePortableBackupProgress();
            Toast.makeText(appContext, doneMessage, Toast.LENGTH_LONG).show();
        });
    }

    private void failPortableBackupImport(@NonNull Context appContext,
                                          final char[] passphrase,
                                          @NonNull Exception e) {
        PortableBackupCrypto.clear(passphrase);
        AppLog.w("PortableBackupUI", "The portable backup import failed: " + e);
        final String message = portableBackupErrorMessage(appContext, e);
        runOnUiThread(() -> {
            hidePortableBackupProgress();
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show();
        });
    }

    @NonNull
    private static String portableBackupErrorMessage(@NonNull Context appContext, @NonNull Exception e) {
        if (e instanceof PortableBackupException
                && e.getMessage() != null
                && !e.getMessage().trim().isEmpty()) {
            return e.getMessage();
        }
        return appContext.getString(R.string.portable_backup_failed);
    }

    private void restoreLatestAutomaticBackup() {
        if (!isAdded()) {
            return;
        }
        final Context appContext = requireContext().getApplicationContext();
        new Thread(() -> {
            File latest = null;
            File directory = PortableBackupManager.automaticBackupDirectory(appContext);
            if (directory != null) {
                List<File> backups = PortableBackupStore.backups(directory);
                if (!backups.isEmpty()) {
                    latest = backups.get(backups.size() - 1);
                }
            }
            final File backup = latest;
            runOnUiThread(() -> {
                if (backup == null) {
                    Toast.makeText(appContext, R.string.portable_backup_no_automatic,
                            Toast.LENGTH_LONG).show();
                } else {
                    startPortableBackupImport(backup, null);
                }
            });
        }, "PortableBackupLatest").start();
    }

    private void showPortableBackupProgress(int message) {
        if (!isAdded()) {
            return;
        }
        hidePortableBackupProgress();
        portableProgressDialog = new AlertDialog.Builder(requireContext())
                .setMessage(message)
                .setCancelable(false)
                .create();
        portableProgressDialog.show();
    }

    private void hidePortableBackupProgress() {
        if (portableProgressDialog != null) {
            portableProgressDialog.dismiss();
            portableProgressDialog = null;
        }
    }

    private void runOnUiThread(@NonNull Runnable action) {
        if (getActivity() != null) {
            getActivity().runOnUiThread(action);
        }
    }

    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences,
                                          String key) {
        if (BuildConfig.DEBUG) {
            AppLog.d("AAA", "changed key:" + key);
        }
        if (key.equals("alarm_external")) {
            boolean active = sharedPreferences.getBoolean(key, false);
            if (active) {
                ApplicationSelectorDialog newFragment = new ApplicationSelectorDialog();
                newFragment.setCallback(this);
                newFragment.show(getActivity().getSupportFragmentManager(), "appPicker");
            }
        }
        if (key.equals(PortableBackupSettings.PREF_AUTO_BACKUP)) {
            PortableBackupWorker.applySetting(requireContext());
        }
        if (key.equals("theme_name") || key.equals("circular_icons") || key.equals("bottom_navigation")) {
            if (key.equals("circular_icons"))
                ((RadioDroidApp) getActivity().getApplication()).getFavouriteManager().updateShortcuts();
            getActivity().recreate();
        }
    }

    @Override
    public void onAppSelected(String packageName, String activityName) {
        if (BuildConfig.DEBUG) {
            AppLog.d("SEL", "selected:" + packageName + "/" + activityName);
        }
        SharedPreferences.Editor ed = getPreferenceManager().getSharedPreferences().edit();
        ed.putString("shareapp_package", packageName);
        ed.putString("shareapp_activity", activityName);
        ed.apply();

        findPreference("shareapp_package").setSummary(packageName);
    }

    private void refreshArtworkCacheSummary(@NonNull Preference preference) {
        final Context appContext = requireContext().getApplicationContext();
        new Thread(() -> {
            long bytes = computeArtworkCacheBytes(appContext);
            String formatted = Utils.getReadableBytes(bytes);
            runOnUiThread(() -> {
                if (isAdded()) {
                    preference.setSummary(getString(R.string.settings_artwork_cache_size, formatted));
                }
            });
        }, "ArtworkCacheSize").start();
    }

    private void clearArtworkCacheAndRefresh(@NonNull Preference preference) {
        final Context appContext = requireContext().getApplicationContext();
        final RadioDroidApp app = (RadioDroidApp) appContext;
        com.bumptech.glide.Glide.get(appContext).clearMemory();
        new Thread(() -> {
            app.getTrackMetadataSearcher().clearCache();
            com.bumptech.glide.Glide.get(appContext).clearDiskCache();
            long bytes = computeArtworkCacheBytes(appContext);
            String formatted = Utils.getReadableBytes(bytes);
            runOnUiThread(() -> {
                if (isAdded()) {
                    preference.setSummary(getString(R.string.settings_artwork_cache_size, formatted));
                    Toast.makeText(appContext, R.string.settings_artwork_cache_cleared, Toast.LENGTH_SHORT).show();
                }
            });
        }, "ArtworkCacheClear").start();
    }

    private static long computeArtworkCacheBytes(@NonNull Context appContext) {
        long total = 0L;
        java.io.File artworkDir = new java.io.File(appContext.getCacheDir(), "artwork-cache");
        total += directorySizeBytes(artworkDir);
        java.io.File glideDir = com.bumptech.glide.Glide.getPhotoCacheDir(appContext);
        if (glideDir != null) {
            total += directorySizeBytes(glideDir);
        }
        return total;
    }

    private static long directorySizeBytes(@androidx.annotation.Nullable java.io.File dir) {
        if (dir == null || !dir.exists()) return 0L;
        if (dir.isFile()) return dir.length();
        long sum = 0L;
        java.io.File[] children = dir.listFiles();
        if (children != null) {
            for (java.io.File child : children) {
                sum += directorySizeBytes(child);
            }
        }
        return sum;
    }
}
