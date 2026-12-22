package ru.orangesoftware.financisto.rates;

import org.junit.After;
import org.junit.Test;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.function.Consumer;

import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.http.ConnectionException;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.RateBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;
import ru.orangesoftware.financisto.test.TransferBuilder;

import static org.junit.Assert.*;

public class MissingRatesTest extends AbstractDbTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);

    private final TimeZone zone = TimeZone.getDefault();
    private Currency jpy, thb, usd;
    private Account jpyAccount, thbAccount, usdAccount;

    /** Answers 2.0 for every rate, one request a date. */
    private static class FakeProvider implements HistoricalRateProvider {
        final List<String> requests = new ArrayList<>();
        int limit = Integer.MAX_VALUE;
        LocalDate lacksOn;
        LocalDate failsOn;
        LocalDate skipsOn;

        @Override
        public List<List<LocalDate>> planRequests(List<LocalDate> dates) {
            List<List<LocalDate>> plan = new ArrayList<>();
            for (LocalDate d : dates) plan.add(List.of(d));
            return plan;
        }

        @Override
        public List<ExchangeRate> getRates(Collection<Currency> currencies, Currency home, List<LocalDate> dates) throws Exception {
            if (requests.size() >= limit) throw new RequestLimitException();
            StringBuilder request = new StringBuilder(dates.get(0).toString());
            List<ExchangeRate> rates = new ArrayList<>();
            if (dates.get(0).equals(failsOn)) throw new Exception("offline");
            for (Currency c : currencies) {
                request.append(' ').append(c.name);
                if (dates.get(0).equals(lacksOn)) continue;
                ExchangeRate r = new ExchangeRate();
                if (dates.get(0).equals(skipsOn)) r.error = "Skipped";
                r.fromCurrencyId = c.id;
                r.toCurrencyId = home.id;
                r.date = DateUtils.startOfDay(dates.get(0));
                r.rate = 2;
                rates.add(r);
            }
            requests.add(request.toString());
            return rates;
        }
    }

    private final FakeProvider provider = new FakeProvider();

    @Override
    public void setUp() throws Exception {
        super.setUp();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));
        jpy = CurrencyBuilder.withDb(db).name("JPY").title("Yen").symbol("¥").makeDefault().create();
        thb = CurrencyBuilder.withDb(db).name("THB").title("Baht").symbol("฿").create();
        usd = CurrencyBuilder.withDb(db).name("USD").title("Dollar").symbol("$").create();
        jpyAccount = AccountBuilder.withDb(db).title("J").currency(jpy).create();
        thbAccount = AccountBuilder.withDb(db).title("T").currency(thb).create();
        usdAccount = AccountBuilder.withDb(db).title("U").currency(usd).create();
    }

    @After
    @Override
    public void tearDown() {
        TimeZone.setDefault(zone);
        super.tearDown();
    }

    private static DateTime day(int day) {
        return DateTime.date(2026, 12, day).at(13, 0, 0, 0);
    }

    private void spend(Account account, int day) {
        TransactionBuilder.withDb(db).account(account).amount(-100).dateTime(day(day)).create();
    }

    private MissingRates missingRates() {
        return new MissingRates(db, provider, TODAY);
    }

    private MissingRates.Result download() throws InterruptedException {
        return missingRates().download(() -> false, (done, total, waiting) -> { });
    }

    @Test
    public void should_find_only_the_dates_reports_convert() {
        spend(thbAccount, 3);
        spend(thbAccount, 3);
        spend(usdAccount, 3);
        spend(usdAccount, 5);
        spend(jpyAccount, 6);
        TransactionBuilder.withDb(db).account(thbAccount).amount(-100).originalAmount(jpy, -400).dateTime(day(7)).create();
        TransactionBuilder.withDb(db).account(thbAccount).amount(-100).originalAmount(usd, -3).dateTime(day(8)).create();
        TransferBuilder.withDb(db).fromAccount(thbAccount).fromAmount(-100).toAccount(jpyAccount).toAmount(400).dateTime(day(9)).create();
        spend(thbAccount, 22);
        spend(thbAccount, 25);
        Map<LocalDate, Set<Long>> missing = missingRates().find(jpy);
        assertEquals(List.of(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 3)),
                new ArrayList<>(missing.keySet()));
        assertEquals(Set.of(thb.id, usd.id), missing.get(LocalDate.of(2026, 12, 3)));
        assertEquals(Set.of(usd.id), missing.get(LocalDate.of(2026, 12, 5)));
    }

    @Test
    public void should_include_accounts_left_out_of_totals_as_budgets_do() {
        thbAccount.isIncludeIntoTotals = false;
        db.saveAccount(thbAccount);
        spend(thbAccount, 3);
        assertEquals(1, missingRates().find(jpy).size());
    }

    @Test
    public void should_download_missing_rates_and_keep_saved_ones() throws Exception {
        spend(thbAccount, 3);
        spend(thbAccount, 4);
        RateBuilder.withDb(db).from(thb).to(jpy).at(day(3)).rate(4.5).create();
        MissingRates.Result result = download();
        assertEquals(List.of("2026-12-04 THB"), provider.requests);
        assertEquals(1, result.added);
        assertEquals(0, result.unavailable);
        assertNull(result.error);
        assertEquals(4.5, db.findRate(thb, jpy, day(3).asLong()).rate, 0.0001);
        assertEquals(2, db.findRate(thb, jpy, day(4).asLong()).rate, 0.0001);
        assertEquals(0.5, db.findRate(jpy, thb, day(4).asLong()).rate, 0.0001);
        // nothing is left for another time
        assertEquals(0, download().added);
        assertEquals(1, provider.requests.size());
    }

    @Test
    public void should_not_miss_saved_rates_after_a_change_of_time_zone() throws Exception {
        spend(thbAccount, 3);
        spend(thbAccount, 9);
        download();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Bangkok"));
        assertTrue(missingRates().find(jpy).isEmpty());
        spend(thbAccount, 12);
        download();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));
        assertTrue(missingRates().find(jpy).isEmpty());
    }

    @Test
    public void should_save_what_came_before_an_error() throws Exception {
        spend(thbAccount, 3);
        spend(thbAccount, 4);
        spend(thbAccount, 5);
        provider.failsOn = LocalDate.of(2026, 12, 4);
        MissingRates.Result result = download();
        assertEquals("offline", result.error);
        assertFalse(result.connectionFailed);
        assertEquals(1, result.added);
        assertEquals(0, result.unavailable);
        assertNotNull(db.findRate(thb, jpy, day(5).asLong()));
    }

    @Test
    public void should_leave_the_oldest_dates_when_requests_are_limited() throws Exception {
        spend(thbAccount, 3);
        spend(thbAccount, 4);
        provider.limit = 1;
        MissingRates.Result result = download();
        assertEquals(List.of("2026-12-04 THB"), provider.requests);
        assertTrue(result.limited);
        assertEquals(0, result.unavailable);
    }

    @Test
    public void should_ask_for_older_rates_when_the_newest_is_not_published_yet() throws Exception {
        spend(thbAccount, 21);
        spend(thbAccount, 3);
        provider.lacksOn = LocalDate.of(2026, 12, 21);
        MissingRates.Result result = download();
        assertEquals(List.of("2026-12-21 THB", "2026-12-03 THB"), provider.requests);
        assertEquals(1, result.added);
        // too recent to tell the user that there is none
        assertEquals(0, result.unavailable);
        assertFalse(result.limited);
    }

    @Test
    public void should_report_older_rates_the_provider_lacks() throws Exception {
        spend(thbAccount, 14);
        spend(usdAccount, 14);
        spend(thbAccount, 3);
        provider.lacksOn = LocalDate.of(2026, 12, 14);
        MissingRates.Result result = download();
        assertEquals(1, result.added);
        assertEquals(2, result.unavailable);
        assertEquals(Set.of("THB", "USD"), result.unavailableCurrencies);
        assertNull(result.error);
    }

    @Test
    public void should_not_report_or_save_rates_it_did_not_ask_for() throws Exception {
        spend(thbAccount, 3);
        provider.skipsOn = LocalDate.of(2026, 12, 3);
        MissingRates.Result result = download();
        assertEquals(0, result.added);
        assertEquals(0, result.unavailable);
        assertNull(db.findRate(thb, jpy, day(3).asLong()));
    }

    @Test
    public void should_edit_and_delete_saved_rates_after_a_change_of_time_zone() {
        for (String[] zones : new String[][]{{"Asia/Tokyo", "Asia/Bangkok"}, {"Asia/Bangkok", "Asia/Tokyo"}}) {
            TimeZone.setDefault(TimeZone.getTimeZone(zones[0]));
            for (int day = 2; day <= 4; day++) RateBuilder.withDb(db).from(thb).to(jpy).at(day(day)).rate(day).create();
            TimeZone.setDefault(TimeZone.getTimeZone(zones[1]));
            // the list shows the day it was saved for
            ExchangeRate shown = db.findRates(thb, jpy).get(1);
            assertEquals(LocalDate.of(2026, 12, 3), DateUtils.toLocalDate(shown.date));
            assertEquals(3, db.findRate(thb, jpy, shown.date).rate, 0.0001);
            // a correction replaces it
            RateBuilder.withDb(db).from(thb).to(jpy).at(day(3)).rate(9).create();
            assertEquals(3, db.findRates(thb, jpy).size());
            assertEquals(9, rateAt(3, 1), 0.0001);
            assertEquals(9, rateAt(3, 23), 0.0001);
            assertEquals(1 / 9.0, db.findRate(jpy, thb, day(3).asLong()).rate, 0.0001);
            db.deleteRate(db.findRates(thb, jpy).get(1));
            assertEquals(2, db.findRates(thb, jpy).size());
            assertEquals(2, db.findRates(jpy, thb).size());
            assertNull(db.findRate(thb, jpy, day(3).asLong()));
            for (ExchangeRate rate : db.findRates(thb, jpy)) db.deleteRate(rate);
            assertTrue(db.findRates(thb, jpy).isEmpty());
        }
    }

    @Test
    public void should_tell_a_failed_connection_and_a_wait() throws Exception {
        spend(thbAccount, 3);
        List<String> progress = new ArrayList<>();
        HistoricalRateProvider offline = new HistoricalRateProvider() {
            Consumer<Boolean> onWaiting;

            @Override
            public List<List<LocalDate>> planRequests(List<LocalDate> dates) {
                return List.of(dates);
            }

            @Override
            public List<ExchangeRate> getRates(Collection<Currency> currencies, Currency home, List<LocalDate> dates) throws Exception {
                onWaiting.accept(true);
                onWaiting.accept(false);
                throw new ConnectionException(new IOException("no route"));
            }

            @Override
            public void setOnWaiting(Consumer<Boolean> onWaiting) {
                this.onWaiting = onWaiting;
            }
        };
        MissingRates.Result result = new MissingRates(db, offline, TODAY).download(() -> false,
                (done, total, waiting) -> progress.add(done + "/" + total + " " + waiting));
        assertTrue(result.connectionFailed);
        assertEquals(0, result.unavailable);
        assertEquals(List.of("0/1 false", "0/1 true", "0/1 false"), progress);
    }

    @Test
    public void should_count_split_parts_but_not_the_split() {
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A1");
        TransactionBuilder.withDb(db).account(thbAccount).amount(-100).dateTime(day(3))
                .withSplit(category, -60).withSplit(category, -40).create();
        assertEquals(Set.of(LocalDate.of(2026, 12, 3)), missingRates().find(jpy).keySet());
        // each part entered in the home currency: the split itself does not ask for a rate
        db.db().execSQL("update transactions set original_currency_id=" + jpy.id + " where parent_id>0");
        assertTrue(missingRates().find(jpy).isEmpty());
    }

    @Test
    public void should_not_replace_a_saved_rate() {
        RateBuilder.withDb(db).from(thb).to(jpy).at(day(3)).rate(4.5).create();
        ExchangeRate other = RateBuilder.inMemory().from(thb).to(jpy).at(day(3)).rate(9).create();
        assertEquals(0, db.addMissingRates(List.of(other)));
        assertEquals(4.5, db.findRate(thb, jpy, day(3).asLong()).rate, 0.0001);
        assertEquals(1 / 4.5, db.findRate(jpy, thb, day(3).asLong()).rate, 0.0001);
    }

    @Test
    public void should_convert_early_morning_transactions_after_a_change_of_time_zone() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Bangkok"));
        RateBuilder.withDb(db).from(thb).to(jpy).at(day(3)).rate(3).create();
        RateBuilder.withDb(db).from(thb).to(jpy).at(day(4)).rate(4).create();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));
        assertEquals(4, rateAt(4, 1), 0.0001);
        assertEquals(3, rateAt(3, 23), 0.0001);
        RateBuilder.withDb(db).from(thb).to(jpy).at(day(5)).rate(5).create();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Bangkok"));
        assertEquals(4, rateAt(4, 23), 0.0001);
        assertEquals(5, rateAt(5, 1), 0.0001);
    }

    private double rateAt(int day, int hour) {
        return db.getHistoryRates().getRate(thb, jpy, DateTime.date(2026, 12, day).at(hour, 0, 0, 0).asLong()).rate;
    }

    @Test
    public void should_stop_when_cancelled() throws Exception {
        spend(thbAccount, 3);
        spend(thbAccount, 4);
        spend(thbAccount, 5);
        int[] checks = {0};
        // before the plan, before and after the first request, then cancelled during the second one
        MissingRates.Result result = missingRates().download(() -> ++checks[0] > 4, (done, total, waiting) -> { });
        assertEquals(2, provider.requests.size());
        assertEquals(1, result.added);
        assertNotNull(db.findRate(thb, jpy, day(5).asLong()));
        assertNull(db.findRate(thb, jpy, day(4).asLong()));
    }

}
