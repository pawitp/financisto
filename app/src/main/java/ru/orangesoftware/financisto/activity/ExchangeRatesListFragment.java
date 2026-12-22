/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.databinding.ExchangeRateListBinding;
import ru.orangesoftware.financisto.databinding.ExchangeRateListItemBinding;
import androidx.annotation.Nullable;
import android.util.Log;
import android.view.LayoutInflater;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import ru.orangesoftware.financisto.dialog.BusyJobListener;
import ru.orangesoftware.financisto.jobs.JobListener;
import ru.orangesoftware.financisto.jobs.Jobs;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.Spinner;
import android.widget.SpinnerAdapter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.ItemListAdapter;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.rates.ExchangeRate;
import ru.orangesoftware.financisto.rates.MissingRates;
import ru.orangesoftware.financisto.rates.RefreshResult;
import ru.orangesoftware.financisto.utils.MyPreferences;

import static ru.orangesoftware.financisto.utils.Utils.formatRateDate;

public class ExchangeRatesListFragment extends AbstractListFragment {

    private ExchangeRateListBinding binding;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        binding = ExchangeRateListBinding.bind(view);
        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private static final int ADD_RATE = 1;
    private static final int EDIT_RATE = 1;

    private Spinner fromCurrencySpinner;
    private Spinner toCurrencySpinner;
    private List<Currency> currencies;

    private long lastSelectedCurrencyId;

    public ExchangeRatesListFragment() {
        super(R.layout.exchange_rate_list);
    }

