/*
 * Copyright (c) 2013 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.rates;

import android.util.Log;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.http.HttpClientWrapper;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.utils.StringUtil;

/**
 * Created with IntelliJ IDEA.
 * User: dsolonenko
 * Date: 2/16/13
 * Time: 6:27 PM
 */
//@NotThreadSafe
public class OpenExchangeRatesDownloader extends AbstractMultipleRatesDownloader implements HistoricalRateProvider {

    private static final String TAG = OpenExchangeRatesDownloader.class.getSimpleName();
    private static final String GET_LATEST = "https://openexchangerates.org/api/latest.json?app_id=";
    private static final String GET_HISTORICAL = "https://openexchangerates.org/api/historical/";
    private static final String GET_USAGE = "https://openexchangerates.org/api/usage.json?app_id=";
    /** Requests of the monthly quota that past rates leave for the latest ones. */
    private static final int RESERVED_REQUESTS = 30;
    /**
     * After this many dates in a row without a currency, requests are spent on it only now and
     * then, twice as rarely each time: it may be one that ended, with rates for the older dates.
     */
    private static final int MAX_DATES_WITHOUT_RATE = 5;
    private static final int MIN_DATES_TO_SKIP = 10;
    private static final String NO_APP_ID = "Set your OpenExchangeRates App ID in Preferences.";
    private static final String INVALID_APP_ID = "OpenExchangeRates did not accept the App ID. Check it in Preferences.";

    private final String appId;
    private final HttpClientWrapper httpClient;

    private JSONObject json;
    private final Map<Long, Integer> datesWithoutRate = new HashMap<>();
    private final Map<Long, Integer> datesToSkip = new HashMap<>();
    private int requestsLeft = Integer.MAX_VALUE;

    public OpenExchangeRatesDownloader(HttpClientWrapper httpClient, String appId) {
        this.httpClient = httpClient;
        this.appId = appId;
    }

    @Override
    public ExchangeRate getRate(Currency fromCurrency, Currency toCurrency) {
        ExchangeRate rate = createRate(fromCurrency, toCurrency);
        if (appIdIsNotSet()) {
            rate.error = NO_APP_ID;
            return rate;
        }
        try {
            downloadLatestRates();
            if (hasError(json)) {
                rate.error = error(json);
            } else {
                updateRate(json, rate, fromCurrency, toCurrency);
            }
        } catch (Exception e) {
            rate.setError(e);
        }
        return rate;
    }

    private ExchangeRate createRate(Currency fromCurrency, Currency toCurrency) {
        ExchangeRate r = new ExchangeRate();
        r.fromCurrencyId = fromCurrency.id;
        r.toCurrencyId = toCurrency.id;
        return r;
    }

    private void downloadLatestRates() throws Exception {
        if (json == null) {
            Log.i(TAG, "Downloading latest rates...");
            json = httpClient.getAsJson(getLatestUrl());
            Log.i(TAG, json.toString());
        }
    }

    private boolean appIdIsNotSet() {
        return StringUtil.isEmpty(appId);
    }

    private String getLatestUrl() {
        return GET_LATEST+appId;
    }

    private boolean hasError(JSONObject json) throws JSONException {
        return json.optBoolean("error", false);
    }

    private String error(JSONObject json) {
        String status = json.optString("status");
        String message = json.optString("message");
        if ("invalid_app_id".equals(message)) return INVALID_APP_ID;
        String description = json.optString("description");
        return status+" ("+message+"): "+description;
    }

    private void updateRate(JSONObject json, ExchangeRate exchangeRate, Currency fromCurrency, Currency toCurrency) throws JSONException {
        JSONObject rates = json.getJSONObject("rates");
        double usdFrom = rates.getDouble(fromCurrency.name);
        double usdTo = rates.getDouble(toCurrency.name);
        exchangeRate.rate = usdTo * (1 / usdFrom);
        exchangeRate.date = 1000*json.optLong("timestamp", System.currentTimeMillis());
    }

    @Override
    public ExchangeRate getRate(Currency fromCurrency, Currency toCurrency, long atTime) {
        throw new UnsupportedOperationException("Not yet implemented");
    }

    /** One request for each date, until the month's quota is spent (asking for it is free). */
    @Override
    public List<List<LocalDate>> planRequests(List<LocalDate> dates) throws Exception {
        if (appIdIsNotSet()) throw new IOException(NO_APP_ID);
        JSONObject usage = getOrThrow(GET_USAGE + appId).getJSONObject("data").getJSONObject("usage");
        // -1 on a plan without a limit
        int remaining = usage.getInt("requests_remaining");
        requestsLeft = usage.optInt("requests_quota") < 0 ? Integer.MAX_VALUE : remaining - RESERVED_REQUESTS;
        List<List<LocalDate>> requests = new ArrayList<>();
        for (LocalDate date : dates) {
            requests.add(List.of(date));
        }
        return requests;
    }

    @Override
    public List<ExchangeRate> getRates(Collection<Currency> currencies, Currency home, List<LocalDate> dates) throws Exception {
        List<ExchangeRate> result = new ArrayList<>();
        for (LocalDate date : dates) {
            List<Currency> wanted = new ArrayList<>(currencies);
            for (Currency currency : currencies) {
                int skip = datesToSkip.getOrDefault(currency.id, 0);
                if (skip == 0) continue;
                datesToSkip.put(currency.id, skip - 1);
                wanted.remove(currency);
                ExchangeRate r = createRate(currency, home);
                r.date = DateUtils.startOfDay(date);
                r.error = "Skipped";
                result.add(r);
            }
            if (wanted.isEmpty()) continue;
            if (requestsLeft <= 0) throw new RequestLimitException();
            requestsLeft--;
            JSONObject rates = getOrThrow(GET_HISTORICAL + date + ".json?app_id=" + appId).getJSONObject("rates");
            double usdHome = rates.optDouble(home.name, 0);
            if (usdHome <= 0) {
                throw new IOException("No rate for " + home.name);
            }
            for (Currency currency : wanted) {
                double usdCurrency = rates.optDouble(currency.name, 0);
                if (usdCurrency <= 0) {
                    int misses = datesWithoutRate.merge(currency.id, 1, Integer::sum);
                    if (misses >= MAX_DATES_WITHOUT_RATE) {
                        datesToSkip.put(currency.id, MIN_DATES_TO_SKIP << Math.min(misses - MAX_DATES_WITHOUT_RATE, 10));
                    }
                    continue;
                }
                datesWithoutRate.remove(currency.id);
                ExchangeRate r = createRate(currency, home);
                r.rate = usdHome / usdCurrency;
                // the date asked for: the answer's time is the end of the day in UTC, the next day in much of the world
                r.date = DateUtils.startOfDay(date);
                result.add(r);
            }
        }
        return result;
    }

    private JSONObject getOrThrow(String url) throws Exception {
        JSONObject answer = httpClient.getAsJson(url);
        if (hasError(answer)) {
            throw new IOException(error(answer));
        }
        return answer;
    }

}
