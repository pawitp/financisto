package ru.orangesoftware.financisto.export;

import android.app.Activity;
import android.content.Context;
import android.util.Log;

import ru.orangesoftware.financisto.backup.DatabaseExport;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.dialog.BusyDialog;

public class BackupExportTask extends ImportExportAsyncTask {

    public record Result(String file, boolean uploadFailed) {}

    private final boolean uploadOnline;

    public BackupExportTask(Activity context, BusyDialog dialog, boolean uploadOnline) {
        super(context, dialog);
        this.uploadOnline = uploadOnline;
    }

    @Override
    protected Result work(Context context, DatabaseAdapter db, String... params) throws Exception {
        String file = new DatabaseExport(context, db.db(), true).export();
        if (uploadOnline) {
            try {
                doUploadToDropbox(context, file);
            } catch (Exception e) {
                Log.e("Financisto", "Dropbox upload failed after local backup", e);
                return new Result(file, true);
            }
        }
        return new Result(file, false);
    }

    @Override
    protected String getSuccessMessage(Object result) {
        return ((Result) result).file();
    }
}
