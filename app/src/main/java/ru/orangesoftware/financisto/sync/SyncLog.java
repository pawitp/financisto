package ru.orangesoftware.financisto.sync;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static ru.orangesoftware.financisto.db.DatabaseHelper.ACCOUNT_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.ATTRIBUTES_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.BUDGET_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.CATEGORY_ATTRIBUTE_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.CATEGORY_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.CCARD_CLOSING_DATE_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.CURRENCY_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.EXCHANGE_RATES_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.LOCATIONS_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.PAYEE_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.PROJECT_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.SMS_TEMPLATES_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.TRANSACTION_ATTRIBUTE_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.TRANSACTION_TABLE;

/**
 * The write log: SQLite triggers record which rows changed, inside the same transaction as the
 * change, so no write path in the app can be missed. Only keys are logged; the sync job reads
 * the rows' current values when it sends them.
 * <p>
 * Each synced table has a key. For most it is the row's {@code _id}. Tables without a primary
 * key are keyed by their parent ({@code transaction_attribute} by {@code transaction_id} and so
 * on): the server replaces every row with that key, which matches how the app writes them
 * (delete all of a parent's rows, then insert the new ones).
 * <p>
 * {@code running_balance} is not logged: it is derived, and the app rewrites it in bulk. The
 * server recalculates it.
 * <p>
 * The table and its triggers exist only while sync is on, so the app pays nothing for them
 * otherwise.
 */
public final class SyncLog {

    static final String TABLE = "sync_log";
    private static final String TRIGGER_PREFIX = "sync_log_";

    /** Table name to key columns (at most three). */
    static final Map<String, String[]> TABLES;

    static {
        Map<String, String[]> t = new LinkedHashMap<>();
        String[] id = {"_id"};
        t.put(ACCOUNT_TABLE, id);
        t.put(ATTRIBUTES_TABLE, id);
        t.put(BUDGET_TABLE, id);
        t.put(CATEGORY_TABLE, id);
        t.put(CURRENCY_TABLE, id);
        t.put(LOCATIONS_TABLE, id);
        t.put(PROJECT_TABLE, id);
        t.put(TRANSACTION_TABLE, id);
        t.put(PAYEE_TABLE, id);
        t.put(SMS_TEMPLATES_TABLE, id);
        t.put("split", id);
        t.put(CATEGORY_ATTRIBUTE_TABLE, new String[]{"category_id"});
        t.put(TRANSACTION_ATTRIBUTE_TABLE, new String[]{"transaction_id"});
        t.put(CCARD_CLOSING_DATE_TABLE, new String[]{"account_id"});
        t.put(EXCHANGE_RATES_TABLE, new String[]{"from_currency_id", "to_currency_id", "rate_date"});
        TABLES = Collections.unmodifiableMap(t);
    }

    private SyncLog() {
    }

