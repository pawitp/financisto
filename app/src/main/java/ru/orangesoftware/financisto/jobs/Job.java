package ru.orangesoftware.financisto.jobs;

import androidx.annotation.WorkerThread;

/**
 * Work that runs off the main thread for a screen, started with {@link Jobs#start}.
 * <p>
 * A job outlives the screen that started it when the screen is recreated, so it should not hold
 * views or the activity: it reads the database through {@link JobContext#db()} and the
 * application through {@link JobContext#context()}. Its result reaches whichever screen is
 * showing when it ends.
 */
@FunctionalInterface
public interface Job<T> {

    @WorkerThread
    T run(JobContext job) throws Exception;

}
