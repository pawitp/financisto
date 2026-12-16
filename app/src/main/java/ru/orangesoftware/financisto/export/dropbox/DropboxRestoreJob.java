/*
 * Copyright (c) 2014 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.export.dropbox;

import ru.orangesoftware.financisto.backup.DatabaseImport;
import ru.orangesoftware.financisto.export.ImportExportJob;
import ru.orangesoftware.financisto.jobs.JobContext;

/** Restores the database from a backup on Dropbox. */
public class DropboxRestoreJob extends ImportExportJob {

    private final String backupFile;

    public DropboxRestoreJob(String backupFile) {
        this.backupFile = backupFile;
    }

    @Override
    protected Object work(JobContext job) throws Exception {
        Dropbox dropbox = new Dropbox(job.context());
        DatabaseImport.createFromDropboxBackup(job.context(), job.db(), dropbox, backupFile).importDatabase();
        return true;
    }

}