    /**
     * Makes sure the log table and every trigger exist.
     *
     * @return false if any trigger was missing (an upgrade script that rebuilds a table drops its
     * triggers), so changes may have gone unlogged and the server needs a full copy
     */
    public static boolean ensureInstalled(SQLiteDatabase db) {
        if (isComplete(db)) {
            return true;
        }
        List<String> tables = existingTables(db);
        db.beginTransaction();
        try {
            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE
                    + " (seq INTEGER PRIMARY KEY AUTOINCREMENT, tbl TEXT NOT NULL, k1, k2, k3)");
            dropTriggers(db);
            for (String table : tables) {
                createTriggers(db, table, TABLES.get(table));
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return false;
    }

    /** Removes the triggers and the log: sync is off. */
    public static void uninstall(SQLiteDatabase db) {
        db.beginTransaction();
        try {
            dropTriggers(db);
            db.execSQL("DROP TABLE IF EXISTS " + TABLE);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** The log table and all three triggers of every synced table exist. */
    static boolean isComplete(SQLiteDatabase db) {
        return hasTable(db) && countTriggers(db) == existingTables(db).size() * 3;
    }

    public static boolean isInstalled(SQLiteDatabase db) {
        return hasTable(db) || countTriggers(db) > 0;
    }

    /** Empties the log, for a new epoch: the server is about to get a full copy anyway. */
    static void clear(SQLiteDatabase db) {
        if (hasTable(db)) {
            db.execSQL("DELETE FROM " + TABLE);
        }
    }

    static long count(SQLiteDatabase db) {
        if (!hasTable(db)) {
            return 0;
        }
        try (Cursor c = db.rawQuery("SELECT count(*) FROM " + TABLE, null)) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    static boolean hasPending(SQLiteDatabase db) {
        if (!hasTable(db)) {
            return false;
        }
        try (Cursor c = db.rawQuery("SELECT EXISTS (SELECT 1 FROM " + TABLE + ")", null)) {
            return c.moveToFirst() && c.getInt(0) == 1;
        }
    }

    /** Deletes the entries the server has confirmed. */
    static void prune(SQLiteDatabase db, long upToSeq) {
        db.execSQL("DELETE FROM " + TABLE + " WHERE seq <= ?", new Object[]{upToSeq});
    }

    /** A logged key: the table and the values of its key columns. */
    static final class Key {
        final String table;
        final Object[] values;

        Key(String table, Object[] values) {
            this.table = table;
            this.values = values;
        }

        String id() {
            StringBuilder sb = new StringBuilder(table);
            for (Object v : values) {
                sb.append('\u001f').append(v == null ? "\u0000" : v.getClass().getSimpleName() + ":" + v);
            }
            return sb.toString();
        }
    }

    /** Entries after {@code afterSeq}, at most {@code limit}, with the same key merged. */
    static final class Page {
        final long lastSeq;
        final List<Key> keys;

        Page(long lastSeq, List<Key> keys) {
            this.lastSeq = lastSeq;
            this.keys = keys;
        }
    }

    static Page read(SQLiteDatabase db, long afterSeq, int limit) {
        LinkedHashMap<String, Key> keys = new LinkedHashMap<>();
        long last = afterSeq;
        try (Cursor c = db.rawQuery("SELECT seq, tbl, k1, k2, k3 FROM " + TABLE
                + " WHERE seq > ? ORDER BY seq LIMIT " + limit, new String[]{String.valueOf(afterSeq)})) {
            while (c.moveToNext()) {
                last = c.getLong(0);
                String table = c.getString(1);
                String[] columns = TABLES.get(table);
                if (columns == null) {
                    continue;
                }
                Object[] values = new Object[columns.length];
                for (int i = 0; i < columns.length; i++) {
                    values[i] = value(c, 2 + i);
                }
                Key key = new Key(table, values);
                keys.put(key.id(), key);
            }
        }
        return new Page(last, new ArrayList<>(keys.values()));
    }

    static Object value(Cursor c, int i) {
        switch (c.getType(i)) {
            case Cursor.FIELD_TYPE_NULL:
                return null;
            case Cursor.FIELD_TYPE_INTEGER:
                return c.getLong(i);
            case Cursor.FIELD_TYPE_FLOAT:
                return c.getDouble(i);
            case Cursor.FIELD_TYPE_BLOB:
                return c.getBlob(i);
            default:
                return c.getString(i);
        }
    }

    // ---- triggers ----

    private static void createTriggers(SQLiteDatabase db, String table, String[] keys) {
        String name = TRIGGER_PREFIX + table;
        db.execSQL("CREATE TRIGGER " + name + "_i AFTER INSERT ON " + table
                + " BEGIN " + logStatement(table, keys, "NEW") + "; END");
        db.execSQL("CREATE TRIGGER " + name + "_d AFTER DELETE ON " + table
                + " BEGIN " + logStatement(table, keys, "OLD") + "; END");
        // An update that changes a key moves the row: both keys are sent.
        StringBuilder moved = new StringBuilder();
        for (String k : keys) {
            if (moved.length() > 0) {
                moved.append(" OR ");
            }
            moved.append("OLD.").append(k).append(" IS NOT NEW.").append(k);
        }
        db.execSQL("CREATE TRIGGER " + name + "_u AFTER UPDATE ON " + table
                + " BEGIN " + logStatement(table, keys, "NEW") + "; "
                + logSelect(table, keys, "OLD") + " WHERE " + moved + "; END");
    }

    private static String logStatement(String table, String[] keys, String row) {
        return "INSERT INTO " + TABLE + " (tbl, k1, k2, k3) VALUES (" + columns(table, keys, row) + ")";
    }

    private static String logSelect(String table, String[] keys, String row) {
        return "INSERT INTO " + TABLE + " (tbl, k1, k2, k3) SELECT " + columns(table, keys, row);
    }

    private static String columns(String table, String[] keys, String row) {
        StringBuilder sb = new StringBuilder("'").append(table).append("'");
        for (int i = 0; i < 3; i++) {
            sb.append(", ").append(i < keys.length ? row + "." + keys[i] : "NULL");
        }
        return sb.toString();
    }

    private static void dropTriggers(SQLiteDatabase db) {
        List<String> names = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'trigger' AND substr(name, 1, ?) = ?",
                new String[]{String.valueOf(TRIGGER_PREFIX.length()), TRIGGER_PREFIX})) {
            while (c.moveToNext()) {
                names.add(c.getString(0));
            }
        }
        for (String name : names) {
            db.execSQL("DROP TRIGGER IF EXISTS " + name);
        }
    }

    private static int countTriggers(SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("SELECT count(*) FROM sqlite_master WHERE type = 'trigger' AND substr(name, 1, ?) = ?",
                new String[]{String.valueOf(TRIGGER_PREFIX.length()), TRIGGER_PREFIX})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    private static boolean hasTable(SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", new String[]{TABLE})) {
            return c.moveToFirst();
        }
    }

    static List<String> existingTables(SQLiteDatabase db) {
        java.util.Set<String> present = new java.util.HashSet<>();
        try (Cursor c = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null)) {
            while (c.moveToNext()) {
                present.add(c.getString(0));
            }
        }
        List<String> result = new ArrayList<>();
        for (String table : TABLES.keySet()) {
            if (present.contains(table)) {
                result.add(table);
            }
        }
        return result;
    }
}
