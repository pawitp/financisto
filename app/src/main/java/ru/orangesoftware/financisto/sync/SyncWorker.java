package ru.orangesoftware.financisto.sync;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.io.IOException;

import ru.orangesoftware.financisto.db.DatabaseHelper;

/** Runs {@link SyncEngine} in the background (see {@link SyncScheduler}). */
public class SyncWorker extends Worker {

    private static final String TAG = "SyncWorker";

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        if (!SyncSettings.isEnabled(context)) {
            return Result.success();
        }
        DatabaseHelper helper = new DatabaseHelper(context);
        try {
            new SyncEngine(context, SyncHttp.get(), helper.getWritableDatabase()).run();
            return Result.success();
        } catch (SyncAuth.SignInRequiredException e) {
            Log.w(TAG, "Sync stopped until the user signs in again: " + e.getMessage());
            return Result.success();
        } catch (IOException e) {
            Log.w(TAG, "Sync failed, will retry", e);
            SyncSettings.failed(context, e.getMessage());
            return Result.retry();
        } catch (RuntimeException e) {
            Log.e(TAG, "Sync failed", e);
            SyncSettings.failed(context, String.valueOf(e));
            return Result.retry();
        } finally {
            helper.close();
        }
    }
}
