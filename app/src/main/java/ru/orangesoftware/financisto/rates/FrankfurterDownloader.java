package ru.orangesoftware.financisto.rates;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.http.HttpClientWrapper;
import ru.orangesoftware.financisto.model.Currency;

/**
 * Daily rates blended from central banks (https://frankfurter.dev): no key and no
 * request quota, only a limit on requests a minute.
 */
public class FrankfurterDownloader implements ExchangeRateProvider, HistoricalRateProvider {

    private static final String RATES = "https://api.frankfurter.dev/v2/rates?";
    /** Every pair of the latest rates is worked out through this currency. */
    private static final String PIVOT = "USD";
    private static final Pattern CODE = Pattern.compile("[A-Z0-9]{3,5}");
    private static final String UNKNOWN_CURRENCY = "invalid currency: ";
    /** A day without a rate takes the one before it, up to this many days back. */
    private static final int MAX_GAP_DAYS = 7;
    /** Older ranges are limited to 10 requests a minute: enough waits for the next minute to come. */
    private static final int RATE_LIMITED = 429;
    private static final int MAX_WAITS = 5;

    private final HttpClientWrapper client;
    private final long now;
    /** The codes the service refused. */
    private final Set<String> unknown = new HashSet<>();
    long waitMillis = 15_000;
    private Consumer<Boolean> onWaiting = waiting -> { };

    public FrankfurterDownloader(HttpClientWrapper client, long now) {
        this.client = client;
        this.now = now;
    }

    @Override
    public ExchangeRate getRate(Currency fromCurrency, Currency toCurrency) {
        return getRates(List.of(fromCurrency, toCurrency)).get(0);
    }

    @Override
    public ExchangeRate getRate(Currency fromCurrency, Currency toCurrency, long atTime) {
        throw new UnsupportedOperationException("Not yet implemented");
    }

    @Override
    public List<ExchangeRate> getRates(List<Currency> currencies) {
        Map<String, Double> latest = new HashMap<>();
        Exception error = null;
        try {
            JSONArray rows = download("", PIVOT, codes(currencies));
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                latest.put(row.getString("quote"), row.getDouble("rate"));
            }
            latest.put(PIVOT, 1.0);
        } catch (Exception e) {
            error = e;
        }
        List<ExchangeRate> rates = new ArrayList<>();
        for (int i = 0; i < currencies.size(); i++) {
            for (int j = i + 1; j < currencies.size(); j++) {
                rates.add(crossRate(currencies.get(i), currencies.get(j), latest, error));
            }
        }
        return rates;
    }

    private ExchangeRate crossRate(Currency from, Currency to, Map<String, Double> latest, Exception error) {
        ExchangeRate r = new ExchangeRate();
        r.fromCurrencyId = from.id;
        r.toCurrencyId = to.id;
        r.date = now;
        Double pivotFrom = latest.get(code(from));
        Double pivotTo = latest.get(code(to));
        if (error != null) {
            r.setError(error);
        } else if (pivotFrom == null || pivotTo == null) {
            r.error = "No rate for " + (pivotFrom == null ? from : to).name;
        } else {
            r.rate = pivotTo / pivotFrom;
        }
        return r;
    }

    @Override
    public void setOnWaiting(Consumer<Boolean> onWaiting) {
        this.onWaiting = onWaiting;
    }

    /** One request for each calendar year: longer ranges can take minutes. */
    @Override
    public List<List<LocalDate>> planRequests(List<LocalDate> dates) {
        Map<Integer, List<LocalDate>> years = new TreeMap<>(Collections.reverseOrder());
        for (LocalDate date : dates) {
            years.computeIfAbsent(date.getYear(), y -> new ArrayList<>()).add(date);
        }
        return new ArrayList<>(years.values());
    }

    @Override
    public List<ExchangeRate> getRates(Collection<Currency> currencies, Currency home, List<LocalDate> dates) throws Exception {
        LocalDate from = Collections.min(dates).minusDays(MAX_GAP_DAYS);
        LocalDate to = Collections.max(dates).plusDays(MAX_GAP_DAYS);
        JSONArray rows = download("from=" + from + "&to=" + to + "&", code(home), codes(currencies));
        Map<String, NavigableMap<LocalDate, Double>> byCode = new HashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            byCode.computeIfAbsent(row.getString("quote"), c -> new TreeMap<>())
                    .put(LocalDate.parse(row.getString("date")), row.getDouble("rate"));
        }
        List<ExchangeRate> rates = new ArrayList<>();
        for (Currency currency : currencies) {
            NavigableMap<LocalDate, Double> days = byCode.get(code(currency));
            if (days == null) continue;
            for (LocalDate date : dates) {
                // a day after the last one is not published yet, rather than a gap
                Map.Entry<LocalDate, Double> day = date.isAfter(days.lastKey()) ? null : days.floorEntry(date);
                if (day == null || day.getKey().isBefore(date.minusDays(MAX_GAP_DAYS)) || day.getValue() <= 0) continue;
                ExchangeRate r = new ExchangeRate();
                r.fromCurrencyId = currency.id;
                r.toCurrencyId = home.id;
                r.date = DateUtils.startOfDay(date);
                r.rate = 1.0 / day.getValue();
                rates.add(r);
            }
        }
        return rates;
    }

    /** The service refuses a request that names a currency it does not know, so asks again without it. */
    private JSONArray download(String range, String base, Set<String> quotes) throws Exception {
        if (!CODE.matcher(base).matches()) {
            throw new IOException("unknown currency " + base);
        }
        Set<String> left = new TreeSet<>(quotes);
        left.remove(base);
        left.removeAll(unknown);
        int waits = 0;
        while (!left.isEmpty()) {
            String answer = client.getAsString(RATES + range + "base=" + base + "&quotes=" + String.join(",", left));
            if (answer.startsWith("[")) {
                return new JSONArray(answer);
            }
            JSONObject error = parseError(answer);
            if (error.optInt("status") == RATE_LIMITED && waits < MAX_WAITS) {
                waits++;
                onWaiting.accept(true);
                Thread.sleep(waitMillis);
                onWaiting.accept(false);
                continue;
            }
            String message = error.optString("message", "unexpected answer from frankfurter.dev");
            String code = message.startsWith(UNKNOWN_CURRENCY) ? message.substring(UNKNOWN_CURRENCY.length()).trim() : "";
            if (!left.remove(code)) {
                throw new IOException(message);
            }
            unknown.add(code);
        }
        return new JSONArray();
    }

    private static JSONObject parseError(String answer) {
        try {
            return new JSONObject(answer);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static Set<String> codes(Collection<Currency> currencies) {
        Set<String> codes = new TreeSet<>();
        for (Currency currency : currencies) {
            String code = code(currency);
            if (CODE.matcher(code).matches()) codes.add(code);
        }
        return codes;
    }

    private static String code(Currency currency) {
        return currency.name.trim().toUpperCase(Locale.ROOT);
    }

}