    @Override
    protected void internalOnCreate(Bundle savedInstanceState) {
        super.internalOnCreate(savedInstanceState);
        currencies = db.getAllCurrenciesList("name");
        observeRatesDownload();

        fromCurrencySpinner = binding.spinnerFromCurrency;
        fromCurrencySpinner.setPromptId(R.string.rate_from_currency);
        toCurrencySpinner = binding.spinnerToCurrency;
        toCurrencySpinner.setPromptId(R.string.rate_to_currency);

        if (currencies.size() > 0) {
            toCurrencySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> adapterView, View view, int i, long l) {
                    updateAdapter();
                }

                @Override
                public void onNothingSelected(AdapterView<?> adapterView) {
                }
            });

            fromCurrencySpinner.setAdapter(createCurrencyAdapter(currencies));
            fromCurrencySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> adapterView, View view, int pos, long id) {
                    List<Currency> currencies = getCurrenciesButSelected(id);
                    if (currencies.size() > 0) {
                        int position = findSelectedCurrency(currencies, lastSelectedCurrencyId);
                        toCurrencySpinner.setAdapter(createCurrencyAdapter(currencies));
                        toCurrencySpinner.setSelection(position);
                    }
                    lastSelectedCurrencyId = id;
                }

                @Override
                public void onNothingSelected(AdapterView<?> adapterView) {
                }
            });
            fromCurrencySpinner.setSelection(findDefaultCurrency());

            ImageButton bFlip = binding.bFlip;
            bFlip.setOnClickListener(arg0 -> flipCurrencies());

            ImageButton bRefresh = binding.bRefresh;
            bRefresh.setOnClickListener(arg0 -> refreshAllRates());
        }
    }

    private SpinnerAdapter createCurrencyAdapter(List<Currency> currencies) {
        ArrayAdapter<Currency> a = new ArrayAdapter<Currency>(requireContext(), android.R.layout.simple_spinner_item, currencies) {
            @Override
            public long getItemId(int position) {
                return getItem(position).id;
            }
        };
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return a;
    }

    private List<Currency> getCurrenciesButSelected(long id) {
        List<Currency> list = new ArrayList<>();
        for (Currency currency : currencies) {
            if (currency.id != id) {
                list.add(currency);
            }
        }
        return list;
    }

    private int findSelectedCurrency(List<Currency> currencies, long id) {
        int i = 0;
        for (Currency currency : currencies) {
            if (currency.id == id) {
                return i;
            }
            ++i;
        }
        return 0;
    }

    private int findDefaultCurrency() {
        int i = 0;
        for (Currency currency : currencies) {
            if (currency.isDefault) {
                return i;
            }
            ++i;
        }
        return 0;
    }

    private void flipCurrencies() {
        Currency toCurrency = (Currency) toCurrencySpinner.getSelectedItem();
        if (toCurrency != null) {
            fromCurrencySpinner.setSelection(findSelectedCurrency(currencies, toCurrency.id));
        }
    }

    private void updateAdapter() {
        Currency fromCurrency = (Currency) fromCurrencySpinner.getSelectedItem();
        Currency toCurrency = (Currency) toCurrencySpinner.getSelectedItem();
        if (fromCurrency != null && toCurrency != null) {
            List<ExchangeRate> rates = db.findRates(fromCurrency, toCurrency);
            ExchangeRateListAdapter adapter = new ExchangeRateListAdapter(requireContext(), rates);
            setListAdapter(adapter);
        }
    }

    @Override
    protected void addItem() {
        long fromCurrencyId = fromCurrencySpinner.getSelectedItemId();
        long toCurrencyId = toCurrencySpinner.getSelectedItemId();
        if (fromCurrencyId > 0 && toCurrencyId > 0) {
            Intent intent = new Intent(requireContext(), ExchangeRateActivity.class);
            intent.putExtra(ExchangeRateActivity.FROM_CURRENCY_ID, fromCurrencyId);
            intent.putExtra(ExchangeRateActivity.TO_CURRENCY_ID, toCurrencyId);
            startForResult(intent, ADD_RATE);
        }
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK) {
            updateAdapter();
        }
    }

    @Override
    protected Cursor createCursor() {
        return null;
    }

    @Override
    protected ItemListAdapter<?> createAdapter(Cursor cursor) {
        return null;
    }

    @Override
    protected void deleteItem(View v, int position, long id) {
        ExchangeRate rate = (ExchangeRate) getListAdapter().getItem(position);
        db.deleteRate(rate);
        updateAdapter();
    }

    @Override
    protected void editItem(View v, int position, long id) {
        ExchangeRate rate = (ExchangeRate) getListAdapter().getItem(position);
        editRate(rate);
    }

    @Override
    protected void viewItem(View v, int position, long id) {
        editItem(v, position, id);
    }

    private void editRate(ExchangeRate rate) {
        Intent intent = new Intent(requireContext(), ExchangeRateActivity.class);
        intent.putExtra(ExchangeRateActivity.FROM_CURRENCY_ID, rate.fromCurrencyId);
        intent.putExtra(ExchangeRateActivity.TO_CURRENCY_ID, rate.toCurrencyId);
        intent.putExtra(ExchangeRateActivity.RATE_DATE, rate.date);
        startForResult(intent, EDIT_RATE);
    }

    private static final String DOWNLOAD = "ratesDownload";

    private void refreshAllRates() {
        List<Currency> currencies = new ArrayList<>(this.currencies);
        Jobs.of(this).start(DOWNLOAD, job -> {
            List<ExchangeRate> rates = MyPreferences.createExchangeRatesProvider(job.context()).getRates(currencies);
            if (job.isCancelled()) {
                return null;
            }
            job.db().saveDownloadedRates(rates);
            Context context = job.context();
            MissingRates.Result past = new MissingRates(job.db(), MyPreferences.createHistoricalRatesProvider(context), LocalDate.now())
                    .download(job::isCancelled, (done, total, waiting) ->
                            job.progress(context.getString(waiting ? R.string.waiting_for_past_rates
                                    : R.string.downloading_past_rates, done, total)));
            return new RefreshResult(currencies, rates, past);
        });
    }

    private void observeRatesDownload() {
        Jobs jobs = Jobs.of(this);
        String message = getString(R.string.downloading_rates, asString(currencies));
        jobs.observe(DOWNLOAD, getViewLifecycleOwner(), new BusyJobListener<>(requireContext(), getViewLifecycleOwner(),
                message, () -> jobs.cancel(DOWNLOAD), new JobListener<RefreshResult>() {
            @Override
            public void onSuccess(RefreshResult result) {
                if (result != null) {
                    showMessage(result.title(requireContext()), result.message(requireContext()));
                    updateAdapter();
                }
            }

            @Override
            public void onFailure(Throwable error) {
                Log.e("ExchangeRates", "Refresh failed", error);
                showMessage(getString(R.string.downloading_rates_failed), String.valueOf(error.getMessage()));
                updateAdapter();
            }

            @Override
            public void onCancelled() {
                // the requests that finished until then are saved
                updateAdapter();
            }
        }));
    }

    private static String asString(List<Currency> currencies) {
        StringBuilder sb = new StringBuilder();
        for (Currency currency : currencies) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(currency.name);
        }
        return sb.toString();
    }

    private void showMessage(String title, String message) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.ok, null)
                .create().show();
    }

    private static class RateViewHolder extends RecyclerView.ViewHolder {
        final ExchangeRateListItemBinding binding;

        RateViewHolder(ExchangeRateListItemBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    private static class ExchangeRateListAdapter extends ItemListAdapter<RateViewHolder> {

        private final List<ExchangeRate> rates;

        private ExchangeRateListAdapter(Context context, List<ExchangeRate> rates) {
            super(context);
            this.rates = rates;
        }

        @Override
        public int getItemCount() {
            return rates.size();
        }

        @Override
        public ExchangeRate getItem(int i) {
            return rates.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        protected RateViewHolder createHolder(@NonNull ViewGroup parent, int viewType) {
            return new RateViewHolder(ExchangeRateListItemBinding.inflate(inflater, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull RateViewHolder v, int position) {
            ExchangeRate rate = getItem(position);
            v.binding.date.setText(formatRateDate(context, rate.date));
            v.binding.rate.setText(ExchangeRate.format(rate.rate));
        }
    }

}
