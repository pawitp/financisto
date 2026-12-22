package ru.orangesoftware.financisto.activity;

import android.content.Intent;
import android.widget.EditText;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.rates.ExchangeRate;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.RateBuilder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Editing a saved exchange rate: small rates keep their digits. */
public class ExchangeRateActivityTest extends AbstractDbTest {

    private final DateTime day = DateTime.date(2026, 5, 1);
    private Currency vnd;
    private Currency usd;

    @Before
    public void createCurrencies() {
        vnd = CurrencyBuilder.withDb(db).name("VND").title("Dong").symbol("d").create();
        usd = CurrencyBuilder.withDb(db).name("USD").title("Dollar").symbol("$").create();
    }

    @Test
    public void ok_without_an_edit_keeps_the_exact_rate() {
        for (double rate : new double[]{0.000004, 0.0000379876543, 0.0065, 0.74321987, 26324.123456789}) {
            save(rate);
            ExchangeRateActivity form = open().get();
            form.findViewById(R.id.bOK).performClick();
            assertTrue(form.isFinishing());
            assertEquals(rate, saved(vnd, usd), 0);
            assertEquals(1 / rate, saved(usd, vnd), 0);
        }
    }

    @Test
    public void a_recreated_screen_keeps_the_exact_rate() {
        save(0.0000379876543);
        ExchangeRateActivity form = open().recreate().get();
        form.findViewById(R.id.bOK).performClick();
        assertEquals(0.0000379876543, saved(vnd, usd), 0);
    }

    @Test
    public void an_edited_rate_is_saved_as_typed() {
        save(0.0000379876543);
        ExchangeRateActivity form = open().get();
        EditText field = form.findViewById(R.id.rate);
        assertEquals("0.0000379877", field.getText().toString());
        field.setText("0.000038");
        form.findViewById(R.id.bOK).performClick();
        assertEquals(0.000038, saved(vnd, usd), 0);
    }

    @Test
    public void a_blank_or_zero_rate_is_refused() {
        save(0.5);
        ExchangeRateActivity form = open().get();
        for (String text : new String[]{"", "0", "0.000"}) {
            ((EditText) form.findViewById(R.id.rate)).setText(text);
            form.findViewById(R.id.bOK).performClick();
            assertFalse(form.isFinishing());
            assertEquals(0.5, saved(vnd, usd), 0);
        }
    }

    @Test
    public void shows_five_decimals_or_six_significant_digits() {
        assertEquals("1.00000", ExchangeRate.format(1));
        assertEquals("0.74322", ExchangeRate.format(0.74321987));
        assertEquals("0.00650", ExchangeRate.format(0.0065));
        assertEquals("0.00654321", ExchangeRate.format(0.0065432123));
        assertEquals("0.000004", ExchangeRate.format(0.000004));
        assertEquals("0.00000", ExchangeRate.format(0));
    }

    private void save(double rate) {
        RateBuilder.withDb(db).at(day).from(vnd).to(usd).rate(rate).create();
    }

    private double saved(Currency from, Currency to) {
        return db.findRate(from, to, day.asLong()).rate;
    }

    private ActivityController<ExchangeRateActivity> open() {
        return Robolectric.buildActivity(ExchangeRateActivity.class, new Intent(context, ExchangeRateActivity.class)
                .putExtra(ExchangeRateActivity.FROM_CURRENCY_ID, vnd.id)
                .putExtra(ExchangeRateActivity.TO_CURRENCY_ID, usd.id)
                .putExtra(ExchangeRateActivity.RATE_DATE, day.asLong())).setup();
    }

}
