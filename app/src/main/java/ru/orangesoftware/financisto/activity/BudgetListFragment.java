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

import ru.orangesoftware.financisto.databinding.BudgetListBinding;
import ru.orangesoftware.financisto.databinding.TotalTextBinding;
import androidx.annotation.Nullable;
import androidx.annotation.NonNull;
import android.view.ViewGroup;
import android.view.LayoutInflater;
import android.content.Context;


import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.DialogInterface;
import android.content.DialogInterface.OnClickListener;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.ItemListAdapter;
import ru.orangesoftware.financisto.adapter.BudgetListAdapter;
import ru.orangesoftware.financisto.blotter.BlotterFilter;
import ru.orangesoftware.financisto.filter.WhereFilter;
import ru.orangesoftware.financisto.filter.DateTimeCriteria;
import ru.orangesoftware.financisto.db.BudgetsTotalCalculator;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.jobs.JobListener;
import ru.orangesoftware.financisto.jobs.Jobs;
import ru.orangesoftware.financisto.filter.Criteria;
import ru.orangesoftware.financisto.model.Budget;
import ru.orangesoftware.financisto.model.Total;
import ru.orangesoftware.financisto.datetime.PeriodType;
import ru.orangesoftware.financisto.utils.RecurUtils;
import ru.orangesoftware.financisto.utils.RecurUtils.Recur;
import ru.orangesoftware.financisto.utils.RecurUtils.RecurInterval;
import ru.orangesoftware.financisto.utils.Utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.List;
import java.util.HashMap;

public class BudgetListFragment extends AbstractListFragment {

    private BudgetListBinding binding;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        binding = BudgetListBinding.bind(view);
        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private static final int NEW_BUDGET_REQUEST = 1;
    private static final int EDIT_BUDGET_REQUEST = 2;
    private static final int VIEW_BUDGET_REQUEST = 3;
    private static final int FILTER_BUDGET_REQUEST = 4;

    private ImageButton bFilter;

    private WhereFilter filter = WhereFilter.empty();

    public BudgetListFragment() {
        super(R.layout.budget_list);
    }

    private ArrayList<Budget> budgets;

