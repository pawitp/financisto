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
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.export.dropbox.Dropbox;
import ru.orangesoftware.financisto.rates.ExchangeRateProviderFactory;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.PreferenceUtils;
import ru.orangesoftware.financisto.utils.SafStorageHelper;

public class PreferencesActivity extends AppCompatActivity
        implements PreferenceFragmentCompat.OnPreferenceStartScreenCallback {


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
            Preference pOpenExchangeRatesAppId = requirePreference("openexchangerates_app_id");
            requirePreference("exchange_rate_provider").setOnPreferenceChangeListener((preference, newValue) -> {
                pOpenExchangeRatesAppId.setEnabled(
                        ExchangeRateProviderFactory.openexchangerates.name().equals(newValue));
                return true;
            });
            pOpenExchangeRatesAppId.setEnabled(MyPreferences.isOpenExchangeRatesProviderSelected(requireContext()));
            linkToDropbox();
            setCurrentDatabaseBackupFolder();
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
