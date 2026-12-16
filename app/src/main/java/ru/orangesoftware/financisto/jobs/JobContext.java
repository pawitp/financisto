package ru.orangesoftware.financisto.jobs;

import android.content.Context;

import androidx.annotation.WorkerThread;

import ru.orangesoftware.financisto.db.DatabaseAdapter;

/**
 * What a running {@link Job} can reach: the application, a database connection of its own, its
 * cancellation and a way to report progress.
 */
public final class JobContext {

    private final Context context;
    private final Jobs.Run run;
    private DatabaseAdapter db;

    JobContext(Context context, Jobs.Run run) {
        this.context = context;
        this.run = run;
    }

    /** The application context: it outlives the screen that started the job. */
    public Context context() {
        return context;
    }

    /** A connection for this job alone, opened on first use and closed when the job ends. */
    @WorkerThread
    public DatabaseAdapter db() {
        if (db == null) {
            db = new DatabaseAdapter(context);
        }
        return db;
    }

    /** Whether the job was cancelled or replaced: its result will not be delivered. */
    public boolean isCancelled() {
        return run.isCancelled();
    }

    /**
     * Sends a value to the screen while the job runs, in order. A screen that is not showing
     * gets only the latest one when it comes back.
     */
    public void progress(Object value) {
        run.progress(value);
    }

    void close() {
        if (db != null) {
            db.closeConnection();
            db = null;
        }
    }
}
