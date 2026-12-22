package ru.orangesoftware.financisto.rates;

import android.content.Context;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.model.Currency;

/** What Refresh on the Exchange rates screen downloaded, and how to tell the user. */
public class RefreshResult {

    private final Map<Long, Currency> currencies = new HashMap<>();
    private final List<ExchangeRate> latest;
    private final MissingRates.Result past;
    private Currency home;

    public RefreshResult(List<Currency> currencies, List<ExchangeRate> latest, MissingRates.Result past) {
        for (Currency currency : currencies) {
            this.currencies.put(currency.id, currency);
            if (currency.isDefault) home = currency;
        }
        this.latest = latest;
        this.past = past;
    }

    public String title(Context context) {
        boolean downloaded = latest.isEmpty() || past.added > 0;
        for (ExchangeRate rate : latest) downloaded |= rate.isOk();
        return context.getString(downloaded ? R.string.downloading_rates_result : R.string.downloading_rates_failed);
    }

    /** The past rates in a line or two, then today's. */
    public String message(Context context) {
        String commonError = commonError(context);
        String pastRates = String.join("\n", pastRates(context, commonError));
        String latestRates = commonError != null ? commonError : String.join("\n", latestRates(context));
        if (pastRates.isEmpty() || latestRates.isEmpty()) return pastRates + latestRates;
        return pastRates + "\n\n" + context.getString(R.string.exchange_rate_provider) + "\n" + latestRates;
    }

    private List<String> pastRates(Context context, String latestError) {
        List<String> lines = new ArrayList<>();
        if (home == null) lines.add(context.getString(R.string.past_rates_no_home_currency));
        if (past.added > 0) lines.add(context.getString(R.string.past_rates_added, past.added));
        if (past.unavailable > 0) lines.add(context.getString(R.string.past_rates_unavailable, past.unavailable,
                String.join(", ", past.unavailableCurrencies)));
        if (past.limited) lines.add(context.getString(R.string.past_rates_limited));
        if (past.error != null) {
            String error = past.connectionFailed ? context.getString(R.string.rates_connection_failed) : past.error;
            // the same reason once
            if (past.added > 0) {
                lines.add(context.getString(R.string.past_rates_rest_failed, error));
            } else if (latestError == null || !latestError.contains(error)) {
                lines.add(context.getString(R.string.past_rates_failed, error));
            }
        }
        return lines;
    }

    /** The error that every rate has, as when the phone is offline, or null. */
    private String commonError(Context context) {
        Set<String> errors = new HashSet<>();
        for (ExchangeRate rate : latest) {
            if (rate.isOk()) return null;
            errors.add(rate.getErrorMessage(context));
        }
        return errors.size() == 1 ? errors.iterator().next() : null;
    }

    /**
     * Each currency's rate to the home currency, then what failed: the currencies of each error,
     * and other pairs only if they alone failed.
     */
    private List<String> latestRates(Context context) {
        List<String> lines = new ArrayList<>();
        Map<String, Set<String>> errors = new LinkedHashMap<>();
        Set<Long> failed = new HashSet<>();
        for (ExchangeRate rate : latest) {
            if (!isHomeRate(rate)) continue;
            ExchangeRate r = home != null && rate.fromCurrencyId == home.id ? rate.flip() : rate;
            if (rate.isOk()) {
                lines.add(context.getString(R.string.latest_rate, name(r.fromCurrencyId),
                        ExchangeRate.formatShort(r.rate), name(r.toCurrencyId)));
            } else {
                failed.add(r.fromCurrencyId);
                errors.computeIfAbsent(shortError(context, rate), e -> new LinkedHashSet<>())
                        .add(home != null ? name(r.fromCurrencyId) : pair(rate));
            }
        }
        for (ExchangeRate rate : latest) {
            if (!rate.isOk() && !isHomeRate(rate)
                    && !failed.contains(rate.fromCurrencyId) && !failed.contains(rate.toCurrencyId)) {
                errors.computeIfAbsent(shortError(context, rate), e -> new LinkedHashSet<>()).add(pair(rate));
            }
        }
        errors.forEach((error, names) -> {
            boolean named = names.size() == 1 && error.contains(names.iterator().next());
            lines.add(named ? error : String.join(", ", names) + ": " + error);
        });
        return lines;
    }

    private static String shortError(Context context, ExchangeRate rate) {
        return rate.connectionFailed ? context.getString(R.string.rate_connection_failed) : rate.getErrorMessage();
    }

    private String pair(ExchangeRate rate) {
        return name(rate.fromCurrencyId) + "/" + name(rate.toCurrencyId);
    }

    /** Without a home currency every pair counts. */
    private boolean isHomeRate(ExchangeRate rate) {
        return home == null || rate.fromCurrencyId == home.id || rate.toCurrencyId == home.id;
    }

    private String name(long currencyId) {
        return currencies.get(currencyId).name;
    }

}
