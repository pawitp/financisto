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
package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.adapter.ItemListAdapter;

import android.database.Cursor;
import android.os.Bundle;
import android.util.Log;
import android.view.View;

import java.util.Map;

import ru.orangesoftware.financisto.adapter.TransactionsListAdapter;
import ru.orangesoftware.financisto.blotter.TotalCalculation;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.model.Budget;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.MyEntity;
import ru.orangesoftware.financisto.model.Project;
import ru.orangesoftware.financisto.model.Total;

public class BudgetBlotterFragment extends BlotterFragment {
	
	private Map<Long, Category> categories;
	private Map<Long, Project> projects;
	
    public BudgetBlotterFragment() {
		super();
	}
        
	@Override
	protected void internalOnCreate(Bundle savedInstanceState) {
		categories = MyEntity.asMap(db.getCategoriesList(true));
		projects = MyEntity.asMap(db.getAllProjectsList(true)); // as the budget list, which counts archived projects too
		super.internalOnCreate(savedInstanceState);
		bFilter.setVisibility(View.GONE);
	}
	
	@Override
	protected Cursor createCursor() {
		long budgetId = blotterFilter.getBudgetId();
		return getBlotterForBudget(budgetId);
	}

	@Override
	protected ItemListAdapter<?> createAdapter(Cursor cursor) {
		return new TransactionsListAdapter(requireContext(), db, cursor);
	}
	
	private Cursor getBlotterForBudget(long budgetId) {
		Budget b = db.load(Budget.class, budgetId);
		String where = Budget.createWhere(b, categories, projects);
		return db.getBlotterWithSplits(where);
	}

    @Override
    protected TotalCalculation createTotalCalculation() {
        return new BudgetTotal(blotterFilter.getBudgetId(), categories, projects);
    }

    /** What the budget has spent, as its row in the budget list shows it. */
    private static class BudgetTotal extends TotalCalculation {

        private final long budgetId;
        private final Map<Long, Category> categories;
        private final Map<Long, Project> projects;

        BudgetTotal(long budgetId, Map<Long, Category> categories, Map<Long, Project> projects) {
            this.budgetId = budgetId;
            this.categories = categories;
            this.projects = projects;
        }

        @Override
        public Total getTotalInHomeCurrency(DatabaseAdapter db) {
            long t0 = System.currentTimeMillis();
            try {
                Budget b = db.load(Budget.class, budgetId);
                return db.fetchBudgetTotal(categories, projects, db.getHistoryRates(), b);
            } finally {
                Log.d("BUDGET TOTALS", (System.currentTimeMillis() - t0) + "ms");
            }
        }

        @Override
        public Total[] getTotals(DatabaseAdapter db) {
            return new Total[0];
        }
    }

}