    @Override
    protected void internalOnCreate(Bundle savedInstanceState) {
        super.internalOnCreate(savedInstanceState);

        TextView totalText = TotalTextBinding.bind(binding.getRoot()).total;
        totalText.setOnClickListener(view -> showTotals());

        bFilter = binding.bFilter;
        bFilter.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), DateFilterActivity.class);
            filter.toIntent(intent);
            startForResult(intent, FILTER_BUDGET_REQUEST);
        });

        if (filter.isEmpty()) {
            filter = WhereFilter.fromSharedPreferences(requireContext().getSharedPreferences("activity.BudgetListActivity", Context.MODE_PRIVATE));
        }
        if (filter.isEmpty()) {
            filter.put(new DateTimeCriteria(PeriodType.THIS_MONTH));
        }

        budgets = db.getAllBudgets(filter);
        observeTotals(totalText);

        applyFilter();
        calculateTotals();
    }

    private void showTotals() {
        Intent intent = new Intent(requireContext(), BudgetListTotalsDetailsActivity.class);
        filter.toIntent(intent);
        startForResult(intent, -1);
    }

    private void saveFilter() {
        SharedPreferences preferences = requireContext().getSharedPreferences("activity.BudgetListActivity", Context.MODE_PRIVATE);
        filter.toSharedPreferences(preferences);
        applyFilter();
        recreateCursor();
    }

    private void applyFilter() {
        FilterState.updateFilterColor(requireContext(), filter, bFilter);
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILTER_BUDGET_REQUEST) {
            if (resultCode == RESULT_FIRST_USER) {
                filter.clear();
            } else if (resultCode == RESULT_OK) {
                String periodType = data.getStringExtra(DateFilterActivity.EXTRA_FILTER_PERIOD_TYPE);
                PeriodType p = PeriodType.valueOf(periodType);
                if (PeriodType.CUSTOM == p) {
                    long periodFrom = data.getLongExtra(DateFilterActivity.EXTRA_FILTER_PERIOD_FROM, 0);
                    long periodTo = data.getLongExtra(DateFilterActivity.EXTRA_FILTER_PERIOD_TO, 0);
                    filter.put(new DateTimeCriteria(periodFrom, periodTo));
                } else {
                    filter.put(new DateTimeCriteria(p));
                }
            }
            saveFilter();
        }
        recreateCursor();
    }

    @Override
    protected ItemListAdapter<?> createAdapter(Cursor cursor) {
        return new BudgetListAdapter(requireContext(), budgets);
    }

    @Override
    protected Cursor createCursor() {
        return null;
    }

    @Override
    protected void requery() {
        if (binding == null) {
            return;
        }
        ArrayList<Budget> loaded = db.getAllBudgets(filter);
        keepCalculatedAmounts(loaded);
        budgets = loaded;
        ((BudgetListAdapter) adapter).setBudgets(budgets);
        calculateTotals();
    }

    /**
     * Gives the budgets that are still listed their last calculated amounts until the new ones
     * are in, rather than showing them as calculating for a moment. Budgets that are gone leave
     * the list at once.
     */
    private void keepCalculatedAmounts(List<Budget> loaded) {
        Map<Long, Budget> shown = new HashMap<>();
        for (Budget b : budgets) {
            if (b.updated) {
                shown.put(b.id, b);
            }
        }
        for (Budget b : loaded) {
            Budget old = shown.get(b.id);
            if (old != null) {
                b.spent = old.spent;
                b.rateError = old.rateError;
                b.categoriesText = old.categoriesText;
                b.projectsText = old.projectsText;
                b.updated = true;
            }
        }
    }

    private static final String TOTALS = "budgetTotals";

    private void observeTotals(TextView totalText) {
        Jobs.of(this).observe(TOTALS, getViewLifecycleOwner(), (JobListener<BudgetTotals>) totals -> {
            showCalculatedAmounts(totals.budgets);
            new Utils(requireContext()).setTotal(totalText, totals.total);
            adapter.notifyDataSetChanged();
        });
    }

    private void calculateTotals() {
        WhereFilter filter = WhereFilter.copyOf(this.filter);
        Jobs.of(this).start(TOTALS, job -> {
            DatabaseAdapter db = job.db();
            List<Budget> budgets = db.getAllBudgets(filter);
            try {
                BudgetsTotalCalculator c = new BudgetsTotalCalculator(db, budgets);
                c.updateBudgets();
                return new BudgetTotals(budgets, c.calculateTotalInHomeCurrency());
            } catch (Exception ex) {
                Log.e("BudgetTotals", "Unexpected error", ex);
                return new BudgetTotals(Collections.emptyList(), Total.ZERO);
            }
        });
    }

    /** Copies the amounts worked out in the background into the budgets shown. */
    private void showCalculatedAmounts(List<Budget> calculated) {
        Map<Long, Budget> byId = new HashMap<>();
        for (Budget b : calculated) {
            byId.put(b.id, b);
        }
        for (Budget b : budgets) {
            Budget c = byId.get(b.id);
            if (c != null) {
                b.spent = c.spent;
                b.rateError = c.rateError;
                b.categoriesText = c.categoriesText;
                b.projectsText = c.projectsText;
                b.updated = true;
            }
        }
    }

    private record BudgetTotals(List<Budget> budgets, Total total) {
    }

    @Override
    protected void addItem() {
        Intent intent = new Intent(requireContext(), BudgetActivity.class);
        startForResult(intent, NEW_BUDGET_REQUEST);
    }

    @Override
    protected void deleteItem(View v, int position, final long id) {
        final Budget b = db.get(Budget.class, id);
        if (b == null) {
            return;
        }
        if (b.parentBudgetId > 0) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setMessage(R.string.delete_budget_recurring_select)
                    .setPositiveButton(R.string.delete_budget_one_entry, (arg0, arg1) -> {
                        db.deleteBudgetOneEntry(id);
                        recreateCursor();
                    })
                    .setNeutralButton(R.string.delete_budget_all_entries, (arg0, arg1) -> {
                        db.deleteBudget(b.parentBudgetId);
                        recreateCursor();
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        } else {
            Recur recur = RecurUtils.createFromExtraString(b.recur);
            new MaterialAlertDialogBuilder(requireContext())
                    .setMessage(recur.interval == RecurInterval.NO_RECUR ? R.string.delete_budget_confirm : R.string.delete_budget_recurring_confirm)
                    .setPositiveButton(R.string.yes, (arg0, arg1) -> {
                        db.deleteBudget(id);
                        recreateCursor();
                    })
                    .setNegativeButton(R.string.no, null)
                    .show();
        }
    }

    @Override
    public void editItem(View v, int position, long id) {
        Budget b = db.get(Budget.class, id);
        if (b == null) {
            return;
        }
        Recur recur = b.getRecur();
        if (recur.interval != RecurInterval.NO_RECUR) {
            Toast t = Toast.makeText(requireContext(), R.string.edit_recurring_budget, Toast.LENGTH_LONG);
            t.show();
        }
        Intent intent = new Intent(requireContext(), BudgetActivity.class);
        intent.putExtra(BudgetActivity.BUDGET_ID_EXTRA, b.parentBudgetId > 0 ? b.parentBudgetId : id);
        startForResult(intent, EDIT_BUDGET_REQUEST);
    }

    @Override
    protected void viewItem(View v, int position, long id) {
        Budget b = db.get(Budget.class, id);
        if (b == null) {
            return;
        }
        Intent intent = new Intent(requireContext(), BudgetBlotterActivity.class);
        Criteria.eq(BlotterFilter.BUDGET_ID, String.valueOf(id))
                .toIntent(b.title, intent);
        startForResult(intent, VIEW_BUDGET_REQUEST);
    }

}
