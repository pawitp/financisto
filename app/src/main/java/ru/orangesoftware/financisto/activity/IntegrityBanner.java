package ru.orangesoftware.financisto.activity;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.TextView;

import androidx.fragment.app.Fragment;

import java.util.function.Function;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.jobs.JobContext;
import ru.orangesoftware.financisto.jobs.JobListener;
import ru.orangesoftware.financisto.jobs.Jobs;
import ru.orangesoftware.financisto.utils.IntegrityCheck;

/**
 * Runs a list's integrity checks in the background and shows the first problem found in its
 * {@code integrity_error} banner.
 */
final class IntegrityBanner {

    private static final String KEY = "integrity";

    private IntegrityBanner() {
    }

    /** Call when the fragment's view is created. */
    static void observe(Fragment fragment) {
        TextView banner = banner(fragment);
        if (banner == null) {
            return;
        }
        Context context = fragment.requireContext();
        Jobs.of(fragment).observe(KEY, fragment.getViewLifecycleOwner(), (JobListener<IntegrityCheck.Result>) result -> {
            if (result.level == IntegrityCheck.Level.OK) {
                banner.setVisibility(View.GONE);
            } else {
                banner.setVisibility(View.VISIBLE);
                banner.setBackgroundColor(context.getColor(colorForLevel(result.level)));
                banner.setTextColor(Color.WHITE);
                banner.setText(context.getString(R.string.integrity_error_message, result.message));
            }
        });
    }

    /** Runs the checks made for the job, in order, until one finds a problem. */
    static void check(Fragment fragment, Function<JobContext, IntegrityCheck[]> checks) {
        if (banner(fragment) == null) {
            return;
        }
        Jobs.of(fragment).start(KEY, job -> {
            for (IntegrityCheck check : checks.apply(job)) {
                IntegrityCheck.Result result = check.check();
                if (result.level != IntegrityCheck.Level.OK) {
                    return result;
                }
            }
            return IntegrityCheck.Result.OK;
        });
    }

    private static TextView banner(Fragment fragment) {
        View view = fragment.getView();
        return view != null ? view.findViewById(R.id.integrity_error) : null;
    }

    private static int colorForLevel(IntegrityCheck.Level level) {
        switch (level) {
            case INFO:
                return R.color.integrity_info_background;
            case WARN:
                return R.color.integrity_warning_background;
            default:
                return R.color.integrity_error_background;
        }
    }
}
