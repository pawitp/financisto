package ru.orangesoftware.financisto.sync;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ru.orangesoftware.financisto.db.DatabaseHelper;

/**
 * Notices changes while the app is on screen. SQLite cannot notify the app of its own writes,
 * so while any screen is open this checks the log every few seconds, and also whenever a
 * screen is paused (most edits end by closing an editor) and when the app goes to the
 * background. The check is one small query; the sync job is scheduled only when the log
 * has entries.
 */
public final class SyncMonitor implements Application.ActivityLifecycleCallbacks {

    private static final String TAG = "SyncMonitor";
    private static final long INTERVAL_MS = 10_000;

    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private DatabaseHelper helper;
    private int started;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            check();
            if (started > 0) {
                handler.postDelayed(this, INTERVAL_MS);
            }
        }
    };

    private SyncMonitor(Context context) {
        this.context = context.getApplicationContext();
    }

    public static void register(Application app) {
        app.registerActivityLifecycleCallbacks(new SyncMonitor(app));
        SyncScheduler.schedulePeriodic(app);
    }

    private void check() {
        if (!SyncSettings.isEnabled(context)) {
            return;
        }
        executor.execute(() -> {
            try {
                if (helper == null) {
                    helper = new DatabaseHelper(context);
                }
                SQLiteDatabase db = helper.getWritableDatabase();
                if (SyncEngine.hasPending(context, db)) {
                    SyncScheduler.requestSync(context);
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "Could not check the sync log", e);
            }
        });
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        if (started++ == 0) {
            handler.postDelayed(tick, INTERVAL_MS);
        }
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {
        check();
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
        if (--started == 0) {
            handler.removeCallbacks(tick);
            check();
        }
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
    }

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) {
    }
}
