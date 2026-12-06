package ru.orangesoftware.financisto.utils;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.MainThread;
import androidx.annotation.WorkerThread;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Replacement for the deprecated {@code android.os.AsyncTask}.
 * <p>
 * Work runs on a shared single background thread, so tasks keep the serial ordering that
 * {@code AsyncTask.execute} provided. Callbacks other than {@link #doInBackground} run on the
 * main thread. When a task is cancelled, {@link #onCancelled()} is called instead of
 * {@link #onPostExecute}.
 */
public abstract class BackgroundTask<Params, Progress, Result> {

    private static final String TAG = "BackgroundTask";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "financisto-background");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicBoolean started = new AtomicBoolean();
    private final Object runnerLock = new Object();
    private Thread runner;

    @SafeVarargs
    @MainThread
    public final BackgroundTask<Params, Progress, Result> execute(Params... params) {
        if (!started.compareAndSet(false, true)) {
            throw new IllegalStateException("Task can be executed only once");
        }
        onPreExecute();
        EXECUTOR.execute(() -> {
            Result result = null;
            Throwable error = null;
            synchronized (runnerLock) {
                runner = Thread.currentThread();
            }
            try {
                if (!cancelled.get()) {
                    result = doInBackground(params);
                }
            } catch (Throwable e) {
                error = e;
            } finally {
                synchronized (runnerLock) {
                    runner = null;
                    // don't leak an interrupt from cancel() into the next task on this thread
                    Thread.interrupted();
                }
            }
            final Result r = result;
            final Throwable err = error;
            MAIN.post(() -> finish(r, err));
        });
        return this;
    }

    private void finish(Result result, Throwable error) {
        if (cancelled.get()) {
            onCancelled();
        } else if (error != null) {
            Log.e(TAG, "Background task failed", error);
            throw new RuntimeException("An error occurred while executing doInBackground()", error);
        } else {
            onPostExecute(result);
        }
    }

    /**
     * Cancels the task. {@link #onPostExecute} is not called afterwards; {@link #onCancelled()}
     * is called on the main thread instead.
     */
    public final boolean cancel(boolean mayInterruptIfRunning) {
        boolean wasCancelled = cancelled.getAndSet(true);
        if (mayInterruptIfRunning) {
            synchronized (runnerLock) {
                if (runner != null) runner.interrupt();
            }
        }
        return !wasCancelled;
    }

    public final boolean isCancelled() {
        return cancelled.get();
    }

    @SafeVarargs
    @WorkerThread
    protected final void publishProgress(Progress... values) {
        if (!cancelled.get()) {
            MAIN.post(() -> {
                if (!cancelled.get()) onProgressUpdate(values);
            });
        }
    }

    @WorkerThread
    @SuppressWarnings("unchecked")
    protected abstract Result doInBackground(Params... params);

    @MainThread
    protected void onPreExecute() {
    }

    @MainThread
    protected void onPostExecute(Result result) {
    }

    @MainThread
    @SuppressWarnings("unchecked")
    protected void onProgressUpdate(Progress... values) {
    }

    @MainThread
    protected void onCancelled() {
    }
}
