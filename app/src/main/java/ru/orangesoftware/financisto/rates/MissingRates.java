package ru.orangesoftware.financisto.rates;

import android.database.Cursor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;

import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.http.ConnectionException;
import ru.orangesoftware.financisto.model.Currency;

import static ru.orangesoftware.financisto.db.DatabaseHelper.EXCHANGE_RATES_TABLE;
import static ru.orangesoftware.financisto.db.DatabaseHelper.V_BLOTTER_FOR_ACCOUNT_WITH_SPLITS;

/**
 * Fills in the rates to the home currency on the past dates whose transactions reports and
 * budgets convert, and which have no rate of their own. Saved rates are never replaced.
 */
public class MissingRates {

    public interface Progress {
        /** @param waiting whether the provider's limit on requests a minute holds the next one up */
        void onProgress(int done, int total, boolean waiting);
    }

    public static class Result {
        /** Rates added. */
        public int added;
        /** Rates the provider was asked for and does not have, and their currencies. */
        public int unavailable;
        public final Set<String> unavailableCurrencies = new TreeSet<>();
        /** The provider's request limit left some dates for another time. */
        public boolean limited;
        /** What stopped the download, or null. */
        public String error;
        /** The error is that the provider could not be reached. */
        public boolean connectionFailed;
    }

    /** A rate this recent may only not be published yet: weekends and holidays take the next one. */
    private static final int PUBLISHING_DAYS = 7;

    private static final ReentrantLock RUNNING = new ReentrantLock();

    private final DatabaseAdapter db;
    private final HistoricalRateProvider provider;
    private final LocalDate today;

    public MissingRates(DatabaseAdapter db, HistoricalRateProvider provider, LocalDate today) {
        this.db = db;
        this.provider = provider;
        this.today = today;
    }

    /** The currencies without a rate on each date, newest date first. */
    NavigableMap<LocalDate, Set<Long>> find(Currency home) {
        NavigableMap<LocalDate, Set<Long>> missing = new TreeMap<>(Collections.reverseOrder());
        Map<Long, Set<LocalDate>> saved = savedDates(home);
        // transfers and split parents are not counted; an amount entered in the home currency needs no rate.
        // Accounts left out of totals are here because budgets count them (Budget.createWhere)
        try (Cursor c = db.db().query(V_BLOTTER_FOR_ACCOUNT_WITH_SPLITS, new String[]{"datetime", "from_account_currency_id"},
                "category_id != -1 and is_transfer = 0"
                        // ids in the text: an argument is bound as text, which ifnull() never finds equal to a number
                        + " and from_account_currency_id != " + home.id + " and ifnull(original_currency_id, 0) != " + home.id,
                null, null, null, null)) {
            while (c.moveToNext()) {
                LocalDate date = DateUtils.toLocalDate(c.getLong(0));
                long currencyId = c.getLong(1);
                if (date.isBefore(today) && !saved.getOrDefault(currencyId, Set.of()).contains(date)) {
                    missing.computeIfAbsent(date, d -> new TreeSet<>()).add(currencyId);
                }
            }
        }
        return missing;
    }

    private Map<Long, Set<LocalDate>> savedDates(Currency home) {
        Map<Long, Set<LocalDate>> saved = new HashMap<>();
        try (Cursor c = db.db().query(EXCHANGE_RATES_TABLE, new String[]{"from_currency_id", "rate_date"},
                "to_currency_id = ?", new String[]{String.valueOf(home.id)}, null, null, null)) {
            while (c.moveToNext()) {
                saved.computeIfAbsent(c.getLong(0), id -> new HashSet<>()).add(ExchangeRate.savedDay(c.getLong(1)));
            }
        }
        return saved;
    }

    /**
     * Downloads the missing rates, newest first, saving after each request. One download runs at a
     * time, also when an earlier one goes on after its screen closed: the next one then finds only
     * what is left, and they do not plan to spend the same request quota.
     */
    public Result download(BooleanSupplier cancelled, Progress progress) throws InterruptedException {
        Result result = new Result();
        Currency home = db.getHomeCurrency();
        if (home == Currency.EMPTY) {
            return result;
        }
        RUNNING.lockInterruptibly();
        try {
            Map<LocalDate, Set<Long>> missing = find(home);
            if (missing.isEmpty() || cancelled.getAsBoolean()) {
                return result;
            }
            try {
                download(home, missing, result, cancelled, progress);
            } catch (RequestLimitException e) {
                result.limited = true;
            } catch (Exception e) {
                result.error = e.getMessage() != null ? e.getMessage() : e.toString();
                result.connectionFailed = e instanceof ConnectionException;
            }
            return result;
        } finally {
            RUNNING.unlock();
        }
    }

    private void download(Currency home, Map<LocalDate, Set<Long>> missing, Result result,
                          BooleanSupplier cancelled, Progress progress) throws Exception {
        List<List<LocalDate>> requests = provider.planRequests(new ArrayList<>(missing.keySet()));
        int total = requests.stream().mapToInt(List::size).sum();
        int done = 0;
        for (List<LocalDate> dates : requests) {
            if (cancelled.getAsBoolean()) return;
            int before = done;
            progress.onProgress(before, total, false);
            provider.setOnWaiting(waiting -> progress.onProgress(before, total, waiting));
            Set<Long> wanted = new TreeSet<>();
            for (LocalDate date : dates) wanted.addAll(missing.get(date));
            Collection<Currency> currencies = currencies(wanted);
            List<ExchangeRate> rates = provider.getRates(currencies, home, dates);
            // the screen has moved on: leave this request's rates for the next refresh
            if (cancelled.getAsBoolean()) return;
            countUnavailable(currencies, dates, missing, rates, result);
            rates.removeIf(r -> !r.isOk() || !missing.get(DateUtils.toLocalDate(r.date)).contains(r.fromCurrencyId));
            result.added += db.addMissingRates(rates);
            done += dates.size();
        }
    }

    private void countUnavailable(Collection<Currency> currencies, List<LocalDate> dates, Map<LocalDate, Set<Long>> missing,
                                  List<ExchangeRate> rates, Result result) {
        // what the provider has, or was not asked for
        Map<Long, Set<LocalDate>> answered = new HashMap<>();
        for (ExchangeRate rate : rates) {
            answered.computeIfAbsent(rate.fromCurrencyId, id -> new HashSet<>()).add(DateUtils.toLocalDate(rate.date));
        }
        LocalDate published = today.minusDays(PUBLISHING_DAYS);
        for (Currency currency : currencies) {
            for (LocalDate date : dates) {
                if (date.isBefore(published) && missing.get(date).contains(currency.id)
                        && !answered.getOrDefault(currency.id, Set.of()).contains(date)) {
                    result.unavailable++;
                    result.unavailableCurrencies.add(currency.name);
                }
            }
        }
    }

    private Collection<Currency> currencies(Set<Long> ids) {
        List<Currency> currencies = new ArrayList<>();
        for (Currency currency : db.getAllCurrenciesList()) {
            if (ids.contains(currency.id)) currencies.add(currency);
        }
        return currencies;
    }

}
