/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.activity;

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.blotter.TotalCalculation;
import ru.orangesoftware.financisto.databinding.TotalsDetailsBinding;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.jobs.JobListener;
import ru.orangesoftware.financisto.jobs.Jobs;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Total;
import ru.orangesoftware.financisto.rates.ExchangeRate;
import ru.orangesoftware.financisto.rates.ExchangeRateProvider;
import ru.orangesoftware.financisto.utils.Utils;

/**
 * Created by IntelliJ IDEA.
 * User: denis.solonenko
 * Date: 3/15/12 16:40 PM
 */
public abstract class AbstractTotalsDetailsActivity extends AbstractActivity {

    private static final String KEY = "totals";

    private TotalsDetailsBinding binding;

    private LinearLayout layout;
    private View calculatingNode;
    private Utils u;
    protected boolean shouldShowHomeCurrencyTotal = true;

    private final int titleNodeResId;

    protected AbstractTotalsDetailsActivity(int titleNodeResId) {
        this.titleNodeResId = titleNodeResId;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = TotalsDetailsBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());

        u = new Utils(this);
        layout = binding.list;
        calculatingNode = x.addTitleNodeNoDivider(layout, R.string.calculating);

        Button bOk = binding.buttons.bOK;
        bOk.setOnClickListener(view -> finish());

        TotalCalculation calculation = createCalculation();
        Jobs jobs = Jobs.of(this);
        jobs.observe(KEY, this, (JobListener<TotalsInfo>) this::showTotals);
        if (!jobs.isRunning(KEY)) {
            jobs.start(KEY, job -> calculateTotals(job.db(), calculation));
        }
    }

    /** What the screen adds up, read from its intent. */
    protected abstract TotalCalculation createCalculation();

    @Override
    protected void onClick(View v, int id) {
    }

    private static TotalsInfo calculateTotals(DatabaseAdapter db, TotalCalculation calculation) {
        Total[] totals = calculation.getTotals(db);
        Total totalInHomeCurrency = calculation.getTotalInHomeCurrency(db);
        Currency homeCurrency = totalInHomeCurrency.currency;
        ExchangeRateProvider rates = db.getLatestRates();
        List<TotalInfo> result = new ArrayList<>();
        for (Total total : totals) {
            ExchangeRate rate = rates.getRate(total.currency, homeCurrency);
            result.add(new TotalInfo(total, rate));
        }
        result.sort(Comparator.comparing(info -> info.total.currency.name));
        return new TotalsInfo(result, totalInHomeCurrency);
    }

    private void showTotals(TotalsInfo totals) {
        calculatingNode.setVisibility(View.GONE);
        for (TotalInfo total : totals.totals) {
            String title = getString(titleNodeResId, total.total.currency.name);
            addAmountNode(total.total, title);
        }
        if (shouldShowHomeCurrencyTotal) {
            addAmountNode(totals.totalInHomeCurrency, getString(R.string.home_currency_total));
        }
    }

    private void addAmountNode(Total total, String title) {
        x.addTitleNodeNoDivider(layout, title);
        if (total.isError()) {
            addAmountAndErrorNode(total);
        } else {
            addSingleAmountNode(total);
        }
    }

    private void addAmountAndErrorNode(Total total) {
        TextView data = x.addInfoNode(layout, -1, R.string.not_available, "");
        Drawable dr = getDrawable(R.drawable.total_error);
        dr.setBounds(0, 0, dr.getIntrinsicWidth(), dr.getIntrinsicHeight());
        if (total.currency == Currency.EMPTY) {
            data.setText(R.string.currency_make_default_warning);
        } else {
            data.setText(total.getError(this));
        }
        data.setError("Error!", dr);
    }

    private void addSingleAmountNode(Total total) {
        TextView label = x.addInfoNodeSingle(layout, -1, "");
        u.setAmountText(label, total);
    }

    private static class TotalInfo {

        public final Total total;
        public final ExchangeRate rate;

        public TotalInfo(Total total, ExchangeRate rate) {
            this.total = total;
            this.rate = rate;
        }
    }

    private static class TotalsInfo {

        public final List<TotalInfo> totals;
        public final Total totalInHomeCurrency;

        public TotalsInfo(List<TotalInfo> totals, Total totalInHomeCurrency) {
            this.totals = totals;
            this.totalInHomeCurrency = totalInHomeCurrency;
        }

    }

}
