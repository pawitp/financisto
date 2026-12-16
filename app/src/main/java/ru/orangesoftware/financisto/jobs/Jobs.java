package ru.orangesoftware.financisto.jobs;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;
import androidx.activity.ComponentActivity;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModelStoreOwner;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Background work of one screen (an activity or a fragment), kept across its recreation.
 * <p>
 * Each job runs under a key: starting another job under the same key replaces the one running.
 * The screen hears about a key's job through a {@link JobListener}, which gets events only while
 * the screen is started, so a result that comes in while the screen is in the background, or
 * being recreated, waits for it.
 * <p>
 * Jobs run on a small shared pool, so a slow download or report does not hold up the others.
 * When their screen is finished for good they run to the end, but nobody hears how they end.
 */
public class Jobs extends ViewModel {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int THREADS = 3;

    private static Executor executor = newPool();

    private final Map<String, Slot> slots = new HashMap<>();
    private long runs;
    /** The application, which the jobs get instead of the screen. */
    private Context context;

    public static Jobs of(@NonNull Fragment fragment) {
        return of(fragment, fragment.requireContext());
    }

    public static Jobs of(@NonNull ComponentActivity activity) {
        return of(activity, activity);
    }

    private static Jobs of(ViewModelStoreOwner owner, Context context) {
        Jobs jobs = new ViewModelProvider(owner).get(Jobs.class);
        jobs.attach(context);
        return jobs;
    }

    @VisibleForTesting
    void attach(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Starts a job under the key, replacing the one running there, which is not reported. */
    @MainThread
    public <T> void start(@NonNull String key, @NonNull Job<T> job) {
        Slot slot = slot(key);
        if (slot.current != null) {
            slot.current.cancel();
        }
        Run run = new Run(++runs, slot, job);
        slot.current = run;
        slot.events.setValue(new Event(run.id, Event.RUNNING, null, null));
        executor.execute(run);
    }

    /** Cancels the job under the key, if one runs: its listener hears {@link JobListener#onCancelled()}. */
    @MainThread
    public void cancel(@NonNull String key) {
        Slot slot = slots.get(key);
        if (slot != null && slot.current != null) {
            Run run = slot.current;
            run.cancel();
            slot.current = null;
            slot.events.setValue(new Event(run.id, Event.CANCELLED, null, null));
        }
    }

    @MainThread
    public boolean isRunning(@NonNull String key) {
        Slot slot = slots.get(key);
        return slot != null && slot.current != null;
    }

    /**
     * Listens to the jobs under the key while the owner is started, until it is destroyed. A
     * job's end goes to one listener only, so a key should have one listener at a time: stop an
     * earlier one with the returned runnable when it no longer applies.
     */
    @MainThread
    public <T> Runnable observe(@NonNull String key, @NonNull LifecycleOwner owner, @NonNull JobListener<T> listener) {
        MutableLiveData<Event> events = slot(key).events;
        Delivery<T> delivery = new Delivery<>(listener);
        events.observe(owner, delivery);
        return () -> events.removeObserver(delivery);
    }

    /**
     * The screen is gone for good. Its jobs still run to the end, unheard, so that one that writes
     * (a restore, a purge) is not cut off halfway, as an interrupt could do to a download.
     */
    @Override
    protected void onCleared() {
        for (Slot slot : slots.values()) {
            if (slot.current != null) {
                slot.current = null;
            }
        }
    }

    private Slot slot(String key) {
        Slot slot = slots.get(key);
        if (slot == null) {
            slot = new Slot();
            slots.put(key, slot);
        }
        return slot;
    }

    /** Runs jobs on the given executor instead of the pool, for example inline in a test. */
    @VisibleForTesting
    public static void setExecutor(Executor testExecutor) {
        executor = testExecutor != null ? testExecutor : newPool();
    }

    private static Executor newPool() {
        AtomicInteger count = new AtomicInteger();
        ThreadPoolExecutor pool = new ThreadPoolExecutor(THREADS, THREADS, 30, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(() -> {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                r.run();
            }, "financisto-job-" + count.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    private static final class Slot {
        final MutableLiveData<Event> events = new MutableLiveData<>();
        Run current;
    }

    private static final class Event {
        static final int RUNNING = 0, PROGRESS = 1, SUCCESS = 2, FAILURE = 3, CANCELLED = 4;

        final long run;
        final int kind;
        final Object value;
        final Throwable error;
        /** An end is delivered once, so a screen recreated afterwards does not show it again. */
        boolean delivered;

        Event(long run, int kind, Object value, Throwable error) {
            this.run = run;
            this.kind = kind;
            this.value = value;
            this.error = error;
        }
    }

    private static final class Delivery<T> implements Observer<Event> {

        private final JobListener<T> listener;
        private long running;

        Delivery(JobListener<T> listener) {
            this.listener = listener;
        }

        @Override
        @SuppressWarnings("unchecked")
        public void onChanged(Event e) {
            if (e.kind == Event.RUNNING || e.kind == Event.PROGRESS) {
                if (running != e.run) {
                    running = e.run;
                    listener.onRunning();
                }
                if (e.kind == Event.PROGRESS) {
                    listener.onProgress(e.value);
                }
                return;
            }
            if (e.delivered) {
                return;
            }
            e.delivered = true;
            running = 0;
            if (e.kind == Event.SUCCESS) {
                listener.onSuccess((T) e.value);
            } else if (e.kind == Event.FAILURE) {
                listener.onFailure(e.error);
            } else {
                listener.onCancelled();
            }
            listener.onFinished();
        }
    }

    final class Run implements Runnable {

        final long id;
        private final Slot slot;
        private final Job<?> job;
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private Thread thread;

        Run(long id, Slot slot, Job<?> job) {
            this.id = id;
            this.slot = slot;
            this.job = job;
        }

        @Override
        public void run() {
            synchronized (this) {
                if (cancelled.get()) {
                    return;
                }
                thread = Thread.currentThread();
            }
            JobContext context = new JobContext(Jobs.this.context, this);
            Object result = null;
            Throwable error = null;
            try {
                result = job.run(context);
            } catch (Throwable e) {
                error = e;
            } finally {
                context.close();
                synchronized (this) {
                    thread = null;
                    // an interrupt from cancel() must not reach the pool's next job
                    Thread.interrupted();
                }
            }
            Object value = result;
            Throwable failure = error;
            MAIN.post(() -> finish(value, failure));
        }

        private void finish(Object value, Throwable error) {
            if (slot.current != this) {
                return; // cancelled or replaced
            }
            slot.current = null;
            slot.events.setValue(error != null
                    ? new Event(id, Event.FAILURE, null, error)
                    : new Event(id, Event.SUCCESS, value, null));
        }

        boolean isCancelled() {
            return cancelled.get();
        }

        void progress(Object value) {
            if (cancelled.get()) {
                return;
            }
            MAIN.post(() -> {
                if (slot.current == this) {
                    slot.events.setValue(new Event(id, Event.PROGRESS, value, null));
                }
            });
        }

        void cancel() {
            cancelled.set(true);
            synchronized (this) {
                if (thread != null) {
                    thread.interrupt();
                }
            }
        }
    }
}
