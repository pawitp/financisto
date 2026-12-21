/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */
package ru.orangesoftware.financisto.activity;

import android.content.Intent;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.blotter.AccountTotalCalculation;
import ru.orangesoftware.financisto.blotter.BlotterFilter;
import ru.orangesoftware.financisto.blotter.BlotterTotalCalculation;
import ru.orangesoftware.financisto.blotter.TotalCalculation;
import ru.orangesoftware.financisto.filter.WhereFilter;

public class BlotterTotalsDetailsActivity extends AbstractTotalsDetailsActivity  {

    public BlotterTotalsDetailsActivity() {
        super(R.string.blotter_total_in_currency);
    }

    @Override
    protected TotalCalculation createCalculation() {
        Intent intent = getIntent();
        WhereFilter filter = intent != null ? WhereFilter.fromIntent(intent) : WhereFilter.empty();
        filter.remove(BlotterFilter.BUDGET_ID);
        if (filter.getAccountId() > 0) {
            shouldShowHomeCurrencyTotal = false;
            boolean isAccountBlotter = intent.getBooleanExtra(BlotterFilterActivity.IS_ACCOUNT_FILTER, false);
            return isAccountBlotter ? new AccountTotalCalculation(filter) : AccountTotalCalculation.ofFilteredBlotter(filter);
        } else {
            return new BlotterTotalCalculation(filter);
        }
    }

}
