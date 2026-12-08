package ru.orangesoftware.financisto.sync;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.UUID;

/**
 * Sync state, kept in its own preferences file so it is left out of Android's cloud backup
 * and device transfer (see data_extraction_rules.xml): a copy restored on another device must
 * not carry this device's sign-in or log position.
 */
public final class SyncSettings {

    static final String FILE = "financisto_sync";

    private static final String SERVER_URL = "server_url";
    private static final String ENABLED = "enabled";
    private static final String NEEDS_SIGN_IN = "needs_sign_in";
    private static final String REFRESH_TOKEN = "refresh_token";
    private static final String CONFIG = "config";
    private static final String EPOCH = "epoch";
    private static final String SCHEMA = "schema";
    private static final String ACKED_SEQ = "acked_seq";
    private static final String SNAPSHOT_NEEDED = "snapshot_needed";
    private static final String LAST_SYNC = "last_sync";
    private static final String LAST_ERROR = "last_error";
    private static final String DEVICE = "device";
    private static final String TAKEOVER = "takeover";
    private static final String REPAIR_NEEDED = "repair_needed";
    private static final String LAST_STATUS_CHECK = "last_status_check";
    private static final String PENDING_STATE = "pending_state";
    private static final String PENDING_VERIFIER = "pending_verifier";
    private static final String PENDING_CONFIG = "pending_config";

    private SyncSettings() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static String getServerUrl(Context context) {
        return prefs(context).getString(SERVER_URL, "");
    }

    static void setServerUrl(Context context, String url) {
        prefs(context).edit().putString(SERVER_URL, url).commit();
    }

