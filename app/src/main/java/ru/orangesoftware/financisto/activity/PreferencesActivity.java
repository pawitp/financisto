/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 *
 * Contributors:
 *     Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.activity;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.browser.customtabs.CustomTabsIntent;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.export.dropbox.Dropbox;
import ru.orangesoftware.financisto.rates.ExchangeRateProviderFactory;
import ru.orangesoftware.financisto.suggest.TrustedApps;
import ru.orangesoftware.financisto.sync.Sync;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.PreferenceUtils;
import ru.orangesoftware.financisto.utils.SafStorageHelper;

public class PreferencesActivity extends AppCompatActivity
        implements PreferenceFragmentCompat.OnPreferenceStartScreenCallback {


    static final String SHOW_DROPBOX = "showDropbox";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(android.R.id.content, SettingsFragment.newInstance(null))
                    .commit();
        }
    }

    @Override
    public boolean onPreferenceStartScreen(@NonNull PreferenceFragmentCompat caller, @NonNull PreferenceScreen pref) {
        getSupportFragmentManager().beginTransaction()
                .replace(android.R.id.content, SettingsFragment.newInstance(pref.getKey()))
                .addToBackStack(pref.getKey())
                .commit();
        return true;
    }

    public static class SettingsFragment extends PreferenceFragmentCompat {

        private final ActivityResultLauncher<android.content.Intent> pickBackupFolder =
                registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            Context context = requireContext();
                            SafStorageHelper.persistUriPermissions(context, uri);
                            MyPreferences.setDatabaseBackupFolderUri(context, uri.toString());
                            setCurrentDatabaseBackupFolder();
                        }
                    }
                });

        private Dropbox dropbox;
        private boolean isRoot;
        private boolean signingIn;

        private final SharedPreferences.OnSharedPreferenceChangeListener syncListener =
                (prefs, key) -> updateSync();

        static SettingsFragment newInstance(String rootKey) {
            SettingsFragment f = new SettingsFragment();
            Bundle args = new Bundle();
            args.putString(ARG_PREFERENCE_ROOT, rootKey);
            f.setArguments(args);
            return f;
        }

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            setPreferencesFromResource(R.xml.preferences, rootKey);
            PreferenceUtils.removeIconSpace(getPreferenceScreen());
            isRoot = rootKey == null;
            if (isRoot) {
                setupRootPreferences();
                if (savedInstanceState == null && requireActivity().getIntent().getBooleanExtra(SHOW_DROPBOX, false)) {
                    scrollToPreference("dropbox_authorize");
                }
            }
        }

        private void setupRootPreferences() {
            dropbox = new Dropbox(requireActivity());
            requirePreference("ui_theme").setOnPreferenceChangeListener((preference, newValue) -> {
                AppCompatDelegate.setDefaultNightMode(MyPreferences.nightMode((String) newValue));
                return true;
            });
            ListPreference uiLanguage = requirePreference("ui_language");
            uiLanguage.setValue(MyPreferences.getUiLanguage(requireContext()));
            uiLanguage.setOnPreferenceChangeListener((preference, newValue) -> {
                MyPreferences.setUiLanguage(requireContext(), (String) newValue);
                return true;
            });
            requirePreference("database_backup_folder").setOnPreferenceClickListener(p -> {
                pickBackupFolder.launch(SafStorageHelper.createDirectoryPickerIntent());
                return true;
            });
            requirePreference("dropbox_authorize").setOnPreferenceClickListener(p -> {
                dropbox.startAuth();
                return true;
            });
            requirePreference("dropbox_unlink").setOnPreferenceClickListener(p -> {
                dropbox.deAuth();
                linkToDropbox();
                return true;
            });
            EditTextPreference pOpenExchangeRatesAppId = requirePreference("openexchangerates_app_id");
            pOpenExchangeRatesAppId.setSummaryProvider(preference -> TextUtils.isEmpty(pOpenExchangeRatesAppId.getText())
                    ? getString(R.string.openexchangerates_app_id_summary) : pOpenExchangeRatesAppId.getText());
            ListPreference pTodayRates = requirePreference("exchange_rate_provider");
            ListPreference pPastRates = requirePreference("exchange_rate_history_provider");
            String openExchangeRates = ExchangeRateProviderFactory.openexchangerates.name();
            pTodayRates.setOnPreferenceChangeListener((preference, newValue) -> {
                pOpenExchangeRatesAppId.setVisible(openExchangeRates.equals(newValue)
                        || openExchangeRates.equals(pPastRates.getValue()));
                return true;
            });
            pPastRates.setOnPreferenceChangeListener((preference, newValue) -> {
                pOpenExchangeRatesAppId.setVisible(openExchangeRates.equals(newValue)
                        || openExchangeRates.equals(pTodayRates.getValue()));
                return true;
            });
            pOpenExchangeRatesAppId.setVisible(MyPreferences.isOpenExchangeRatesProviderSelected(requireContext()));
            linkToDropbox();
            setCurrentDatabaseBackupFolder();
            setupSync();
            requirePreference("suggestion_apps").setOnPreferenceClickListener(p -> {
                chooseSuggestionAppToRemove();
                return true;
            });
        }

        private void updateSuggestionApps() {
            Context context = requireContext();
            List<String> labels = new ArrayList<>();
            for (String packageName : TrustedApps.packages(context)) {
                labels.add(TrustedApps.label(context, packageName));
            }
            requirePreference("suggestion_apps").setSummary(labels.isEmpty()
                    ? getString(R.string.suggestions_apps_none) : String.join(", ", labels));
        }

        /** Lists the apps allowed to suggest changes; picking one asks whether to stop allowing it. */
        private void chooseSuggestionAppToRemove() {
            Context context = requireContext();
            List<String> packages = TrustedApps.packages(context);
            if (packages.isEmpty()) {
                return;
            }
            String[] items = new String[packages.size()];
            for (int i = 0; i < items.length; i++) {
                items[i] = TrustedApps.label(context, packages.get(i)) + "\n" + packages.get(i);
            }
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.suggestions_apps)
                    .setItems(items, (d, which) -> {
                        String packageName = packages.get(which);
                        new MaterialAlertDialogBuilder(context)
                                .setTitle(getString(R.string.suggestions_remove_title, TrustedApps.label(context, packageName)))
                                .setMessage(R.string.suggestions_remove_message)
                                .setPositiveButton(R.string.suggestions_remove, (d2, w) -> {
                                    TrustedApps.remove(context, packageName);
                                    updateSuggestionApps();
                                })
                                .setNegativeButton(R.string.cancel, null)
                                .show();
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        }

        private void setupSync() {
            EditTextPreference server = requirePreference("sync_server_url");
            server.setOnBindEditTextListener(editText -> {
                editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
                editText.setSelection(editText.getText().length());
            });
            server.setOnPreferenceChangeListener((preference, newValue) -> {
                Sync.setServerUrl(requireContext(), (String) newValue);
                updateSync();
                return false;
            });
            requirePreference("sync_sign_in").setOnPreferenceClickListener(p -> {
                signIn();
                return true;
            });
            requirePreference("sync_now").setOnPreferenceClickListener(p -> {
                Sync.syncNow(requireContext());
                return true;
            });
            requirePreference("sync_sign_out").setOnPreferenceClickListener(p -> {
                Sync.signOut(requireContext(), (result, error) -> {
                    if (error != null && isAdded()) {
                        Toast.makeText(requireContext(), error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                    updateSync();
                });
                return true;
            });
            updateSync();
        }

        private void signIn() {
            Context context = requireContext();
            String server = Sync.getServerUrl(context);
            if (server.isEmpty()) {
                Toast.makeText(context, R.string.sync_no_server, Toast.LENGTH_SHORT).show();
                return;
            }
            signingIn = true;
            updateSync();
            Sync.beginSignIn(context, server, (uri, error) -> {
                signingIn = false;
                if (!isAdded()) {
                    return;
                }
                updateSync();
                if (error != null) {
                    Toast.makeText(requireContext(), getString(R.string.sync_sign_in_failed, error.getMessage()), Toast.LENGTH_LONG).show();
                    return;
                }
                try {
                    new CustomTabsIntent.Builder().build().launchUrl(requireActivity(), uri);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(requireContext(), R.string.sync_no_browser, Toast.LENGTH_LONG).show();
                }
            });
        }

        private void updateSync() {
            if (!isRoot || !isAdded()) {
                return;
            }
            Context context = requireContext();
            boolean enabled = Sync.isEnabled(context);
            boolean needsSignIn = Sync.needsSignIn(context);
            String server = Sync.getServerUrl(context);

            EditTextPreference serverPref = requirePreference("sync_server_url");
            serverPref.setText(server);
            serverPref.setSummary(server.isEmpty() ? getString(R.string.sync_server_url_not_set) : server);
            serverPref.setEnabled(!enabled);

            Preference signIn = requirePreference("sync_sign_in");
            signIn.setVisible(!enabled || needsSignIn);
            signIn.setEnabled(!signingIn && !server.isEmpty());
            signIn.setTitle(needsSignIn ? R.string.sync_sign_in_again : R.string.sync_sign_in);
            signIn.setSummary(signingIn ? getString(R.string.sync_opening_sign_in)
                    : needsSignIn ? signInAgainReason(context)
                    : getString(R.string.sync_sign_in_summary));

            Preference now = requirePreference("sync_now");
            now.setVisible(enabled && !needsSignIn);
            now.setSummary(syncStatus(context));

            requirePreference("sync_sign_out").setVisible(enabled);
        }

        /** Why sync stopped (the error that stopped it), or the general reason. */
        private String signInAgainReason(Context context) {
            String error = Sync.getLastError(context);
            return error != null ? getString(R.string.sync_stopped_reason, error)
                    : getString(R.string.sync_sign_in_again_summary);
        }

        private String syncStatus(Context context) {
            String error = Sync.getLastError(context);
            if (error != null) {
                return getString(R.string.sync_status_error, error);
            }
            long last = Sync.getLastSync(context);
            if (last == 0) {
                return getString(R.string.sync_status_never);
            }
            if (Math.abs(System.currentTimeMillis() - last) < DateUtils.MINUTE_IN_MILLIS) {
                return getString(R.string.sync_status_just_now);
            }
            return getString(R.string.sync_status_last, DateUtils.getRelativeDateTimeString(context, last,
                    DateUtils.MINUTE_IN_MILLIS, DateUtils.WEEK_IN_MILLIS, 0));
        }

        @Override
        public void onResume() {
            super.onResume();
            PreferenceScreen screen = getPreferenceScreen();
            CharSequence title = screen != null ? screen.getTitle() : null;
            requireActivity().setTitle(title != null ? title : getString(R.string.preferences));
            if (isRoot) {
                dropbox.completeAuth();
                linkToDropbox();
                Sync.preferences(requireContext()).registerOnSharedPreferenceChangeListener(syncListener);
                updateSync();
                updateSuggestionApps();
            }
        }

        @Override
        public void onPause() {
            super.onPause();
            if (isRoot) {
                Sync.preferences(requireContext()).unregisterOnSharedPreferenceChangeListener(syncListener);
            }
        }

        @NonNull
        private <T extends Preference> T requirePreference(String key) {
            T p = findPreference(key);
            if (p == null) {
                throw new IllegalStateException("Missing preference " + key);
            }
            return p;
        }

        private void linkToDropbox() {
            boolean dropboxAuthorized = MyPreferences.isDropboxAuthorized(requireContext());
            requirePreference("dropbox_unlink").setEnabled(dropboxAuthorized);
            requirePreference("dropbox_upload_backup").setEnabled(dropboxAuthorized);
            requirePreference("dropbox_upload_autobackup").setEnabled(dropboxAuthorized);
        }

        private void setCurrentDatabaseBackupFolder() {
            Context context = requireContext();
            String folder = SafStorageHelper.hasDirectoryAccess(context)
                    ? SafStorageHelper.getDirectoryDisplayName(context)
                    : getString(R.string.no_folder_selected);
            requirePreference("database_backup_folder")
                    .setSummary(getString(R.string.database_backup_folder_summary, folder));
        }
    }

}
