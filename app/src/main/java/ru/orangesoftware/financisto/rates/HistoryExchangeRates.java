/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.rates;

import ru.orangesoftware.financisto.model.Currency;

import java.util.*;

/**
 * Not thread safe
 *
 * Created by IntelliJ IDEA.
 * User: denis.solonenko
 * Date: 1/30/12 7:54 PM
 */
public class HistoryExchangeRates implements ExchangeRateProvider, ExchangeRatesCollection {

    private final Map<Long, Map<Long, SortedSet<ExchangeRate>>> rates = new HashMap<>();

    @Override
    public void addRate(ExchangeRate r) {
        SortedSet<ExchangeRate> s = getRates(r.fromCurrencyId, r.toCurrencyId);
        // of two rates of a day, saved in two time zones, the newer one counts
        s.remove(r);
        s.add(r);
    }

    @Override
    public ExchangeRate getRate(Currency fromCurrency, Currency toCurrency) {
        SortedSet<ExchangeRate> s = getRates(fromCurrency.id, toCurrency.id);
        return s.first();
    }

    @Override
    public ExchangeRate getRate(Currency fromCurrency, Currency toCurrency, long atTime) {
        SortedSet<ExchangeRate> s = getRates(fromCurrency.id, toCurrency.id);
        // a key of its own: budget and blotter totals look up rates on several threads at once
        ExchangeRate r = new ExchangeRate();
        r.date = atTime;
        // s.tailSet(r) still creates a new TreeSet object
        SortedSet<ExchangeRate> rates = s.tailSet(r);
        if (rates.isEmpty()) {
            ExchangeRate defaultRate = ExchangeRate.NA;
            s.add(defaultRate);
            return defaultRate;
        }
        return rates.first();
    }

    @Override
    public List<ExchangeRate> getRates(List<Currency> currencies) {
        throw new UnsupportedOperationException();
    }

    private SortedSet<ExchangeRate> getRates(long fromCurrencyId, long toCurrencyId) {
        Map<Long, SortedSet<ExchangeRate>> map = getMapFor(fromCurrencyId);
        return getSetFor(map, toCurrencyId);
    }

    private Map<Long, SortedSet<ExchangeRate>> getMapFor(long fromCurrencyId) {
        return rates.computeIfAbsent(fromCurrencyId, k -> new HashMap<>());
    }
    
    private SortedSet<ExchangeRate> getSetFor(Map<Long, SortedSet<ExchangeRate>> rates, long date) {
        return rates.computeIfAbsent(date, k -> new TreeSet<>());
    }

}
