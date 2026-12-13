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

import ru.orangesoftware.financisto.utils.BackgroundTask;

import android.app.Activity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import ru.orangesoftware.financisto.dialog.BusyDialog;
import android.content.Context;
import android.util.Log;
import android.widget.Toast;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.activity.MainActivity;
import ru.orangesoftware.financisto.db.DatabaseAdapter;

import static ru.orangesoftware.financisto.export.Export.uploadBackupFileToDropbox;

public abstract class ImportExportAsyncTask extends BackgroundTask<String, String, Object> {

    protected final Activity context;
    protected final BusyDialog dialog;
    private boolean showResultMessage = true;

    private ImportExportAsyncTaskListener listener;

    public ImportExportAsyncTask(Activity context, BusyDialog dialog) {
        this.dialog = dialog;
        this.context = context;
    }

    public void setListener(ImportExportAsyncTaskListener listener) {
        this.listener = listener;
    }

    public void setShowResultMessage(boolean showResultMessage) {
        this.showResultMessage = showResultMessage;
    }

    @Override
    protected Object doInBackground(String... params) {
        DatabaseAdapter db = new DatabaseAdapter(context);
        db.open();
        try {
            return work(context, db, params);
        } catch (Exception ex) {
            Log.e("Financisto", "Unable to do import/export", ex);
            return ex;
        } finally {
            db.close();
        }
    }

    protected abstract Object work(Context context, DatabaseAdapter db, String... params) throws Exception;

    protected abstract String getSuccessMessage(Object result);

    protected void doUploadToDropbox(Context context, String backupFileName) throws Exception {
        publishProgress(context.getString(R.string.dropbox_uploading_file));
        uploadBackupFileToDropbox(context, backupFileName);
    }

    @Override
    protected void onProgressUpdate(String... values) {
        super.onProgressUpdate(values);
        dialog.setMessage(values[0]);
    }

    @Override
    protected void onPostExecute(Object result) {
        dialog.dismiss();
        if (context.isDestroyed() || context.isFinishing()) return;

        if (result instanceof ImportExportException) {
            ImportExportException exception = (ImportExportException) result;
            StringBuilder sb = new StringBuilder();
            if (exception.formatArgs != null){
                sb.append(context.getString(exception.errorResId, exception.formatArgs));
            } else {
                sb.append(context.getString(exception.errorResId));
            }

            if (exception.cause != null) {
                sb.append(" : ").append(exception.cause);
            }
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.fail)
                    .setMessage(sb.toString())
                    .setPositiveButton(R.string.ok, null)
                    .show();
            return;
        }

        if (result instanceof Exception error) {
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.fail)
                    .setMessage(context.getString(R.string.backup_operation_failed,
                            error.getLocalizedMessage() == null ? "" : error.getLocalizedMessage()))
                    .setPositiveButton(R.string.ok, null)
                    .show();
            return;
        }

        String message = getSuccessMessage(result);

        refreshMainActivity();
        if (listener != null) {
            listener.onCompleted(result);
        }

        if (showResultMessage) {
            Toast.makeText(context, context.getString(R.string.success, message), Toast.LENGTH_LONG).show();
        }
    }

    private void refreshMainActivity() {
        if (context instanceof MainActivity && !context.isDestroyed()) {
            ((MainActivity) context).refreshCurrentTab();
        }
    }

}

