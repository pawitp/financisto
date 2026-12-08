package ru.orangesoftware.financisto.sync;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.GZIPOutputStream;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.RequestBody;

/**
 * Sends the phone's changes to the sync server, one way. The phone is the only writer; the
 * server keeps a read-only copy. See docs/sync-protocol.md.
 * <ul>
 * <li>An epoch starts with a full copy of the database ({@code PUT v1/snapshot}), taken with
 * {@code VACUUM INTO} so it is consistent with the log position it reports.</li>
 * <li>After that, batches of logged changes ({@code POST v1/batch}): for each changed key, the
 * rows that now have it (none if deleted). The server applies a batch only if it continues
 * from the position it holds, and confirms the new position; the phone then prunes its log.</li>
 * <li>A new epoch starts on first sign-in, after a restore, after a database upgrade, when
 * triggers were found missing, when the log grows past {@link #MAX_LOG}, when the server
 * asks for one (HTTP 409), or when the server's state (checked every {@link #STATUS_INTERVAL_MS}
 * and on Sync now) shows it lost or never had this epoch.</li>
 * <li>Only one installation writes to the server's copy. Another one gets HTTP 409
 * {@code another_device}, which stops sync until the user signs in again there; its first
 * full copy after signing in takes the copy over.</li>
 * </ul>
 */
public final class SyncEngine {

    private static final String TAG = "SyncEngine";

    static final Object LOCK = new Object();
    static final int PAGE = 1000;
    static final long MAX_LOG = 100_000;
    /** How often the server's state is checked when there is nothing to send. */
    static final long STATUS_INTERVAL_MS = 6 * 60 * 60 * 1000L;

    private static final MediaType JSON = MediaType.get("application/json");
    private static final MediaType GZIP = MediaType.get("application/gzip");

    private final Context context;
    private final SyncHttp http;
    private final SQLiteDatabase db;

    SyncEngine(Context context, SyncHttp http, SQLiteDatabase db) {
        this.context = context.getApplicationContext();
        this.http = http;
        this.db = db;
    }

    /** Hook for every database open: keeps the triggers in step with the sync setting. */
    public static void onDatabaseOpen(Context context, SQLiteDatabase db) {
        if (db.isReadOnly()) {
            return;
        }
        // No LOCK here: a running sync holds it while it uploads, and opening the database on
        // the main thread must not wait for the network. Installing is one transaction.
        if (SyncSettings.isActive(context)) {
            if (!SyncLog.isComplete(db) && !SyncLog.ensureInstalled(db)) {
                // Changes may have been made without triggers: the next run starts a new epoch.
                SyncSettings.setRepairNeeded(context);
                if (!SyncSettings.isActive(context)) {
                    // Signed out meanwhile.
                    SyncLog.uninstall(db);
                }
            }
            checkedOff = false;
        } else if (!checkedOff) {
            if (SyncLog.isInstalled(db)) {
                // For example a database restored from Android's backup onto a device that never
                // signed in, or sync stopped until the user signs in again.
                SyncLog.uninstall(db);
            }
            checkedOff = true;
        }
    }

    /** Sync is off and the database was checked to have no log in this process. */
    static volatile boolean checkedOff;

    /**
     * After a restore replaced the data: start again with a full copy. {@link SyncMonitor}
     * notices the pending copy and schedules the job.
     */
    public static void onDatabaseReplaced(Context context, SQLiteDatabase db) {
        synchronized (LOCK) {
            if (!SyncSettings.isActive(context)) {
                return;
            }
            SyncLog.ensureInstalled(db);
            startOver(context, db);
        }
    }

    /** Sign-in: create the log and send a full copy. */
    static void enable(Context context, SQLiteDatabase db) {
        synchronized (LOCK) {
            SyncLog.ensureInstalled(db);
            startOver(context, db);
            checkedOff = false;
        }
    }

    /**
     * A new epoch. The epoch is recorded first: if the process dies before the log is cleared,
     * the full copy still covers the entries left behind (they are older than its position).
     * The other way round, a cleared log with the old epoch would lose those changes.
     */
    private static void startOver(Context context, SQLiteDatabase db) {
        SyncSettings.startNewEpoch(context, db.getVersion());
        SyncLog.clear(db);
    }

    /** Sign-out: remove the log and triggers and forget the sign-in. */
    static void disable(Context context, SQLiteDatabase db) {
        synchronized (LOCK) {
            SyncLog.uninstall(db);
            SyncSettings.signedOut(context);
            SyncAuth.forget();
        }
    }

    static boolean hasPending(Context context, SQLiteDatabase db) {
        return SyncSettings.isEnabled(context)
                && !SyncSettings.needsSignIn(context)
                && (SyncSettings.isSnapshotNeeded(context) || SyncLog.hasPending(db));
    }

