package ru.orangesoftware.financisto.activity;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.documentfile.provider.DocumentFile;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.util.Arrays;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.backup.Backup;
import ru.orangesoftware.financisto.databinding.RestoreBackupBinding;
import ru.orangesoftware.financisto.dialog.BusyJobListener;
import ru.orangesoftware.financisto.export.BackupExportJob;
import ru.orangesoftware.financisto.export.BackupImportJob;
import ru.orangesoftware.financisto.export.Export;
import ru.orangesoftware.financisto.export.ImportExportJob;
import ru.orangesoftware.financisto.export.dropbox.Dropbox;
import ru.orangesoftware.financisto.export.dropbox.DropboxBackupJob;
import ru.orangesoftware.financisto.export.dropbox.DropboxRestoreJob;
import ru.orangesoftware.financisto.jobs.JobListener;
import ru.orangesoftware.financisto.jobs.Jobs;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.SafStorageHelper;

import static android.content.DialogInterface.BUTTON_NEUTRAL;
import static android.content.DialogInterface.BUTTON_POSITIVE;

/**
 * Backing up and restoring from the menu. The work runs in jobs of the menu fragment, so a backup
 * or restore that is running when the screen is recreated still reports when it ends.
 */
final class BackupDialogs {

    private static final String BACKUP = "backup";
    private static final String UPLOAD = "dropboxUpload";
    private static final String RESTORE = "restore";
    private static final String FILES = "backupFiles";

    /** Shows the backup and restore jobs' progress and results. Call when the fragment's view is created. */
    static void observe(Fragment host) {
        Activity activity = host.requireActivity();
        LifecycleOwner owner = host.getViewLifecycleOwner();
        Jobs jobs = Jobs.of(host);
        jobs.observe(BACKUP, owner, busy(activity, owner, R.string.backup_database_inprogress, result -> {
            if (ImportExportJob.showResult(activity, result, null)) {
                showBackedUp(host, (BackupExportJob.Result) result);
            }
        }));
        jobs.observe(UPLOAD, owner, busy(activity, owner, R.string.dropbox_uploading_file,
                result -> ImportExportJob.showResult(activity, result, String.valueOf(result))));
        jobs.observe(RESTORE, owner, busy(activity, owner, R.string.restore_database_inprogress,
                result -> ImportExportJob.showResult(activity, result, activity.getString(R.string.restore_database_success))));
    }

    private static JobListener<Object> busy(Activity activity, LifecycleOwner owner, int message, JobListener<Object> listener) {
        return new BusyJobListener<>(activity, owner, activity.getString(message), null, listener);
    }

    static void backUp(Fragment host) {
        boolean upload = MyPreferences.isDropboxUploadBackups(host.requireContext());
        Jobs.of(host).start(BACKUP, new BackupExportJob(upload));
    }

    private static void showBackedUp(Fragment host, BackupExportJob.Result backup) {
        Activity activity = host.requireActivity();
        String file = backup.file();
        int message = backup.uploadFailed() ? R.string.backup_upload_failed
                : backup.upload() ? R.string.backup_saved_both : R.string.backup_saved_local;
        MaterialAlertDialogBuilder saved = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.backup_saved)
                .setMessage(activity.getString(message, file))
                .setPositiveButton(R.string.close, null)
                .setNeutralButton(R.string.backup_share, (d, which) -> share(activity, file));
        if ((!backup.upload() || backup.uploadFailed()) && MyPreferences.isDropboxAuthorized(activity)) {
            saved.setNegativeButton(R.string.backup_upload, (d, which) -> Jobs.of(host).start(UPLOAD, new DropboxBackupJob(file)));
        }
        saved.show();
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

    private final Fragment host;
    private final Activity activity;
    private final Runnable pickFolder;
    private final Runnable preferences;
    private final RestoreBackupBinding view;
    private final AlertDialog dialog;
    private Runnable stopListening;
    private boolean dropbox;

    BackupDialogs(Fragment host, Runnable pickFolder, Runnable preferences) {
        this.host = host;
        this.activity = host.requireActivity();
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
        Jobs jobs = Jobs.of(host);
        stopListening = jobs.observe(FILES, host.getViewLifecycleOwner(), (JobListener<String[]>) this::showLoaded);
        dialog.setOnDismissListener(d -> {
            jobs.cancel(FILES);
            stopListening.run();
        });
        dialog.show();
        view.sources.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) { load(tab.getPosition() == 1); }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
        load(false);
    }

    private void load(boolean dropbox) {
        Jobs jobs = Jobs.of(host);
        jobs.cancel(FILES);
        this.dropbox = dropbox;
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
        jobs.start(FILES, job -> {
            try {
                return dropbox ? new Dropbox(job.context()).listFiles().toArray(new String[0])
                        : Backup.listBackups(job.context());
            } catch (Exception e) {
                return null;
            }
        });
    }

    private void showLoaded(String[] files) {
        if (!dialog.isShowing()) return;
        view.progress.setVisibility(View.GONE);
        if (files == null || files.length == 0) {
            view.message.setText(files != null ? R.string.restore_empty
                    : dropbox ? R.string.dropbox_error : R.string.backup_missing);
            view.message.setVisibility(View.VISIBLE);
            return;
        }
        showFiles(files, dropbox);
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
                    Jobs.of(host).start(RESTORE, dropbox ? new DropboxRestoreJob(file) : new BackupImportJob(file));
                }).show();
    }
}
