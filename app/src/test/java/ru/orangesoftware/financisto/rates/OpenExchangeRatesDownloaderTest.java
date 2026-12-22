package ru.orangesoftware.financisto.rates;

import org.junit.Test;

import java.time.LocalDate;
import java.util.List;

import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.utils.FileUtils;

import static org.junit.Assert.*;

public class OpenExchangeRatesDownloaderTest extends AbstractRatesDownloaderTest {

    OpenExchangeRatesDownloader openRates = new OpenExchangeRatesDownloader(client, "MY_APP_ID");

    @Override
    ExchangeRateProvider service() {
        return openRates;
    }

    @Test
    public void should_download_single_rate_usd_to_cur() {
        //given
        givenResponseFromWebService("https://openexchangerates.org/api/latest.json?app_id=MY_APP_ID",
                "open_exchange_normal_response.json");
        //when
        ExchangeRate downloadedExchangeRate = downloadRate("USD", "SGD");
        //then
        assertTrue(downloadedExchangeRate.isOk());
        assertEquals(1.236699, downloadedExchangeRate.rate, 0.00001);
        assertEquals(1361034009000L, downloadedExchangeRate.date);
    }

    @Test
    public void should_download_single_rate_cur_to_cur() {
        //given
        givenResponseFromWebService(anyUrl(), "open_exchange_normal_response.json");
        //then
        assertEquals(1.0 / 1.236699, downloadRate("SGD", "USD").rate, 0.00001);
        assertEquals(0.00010655, downloadRate("BYR", "CHF").rate, 0.00001);
    }

    @Test
    public void should_download_multiple_rates() {
        //given
        givenResponseFromWebService(anyUrl(), "open_exchange_normal_response.json");
        //when
        List<ExchangeRate> rates = openRates.getRates(currencies("USD", "SGD", "RUB"));
        //then
        assertEquals(3, rates.size());
        assertRate(rates.get(0), "USD", "SGD", 1.236699, 1361034009000L);
        assertRate(rates.get(1), "USD", "RUB", 30.117065, 1361034009000L);
        assertRate(rates.get(2), "SGD", "RUB", 24.352785, 1361034009000L);
    }

    @Test
    public void should_skip_unknown_currency() {
        //given
        givenResponseFromWebService(anyUrl(), "open_exchange_normal_response.json");
        //when
        ExchangeRate rate = downloadRate("USD", "AAA");
        //then
        assertFalse(rate.isOk());
        assertRate(rate, "USD", "AAA");
    }

    @Test
    public void should_handle_error_from_webservice_properly() {
        //given
        givenResponseFromWebService(anyUrl(), "open_exchange_error_response.json");
        //when
        ExchangeRate downloadedRate = downloadRate("USD", "SGD");
        //then
        assertFalse(downloadedRate.isOk());
        assertRate(downloadedRate, "USD", "SGD");
        assertEquals("OpenExchangeRates did not accept the App ID. Check it in Preferences.", downloadedRate.getErrorMessage());
    }

    @Test
    public void should_handle_runtime_error_properly() {
        //given
        givenExceptionWhileRequestingWebService();
        //when
        ExchangeRate downloadedRate = downloadRate("USD", "SGD");
        //then
        assertFalse(downloadedRate.isOk());
        assertEquals("Unable to get exchange rates: Timeout", downloadedRate.getErrorMessage());
    }

    private void givenRequestsLeft(int remaining, int quota) {
        client.givenResponse("https://openexchangerates.org/api/usage.json?app_id=MY_APP_ID",
                "{\"status\":200,\"data\":{\"usage\":{\"requests_quota\":" + quota + ",\"requests_remaining\":" + remaining + "}}}");
    }

    private static final LocalDate DATE = LocalDate.of(2018, 10, 15);

    @Test
    public void should_send_requests_until_the_quota_is_spent() throws Exception {
        givenResponseFromWebServiceText(anyUrl(), "{\"rates\":{\"USD\":1,\"JPY\":112,\"THB\":32}}");
        List<LocalDate> dates = List.of(DATE, DATE.minusDays(1), DATE.minusDays(2));
        givenRequestsLeft(32, 1000);
        assertEquals(3, openRates.planRequests(dates).size());
        for (int i = 0; i < 2; i++) assertEquals(1, openRates.getRates(currencies("THB"), currency("JPY"), List.of(DATE)).size());
        assertThrows(RequestLimitException.class, () -> openRates.getRates(currencies("THB"), currency("JPY"), List.of(DATE)));
        givenRequestsLeft(5, 1000);
        openRates.planRequests(dates);
        assertThrows(RequestLimitException.class, () -> openRates.getRates(currencies("THB"), currency("JPY"), List.of(DATE)));
        givenRequestsLeft(-1, -1);
        openRates.planRequests(dates);
        assertEquals(1, openRates.getRates(currencies("THB"), currency("JPY"), List.of(DATE)).size());
    }

