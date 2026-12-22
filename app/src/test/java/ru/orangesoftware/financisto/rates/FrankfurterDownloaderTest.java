package ru.orangesoftware.financisto.rates;

import org.junit.Test;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.http.ConnectionException;

import static org.junit.Assert.*;

public class FrankfurterDownloaderTest extends AbstractRatesDownloaderTest {

    private static final long NOW = 1361034009000L;
    private static final String API = "https://api.frankfurter.dev/v2/rates?";

    private final FrankfurterDownloader frankfurter = new FrankfurterDownloader(client, NOW);

    @Override
    ExchangeRateProvider service() {
        return frankfurter;
    }

    private static String row(String date, String base, String quote, double rate) {
        return "{\"date\":\"" + date + "\",\"base\":\"" + base + "\",\"quote\":\"" + quote + "\",\"rate\":" + rate + "}";
    }

    private static String rows(String... rows) {
        return "[" + String.join(",", rows) + "]";
    }

    @Test
    public void should_download_every_pair_of_latest_rates_in_one_request() {
        givenResponseFromWebService(API + "base=USD&quotes=JPY,THB",
                rows(row("2026-12-22", "USD", "JPY", 160), row("2026-12-22", "USD", "THB", 32)));
        List<ExchangeRate> rates = frankfurter.getRates(currencies("USD", "THB", "JPY"));
        assertEquals(3, rates.size());
        assertRate(rates.get(0), "USD", "THB", 32, NOW);
        assertRate(rates.get(1), "USD", "JPY", 160, NOW);
        assertRate(rates.get(2), "THB", "JPY", 5, NOW);
        assertEquals(1, client.requests.size());
    }

    @Test
    public void should_ask_again_without_an_unknown_currency() {
        givenResponseFromWebService(API + "base=USD&quotes=AAA,THB", "{\"status\":422,\"message\":\"invalid currency: AAA\"}");
        givenResponseFromWebService(API + "base=USD&quotes=THB", rows(row("2026-12-22", "USD", "THB", 32)));
        List<ExchangeRate> rates = frankfurter.getRates(currencies("USD", "THB", "AAA", "My points"));
        assertRate(rates.get(0), "USD", "THB", 32, NOW);
        assertEquals("No rate for AAA", rates.get(1).getErrorMessage());
        assertEquals("No rate for My points", rates.get(2).getErrorMessage());
        assertEquals("No rate for AAA", rates.get(3).getErrorMessage());
    }

    @Test
    public void should_ask_for_an_unknown_currency_only_once() throws Exception {
        givenResponseFromWebService(anyUrl(), "{\"status\":422,\"message\":\"invalid currency: AAA\"}");
        for (int year = 2020; year > 2015; year--) {
            assertEquals(0, frankfurter.getRates(currencies("AAA"), currency("JPY"), List.of(LocalDate.of(year, 5, 5))).size());
        }
        assertEquals(1, client.requests.size());
    }

    @Test
    public void should_report_errors() {
        givenResponseFromWebService(anyUrl(), "<html>Bad gateway</html>");
        assertEquals("Unable to get exchange rates: unexpected answer from frankfurter.dev",
                downloadRate("USD", "THB").getErrorMessage());
        assertFalse(downloadRate("USD", "THB").connectionFailed);
        client.error = new ConnectionException(new IOException("no route"));
        assertTrue(downloadRate("USD", "THB").connectionFailed);
        givenExceptionWhileRequestingWebService();
        assertEquals("Unable to get exchange rates: Timeout", downloadRate("USD", "THB").getErrorMessage());
    }

    @Test
    public void should_plan_one_request_a_year_newest_first() {
        LocalDate a = LocalDate.of(2026, 1, 2), b = LocalDate.of(2025, 12, 31), c = LocalDate.of(2025, 3, 1), d = LocalDate.of(2011, 5, 5);
        assertEquals(List.of(List.of(a), List.of(b, c), List.of(d)), frankfurter.planRequests(List.of(a, b, c, d)));
    }

    @Test
    public void should_download_past_rates_filling_gaps_but_not_unpublished_days() throws Exception {
        givenResponseFromWebService(API + "from=2018-10-08&to=2018-10-27&base=JPY&quotes=THB,TWD", rows(
                row("2018-10-14", "JPY", "TWD", 0.25), row("2018-10-16", "JPY", "TWD", 0.2),
                row("2018-10-15", "JPY", "THB", 0.5), row("2018-10-20", "JPY", "THB", 0.4)));
        LocalDate first = LocalDate.of(2018, 10, 15), last = LocalDate.of(2018, 10, 20);
        List<ExchangeRate> rates = frankfurter.getRates(currencies("THB", "TWD"), currency("JPY"), List.of(last, first));
        assertEquals(3, rates.size());
        assertRate(rates.get(0), "THB", "JPY", 2.5, DateUtils.startOfDay(last));
        assertRate(rates.get(1), "THB", "JPY", 2, DateUtils.startOfDay(first));
        // no TWD rate on the 15th: the 14th's; none published for the 20th yet
        assertRate(rates.get(2), "TWD", "JPY", 4, DateUtils.startOfDay(first));
    }

    @Test
    public void should_wait_and_ask_again_when_rate_limited() throws Exception {
        List<Boolean> waits = new ArrayList<>();
        frankfurter.waitMillis = 0;
        frankfurter.setOnWaiting(waits::add);
        String url = API + "from=2018-10-08&to=2018-10-22&base=JPY&quotes=THB";
        givenResponseFromWebService(url, "{\"status\":429,\"message\":\"slow down\"}");
        client.onRequest = () -> {
            if (client.requests.size() == 3) givenResponseFromWebService(url, rows(row("2018-10-15", "JPY", "THB", 0.5)));
        };
        List<LocalDate> dates = List.of(LocalDate.of(2018, 10, 15));
        assertEquals(1, frankfurter.getRates(currencies("THB"), currency("JPY"), dates).size());
        assertEquals(3, client.requests.size());
        assertEquals(List.of(true, false, true, false), waits);
    }

    @Test
    public void should_fail_on_an_error_for_past_rates() {
        frankfurter.waitMillis = 0;
        givenResponseFromWebService(anyUrl(), "{\"status\":429,\"message\":\"slow down\"}");
        Exception e = assertThrows(Exception.class, () ->
                frankfurter.getRates(currencies("THB"), currency("JPY"), List.of(LocalDate.of(2018, 10, 15))));
        assertEquals("slow down", e.getMessage());
    }

}
