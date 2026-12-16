package ru.orangesoftware.financisto.export;

import android.util.Log;

import ru.orangesoftware.financisto.backup.DatabaseExport;
import ru.orangesoftware.financisto.jobs.JobContext;

/** Backs the database up to the backup folder and, if asked, uploads it to Dropbox. */
public class BackupExportJob extends ImportExportJob {

    /**
     * @param upload       whether the backup was to be uploaded
     * @param uploadFailed whether that upload failed, though the backup was saved
     */
    public record Result(String file, boolean upload, boolean uploadFailed) {}

    private final boolean uploadOnline;

    public BackupExportJob(boolean uploadOnline) {
        this.uploadOnline = uploadOnline;
    }

    @Override
    protected Result work(JobContext job) throws Exception {
        String file = new DatabaseExport(job.context(), job.db().db(), true).export();
        if (uploadOnline) {
            try {
                uploadToDropbox(job, file);
            } catch (Exception e) {
                Log.e("Financisto", "Dropbox upload failed after local backup", e);
                return new Result(file, true, true);
            }
        }
        return new Result(file, uploadOnline, false);
    }

}
