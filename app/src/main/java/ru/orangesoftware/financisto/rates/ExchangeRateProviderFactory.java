/*
 * Copyright (c) 2013 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.rates;

import android.content.SharedPreferences;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import ru.orangesoftware.financisto.http.HttpClientWrapper;

/**
 * Created with IntelliJ IDEA.
 * User: dsolonenko
 * Date: 2/19/13
 * Time: 12:06 AM
 */
public enum ExchangeRateProviderFactory {

    frankfurter(){
        @Override
        public ExchangeRateProvider createProvider(SharedPreferences sharedPreferences) {
            return createFrankfurter();
        }
    },
    openexchangerates(){
        @Override
        public ExchangeRateProvider createProvider(SharedPreferences sharedPreferences) {
            return createOpenExchangeRates(sharedPreferences);
        }
    },
    freeCurrency(){
        @Override
        public ExchangeRateProvider createProvider(SharedPreferences sharedPreferences) {
            return new FreeCurrencyRateDownloader(createDefaultWrapper(), System.currentTimeMillis());
        }
    };

    public abstract ExchangeRateProvider createProvider(SharedPreferences sharedPreferences);

    /** The provider of past rates: only some of the providers have them. */
    public static HistoricalRateProvider createHistoricalProvider(SharedPreferences sharedPreferences) {
        return isOpenExchangeRatesSelectedForPast(sharedPreferences)
                ? createOpenExchangeRates(sharedPreferences) : createFrankfurter();
    }

    public static boolean isOpenExchangeRatesSelectedForPast(SharedPreferences sharedPreferences) {
        return openexchangerates.name().equals(sharedPreferences.getString("exchange_rate_history_provider", frankfurter.name()));
    }

    private static FrankfurterDownloader createFrankfurter() {
        // a year of rates can take half a minute to start arriving
        OkHttpClient client = new OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build();
        return new FrankfurterDownloader(new HttpClientWrapper(client), System.currentTimeMillis());
    }

    private static OpenExchangeRatesDownloader createOpenExchangeRates(SharedPreferences sharedPreferences) {
        String appId = sharedPreferences.getString("openexchangerates_app_id", "");
        return new OpenExchangeRatesDownloader(createDefaultWrapper(), appId);
    }

    private static HttpClientWrapper createDefaultWrapper() {
        return new HttpClientWrapper(new OkHttpClient());
    }

}
