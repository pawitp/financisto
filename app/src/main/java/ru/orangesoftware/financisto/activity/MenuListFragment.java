/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 * <p/>
 * Contributors:
 * Denis Solonenko - initial API and implementation
 * Abdsandryk Souza - implementing 2D chart reports
 ******************************************************************************/
package ru.orangesoftware.financisto.activity;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.databinding.MenuRowBinding;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.dialog.BusyDialog;
import ru.orangesoftware.financisto.utils.BackgroundTask;
import ru.orangesoftware.financisto.utils.IntegrityFix;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.SafStorageHelper;

import static ru.orangesoftware.financisto.service.DailyAutoBackupScheduler.scheduleNextAutoBackup;

public class MenuListFragment extends Fragment {

    private final ActivityResultLauncher<Intent> preferences = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                updateBackupDestination();
                scheduleNextAutoBackup(requireContext());
            });

    private final ActivityResultLauncher<Uri> backupFolder = folderPicker(true);
    private final ActivityResultLauncher<Uri> restoreFolder = folderPicker(false);
    private TextView destination;

    public MenuListFragment() {
        super(R.layout.activity_menu_list);
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        ViewGroup items = view.findViewById(R.id.menu_items);
        heading(items, R.string.menu_general);
        row(items, R.string.preferences, R.drawable.drawer_action_preferences, this::openPreferences);

        heading(items, R.string.menu_manage);
        row(items, R.string.categories, R.drawable.ic_action_category, () -> open(CategoryListActivity2.class));
        row(items, R.string.projects, R.drawable.ic_menu_projects, () -> open(ProjectListActivity.class));
        row(items, R.string.currencies, R.drawable.ic_action_money, () -> open(CurrencyListActivity.class));
        row(items, R.string.exchange_rates, R.drawable.ic_action_line_chart, () -> open(ExchangeRatesListActivity.class));

        heading(items, R.string.menu_backup_restore);
        destination = row(items, R.string.backup_database, R.drawable.actionbar_db_backup, this::backUp);
        updateBackupDestination();
        destination.setVisibility(View.VISIBLE);
        row(items, R.string.restore_backup, R.drawable.actionbar_db_restore, this::restore);

        heading(items, R.string.other);
        TextView summary = row(items, R.string.integrity_fix, R.drawable.actionbar_flash,
                () -> new IntegrityFixTask(requireActivity()).execute());
        summary.setText(R.string.integrity_fix_summary);
        summary.setVisibility(View.VISIBLE);
        row(items, R.string.about, R.drawable.ic_action_info, () -> open(AboutActivity.class));
    }

    private void heading(ViewGroup items, int title) {
        TextView heading = (TextView) getLayoutInflater().inflate(R.layout.menu_heading, items, false);
        heading.setText(title);
        items.addView(heading);
    }

    private TextView row(ViewGroup items, int title, int icon, Runnable action) {
        MenuRowBinding row = MenuRowBinding.inflate(getLayoutInflater(), items, true);
        row.title.setText(title);
        row.icon.setImageResource(icon);
        row.getRoot().setOnClickListener(v -> action.run());
        return row.summary;
    }

    private void updateBackupDestination() {
        destination.setText(MyPreferences.isDropboxUploadBackups(requireContext())
                ? R.string.backup_both : R.string.backup_local);
    }

    @Override
    public void onDestroyView() {
        destination = null;
        super.onDestroyView();
    }

    private void open(Class<? extends Activity> screen) {
        startActivity(new Intent(requireContext(), screen));
    }

    private void openPreferences() {
        preferences.launch(new Intent(requireContext(), PreferencesActivity.class));
    }

    private ActivityResultLauncher<Uri> folderPicker(boolean forBackup) {
        return registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri == null) return;
            SafStorageHelper.persistUriPermissions(requireContext(), uri);
            MyPreferences.setDatabaseBackupFolderUri(requireContext(), uri.toString());
            if (!SafStorageHelper.hasDirectoryAccess(requireContext())) {
                Toast.makeText(requireContext(), R.string.select_folder_required, Toast.LENGTH_LONG).show();
            } else if (forBackup) {
                backUp();
            } else {
                restore();
            }
        });
    }

    private void backUp() {
        if (SafStorageHelper.hasDirectoryAccess(requireContext())) {
            BackupDialogs.backUp(requireActivity());
        } else {
            backupFolder.launch(null);
        }
    }

    private void restore() {
        new BackupDialogs(requireActivity(), () -> restoreFolder.launch(null),
                () -> preferences.launch(new Intent(requireContext(), PreferencesActivity.class)
                        .putExtra(PreferencesActivity.SHOW_DROPBOX, true))).show();
    }

    private static class IntegrityFixTask extends BackgroundTask<Void, Void, Void> {

        private final Activity context;
        private BusyDialog progressDialog;

        IntegrityFixTask(Activity context) {
            this.context = context;
        }

        @Override
        protected void onPreExecute() {
            progressDialog = BusyDialog.show(context, null, context.getString(R.string.integrity_fix_in_progress));
        }

        @Override
        protected void onPostExecute(Void o) {
            if (context instanceof MainActivity) {
                ((MainActivity) context).refreshCurrentTab();
            }
            progressDialog.dismiss();
        }

        @Override
        protected Void doInBackground(Void... objects) {
            DatabaseAdapter db = new DatabaseAdapter(context);
            new IntegrityFix(db).fix();
            return null;
        }
    }

}
