package ru.orangesoftware.financisto.sync;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.zip.GZIPInputStream;

import mockwebserver3.Dispatcher;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import okhttp3.HttpUrl;
import okio.ByteString;

/**
 * A sync server and OAuth issuer for tests. It follows the rules of docs/sync-protocol.md and
 * records what it accepted; {@link #applyTo(File)} builds the server's copy from that, on the
 * test's own thread.
 */
class FakeSyncServer {

    final MockWebServer web = new MockWebServer();

    String epoch;
    long seq;
    int schema;
    /** The installation that owns the copy. */
    String device;
    int statusChecks;

    /** Accepted uploads in order: a snapshot (gzipped bytes) or a batch (JSON). */
    final List<Object> accepted = new ArrayList<>();
    int snapshots;
    int batches;
    int conflictsToSend;
    int unauthorizedToSend;
    boolean refuseRefresh;
    int refreshes;
    String lastRefreshToken;
    String lastResource;
    String lastAuthorization;
    int tokenCounter;

    void start() throws IOException {
        web.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                try {
                    return handle(request);
                } catch (Exception e) {
                    return json(500, "{\"error\":\"" + e + "\"}");
                }
            }
        });
        web.start();
    }

    /** The server lost its copy (restored from a backup, or reset by hand). */
    void reset() {
        epoch = null;
        seq = 0;
        schema = 0;
        device = null;
    }

    void stop() throws IOException {
        web.close();
    }

    String serverUrl() {
        return web.url("/sync/").toString();
    }

    String issuer() {
        return web.url("/issuer").toString();
    }

    SyncServerConfig config() {
        return new SyncServerConfig(serverUrl(), issuer(), "financisto", "https://finance.example.com", "offline_access",
                web.url("/issuer/authorize").toString(), web.url("/issuer/token").toString());
    }

    private synchronized MockResponse handle(RecordedRequest request) throws Exception {
        HttpUrl url = request.getUrl();
        String path = url.encodedPath();
        String method = request.getMethod();
        if (path.equals("/sync/.well-known/financisto-sync")) {
            return json(200, new JSONObject()
                    .put("issuer", issuer())
                    .put("client_id", "financisto")
                    .put("scope", "offline_access")
                    .put("resource", "https://finance.example.com").toString());
        }
        if (path.equals("/issuer/.well-known/openid-configuration")) {
            return json(200, new JSONObject()
                    .put("issuer", issuer())
                    .put("authorization_endpoint", web.url("/issuer/authorize").toString())
                    .put("token_endpoint", web.url("/issuer/token").toString()).toString());
        }
        if (path.equals("/issuer/token")) {
            return token(form(body(request)));
        }
        if (path.startsWith("/sync/v1/")) {
            lastAuthorization = request.getHeaders().get("Authorization");
            if (lastAuthorization == null || !lastAuthorization.startsWith("Bearer access-")) {
                return json(401, "{}");
            }
            if (unauthorizedToSend > 0) {
                unauthorizedToSend--;
                return json(401, "{}");
            }
            if (path.equals("/sync/v1/status") && method.equals("GET")) {
                statusChecks++;
                JSONObject status = new JSONObject();
                if (epoch != null) {
                    status.put("epoch", epoch).put("schema", schema).put("seq", seq).put("device", device);
                }
                return json(200, status.toString());
            }
            if (path.equals("/sync/v1/snapshot") && method.equals("PUT")) {
                String from = url.queryParameter("device");
                if (from == null) {
                    return json(400, "{}");
                }
                if (device != null && !device.equals(from) && !"1".equals(url.queryParameter("takeover"))) {
                    return json(409, "{\"error\":\"another_device\"}");
                }
                device = from;
                epoch = url.queryParameter("epoch");
                schema = Integer.parseInt(url.queryParameter("schema"));
                seq = Long.parseLong(url.queryParameter("seq"));
                accepted.add(body(request).toByteArray());
                snapshots++;
                return json(200, new JSONObject().put("epoch", epoch).put("seq", seq).toString());
            }
            if (path.equals("/sync/v1/batch") && method.equals("POST")) {
                JSONObject batch = new JSONObject(body(request).utf8());
                if (device != null && !device.equals(batch.getString("device"))) {
                    return json(409, "{\"error\":\"another_device\"}");
                }
                if (conflictsToSend > 0) {
                    conflictsToSend--;
                    return json(409, "{\"error\":\"snapshot_required\"}");
                }
                if (epoch == null || !epoch.equals(batch.getString("epoch")) || schema != batch.getInt("schema")) {
                    return json(409, "{\"error\":\"snapshot_required\"}");
                }
                long base = batch.getLong("base");
                long to = batch.getLong("seq");
                if (to <= seq) {
                    return json(200, new JSONObject().put("epoch", epoch).put("seq", seq).toString());
                }
                if (base != seq) {
                    return json(409, "{\"error\":\"snapshot_required\"}");
                }
                accepted.add(batch);
                seq = to;
                batches++;
                return json(200, new JSONObject().put("epoch", epoch).put("seq", seq).toString());
            }
        }
        return json(404, "{}");
    }

    private MockResponse token(JSONObject form) throws Exception {
        lastResource = form.optString("resource", null);
        String grant = form.getString("grant_type");
        if (grant.equals("refresh_token")) {
            refreshes++;
            lastRefreshToken = form.getString("refresh_token");
            if (refuseRefresh) {
                return json(400, "{\"error\":\"invalid_grant\"}");
            }
        } else if (!grant.equals("authorization_code") || !form.getString("code").equals("good-code")) {
            return json(400, "{\"error\":\"invalid_grant\"}");
        }
        tokenCounter++;
        return json(200, new JSONObject()
                .put("access_token", "access-" + tokenCounter)
                .put("refresh_token", "refresh-" + tokenCounter)
                .put("token_type", "Bearer")
                .put("expires_in", 3600).toString());
    }

    private static ByteString body(RecordedRequest request) {
        ByteString b = request.getBody();
        return b != null ? b : ByteString.EMPTY;
    }

    private static JSONObject form(ByteString body) throws Exception {
        JSONObject o = new JSONObject();
        for (String pair : body.utf8().split("&")) {
            int i = pair.indexOf('=');
            if (i > 0) {
                o.put(java.net.URLDecoder.decode(pair.substring(0, i), "UTF-8"),
                        java.net.URLDecoder.decode(pair.substring(i + 1), "UTF-8"));
            }
        }
        return o;
    }

    private static MockResponse json(int code, String body) {
        return new MockResponse.Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build();
    }

    // ---- the server's copy ----

    /** Builds the server's copy from the latest snapshot and the batches after it. */
    synchronized SQLiteDatabase applyTo(File file) throws Exception {
        int start = -1;
        for (int i = 0; i < accepted.size(); i++) {
            if (accepted.get(i) instanceof byte[]) {
                start = i;
            }
        }
        if (start < 0) {
            throw new IllegalStateException("No snapshot was sent");
        }
        file.delete();
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream((byte[]) accepted.get(start)));
             OutputStream out = new FileOutputStream(file)) {
            in.transferTo(out);
        }
        SQLiteDatabase copy = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        for (int i = start + 1; i < accepted.size(); i++) {
            apply(copy, (JSONObject) accepted.get(i));
        }
        return copy;
    }

    private static void apply(SQLiteDatabase db, JSONObject batch) throws Exception {
        JSONArray changes = batch.getJSONArray("changes");
        db.beginTransaction();
        try {
            for (int i = 0; i < changes.length(); i++) {
                JSONObject change = changes.getJSONObject(i);
                String table = change.getString("table");
                JSONObject key = change.getJSONObject("key");
                StringBuilder where = new StringBuilder();
                List<String> args = new ArrayList<>();
                for (Iterator<String> it = key.keys(); it.hasNext(); ) {
                    String column = it.next();
                    if (where.length() > 0) {
                        where.append(" AND ");
                    }
                    where.append(column).append(" = ?");
                    args.add(key.get(column).toString());
                }
                db.delete(table, where.toString(), args.toArray(new String[0]));
                JSONArray rows = change.getJSONArray("rows");
                for (int r = 0; r < rows.length(); r++) {
                    JSONObject row = rows.getJSONObject(r);
                    ContentValues values = new ContentValues();
                    for (Iterator<String> it = row.keys(); it.hasNext(); ) {
                        String column = it.next();
                        Object v = row.get(column);
                        if (v == JSONObject.NULL) {
                            values.putNull(column);
                        } else if (v instanceof Integer) {
                            values.put(column, (Integer) v);
                        } else if (v instanceof Long) {
                            values.put(column, (Long) v);
                        } else if (v instanceof Double) {
                            values.put(column, (Double) v);
                        } else {
                            values.put(column, v.toString());
                        }
                    }
                    db.insertOrThrow(table, null, values);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Every synced table's rows, as text, sorted: equal for two databases with the same data. */
    static List<String> dump(SQLiteDatabase db) {
        List<String> lines = new ArrayList<>();
        for (String table : SyncLog.existingTables(db)) {
            try (Cursor c = db.rawQuery("SELECT * FROM " + table, null)) {
                String[] names = c.getColumnNames();
                while (c.moveToNext()) {
                    StringBuilder sb = new StringBuilder(table).append(':');
                    for (int i = 0; i < names.length; i++) {
                        sb.append(names[i]).append('=').append(c.isNull(i) ? "null" : c.getString(i)).append(';');
                    }
                    lines.add(sb.toString());
                }
            }
        }
        java.util.Collections.sort(lines);
        return lines;
    }
}