    /** True once the user has signed in to a sync server, until they sign out. */
    public static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(ENABLED, false);
    }

    /** The refresh token was refused: syncing has stopped until the user signs in again. */
    public static boolean needsSignIn(Context context) {
        return isEnabled(context) && prefs(context).getBoolean(NEEDS_SIGN_IN, false);
    }

    static void setNeedsSignIn(Context context, boolean value) {
        prefs(context).edit().putBoolean(NEEDS_SIGN_IN, value).commit();
    }

    /** Signed in, and the sign-in still works: changes are logged and sent. */
    static boolean isActive(Context context) {
        return isEnabled(context) && !needsSignIn(context);
    }

    /**
     * This installation's ID. The server lets only one installation write to its copy; a new
     * one takes over by signing in. Kept across sign-outs, and left out of backups like the rest
     * of this file, so a restored or cloned app gets its own.
     */
    static synchronized String getDevice(Context context) {
        String device = prefs(context).getString(DEVICE, null);
        if (device == null) {
            device = UUID.randomUUID().toString();
            prefs(context).edit().putString(DEVICE, device).commit();
        }
        return device;
    }

    /** True from sign-in until the first full copy is accepted: that copy may take over. */
    static boolean isTakeover(Context context) {
        return prefs(context).getBoolean(TAKEOVER, false);
    }

    /** The database was opened with the triggers incomplete: start a new epoch at the next run. */
    static void setRepairNeeded(Context context) {
        prefs(context).edit().putBoolean(REPAIR_NEEDED, true).commit();
    }

    static boolean isRepairNeeded(Context context) {
        return prefs(context).getBoolean(REPAIR_NEEDED, false);
    }

    static long getLastStatusCheck(Context context) {
        return prefs(context).getLong(LAST_STATUS_CHECK, 0);
    }

    static void setLastStatusCheck(Context context, long time) {
        prefs(context).edit().putLong(LAST_STATUS_CHECK, time).commit();
    }

    static void signedIn(Context context, SyncServerConfig config, String encryptedRefreshToken) {
        prefs(context).edit()
                .putBoolean(ENABLED, true)
                .putBoolean(NEEDS_SIGN_IN, false)
                .putString(CONFIG, config.toJson())
                .putString(REFRESH_TOKEN, encryptedRefreshToken)
                .putBoolean(TAKEOVER, true)
                .remove(LAST_ERROR)
                .commit();
    }

    static void signedOut(Context context) {
        prefs(context).edit()
                .remove(ENABLED)
                .remove(NEEDS_SIGN_IN)
                .remove(CONFIG)
                .remove(REFRESH_TOKEN)
                .remove(EPOCH)
                .remove(SCHEMA)
                .remove(ACKED_SEQ)
                .remove(SNAPSHOT_NEEDED)
                .remove(LAST_SYNC)
                .remove(LAST_ERROR)
                .remove(TAKEOVER)
                .remove(REPAIR_NEEDED)
                .remove(LAST_STATUS_CHECK)
                .commit();
        clearPendingSignIn(context);
    }

    static SyncServerConfig getConfig(Context context) {
        String json = prefs(context).getString(CONFIG, null);
        return json != null ? SyncServerConfig.fromJson(json) : null;
    }

    static String getEncryptedRefreshToken(Context context) {
        return prefs(context).getString(REFRESH_TOKEN, null);
    }

    static void setEncryptedRefreshToken(Context context, String value) {
        prefs(context).edit().putString(REFRESH_TOKEN, value).commit();
    }

    // ---- log position ----

    static String getEpoch(Context context) {
        return prefs(context).getString(EPOCH, null);
    }

    static int getSchema(Context context) {
        return prefs(context).getInt(SCHEMA, 0);
    }

    static long getAckedSeq(Context context) {
        return prefs(context).getLong(ACKED_SEQ, 0);
    }

    static void setAckedSeq(Context context, long seq) {
        prefs(context).edit().putLong(ACKED_SEQ, seq).commit();
    }

    static boolean isSnapshotNeeded(Context context) {
        return prefs(context).getBoolean(SNAPSHOT_NEEDED, true) || getEpoch(context) == null;
    }

    /** Starts a new epoch: the server gets a full copy before any further batch. */
    static void startNewEpoch(Context context, int schema) {
        prefs(context).edit()
                .putString(EPOCH, UUID.randomUUID().toString())
                .putInt(SCHEMA, schema)
                .putLong(ACKED_SEQ, 0)
                .putBoolean(SNAPSHOT_NEEDED, true)
                .remove(REPAIR_NEEDED)
                .commit();
    }

    static void snapshotSent(Context context, long seq) {
        prefs(context).edit()
                .putLong(ACKED_SEQ, seq)
                .putBoolean(SNAPSHOT_NEEDED, false)
                .remove(TAKEOVER)
                .commit();
    }

    // ---- status ----

    public static long getLastSync(Context context) {
        return prefs(context).getLong(LAST_SYNC, 0);
    }

    public static String getLastError(Context context) {
        return prefs(context).getString(LAST_ERROR, null);
    }

    static void synced(Context context) {
        prefs(context).edit().putLong(LAST_SYNC, System.currentTimeMillis()).remove(LAST_ERROR).commit();
    }

    static void failed(Context context, String error) {
        prefs(context).edit().putString(LAST_ERROR, error).commit();
    }

    // ---- sign-in in progress (survives the process being killed while the browser is open) ----

    static void setPendingSignIn(Context context, String state, String verifier, SyncServerConfig config) {
        prefs(context).edit()
                .putString(PENDING_STATE, state)
                .putString(PENDING_VERIFIER, verifier)
                .putString(PENDING_CONFIG, config.toJson())
                .commit();
    }

    static String getPendingState(Context context) {
        return prefs(context).getString(PENDING_STATE, null);
    }

    static String getPendingVerifier(Context context) {
        return prefs(context).getString(PENDING_VERIFIER, null);
    }

    static SyncServerConfig getPendingConfig(Context context) {
        String json = prefs(context).getString(PENDING_CONFIG, null);
        return json != null ? SyncServerConfig.fromJson(json) : null;
    }

    static void clearPendingSignIn(Context context) {
        prefs(context).edit()
                .remove(PENDING_STATE)
                .remove(PENDING_VERIFIER)
                .remove(PENDING_CONFIG)
                .commit();
    }
}
