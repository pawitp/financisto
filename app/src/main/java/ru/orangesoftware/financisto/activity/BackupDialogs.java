package ru.orangesoftware.financisto.activity;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.documentfile.provider.DocumentFile;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.util.Arrays;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.backup.Backup;
import ru.orangesoftware.financisto.databinding.RestoreBackupBinding;
import ru.orangesoftware.financisto.dialog.BusyDialog;
import ru.orangesoftware.financisto.export.BackupExportTask;
import ru.orangesoftware.financisto.export.BackupImportTask;
import ru.orangesoftware.financisto.export.Export;
import ru.orangesoftware.financisto.export.dropbox.Dropbox;
import ru.orangesoftware.financisto.export.dropbox.DropboxBackupTask;
import ru.orangesoftware.financisto.export.dropbox.DropboxRestoreTask;
import ru.orangesoftware.financisto.utils.BackgroundTask;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.SafStorageHelper;

import static android.content.DialogInterface.BUTTON_NEUTRAL;
import static android.content.DialogInterface.BUTTON_POSITIVE;

final class BackupDialogs {

    static void backUp(Activity activity) {
        boolean upload = MyPreferences.isDropboxUploadBackups(activity);
        BusyDialog progress = BusyDialog.show(activity, null, activity.getString(R.string.backup_database_inprogress));
        BackupExportTask task = new BackupExportTask(activity, progress, upload);
        task.setShowResultMessage(false);
        task.setListener(result -> {
            BackupExportTask.Result backup = (BackupExportTask.Result) result;
            String file = backup.file();
            int message = backup.uploadFailed() ? R.string.backup_upload_failed
                    : upload ? R.string.backup_saved_both : R.string.backup_saved_local;
            MaterialAlertDialogBuilder saved = new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.backup_saved)
                    .setMessage(activity.getString(message, file))
                    .setPositiveButton(R.string.close, null)
                    .setNeutralButton(R.string.backup_share, (d, which) -> share(activity, file));
            if ((!upload || backup.uploadFailed()) && MyPreferences.isDropboxAuthorized(activity)) {
                saved.setNegativeButton(R.string.backup_upload, (d, which) -> {
                    BusyDialog busy = BusyDialog.show(activity, null, activity.getString(R.string.dropbox_uploading_file));
                    new DropboxBackupTask(activity, busy).execute(file);
                });
            }
            saved.show();
        });
        task.execute();
    }

    private static void share(Activity activity, String file) {
        DocumentFile document = Export.getBackupFile(activity, file);
        if (document == null) {
            Toast.makeText(activity, R.string.backup_missing, Toast.LENGTH_LONG).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND)
                .putExtra(Intent.EXTRA_STREAM, document.getUri())
                .setType(Export.BACKUP_MIME_TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(Intent.createChooser(send, activity.getString(R.string.backup_share)));
    }

    private final Activity activity;
    private final Runnable pickFolder;
    private final Runnable preferences;
    private final RestoreBackupBinding view;
    private final AlertDialog dialog;
    private BackgroundTask<Void, Void, String[]> loading;

    BackupDialogs(Activity activity, Runnable pickFolder, Runnable preferences) {
        this.activity = activity;
        this.pickFolder = pickFolder;
        this.preferences = preferences;
        view = RestoreBackupBinding.inflate(activity.getLayoutInflater());
        dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.restore_backup)
                .setView(view.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(R.string.backup_share, null)
                .setPositiveButton(R.string.restore, null)
                .create();
    }

    void show() {
        dialog.setOnDismissListener(d -> cancelLoading());
        dialog.show();
        view.sources.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) { load(tab.getPosition() == 1); }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
        load(false);
    }

    private void cancelLoading() {
        if (loading != null) loading.cancel(false);
    }

    private void load(boolean dropbox) {
        cancelLoading();
        dialog.getButton(BUTTON_POSITIVE).setEnabled(false);
        dialog.getButton(BUTTON_NEUTRAL).setVisibility(View.GONE);
        view.files.setVisibility(View.GONE);
        view.empty.setVisibility(View.VISIBLE);
        view.message.setVisibility(View.GONE);
        view.setup.setVisibility(View.GONE);
        view.progress.setVisibility(View.GONE);
        if (dropbox && !MyPreferences.isDropboxAuthorized(activity)) {
            setup(R.string.restore_link, R.string.preferences, preferences);
            return;
        }
        if (!dropbox && !SafStorageHelper.hasDirectoryAccess(activity)) {
            setup(R.string.select_folder_required, R.string.choose_backup_folder, pickFolder);
            return;
        }
        view.progress.setVisibility(View.VISIBLE);
        loading = new BackgroundTask<Void, Void, String[]>() {
            @Override
            protected String[] doInBackground(Void... params) {
                try {
                    return dropbox ? new Dropbox(activity).listFiles().toArray(new String[0])
                            : Backup.listBackups(activity);
                } catch (Exception e) {
                    return null;
                }
            }

            @Override
            protected void onPostExecute(String[] files) {
                if (!dialog.isShowing() || activity.isDestroyed() || activity.isFinishing()) return;
                view.progress.setVisibility(View.GONE);
                if (files == null || files.length == 0) {
                    view.message.setText(files != null ? R.string.restore_empty
                            : dropbox ? R.string.dropbox_error : R.string.backup_missing);
                    view.message.setVisibility(View.VISIBLE);
                    return;
                }
                showFiles(files, dropbox);
            }
        }.execute();
    }

    private void setup(int message, int action, Runnable launch) {
        view.message.setText(message);
        view.message.setVisibility(View.VISIBLE);
        view.setup.setVisibility(View.VISIBLE);
        view.setup.setText(action);
        view.setup.setOnClickListener(v -> {
            dialog.dismiss();
            launch.run();
        });
    }

    private void showFiles(String[] files, boolean dropbox) {
        view.empty.setVisibility(View.GONE);
        view.files.setVisibility(View.VISIBLE);
        String[] labels = Arrays.stream(files).map(Export::backupLabel).toArray(String[]::new);
        view.files.clearChoices();
        view.files.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_list_item_single_choice, labels));
        view.files.setOnItemClickListener((parent, item, position, id) -> {
            dialog.getButton(BUTTON_POSITIVE).setEnabled(true);
            dialog.getButton(BUTTON_POSITIVE).setOnClickListener(v -> confirm(files[position], dropbox));
            if (!dropbox) {
                dialog.getButton(BUTTON_NEUTRAL).setVisibility(View.VISIBLE);
                dialog.getButton(BUTTON_NEUTRAL).setOnClickListener(v -> share(activity, files[position]));
            }
        });
    }

    private void confirm(String file, boolean dropbox) {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.restore_backup)
                .setMessage(activity.getString(R.string.restore_confirm, Export.backupLabel(file)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.restore, (d, which) -> {
                    dialog.dismiss();
                    BusyDialog busy = BusyDialog.show(activity, null, activity.getString(R.string.restore_database_inprogress));
                    if (dropbox) {
                        new DropboxRestoreTask(activity, busy, file).execute();
                    } else {
                        new BackupImportTask(activity, busy).execute(file);
                    }
                }).show();
    }
}
