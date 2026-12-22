package ru.orangesoftware.financisto.report;

import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.shadows.ShadowLooper;

import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.activity.ReportActivity;
import ru.orangesoftware.financisto.activity.ReportsListFragment;
import ru.orangesoftware.financisto.graph.GraphUnit;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.RateBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;
import ru.orangesoftware.financisto.test.TransferBuilder;

import static org.junit.Assert.*;

public class PeriodReportTest extends AbstractReportTest {

    @Test
    public void leaves_out_transfers() {
        //given
        TransactionBuilder.withDb(db).account(a1).dateTime(DateTime.today()).amount(-1000).create();
        TransactionBuilder.withDb(db).account(a1).dateTime(DateTime.today()).amount(-2500).create();
        TransferBuilder.withDb(db).fromAccount(a1).toAccount(a2).fromAmount(-1200).toAmount(250).dateTime(DateTime.today()).create();
        //when
        report = createReport();
        List<GraphUnit> units = assertReportReturnsData();
        //then
        assertIncome(units.get(0), 0);
        assertExpense(units.get(0), -3500);
    }

    @Test
    public void leaves_out_transfer_split_parts() {
        //given
        TransactionBuilder.withDb(db).account(a1).dateTime(DateTime.today()).amount(-10000)
                .withSplit(categories.get("A1"), -8000)
                .withTransferSplit(a2, -2000, 2000)
                .create();
        //when
        report = createReport();
        List<GraphUnit> units = assertReportReturnsData();
        //then
        assertIncome(units.get(0), 0);
        assertExpense(units.get(0), -8000);
    }

    @Test
    public void converts_to_the_home_currency_and_leaves_out_transfers() {
        //given
        RateBuilder.withDb(db).at(DateTime.today()).from(c2).to(c1).rate(0.1f).create();
        TransactionBuilder.withDb(db).account(a1).dateTime(DateTime.today()).amount(-1000).create();
        TransactionBuilder.withDb(db).account(a1).dateTime(DateTime.today()).amount(-2500).create();
        TransactionBuilder.withDb(db).account(a3).dateTime(DateTime.today()).amount(-1500).create();
        TransferBuilder.withDb(db).fromAccount(a1).toAccount(a3).fromAmount(-1200).toAmount(250).dateTime(DateTime.today()).create();
        //when
        report = createReport();
        List<GraphUnit> units = assertReportReturnsData();
        //then
        assertIncome(units.get(0), 0);
        assertExpense(units.get(0), -3650);
    }

    @Test
    public void shows_income_expense_or_both_without_transfers() {
        //given
        RateBuilder.withDb(db).at(DateTime.today()).from(c2).to(c1).rate(0.1f).create();
        TransactionBuilder.withDb(db).account(a1).dateTime(DateTime.today()).amount(500).create();
        TransactionBuilder.withDb(db).account(a1).dateTime(DateTime.today()).amount(-1000).create();
        TransactionBuilder.withDb(db).account(a1).dateTime(DateTime.today()).amount(-2500).create();
        TransactionBuilder.withDb(db).account(a3).dateTime(DateTime.today()).amount(-1500).create();
        TransferBuilder.withDb(db).fromAccount(a1).toAccount(a3).fromAmount(-1200).toAmount(250).dateTime(DateTime.today()).create();
        //when
        report = createReport();
        List<GraphUnit> units = assertReportReturnsData(IncomeExpense.BOTH);
        //then
        assertIncome(units.get(0), 500);
        assertExpense(units.get(0), -3650);
        //when
        report = createReport();
        units = assertReportReturnsData(IncomeExpense.INCOME);
        //then
        assertIncome(units.get(0), 500);
        assertExpense(units.get(0), 0);
        //when
        report = createReport();
        units = assertReportReturnsData(IncomeExpense.EXPENSE);
        //then
        assertIncome(units.get(0), 0);
        assertExpense(units.get(0), -3650);
        //when
        report = createReport();
        units = assertReportReturnsData(IncomeExpense.SUMMARY);
        //then
        assertIncome(units.get(0), -3150);
        assertExpense(units.get(0), 0);
    }

    @Test
    public void a_period_with_nothing_but_missing_rates_makes_the_total_unavailable() {
        TransactionBuilder.withDb(db).account(a3).dateTime(DateTime.today()).amount(-900).create();
        ReportData data = createReport().getReport(db, filter);
        assertTrue(data.total.isError());
        assertTrue(data.units.isEmpty());
    }

    @Test
    public void the_screen_shows_the_total_only_when_a_rate_is_missing() {
        TransactionBuilder.withDb(db).account(a1).dateTime(DateTime.today()).amount(-1000).create();
        assertEquals(View.GONE, openTotal().getVisibility());
        TransactionBuilder.withDb(db).account(a3).dateTime(DateTime.today()).amount(-900).create();
        TextView total = openTotal();
        assertEquals(View.VISIBLE, total.getVisibility());
        assertEquals(getContext().getString(R.string.not_available), total.getText().toString());
    }

    private TextView openTotal() {
        Intent intent = new Intent(getContext(), ReportActivity.class)
                .putExtra(ReportsListFragment.EXTRA_REPORT_TYPE, ReportType.BY_PERIOD.name());
        ReportActivity activity = Robolectric.buildActivity(ReportActivity.class, intent).setup().get();
        ShadowLooper.idleMainLooper();
        return activity.findViewById(R.id.total);
    }

    @Override
    protected Report createReport() {
        return new PeriodReport(getContext(), c1);
    }

}
