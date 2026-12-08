package ru.orangesoftware.financisto.utils;

import android.content.Context;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.sync.Sync;

/** Says so on the accounts page when sync to the server has stopped for want of a sign-in. */
public class IntegrityCheckSync implements IntegrityCheck {

    private final Context context;

    public IntegrityCheckSync(Context context) {
        this.context = context;
    }

    @Override
    public Result check() {
        if (Sync.needsSignIn(context)) {
            return new Result(Level.WARN, context.getString(R.string.sync_stopped_banner));
        }
        return Result.OK;
    }
}