    /**
     * Sends everything pending. Blocks; returns once the log is empty.
     *
     * @throws SyncAuth.SignInRequiredException when the user has to sign in again (recorded in
     *                                          the settings, so the app can say so)
     * @throws IOException                      on any other failure, to be retried later
     */
    void run() throws IOException {
        synchronized (LOCK) {
            if (!SyncSettings.isActive(context)) {
                return;
            }
            int schema = db.getVersion();
            boolean intact = SyncLog.ensureInstalled(db);
            if (!intact || SyncSettings.isRepairNeeded(context) || SyncSettings.getEpoch(context) == null
                    || schema != SyncSettings.getSchema(context)
                    || SyncLog.count(db) > MAX_LOG) {
                newEpoch(schema);
            }
            try {
                boolean checked = !SyncSettings.isSnapshotNeeded(context) && statusCheckDue();
                if (checked) {
                    checkServer(schema);
                }
                if (!SyncSettings.isSnapshotNeeded(context) && !SyncLog.hasPending(db)) {
                    if (checked) {
                        SyncSettings.synced(context);
                    }
                    return;
                }
                for (int attempt = 0; ; attempt++) {
                    if (SyncSettings.isSnapshotNeeded(context)) {
                        sendSnapshot();
                    }
                    if (sendBatches()) {
                        break;
                    }
                    // The server asked for a full copy.
                    if (attempt >= 2) {
                        throw new IOException("The server keeps asking for a full copy");
                    }
                    newEpoch(schema);
                }
            } catch (SyncAuth.SignInRequiredException e) {
                // Stop logging: signing in again starts a new epoch anyway.
                SyncSettings.setNeedsSignIn(context, true);
                SyncSettings.failed(context, e.getMessage());
                SyncLog.uninstall(db);
                throw e;
            }
            SyncSettings.synced(context);
        }
    }

    private void newEpoch(int schema) {
        startOver(context, db);
    }

    // ---- the server's state ----

    private boolean statusCheckDue() {
        long last = SyncSettings.getLastStatusCheck(context);
        long now = System.currentTimeMillis();
        return last > now || now - last >= STATUS_INTERVAL_MS;
    }

    /**
     * Checks that the server still holds this epoch, for example after it was restored or reset:
     * with nothing logged, no batch would find out. It also keeps the refresh token in use.
     */
    private void checkServer(int schema) throws IOException {
        JSONObject status = send(config().api("v1/status"), "GET", null);
        SyncSettings.setLastStatusCheck(context, System.currentTimeMillis());
        String device = status.optString("device", "");
        if (!device.isEmpty() && !device.equals(SyncSettings.getDevice(context))) {
            throw anotherDevice();
        }
        if (!SyncSettings.getEpoch(context).equals(status.optString("epoch"))
                || status.optInt("schema") != schema
                || status.optLong("seq", -1) < SyncSettings.getAckedSeq(context)) {
            Log.i(TAG, "The server does not hold this epoch (" + status + "): sending a full copy");
            newEpoch(schema);
        }
    }

    private static SyncAuth.SignInRequiredException anotherDevice() {
        return new SyncAuth.SignInRequiredException(
                "Another device is syncing to this server. Signing in here makes this device the one that syncs.");
    }

    // ---- full copy ----

