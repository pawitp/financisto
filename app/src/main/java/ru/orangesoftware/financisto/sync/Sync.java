package ru.orangesoftware.financisto.sync;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ru.orangesoftware.financisto.db.DatabaseHelper;

/** What the settings screen and the sign-in redirect need, run off the main thread. */
public final class Sync {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Callback<T> {
        void onResult(T result, Exception error);
    }

    private Sync() {
    }

    /** Looks up the server and returns the sign-in page to open in the browser. */
    public static void beginSignIn(Context context, String serverUrl, Callback<Uri> callback) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            try {
                Uri uri = SyncAuth.beginSignIn(app, serverUrl);
                SyncSettings.setServerUrl(app, serverUrl.trim());
                post(callback, uri, null);
            } catch (Exception e) {
                post(callback, null, e);
            }
        });
    }

    /** Finishes the sign-in from the browser's redirect, then sends a full copy. */
    public static void completeSignIn(Context context, Uri redirect, Callback<Void> callback) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            try {
                SyncAuth.completeSignIn(app, redirect);
                DatabaseHelper helper = new DatabaseHelper(app);
                try {
                    SyncEngine.enable(app, helper.getWritableDatabase());
                } finally {
                    helper.close();
                }
                SyncScheduler.schedulePeriodic(app);
                SyncScheduler.requestSync(app, 0);
                post(callback, null, null);
            } catch (Exception e) {
                post(callback, null, e);
            }
        });
    }

    public static void signOut(Context context, Callback<Void> callback) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            try {
                SyncScheduler.cancel(app);
                DatabaseHelper helper = new DatabaseHelper(app);
                try {
                    SyncEngine.disable(app, helper.getWritableDatabase());
                } finally {
                    helper.close();
                }
                post(callback, null, null);
            } catch (Exception e) {
                post(callback, null, e);
            }
        });
    }

    public static void syncNow(Context context) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> SyncScheduler.syncNow(app));
    }

    public static boolean isEnabled(Context context) {
        return SyncSettings.isEnabled(context);
    }

    public static boolean needsSignIn(Context context) {
        return SyncSettings.needsSignIn(context);
    }

    public static String getServerUrl(Context context) {
        return SyncSettings.getServerUrl(context);
    }

    public static void setServerUrl(Context context, String url) {
        SyncSettings.setServerUrl(context, url == null ? "" : url.trim());
    }

    public static long getLastSync(Context context) {
        return SyncSettings.getLastSync(context);
    }

    public static String getLastError(Context context) {
        return SyncSettings.getLastError(context);
    }

    /** The sync state's preferences, to listen for status changes. */
    public static android.content.SharedPreferences preferences(Context context) {
        return SyncSettings.prefs(context);
    }

    public static boolean isRedirect(Context context, Uri uri) {
        return uri != null
                && context.getPackageName().equals(uri.getScheme())
                && SyncAuth.REDIRECT_PATH.equals(uri.getPath());
    }

    private static <T> void post(Callback<T> callback, T result, Exception error) {
        if (callback != null) {
            MAIN.post(() -> callback.onResult(result, error));
        }
    }
}
