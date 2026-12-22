/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 * 
 * Contributors:
 *     Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.report;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import ru.orangesoftware.financisto.activity.BlotterActivity;
import ru.orangesoftware.financisto.blotter.BlotterFilter;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper;
import ru.orangesoftware.financisto.db.DatabaseHelper.ReportColumns;
import ru.orangesoftware.financisto.db.TransactionsTotalCalculator;
import ru.orangesoftware.financisto.db.UnableToCalculateRateException;
import ru.orangesoftware.financisto.filter.Criteria;
import ru.orangesoftware.financisto.filter.WhereFilter;
import ru.orangesoftware.financisto.graph.Amount;
import ru.orangesoftware.financisto.graph.GraphStyle;
import ru.orangesoftware.financisto.graph.GraphUnit;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Total;
import ru.orangesoftware.financisto.model.TotalError;
import ru.orangesoftware.financisto.rates.ExchangeRateProvider;

public abstract class Report {
	
	public final GraphStyle style;
    public final ReportType reportType;
	
	protected final Context context;
    protected final Currency currency;

    protected IncomeExpense incomeExpense = IncomeExpense.BOTH;
	
	public Report(ReportType reportType, Context context, Currency currency) {
        this.reportType = reportType;
        this.context = context;
        this.style = new GraphStyle.Builder(context).build();
        this.currency = currency;
	}

    public void setIncomeExpense(IncomeExpense incomeExpense) {
        this.incomeExpense = incomeExpense;
    }

    protected String alterName(long id, String name) {
		return name;
	}

    public abstract ReportData getReport(DatabaseAdapter db, WhereFilter filter);

    /** The currency the report's amounts are in. */
    public Currency getCurrency() {
        return currency;
    }

    public ReportData getReportForChart(DatabaseAdapter db, WhereFilter filter) {
        return getReport(db, filter);
    }

	protected ReportData queryReport(DatabaseAdapter db, String table, WhereFilter filter) {
		filterTransfers(filter);
		Cursor c = db.db().query(table, DatabaseHelper.ReportColumns.NORMAL_PROJECTION,
                filter.getSelection(), filter.getSelectionArgs(), null, null, "_id");
		ArrayList<GraphUnit> units = getUnitsFromCursor(db, c);
        Total total = calculateTotal(units);
        removeEmptyUnits(units);
        return new ReportData(units, total);
	}

    /** Reports never count transfers. */
    protected void filterTransfers(WhereFilter filter) {
		filter.put(Criteria.eq(ReportColumns.IS_TRANSFER, "0"));
	}

	/** Keeps units without amounts: one may still carry a missing rate, which the total has to show. */
	protected ArrayList<GraphUnit> getUnitsFromCursor(DatabaseAdapter db, Cursor c) {
		try {
            ExchangeRateProvider rates = db.getHistoryRates();
            ArrayList<GraphUnit> units = new ArrayList<GraphUnit>();
            GraphUnit u = null;
            long lastId = -1;
            while (c.moveToNext()) {
                long id = getId(c);
                if (id != lastId) {
                    if (u != null) {
                        units.add(u);
                    }
                    String name = c.getString(c.getColumnIndex(ReportColumns.NAME));
                    u = new GraphUnit(id, alterName(id, name), currency, style);
                    lastId = id;
                }
                BigDecimal amount;
                try {
                    amount = TransactionsTotalCalculator.getAmountFromCursor(db, c, currency, rates, c.getColumnIndex(ReportColumns.DATETIME));
                } catch (UnableToCalculateRateException e) {
                    amount = BigDecimal.ZERO;
                    if (isReported(c)) {
                        u.error = TotalError.atDateRateError(e.fromCurrency, e.datetime);
                    }
                }
				u.addAmount(amount);
			}
			if (u != null) {
				units.add(u);
			}
            for (GraphUnit unit : units) {
                unit.flatten(incomeExpense);
            }
            Collections.sort(units);
			return units;
		} finally {
			c.close();
		}
	}

    /** Whether the row's amount is on the side, income or expense, that the report shows. */
    protected boolean isReported(Cursor c) {
        long amount = c.getLong(c.getColumnIndexOrThrow(ReportColumns.FROM_AMOUNT));
        switch (incomeExpense) {
            case INCOME:
                return amount > 0;
            case EXPENSE:
                return amount < 0;
            default:
                return amount != 0;
        }
    }

    protected void removeEmptyUnits(ArrayList<GraphUnit> units) {
        Iterator<GraphUnit> unit = units.iterator();
        while (unit.hasNext()) {
            GraphUnit u = unit.next();
            if (u.maxAmount == 0) {
                unit.remove();
            }
        }
    }

    protected Total calculateTotal(List<? extends GraphUnit> units) {
        Total total = new Total(currency, true);
        for (GraphUnit u : units) {
            if (u.error != null) {
                return new Total(currency, u.error);
            }
            for (Amount a : u) {
                long amount = a.amount;
                if (amount > 0) {
                    total.amount += amount;
                } else {
                    total.balance += amount;
                }
            }
        }
        return total;
    }

	protected long getId(Cursor c) {
		return c.getLong(0);
	}

	public Intent createActivityIntent(Context context, DatabaseAdapter db, WhereFilter parentFilter, long id) {
        WhereFilter filter = WhereFilter.empty();
        Criteria c = parentFilter.get(BlotterFilter.DATETIME);
        if (c != null) {
            filter.put(c);
        }
        c = parentFilter.get(BlotterFilter.CATEGORY_LEFT);
        if (c != null) {
            filter.put(c);
        }
        c = parentFilter.get(BlotterFilter.PROJECT_ID);
        if (c != null) {
            filter.put(c);
        }
        c = getCriteriaForId(db, id);
        if (c != null) {
            filter.put(c);
        }
        filter.eq("from_account_is_include_into_totals", "1");
		Intent intent = new Intent(context, getBlotterActivityClass());
		filter.toIntent(intent);
		return intent;
	}

    protected abstract Criteria getCriteriaForId(DatabaseAdapter db, long id);

    protected Class<? extends Activity> getBlotterActivityClass() {
        return BlotterActivity.class;
    }

    protected void cleanupFilter(WhereFilter filter) {
        // fixing a bug with saving incorrect filter fot this report have to remove it here
        filter.remove("left");
        filter.remove("right");
    }

    public boolean shouldDisplayTotal() {
        return true;
    }

}