    private void sendSnapshot() throws IOException {
        File dir = new File(context.getCacheDir(), "sync");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Cannot create " + dir);
        }
        File copy = new File(dir, "snapshot.db");
        File gz = new File(dir, "snapshot.db.gz");
        deleteCopy(copy, gz);
        try {
            db.execSQL("VACUUM INTO ?", new Object[]{copy.getPath()});
            long seq = prepareCopy(copy);
            gzip(copy, gz);
            String epoch = SyncSettings.getEpoch(context);
            HttpUrl.Builder builder = config().api("v1/snapshot").newBuilder()
                    .addQueryParameter("epoch", epoch)
                    .addQueryParameter("schema", String.valueOf(SyncSettings.getSchema(context)))
                    .addQueryParameter("seq", String.valueOf(seq))
                    .addQueryParameter("device", SyncSettings.getDevice(context));
            if (SyncSettings.isTakeover(context)) {
                builder.addQueryParameter("takeover", "1");
            }
            HttpUrl url = builder.build();
            JSONObject answer = send(url, "PUT", RequestBody.create(gz, GZIP));
            if (answer.optLong("seq", -1) != seq || !epoch.equals(answer.optString("epoch"))) {
                throw new IOException("The server did not confirm the full copy");
            }
            SyncLog.prune(db, seq);
            SyncSettings.snapshotSent(context, seq);
            Log.i(TAG, "Sent a full copy at seq " + seq + " (" + gz.length() + " bytes)");
        } finally {
            deleteCopy(copy, gz);
        }
    }

    /** Reads the log position the copy reflects, and removes the log from the copy. */
    private static long prepareCopy(File copy) {
        SQLiteDatabase c = SQLiteDatabase.openDatabase(copy.getPath(), null,
                SQLiteDatabase.OPEN_READWRITE | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
        try {
            long seq = 0;
            try (Cursor cursor = c.rawQuery("SELECT seq FROM sqlite_sequence WHERE name = ?", new String[]{SyncLog.TABLE})) {
                if (cursor.moveToFirst()) {
                    seq = cursor.getLong(0);
                }
            }
            SyncLog.uninstall(c);
            c.execSQL("DELETE FROM sqlite_sequence WHERE name = ?", new Object[]{SyncLog.TABLE});
            return seq;
        } finally {
            c.close();
        }
    }

    private static void gzip(File from, File to) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        try (InputStream in = new FileInputStream(from); OutputStream out = new GZIPOutputStream(new FileOutputStream(to))) {
            int n;
            while ((n = in.read(buffer)) > 0) {
                out.write(buffer, 0, n);
            }
        }
    }

    private static void deleteCopy(File copy, File gz) {
        for (File f : new File[]{copy, gz, new File(copy.getPath() + "-journal"), new File(copy.getPath() + "-wal"), new File(copy.getPath() + "-shm")}) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    // ---- batches ----

    /** @return false if the server asked for a full copy */
    private boolean sendBatches() throws IOException {
        while (true) {
            long acked = SyncSettings.getAckedSeq(context);
            SyncLog.Page page;
            JSONObject batch;
            // The page and the rows it names are read in one transaction, so a batch never mixes
            // rows from before and after another change. It is short and only reads.
            db.beginTransactionNonExclusive();
            try {
                page = SyncLog.read(db, acked, PAGE);
                if (page.lastSeq == acked) {
                    return true;
                }
                batch = new JSONObject()
                        .put("epoch", SyncSettings.getEpoch(context))
                        .put("schema", SyncSettings.getSchema(context))
                        .put("device", SyncSettings.getDevice(context))
                        .put("base", acked)
                        .put("seq", page.lastSeq)
                        .put("changes", changes(page));
            } catch (JSONException e) {
                throw new IOException(e);
            } finally {
                db.endTransaction();
            }
            JSONObject answer;
            try {
                answer = send(config().api("v1/batch"), "POST", RequestBody.create(batch.toString(), JSON));
            } catch (SyncHttp.HttpStatusException e) {
                if (e.code == 409) {
                    Log.i(TAG, "The server asked for a full copy: " + e.getMessage());
                    return false;
                }
                throw e;
            }
            if (answer.optLong("seq", -1) < page.lastSeq) {
                throw new IOException("The server did not confirm the batch");
            }
            SyncLog.prune(db, page.lastSeq);
            SyncSettings.setAckedSeq(context, page.lastSeq);
        }
    }

    private JSONArray changes(SyncLog.Page page) throws JSONException {
        JSONArray changes = new JSONArray();
        for (SyncLog.Key key : page.keys) {
            String[] columns = SyncLog.TABLES.get(key.table);
            JSONObject keyJson = new JSONObject();
            StringBuilder where = new StringBuilder();
            java.util.List<String> args = new java.util.ArrayList<>();
            for (int i = 0; i < columns.length; i++) {
                keyJson.put(columns[i], json(key.values[i]));
                if (i > 0) {
                    where.append(" AND ");
                }
                if (key.values[i] == null) {
                    where.append(columns[i]).append(" IS NULL");
                } else {
                    where.append(columns[i]).append(" = ?");
                    args.add(String.valueOf(key.values[i]));
                }
            }
            JSONArray rows = new JSONArray();
            try (Cursor c = db.rawQuery("SELECT * FROM " + key.table + " WHERE " + where, args.toArray(new String[0]))) {
                String[] names = c.getColumnNames();
                while (c.moveToNext()) {
                    JSONObject row = new JSONObject();
                    for (int i = 0; i < names.length; i++) {
                        row.put(names[i], json(SyncLog.value(c, i)));
                    }
                    rows.put(row);
                }
            }
            changes.put(new JSONObject().put("table", key.table).put("key", keyJson).put("rows", rows));
        }
        return changes;
    }

    private static Object json(Object value) throws JSONException {
        if (value == null) {
            return JSONObject.NULL;
        }
        if (value instanceof byte[]) {
            return new JSONObject().put("base64", Base64.encodeToString((byte[]) value, Base64.NO_WRAP));
        }
        if (value instanceof Double && (((Double) value).isNaN() || ((Double) value).isInfinite())) {
            return JSONObject.NULL;
        }
        return value;
    }

    // ---- HTTP ----

    private SyncServerConfig config() throws IOException {
        SyncServerConfig config = SyncSettings.getConfig(context);
        if (config == null) {
            throw new SyncAuth.SignInRequiredException("Not signed in");
        }
        return config;
    }

    private JSONObject send(HttpUrl url, String method, RequestBody body) throws IOException {
        try {
            try {
                return http.send(url, method, body, SyncAuth.accessToken(context, http));
            } catch (SyncHttp.HttpStatusException e) {
                if (e.code != 401) {
                    throw e;
                }
                // The access token may have been revoked early: try once with a new one.
                SyncAuth.invalidateAccessToken();
                return http.send(url, method, body, SyncAuth.accessToken(context, http));
            }
        } catch (SyncHttp.HttpStatusException e) {
            if (e.code == 409 && "another_device".equals(e.oauthError())) {
                throw anotherDevice();
            }
            throw e;
        }
    }
}
