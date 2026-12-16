/*
 * Copyright (c) 2011 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.export;

import ru.orangesoftware.financisto.backup.DatabaseImport;
import ru.orangesoftware.financisto.jobs.JobContext;

/** Restores the database from a backup in the backup folder. */
public class BackupImportJob extends ImportExportJob {

    private final String backupFile;

    public BackupImportJob(String backupFile) {
        this.backupFile = backupFile;
    }

    @Override
    protected Object work(JobContext job) throws Exception {
        DatabaseImport.createFromFileBackup(job.context(), job.db(), backupFile).importDatabase();
        return true;
    }

}
