/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */
package ru.orangesoftware.financisto.blotter;

import android.content.Context;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.jobs.JobListener;
import ru.orangesoftware.financisto.jobs.Jobs;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Total;
import ru.orangesoftware.financisto.utils.Utils;

/**
 * What a list's total line, and its totals details screen, add up. It runs in a background job
 * with the job's own connection, so it keeps no screen.
 */
public abstract class TotalCalculation {

    private static final String KEY = "total";

    public abstract Total getTotalInHomeCurrency(DatabaseAdapter db);

    public abstract Total[] getTotals(DatabaseAdapter db);

    /** Shows the fragment's total in the text when it is worked out. Call when its view is created. */
    public static void observe(Fragment fragment, TextView totalText) {
        Context context = fragment.requireContext();
        Jobs.of(fragment).observe(KEY, fragment.getViewLifecycleOwner(),
                (JobListener<Total>) total -> show(context, totalText, total));
    }

    /** Works out the fragment's total in the home currency, replacing a calculation still running. */
    public static void start(Fragment fragment, TotalCalculation calculation) {
        Jobs.of(fragment).start(KEY, job -> {
            try {
                return calculation.getTotalInHomeCurrency(job.db());
            } catch (Exception ex) {
                Log.e("TotalBalance", "Unexpected error", ex);
                return Total.ZERO;
            }
        });
    }

    public static void show(Context context, TextView totalText, Total total) {
        if (total.currency == Currency.EMPTY) {
            Toast.makeText(context, R.string.currency_make_default_warning, Toast.LENGTH_LONG).show();
        }
        new Utils(context).setTotal(totalText, total);
    }

}
