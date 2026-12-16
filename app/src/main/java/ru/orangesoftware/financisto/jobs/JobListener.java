package ru.orangesoftware.financisto.jobs;

import android.util.Log;

import androidx.annotation.MainThread;

/**
 * Receives a job's events on the main thread while its screen is started. A screen that comes
 * back, or is recreated, while the job runs gets {@link #onRunning()} again, then the latest
 * progress; the end of a job is delivered once.
 */
public interface JobListener<T> {

    /** The job is running: show that it is busy. */
    @MainThread
    default void onRunning() {
    }

    @MainThread
    default void onProgress(Object value) {
    }

    @MainThread
    void onSuccess(T result);

    @MainThread
    default void onFailure(Throwable error) {
        Log.e("Jobs", "Job failed", error);
    }

    /** Cancelled with {@link Jobs#cancel}. A job replaced by a new one under its key is not reported. */
    @MainThread
    default void onCancelled() {
    }

    /** After {@link #onSuccess}, {@link #onFailure} or {@link #onCancelled}: stop showing that it is busy. */
    @MainThread
    default void onFinished() {
    }
}
