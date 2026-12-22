/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.widget;

import androidx.fragment.app.FragmentActivity;

import android.app.Activity;
import ru.orangesoftware.financisto.dialog.BusyJobListener;
import ru.orangesoftware.financisto.jobs.JobListener;
import ru.orangesoftware.financisto.jobs.Jobs;
import android.util.Log;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.function.Supplier;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.activity.ActivityLayout;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.rates.ExchangeRate;
import ru.orangesoftware.financisto.rates.ExchangeRateProvider;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.Utils;

public class RateNode {

    public static final int EDIT_RATE = 112;

    private final RateNodeOwner owner;
    private final ActivityLayout x;
    private final LinearLayout layout;

    View rateInfoNode;

    private TextView rateInfo;
    private EditText rate;

    // The field shows a rounded rate; the exact one stands for as long as that text is unchanged.
    private double exactRate;
    private String exactRateText;

    private ImageButton bCalc;
    private ImageButton bDownload;

    public RateNode(RateNodeOwner owner, ActivityLayout x, LinearLayout layout) {
        this.owner = owner;
        this.x = x;
        this.layout = layout;
        createUI();
    }

    private void createUI() {
        if (owner instanceof RateLayoutView) {
            rateInfoNode = View.inflate(layout.getContext(), R.layout.editor_rate, null);
            layout.addView(rateInfoNode);
        } else {
            rateInfoNode = x.addRateNode(layout);
        }
        rate = rateInfoNode.findViewById(R.id.rate);
        rate.addTextChangedListener(rateWatcher);
        // In the editors, restoring the text would recompute the amounts the form has just restored.
        rate.setSaveEnabled(!(owner instanceof RateLayoutView));
        rate.setSelectAllOnFocus(true);
        rateInfo = rateInfoNode.findViewById(R.id.data);
        bCalc = rateInfoNode.findViewById(R.id.rateCalculator);
        bCalc.setContentDescription(layout.getContext().getString(R.string.editor_rate_calculator));
        bCalc.setOnClickListener(v -> {
            FragmentActivity activity = owner.getActivity();

            String shown = getRate() == 0 ? "0" : Utils.text(rate).replace(',', '.');
            CalculatorInput input = CalculatorInput.newInstance(shown);
            input.setListener(amount -> {
                if (amount.equals(shown)) {
                    return;
                }
                try {
                    setRate(Double.parseDouble(amount));
                    updateRateInfo();
                    owner.onRateChanged();
                } catch (NumberFormatException ignored) {
                }
            });
            input.show(activity.getSupportFragmentManager(), "calculator");
        });
        bDownload = rateInfoNode.findViewById(R.id.rateDownload);
        bDownload.setContentDescription(layout.getContext().getString(R.string.editor_download_rate));
        bDownload.setOnClickListener(v -> downloadRate());
        observeRateDownload();
    }

    public void disableAll() {
        rate.setEnabled(false);
        bCalc.setEnabled(false);
        bDownload.setEnabled(false);
    }

    public void enableAll() {
        rate.setEnabled(true);
        bCalc.setEnabled(true);
        bDownload.setEnabled(true);
    }

    public double getRate() {
        try {
            String rateText = Utils.text(rate);
            if (rateText != null) {
                if (rateText.equals(exactRateText)) {
                    return exactRate;
                }
                rateText = rateText.replace(',', '.');
                return Double.parseDouble(rateText);
            }
            return 0;
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    void clearRate() {
        rate.removeTextChangedListener(rateWatcher);
        rate.setText(null);
        exactRateText = null;
        rate.addTextChangedListener(rateWatcher);
        updateRateInfo();
    }

    public void setRate(double r) {
        rate.removeTextChangedListener(rateWatcher);
        if (r == 0 || !Double.isFinite(r)) {
            exactRateText = null;
        } else {
            exactRate = Math.abs(r);
            exactRateText = ExchangeRate.format(exactRate);
        }
        rate.setText(exactRateText);
        rate.addTextChangedListener(rateWatcher);
    }

    public void updateRateInfo() {
        double r = getRate();
        StringBuilder sb = new StringBuilder();
        Currency currencyFrom = owner.getCurrencyFrom();
        Currency currencyTo = owner.getCurrencyTo();
        if (owner instanceof RateLayoutView && currencyFrom != null && currencyTo != null) {
            TextView label = rateInfoNode.findViewById(R.id.label);
            label.setText(layout.getContext().getString(R.string.editor_rate, currencyTo.name, currencyFrom.name));
        }
        if (currencyFrom != null && currencyTo != null && r > 0 && Double.isFinite(r)) {
            sb.append("1").append(currencyFrom.name).append("=").append(ExchangeRate.format(r)).append(currencyTo.name).append(", ");
            sb.append("1").append(currencyTo.name).append("=").append(ExchangeRate.format(1.0 / r)).append(currencyFrom.name);
        }
        rateInfo.setText(sb.toString());
        rateInfo.setVisibility(sb.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private static final String DOWNLOAD = "rateDownload";

    private void downloadRate() {
        Currency fromCurrency = owner.getCurrencyFrom();
        Currency toCurrency = owner.getCurrencyTo();
        if (fromCurrency == null || toCurrency == null) {
            return;
        }
        Jobs.of(owner.getActivity()).start(DOWNLOAD, job ->
                MyPreferences.createExchangeRatesProvider(job.context()).getRate(fromCurrency, toCurrency));
    }

    /**
     * Follows a download into a recreated screen: the busy dialog and the disabled fields come
     * back, and the rate fills in when it arrives.
     */
    private void observeRateDownload() {
        FragmentActivity activity = owner.getActivity();
        Jobs jobs = Jobs.of(activity);
        Supplier<CharSequence> message = () -> activity.getString(R.string.downloading_rate,
                owner.getCurrencyFrom(), owner.getCurrencyTo());
        jobs.observe(DOWNLOAD, activity, new BusyJobListener<>(activity, activity, message,
                () -> jobs.cancel(DOWNLOAD), new JobListener<ExchangeRate>() {
            @Override
            public void onRunning() {
                owner.onBeforeRateDownload();
            }

            @Override
            public void onSuccess(ExchangeRate result) {
                owner.onAfterRateDownload();
                if (result != null) {
                    if (result.isOk()) {
                        setRate(result.rate);
                        owner.onSuccessfulRateDownload();
                    } else {
                        Toast.makeText(activity, result.getErrorMessage(activity), Toast.LENGTH_LONG).show();
                    }
                }
            }

            @Override
            public void onFailure(Throwable error) {
                Log.e("Financisto", "Unable to download the rate", error);
                owner.onAfterRateDownload();
            }

            @Override
            public void onCancelled() {
                owner.onAfterRateDownload();
            }
        }));
    }

    private final TextWatcher rateWatcher = new TextWatcher() {
        @Override
        public void afterTextChanged(Editable s) {
            owner.onRateChanged();
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }
    };

}
