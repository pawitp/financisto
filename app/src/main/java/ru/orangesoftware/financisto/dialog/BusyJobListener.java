package ru.orangesoftware.financisto.dialog;

import android.content.Context;

import java.util.function.Supplier;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import ru.orangesoftware.financisto.jobs.JobListener;

/**
 * Shows a {@link BusyDialog} while a job runs, showing it again when the screen is recreated
 * meanwhile, and passes the job's events on. A text progress value becomes the dialog's message.
 */
public final class BusyJobListener<T> implements JobListener<T>, DefaultLifecycleObserver {

    private final Context context;
    private final Supplier<CharSequence> message;
    private final Runnable cancel;
    private final JobListener<T> listener;
    private BusyDialog dialog;
    private CharSequence progress;

    /**
     * @param owner  the screen whose lifecycle the listener follows; the dialog closes with it
     * @param cancel what Back does in the dialog, or null for a dialog that cannot be cancelled
     */
    public BusyJobListener(Context context, LifecycleOwner owner, CharSequence message,
                           @Nullable Runnable cancel, JobListener<T> listener) {
        this(context, owner, () -> message, cancel, listener);
    }

    /** With a message worked out when the dialog shows. */
    public BusyJobListener(Context context, LifecycleOwner owner, Supplier<CharSequence> message,
                           @Nullable Runnable cancel, JobListener<T> listener) {
        this.context = context;
        this.message = message;
        this.cancel = cancel;
        this.listener = listener;
        owner.getLifecycle().addObserver(this);
    }

    @Override
    public void onRunning() {
        if (dialog == null) {
            dialog = BusyDialog.show(context, null, progress != null ? progress : message.get(),
                    cancel != null, cancel == null ? null : d -> cancel.run());
        }
        listener.onRunning();
    }

    @Override
    public void onProgress(Object value) {
        if (value instanceof CharSequence) {
            progress = (CharSequence) value;
            if (dialog != null) dialog.setMessage(progress);
        }
        listener.onProgress(value);
    }

    @Override
    public void onSuccess(T result) {
        dismiss();
        listener.onSuccess(result);
    }

    @Override
    public void onFailure(Throwable error) {
        dismiss();
        listener.onFailure(error);
    }

    @Override
    public void onCancelled() {
        dismiss();
        listener.onCancelled();
    }

    @Override
    public void onFinished() {
        listener.onFinished();
    }

    @Override
    public void onDestroy(@NonNull LifecycleOwner owner) {
        dismiss();
    }

    private void dismiss() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
        progress = null;
    }
}
