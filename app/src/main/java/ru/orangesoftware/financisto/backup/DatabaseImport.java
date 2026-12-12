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
package ru.orangesoftware.financisto.backup;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.util.Log;
import androidx.documentfile.provider.DocumentFile;

import com.dropbox.core.util.IOUtil;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import ru.orangesoftware.financisto.db.Database;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseSchemaEvolution;
import ru.orangesoftware.financisto.export.Export;
import ru.orangesoftware.financisto.export.dropbox.Dropbox;
import ru.orangesoftware.financisto.utils.SafStorageHelper;

import static ru.orangesoftware.financisto.backup.Backup.RESTORE_SCRIPTS;
import static ru.orangesoftware.financisto.backup.Backup.tableHasOrder;
import static ru.orangesoftware.financisto.db.DatabaseHelper.ATTRIBUTES_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.LOCATIONS_TABLE;
import static ru.orangesoftware.orb.EntityManager.DEF_SORT_COL;

public class DatabaseImport extends FullDatabaseImport {

    private final DatabaseSchemaEvolution schemaEvolution;
    private final InputStream backupStream;

    public static DatabaseImport createFromFileBackup(Context context, DatabaseAdapter dbAdapter, String backupFile) throws FileNotFoundException {
        DocumentFile documentFile = Export.getBackupFile(context, backupFile);
        if (documentFile == null) {
            throw new FileNotFoundException("Backup file not found: " + backupFile);
        }
        InputStream inputStream = SafStorageHelper.openInputStream(context, documentFile);
        if (inputStream == null) {
            throw new FileNotFoundException("Cannot open backup file: " + backupFile);
        }
        return new DatabaseImport(context, dbAdapter, inputStream);
    }


    public static DatabaseImport createFromDropboxBackup(Context context, DatabaseAdapter dbAdapter, Dropbox dropbox, String backupFile)
            throws Exception {
        InputStream inputStream = dropbox.getFileAsStream(backupFile);
        InputStream in = new GZIPInputStream(inputStream);
        return new DatabaseImport(context, dbAdapter, in);
    }

    private DatabaseImport(Context context, DatabaseAdapter dbAdapter, InputStream backupStream) {
        super(context, dbAdapter);
        this.schemaEvolution = new DatabaseSchemaEvolution(context, Database.DATABASE_NAME, null, Database.DATABASE_VERSION);
        this.backupStream = backupStream;
    }

    @Override
    protected void restoreDatabase() throws IOException {
        InputStream s = decompressStream(backupStream);
        InputStreamReader isr = new InputStreamReader(s, StandardCharsets.UTF_8);
        BufferedReader br = new BufferedReader(isr, 65535);
        try {
            recoverDatabase(br);
            runRestoreAlterscripts();
        } finally {
            IOUtil.closeInput(br);
        }
    }

    private InputStream decompressStream(InputStream input) throws IOException {
        PushbackInputStream pb = new PushbackInputStream(input, 2);
        byte[] bytes = new byte[2];
        pb.read(bytes);
        pb.unread(bytes);
        int head = ((int) bytes[0] & 0xff) | ((bytes[1] << 8) & 0xff00);
        if (GZIPInputStream.GZIP_MAGIC == head)
            return new GZIPInputStream(pb);
        else
            return pb;
    }

    private void recoverDatabase(BufferedReader br) throws IOException {
        if (!("PACKAGE:" + context.getPackageName()).equals(br.readLine())) {
            throw new IOException("Invalid backup package");
        }
        boolean escaped = false;
        String line;
        while (!"#START".equals(line = br.readLine())) {
            if ("FORMAT:2".equals(line)) {
                escaped = true;
            } else if (line == null || !(line.startsWith("VERSION_CODE:") ||
                    line.startsWith("VERSION_NAME:") || line.startsWith("DATABASE_VERSION:"))) {
                throw new IOException("Invalid backup header");
            }
        }

        long rowNum = 0;
        boolean restored = false;
        while ((line = br.readLine()) != null) {
            if ("#END".equals(line)) {
                if (!restored) {
                    throw new IOException("Empty backup");
                }
                // Read through EOF so gzip verifies its trailer before the restore commits.
                while ((line = br.readLine()) != null) {
                    if (!line.trim().isEmpty()) {
                        throw new IOException("Unexpected data after the backup end marker");
                    }
                }
                return;
            }
            if (!line.startsWith("$ENTITY:")) {
                throw new IOException("Expected backup record");
            }
            String tableName = line.substring("$ENTITY:".length());
            if (!Arrays.asList(Backup.BACKUP_TABLES).contains(tableName)) {
                throw new IOException("Unknown backup table");
            }
            ContentValues values = readRecord(br, escaped);
            cleanupValues(tableName, values);
            if (values.size() == 0) {
                continue; // Legacy system entities are recreated during the integrity repair.
            }
            if (tableHasOrder(tableName) && !values.containsKey(DEF_SORT_COL)) {
                values.put(DEF_SORT_COL, ++rowNum);
            }
            db.insertOrThrow(tableName, null, values);
            restored = true;
        }
        throw new EOFException("Backup is incomplete: missing #END marker");
    }

    private ContentValues readRecord(BufferedReader br, boolean escaped) throws IOException {
        ContentValues values = new ContentValues();
        String line;
        while ((line = br.readLine()) != null) {
            if ("$$".equals(line) && values.size() > 0) {
                return values;
            }
            int separator = line.indexOf(':');
            if (separator <= 0 || line.startsWith("$") || line.startsWith("#")) {
                throw new IOException("Invalid backup field");
            }
            String column = line.substring(0, separator);
            if (values.containsKey(column)) {
                throw new IOException("Duplicate backup field");
            }
            String value = line.substring(separator + 1);
            if (escaped) {
                value = value.replace("%0A", "\n").replace("%0D", "\r").replace("%25", "%");
            }
            values.put(column, value);
        }
        throw new EOFException("Incomplete backup record");
    }

    private void runRestoreAlterscripts() throws IOException {
        for (String script : RESTORE_SCRIPTS) {
            schemaEvolution.runAlterScript(db, script);
        }
    }

    private void cleanupValues(String tableName, ContentValues values) {
        // remove system entities
        Long id = values.getAsLong("_id");
        if (id != null && id <= 0) {
            Log.w("Financisto", "Removing system entity: " + values);
            values.clear();
            return;
        }
        // fix columns
        values.remove("updated_on");
        values.remove("remote_key");
        if (LOCATIONS_TABLE.equals(tableName)) {
            if (values.containsKey("name")) {
                values.put("title", values.getAsString("name"));
            }
        } else if (ATTRIBUTES_TABLE.equals(tableName)) {
            if (values.containsKey("name")) {
                values.put("title", values.getAsString("name"));
                values.remove("name");
            }
        }
        // remove unknown columns
        String sql = "select * from " + tableName + " WHERE 1=0";
        try (Cursor c = db.rawQuery(sql, null)) {
            final String[] columnNames = c.getColumnNames();
            removeUnknownColumns(values, columnNames, tableName);
        }
    }

    private void removeUnknownColumns(ContentValues values, String[] columnNames, String tableName) {
        Set<String> possibleKeys = new HashSet<>(Arrays.asList(columnNames));
        Set<String> keys = new HashSet<>(values.keySet());
        for (String key : keys) {
            if (!possibleKeys.contains(key)) {
                values.remove(key);
                Log.i("Financisto", "Removing "+key+" from backup values for "+tableName);
            }
        }
    }

}
