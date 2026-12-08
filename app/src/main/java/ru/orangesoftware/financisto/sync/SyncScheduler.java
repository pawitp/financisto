package ru.orangesoftware.financisto.sync;

import android.content.Context;

import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/**
 * When the sync job runs: a few seconds after a change is noticed (see {@link SyncMonitor}),
 * and every 15 minutes as a fallback for changes made while no screen is open (such as
 * scheduled transactions). With an empty log the job only checks the server's state, at most
 * every few hours ({@link SyncEngine#STATUS_INTERVAL_MS}).
 */
public final class SyncScheduler {

    private static final String NOW = "financisto-sync";
    private static final String PERIODIC = "financisto-sync-periodic";
    static final long DELAY_SECONDS = 5;

    private SyncScheduler() {
    }

    private static Constraints constraints() {
        return new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
    }

    /** Runs the job soon, unless a run is already waiting (it will pick up this change too). */
    public static void requestSync(Context context) {
        requestSync(context, DELAY_SECONDS);
    }

    static void requestSync(Context context, long delaySeconds) {
        requestSync(context, delaySeconds, ExistingWorkPolicy.KEEP);
    }

    /**
     * Sync now: replaces a run waiting out its retry backoff (KEEP would leave it waiting), and
     * checks the server's state even if nothing is logged.
     */
    static void syncNow(Context context) {
        SyncSettings.setLastStatusCheck(context, 0);
        requestSync(context, 0, ExistingWorkPolicy.REPLACE);
    }

    private static void requestSync(Context context, long delaySeconds, ExistingWorkPolicy policy) {
        if (!SyncSettings.isEnabled(context)) {
            return;
        }
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, policy, request);
    }

    /** Called at app start and after sign-in. */
    public static void schedulePeriodic(Context context) {
        if (!SyncSettings.isEnabled(context)) {
            return;
        }
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(SyncWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(constraints())
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    static void cancel(Context context) {
        WorkManager wm = WorkManager.getInstance(context);
        wm.cancelUniqueWork(NOW);
        wm.cancelUniqueWork(PERIODIC);
    }
}
