/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.rates;

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.db.DatabaseHelper;
import ru.orangesoftware.financisto.http.ConnectionException;

/**
 * Created by IntelliJ IDEA.
 * User: denis.solonenko
 * Date: 1/17/12 11:25 PM
 */
public class ExchangeRate implements Comparable<ExchangeRate> {

    public static final ExchangeRate ONE = new ExchangeRate();
    public static final ExchangeRate NA = new ExchangeRate();

    static {
        ONE.rate = 1.0d;
        NA.error = "N/A";
    }

    public static ExchangeRate fromCursor(Cursor c) {
        ExchangeRate r = new ExchangeRate();
        r.fromCurrencyId = c.getLong(DatabaseHelper.ExchangeRateColumns.from_currency_id.ordinal());
        r.toCurrencyId = c.getLong(DatabaseHelper.ExchangeRateColumns.to_currency_id.ordinal());
        // midnight here, also if it was saved at midnight in another time zone
        r.date = DateUtils.startOfDay(savedDay(c.getLong(DatabaseHelper.ExchangeRateColumns.rate_date.ordinal())));
        r.rate = c.getDouble(DatabaseHelper.ExchangeRateColumns.rate.ordinal());
        return r;
    }

    public ContentValues toValues() {
        ContentValues values = new ContentValues();
        values.put(DatabaseHelper.ExchangeRateColumns.from_currency_id.name(), fromCurrencyId);
        values.put(DatabaseHelper.ExchangeRateColumns.to_currency_id.name(), toCurrencyId);
        values.put(DatabaseHelper.ExchangeRateColumns.rate_date.name(), date);
        values.put(DatabaseHelper.ExchangeRateColumns.rate.name(), rate);
        return values;
    }

    /** Five decimals, or as many more as a small rate needs to show six significant digits. */
    public static String format(double rate) {
        DecimalFormat nf = new DecimalFormat("0.00000");
        if (rate != 0 && Double.isFinite(rate)) {
            nf.setMaximumFractionDigits(Math.max(5, 5 - (int) Math.floor(Math.log10(Math.abs(rate)))));
        }
        return nf.format(rate);
    }

    /** For a glance: two decimals, or four significant digits of a rate below one. */
    public static String formatShort(double rate) {
        DecimalFormat nf = new DecimalFormat("0.00");
        if (rate > 0 && rate < 1) {
            int digits = 3 - (int) Math.floor(Math.log10(rate));
            nf.setMinimumFractionDigits(digits);
            nf.setMaximumFractionDigits(digits);
        }
        return nf.format(rate);
    }

    public long fromCurrencyId;
    public long toCurrencyId;
    public long date;
    public double rate;
    public String error;
    /** The error is that the provider could not be reached. */
    public boolean connectionFailed;

    public ExchangeRate flip() {
        ExchangeRate r = new ExchangeRate();
        r.fromCurrencyId = toCurrencyId;
        r.toCurrencyId = fromCurrencyId;
        r.date = date;
        r.rate = rate == 0 ? 0 : 1.0d/rate;
        return r;
    }

    @Override
    public int compareTo(ExchangeRate that) {
        long d0 = this.date;
        long d1 = that.date;
        return d0 > d1 ? -1 : (d0 < d1 ? 1 : 0);
    }

    /**
     * The day of a saved rate. Rates are saved at midnight where the phone was; the nearest midnight
     * here is the same day, so a trip to another time zone (up to 12 hours away) does not move it.
     */
    public static LocalDate savedDay(long date) {
        return DateUtils.toLocalDate(date + TimeUnit.HOURS.toMillis(12));
    }

    /** The first and the end of the timestamps a rate of the day (any time of it here) can be saved with. */
    public static long[] savedRange(long date) {
        LocalDate day = DateUtils.toLocalDate(date);
        long half = TimeUnit.HOURS.toMillis(12);
        return new long[]{DateUtils.startOfDay(day) - half, DateUtils.startOfDay(day.plusDays(1)) - half};
    }

    public boolean isOk() {
        return error == null;
    }

    public String getErrorMessage() {
        return error != null ? error : "";
    }

    /** The error in words for the user: a failed connection without its technical reason. */
    public String getErrorMessage(Context context) {
        return connectionFailed ? context.getString(R.string.rates_connection_failed) : getErrorMessage();
    }

    void setError(Exception e) {
        error = "Unable to get exchange rates: " + e.getMessage();
        connectionFailed = e instanceof ConnectionException;
    }

}
