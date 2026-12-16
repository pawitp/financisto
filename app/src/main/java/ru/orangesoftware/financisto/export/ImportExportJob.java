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
package ru.orangesoftware.financisto.export;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.activity.MainActivity;
import ru.orangesoftware.financisto.jobs.Job;
import ru.orangesoftware.financisto.jobs.JobContext;

import static ru.orangesoftware.financisto.export.Export.uploadBackupFileToDropbox;

/**
 * A backup, restore or upload run as a {@link Job}. Its result is what the work returned, or the
 * exception it failed with, which {@link #showResult} reports.
 */
public abstract class ImportExportJob implements Job<Object> {

    @Override
    public final Object run(JobContext job) {
        try {
            return work(job);
        } catch (Exception ex) {
            Log.e("Financisto", "Unable to do import/export", ex);
            return ex;
        }
    }

    protected abstract Object work(JobContext job) throws Exception;

    protected static void uploadToDropbox(JobContext job, String backupFileName) throws Exception {
        Context context = job.context();
        job.progress(context.getString(R.string.dropbox_uploading_file));
        uploadBackupFileToDropbox(context, backupFileName);
    }

    /**
     * Shows that the job failed, or refreshes the main screen and, given a message, says that it
     * worked.
     *
     * @return whether it worked
     */
    public static boolean showResult(Activity activity, Object result, String successMessage) {
        if (result instanceof ImportExportException exception) {
            StringBuilder sb = new StringBuilder();
            if (exception.formatArgs != null) {
                sb.append(activity.getString(exception.errorResId, exception.formatArgs));
            } else {
                sb.append(activity.getString(exception.errorResId));
            }
            if (exception.cause != null) {
                sb.append(" : ").append(exception.cause);
            }
            showError(activity, sb.toString());
            return false;
        }
        if (result instanceof Exception error) {
            showError(activity, activity.getString(R.string.backup_operation_failed,
                    error.getLocalizedMessage() == null ? "" : error.getLocalizedMessage()));
            return false;
        }
        if (activity instanceof MainActivity main) {
            main.refreshCurrentTab();
        }
        if (successMessage != null) {
            Toast.makeText(activity, activity.getString(R.string.success, successMessage), Toast.LENGTH_LONG).show();
        }
        return true;
    }

    private static void showError(Activity activity, String message) {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.fail)
                .setMessage(message)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

}
