/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */
package ru.orangesoftware.financisto.activity;

import android.content.Intent;

import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.blotter.TotalCalculation;
import ru.orangesoftware.financisto.db.BudgetsTotalCalculator;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.filter.WhereFilter;
import ru.orangesoftware.financisto.model.Budget;
import ru.orangesoftware.financisto.model.Total;

public class BudgetListTotalsDetailsActivity extends AbstractTotalsDetailsActivity  {

    public BudgetListTotalsDetailsActivity() {
        super(R.string.budget_total_in_currency);
    }

    @Override
    protected TotalCalculation createCalculation() {
        Intent intent = getIntent();
        return new BudgetsTotal(intent != null ? WhereFilter.fromIntent(intent) : WhereFilter.empty());
    }

    /** The budgets in the filter: each is added up once, for both the totals. */
    private static class BudgetsTotal extends TotalCalculation {

        private final WhereFilter filter;
        private BudgetsTotalCalculator calculator;

        BudgetsTotal(WhereFilter filter) {
            this.filter = filter;
        }

        private BudgetsTotalCalculator calculator(DatabaseAdapter db) {
            if (calculator == null) {
                List<Budget> budgets = db.getAllBudgets(filter);
                calculator = new BudgetsTotalCalculator(db, budgets);
                calculator.updateBudgets();
            }
            return calculator;
        }

        @Override
        public Total getTotalInHomeCurrency(DatabaseAdapter db) {
            return calculator(db).calculateTotalInHomeCurrency();
        }

        @Override
        public Total[] getTotals(DatabaseAdapter db) {
            return calculator(db).calculateTotals();
        }
    }

}