    @Test
    public void should_not_spend_the_quota_on_dates_it_skips() throws Exception {
        givenResponseFromWebServiceText(anyUrl(), "{\"rates\":{\"USD\":1,\"JPY\":112,\"THB\":32}}");
        givenRequestsLeft(37, 1000);
        openRates.planRequests(List.of(DATE));
        // 5 of the 7 requests, then none
        for (int i = 0; i < 15; i++) openRates.getRates(currencies("AAA"), currency("JPY"), List.of(DATE.minusDays(i)));
        assertEquals(1, openRates.getRates(currencies("THB"), currency("JPY"), List.of(DATE.minusDays(15))).size());
    }

    @Test
    public void should_find_the_older_rates_of_a_currency_that_ended() throws Exception {
        givenResponseFromWebServiceText(anyUrl(), "{\"rates\":{\"USD\":1,\"JPY\":112}}");
        for (int i = 20; i < 100; i++) {
            givenResponseFromWebServiceText("https://openexchangerates.org/api/historical/" + DATE.minusDays(i) + ".json?app_id=MY_APP_ID",
                    "{\"rates\":{\"USD\":1,\"JPY\":112,\"HRK\":7}}");
        }
        int ok = 0;
        for (int i = 0; i < 100; i++) {
            for (ExchangeRate r : openRates.getRates(currencies("HRK"), currency("JPY"), List.of(DATE.minusDays(i)))) {
                if (r.isOk()) ok++;
            }
        }
        // asked on the days 0-4 and 15, then from day 36 on
        assertEquals(64, ok);
        assertEquals(70, client.requests.size());
    }

    @Test
    public void should_download_past_rates_under_the_date_asked_for() throws Exception {
        client.givenResponse("https://openexchangerates.org/api/historical/2018-10-15.json?app_id=MY_APP_ID",
                "{\"timestamp\":1539647999,\"base\":\"USD\",\"rates\":{\"USD\":1,\"JPY\":112,\"THB\":32}}");
        LocalDate date = LocalDate.of(2018, 10, 15);
        List<ExchangeRate> rates = openRates.getRates(currencies("THB", "USD", "AAA"), currency("JPY"), List.of(date));
        assertEquals(2, rates.size());
        assertRate(rates.get(0), "THB", "JPY", 3.5, DateUtils.startOfDay(date));
        assertRate(rates.get(1), "USD", "JPY", 112, DateUtils.startOfDay(date));
    }

    @Test
    public void should_stop_spending_requests_on_a_currency_it_lacks() throws Exception {
        client.givenResponse(anyUrl(), "{\"rates\":{\"USD\":1,\"JPY\":112,\"THB\":32}}");
        LocalDate date = LocalDate.of(2018, 10, 15);
        for (int i = 0; i < 8; i++) {
            List<ExchangeRate> rates = openRates.getRates(currencies("AAA"), currency("JPY"), List.of(date.minusDays(i)));
            // left out while asked for, then marked as skipped
            assertEquals(i < 5 ? 0 : 1, rates.size());
            for (ExchangeRate rate : rates) assertFalse(rate.isOk());
        }
        assertEquals(5, client.requests.size());
        assertEquals(1, openRates.getRates(currencies("AAA", "THB"), currency("JPY"), List.of(date)).stream().filter(ExchangeRate::isOk).count());
        Exception e = assertThrows(Exception.class, () -> openRates.getRates(currencies("THB"), currency("BBB"), List.of(date)));
        assertEquals("No rate for BBB", e.getMessage());
    }

    @Test
    public void should_fail_on_an_error_for_past_rates() {
        givenResponseFromWebService(anyUrl(), "open_exchange_error_response.json");
        Exception e = assertThrows(Exception.class, () -> openRates.planRequests(List.of(LocalDate.of(2018, 10, 15))));
        assertEquals("OpenExchangeRates did not accept the App ID. Check it in Preferences.", e.getMessage());
    }

    @Test
    public void should_ask_for_the_app_id() {
        OpenExchangeRatesDownloader noId = new OpenExchangeRatesDownloader(client, "");
        String message = "Set your OpenExchangeRates App ID in Preferences.";
        assertEquals(message, noId.getRate(currency("USD"), currency("THB")).getErrorMessage());
        assertEquals(message, assertThrows(Exception.class, () -> noId.planRequests(List.of(DATE))).getMessage());
        assertEquals(0, client.requests.size());
    }

    private void givenResponseFromWebServiceText(String url, String response) {
        client.givenResponse(url, response);
    }

    @Override
    void givenResponseFromWebService(String url, String fileName) {
        super.givenResponseFromWebService(url, FileUtils.testFileAsString(fileName));
    }

}
