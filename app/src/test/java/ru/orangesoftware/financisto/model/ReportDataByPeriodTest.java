package ru.orangesoftware.financisto.model;

import androidx.preference.PreferenceManager;

import org.junit.Test;

import java.time.YearMonth;
import java.util.Map;

import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.RateBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;
import ru.orangesoftware.financisto.test.TransferBuilder;
import ru.orangesoftware.financisto.utils.CurrencyCache;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ReportDataByPeriodTest extends AbstractDbTest {

    private static final YearMonth MARCH = YearMonth.of(2026, 3);

    private Currency usd;
    private Currency sgd;
    private Account usdAccount;
    private Account otherUsdAccount;
    private Account sgdAccount;
    private Map<String, Category> categories;

    @Override
    public void setUp() throws Exception {
        super.setUp();
        usd = CurrencyBuilder.withDb(db).name("USD").title("Dollar").symbol("$").makeDefault().create();
        sgd = CurrencyBuilder.withDb(db).name("SGD").title("Singapore Dollar").symbol("S$").create();
        usdAccount = AccountBuilder.createDefault(db, usd);
        otherUsdAccount = AccountBuilder.createDefault(db, usd);
        sgdAccount = AccountBuilder.createDefault(db, sgd);
        categories = CategoryBuilder.createDefaultHierarchy(db);
        CurrencyCache.initialize(db);
        includeTransfers(false);
    }

    @Test
    public void converts_amounts_in_other_currencies_at_the_rate_on_their_date() {
        Category food = categories.get("A1");
        RateBuilder.withDb(db).at(DateTime.date(2026, 3, 10)).from(sgd).to(usd).rate(0.5f).create();
        TransactionBuilder.withDb(db).account(usdAccount).category(food).dateTime(DateTime.date(2026, 3, 10)).amount(-1000).create();
        TransactionBuilder.withDb(db).account(sgdAccount).category(food).dateTime(DateTime.date(2026, 3, 10)).amount(-4000).create();

        ReportDataByPeriod data = byCategory(food, usd);

        assertEquals(-3000, valueIn(data, MARCH), 0.5);
        assertNull(data.getRateError());
    }

    @Test
    public void leaves_out_an_amount_without_a_rate_and_says_so() {
        Category food = categories.get("A1");
        TransactionBuilder.withDb(db).account(usdAccount).category(food).dateTime(DateTime.date(2026, 3, 10)).amount(-1000).create();
        TransactionBuilder.withDb(db).account(sgdAccount).category(food).dateTime(DateTime.date(2026, 3, 12)).amount(-4000).create();

        ReportDataByPeriod data = byCategory(food, usd);

        assertEquals(-1000, valueIn(data, MARCH), 0.5);
        assertNotNull(data.getRateError());
        assertEquals(sgd.id, data.getRateError().currency.id);
    }

    @Test
    public void counts_split_parts_and_not_their_parent() {
        Category a1 = categories.get("A1");
        Category a2 = categories.get("A2");
        TransactionBuilder.withDb(db).account(usdAccount).dateTime(DateTime.date(2026, 3, 10)).amount(-1000)
                .withSplit(a1, -600)
                .withSplit(a2, -400)
                .create();

        assertEquals(-600, valueIn(byCategory(a1, usd), MARCH), 0.5);
        assertEquals(-1000, valueIn(byAccount(usdAccount), MARCH), 0.5);
    }

    @Test
    public void an_account_chart_has_both_halves_of_its_transfers_whatever_the_preference() {
        TransactionBuilder.withDb(db).account(usdAccount).dateTime(DateTime.date(2026, 3, 10)).amount(-100).create();
        TransferBuilder.withDb(db).fromAccount(usdAccount).toAccount(otherUsdAccount).fromAmount(-700).toAmount(700)
                .dateTime(DateTime.date(2026, 3, 10)).create();

        assertEquals(-800, valueIn(byAccount(usdAccount), MARCH), 0.5);
        assertEquals(700, valueIn(byAccount(otherUsdAccount), MARCH), 0.5);
    }

    @Test
    public void a_category_chart_has_transfers_only_when_the_preference_includes_them() {
        // to an account left out of totals, so only the sending half counts
        Account savingsAccount = AccountBuilder.withDb(db).title("Savings").currency(usd).doNotIncludeIntoTotals().create();
        Category savings = categories.get("A2");
        TransferBuilder.withDb(db).fromAccount(usdAccount).toAccount(savingsAccount).fromAmount(-700).toAmount(700)
                .dateTime(DateTime.date(2026, 3, 10)).create();
        db.db().execSQL("update transactions set category_id = " + savings.id);

        assertEquals(0, valueIn(byCategory(savings, usd), MARCH), 0.5);
        includeTransfers(true);
        assertEquals(-700, valueIn(byCategory(savings, usd), MARCH), 0.5);
    }

    @Test
    public void needs_no_rates_when_every_amount_is_in_the_chart_currency() {
        Category food = categories.get("A1");
        TransactionBuilder.withDb(db).account(usdAccount).category(food).dateTime(DateTime.date(2026, 3, 10)).amount(-1000).create();

        ReportDataByPeriod data = new ReportDataByPeriod(context, YearMonth.of(2026, 2), 3, usd, "category_id", (int) food.id, db,
                () -> { throw new AssertionError("rates loaded"); });

        assertEquals(-1000, valueIn(data, MARCH), 0.5);
    }

    @Test
    public void puts_each_amount_in_its_month() {
        Category food = categories.get("A1");
        TransactionBuilder.withDb(db).account(usdAccount).category(food).dateTime(DateTime.date(2026, 2, 28)).amount(-100).create();
        TransactionBuilder.withDb(db).account(usdAccount).category(food).dateTime(DateTime.date(2026, 3, 1)).amount(-200).create();
        TransactionBuilder.withDb(db).account(usdAccount).category(food).dateTime(DateTime.date(2026, 5, 1)).amount(-400).create();

        ReportDataByPeriod data = byCategory(food, usd);

        assertEquals(-100, valueIn(data, YearMonth.of(2026, 2)), 0.5);
        assertEquals(-200, valueIn(data, MARCH), 0.5);
        assertEquals(0, valueIn(data, YearMonth.of(2026, 4)), 0.5);
        assertEquals(-300, data.getSum(), 0.5); // May is after the period
        assertTrue(data.getPeriodValues().size() == 3);
    }

    private ReportDataByPeriod byCategory(Category category, Currency currency) {
        return new ReportDataByPeriod(context, YearMonth.of(2026, 2), 3, currency, "category_id", (int) category.id, db, db::getHistoryRates);
    }

    private ReportDataByPeriod byAccount(Account account) {
        return new ReportDataByPeriod(context, YearMonth.of(2026, 2), 3, account.currency, "from_account_id", (int) account.id, db, db::getHistoryRates);
    }

    private static double valueIn(ReportDataByPeriod data, YearMonth month) {
        for (PeriodValue v : data.getPeriodValues()) {
            if (v.getMonth().equals(month)) return v.getValue();
        }
        throw new AssertionError("no " + month);
    }

    private void includeTransfers(boolean include) {
        assertTrue(PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean("include_transfers_into_reports", include).commit());
    }

}
