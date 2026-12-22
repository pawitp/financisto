package ru.orangesoftware.financisto.rates;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.IOException;
import java.util.List;

import ru.orangesoftware.financisto.http.ConnectionException;
import ru.orangesoftware.financisto.model.Currency;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class RefreshResultTest {

    private static final String OFFLINE = "Couldn't connect. Check your internet connection and try again.";

    private final Context context = ApplicationProvider.getApplicationContext();
    private final Currency jpy = currency(1, "JPY"), thb = currency(2, "THB"), krw = currency(3, "KRW");
    private final MissingRates.Result past = new MissingRates.Result();

    private static Currency currency(long id, String name) {
        Currency c = new Currency();
        c.id = id;
        c.name = name;
        return c;
    }

    private static ExchangeRate rate(Currency from, Currency to, double rate) {
        ExchangeRate r = new ExchangeRate();
        r.fromCurrencyId = from.id;
        r.toCurrencyId = to.id;
        r.rate = rate;
        return r;
    }

    private static ExchangeRate failed(Currency from, Currency to, Exception e) {
        ExchangeRate r = rate(from, to, 0);
        r.setError(e);
        return r;
    }

    private void assertShows(String title, String message, ExchangeRate... latest) {
        RefreshResult result = new RefreshResult(List.of(jpy, thb, krw), List.of(latest), past);
        assertEquals(message, result.message(context));
        assertEquals(title, result.title(context));
    }

    @Test
    public void should_show_each_currency_in_the_home_currency() {
        jpy.isDefault = true;
        past.added = 4254;
        assertShows("Downloaded exchange rates", "Past rates added: 4,254\n\nToday's rates\n1 THB = 4.73 JPY\n1 KRW = 0.1135 JPY",
                rate(jpy, thb, 0.2113), rate(krw, jpy, 0.1135), rate(thb, krw, 41.7));
    }

    @Test
    public void should_show_every_pair_without_a_home_currency() {
        assertShows("Downloaded exchange rates", "Set a default currency to download past rates.\n\nToday's rates\n1 JPY = 0.2113 THB\n1 THB = 41.70 KRW",
                rate(jpy, thb, 0.2113), rate(thb, krw, 41.7));
    }

    @Test
    public void should_show_a_failed_connection_once() {
        jpy.isDefault = true;
        past.error = "no route";
        past.connectionFailed = true;
        ConnectionException e = new ConnectionException(new IOException("no route"));
        assertShows("Exchange rates not downloaded", OFFLINE, failed(jpy, thb, e), failed(jpy, krw, e), failed(thb, krw, e));
        assertShows("Downloaded exchange rates", "Past rates not downloaded: " + OFFLINE + "\n\nToday's rates\n1 THB = 5.00 JPY",
                rate(jpy, thb, 0.2));
    }

    @Test
    public void should_tell_what_did_not_connect() {
        jpy.isDefault = true;
        past.added = 3000;
        past.error = "no route";
        past.connectionFailed = true;
        ConnectionException e = new ConnectionException(new IOException("no route"));
        assertShows("Downloaded exchange rates", "Past rates added: 3,000\nThe rest were not downloaded: " + OFFLINE
                + "\n\nToday's rates\n1 THB = 5.00 JPY\nKRW: couldn't connect", rate(jpy, thb, 0.2), failed(jpy, krw, e), failed(thb, krw, e));
    }

    @Test
    public void should_name_an_unknown_home_currency_once() {
        jpy.isDefault = true;
        ExchangeRate a = rate(jpy, thb, 0), b = rate(jpy, krw, 0);
        a.error = b.error = "No rate for JPY";
        assertShows("Downloaded exchange rates", "THB, KRW: No rate for JPY", a, b, rate(thb, krw, 41.7));
    }

    @Test
    public void should_tell_when_requests_ran_out() {
        jpy.isDefault = true;
        past.added = 970;
        past.limited = true;
        assertShows("Downloaded exchange rates", "Past rates added: 970\nMonthly request limit for past rates reached. "
                + "Refresh again after it resets to get the rest.\n\nToday's rates\n1 THB = 5.00 JPY", rate(jpy, thb, 0.2));
    }

    @Test
    public void should_round_rates_for_a_glance() {
        assertEquals("161.70", ExchangeRate.formatShort(161.7004));
        assertEquals("1.00", ExchangeRate.formatShort(1));
        assertEquals("0.1135", ExchangeRate.formatShort(0.11346));
        assertEquals("0.00003821", ExchangeRate.formatShort(0.000038214));
        assertEquals("0.00", ExchangeRate.formatShort(0));
    }

    @Test
    public void should_show_an_error_for_both_once() {
        jpy.isDefault = true;
        past.error = "Set your App ID.";
        ExchangeRate a = rate(jpy, thb, 0), b = rate(jpy, krw, 0);
        a.error = b.error = "Set your App ID.";
        assertShows("Exchange rates not downloaded", "Set your App ID.", a, b);
    }

    @Test
    public void should_name_the_currencies_that_failed() {
        jpy.isDefault = true;
        past.unavailable = 12;
        past.unavailableCurrencies.add("KRW");
        ExchangeRate noRate = rate(jpy, krw, 0);
        noRate.error = "No rate for KRW";
        assertShows("Downloaded exchange rates", "Past rates not available: 12 (KRW)\n\nToday's rates\n1 THB = 5.00 JPY\nNo rate for KRW",
                rate(jpy, thb, 0.2), noRate, failed(thb, krw, new Exception("bad answer")));
        assertShows("Downloaded exchange rates", "Past rates not available: 12 (KRW)\n\nToday's rates\n1 THB = 5.00 JPY\n1 KRW = 0.1000 JPY\n"
                        + "THB/KRW: Unable to get exchange rates: bad answer",
                rate(jpy, thb, 0.2), rate(jpy, krw, 10), failed(thb, krw, new Exception("bad answer")));
    }

}
