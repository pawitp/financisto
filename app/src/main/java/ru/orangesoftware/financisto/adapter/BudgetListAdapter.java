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
package ru.orangesoftware.financisto.adapter;

import ru.orangesoftware.financisto.databinding.BudgetListItemBinding;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.model.Budget;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.utils.Utils;
import ru.orangesoftware.financisto.utils.RecurUtils.Recur;
import ru.orangesoftware.financisto.utils.RecurUtils.RecurInterval;
import android.content.Context;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

public class BudgetListAdapter extends ItemListAdapter<BudgetListAdapter.Holder> {

	private final Utils u;

    private List<Budget> budgets;
	
	public BudgetListAdapter(Context context, List<Budget> budgets) {
		super(context);
		this.budgets = budgets;
		this.u = new Utils(context);
	}
	
	public void setBudgets(List<Budget> budgets) {
		this.budgets = budgets;
		notifyDataSetChanged();
	}

	@Override
	public int getItemCount() {
		return budgets.size();
	}

	@Override
	public Budget getItem(int i) {
		return budgets.get(i);
	}

	@Override
	public long getItemId(int i) {
		return getItem(i).id;
	}

	private final StringBuilder sb = new StringBuilder();

	@Override
	protected Holder createHolder(@NonNull ViewGroup parent, int viewType) {
		return new Holder(BudgetListItemBinding.inflate(inflater, parent, false));
	}

	@Override
	public void onBindViewHolder(@NonNull Holder v, int position) {
		Budget b = getItem(position);
		v.bottomView.setText("*/*");
		v.centerView.setText(b.title);
		
		Currency c = b.getBudgetCurrency();
		long amount = b.amount;
		v.rightCenterView.setText(Utils.amountToString(c, Math.abs(amount)));
		
		StringBuilder sb = this.sb;

		sb.setLength(0);
		Recur r = b.getRecur();
		if (r.interval != RecurInterval.NO_RECUR) {
			sb.append("#").append(b.recurNum+1).append(" ");
		}
		sb.append(DateUtils.formatDateRange(context, b.startDate, b.endDate, 
				DateUtils.FORMAT_SHOW_TIME|DateUtils.FORMAT_SHOW_DATE|DateUtils.FORMAT_ABBREV_MONTH));
		v.topView.setText(sb.toString());
		
		if (b.updated) {			
			long spent = b.spent;
			long balance = amount+spent;
			if (b.rateError != null) {
				// a transaction in another currency has no rate to the budget's on its date
				v.rightView1.setText(R.string.not_available);
				v.rightView2.setText(R.string.not_available);
				v.rightView1.setTextColor(u.zeroColor);
				v.rightView2.setTextColor(u.zeroColor);
			} else {
				u.setAmountText(v.rightView1, c, balance, false);
				u.setAmountText(v.rightView2, c, spent, false);
			}

			sb.setLength(0);
			String categoriesText = b.categoriesText;
			if (Utils.isEmpty(categoriesText)) {
				sb.append("*");
			} else {
				sb.append( categoriesText);
			}
			if (b.includeSubcategories) {
				sb.append("/*");
			}
			if (!Utils.isEmpty(b.projectsText)) {
				sb.append(" [").append(b.projectsText).append("]");
			}
			v.bottomView.setText(sb.toString());
            if (b.rateError != null) {
                v.progressBar.setMax(1);
                v.progressBar.setProgress(0);
            } else if (b.amount > 0) {
			    v.progressBar.setMax((int)Math.abs(b.amount));
			    v.progressBar.setProgress((int)(balance-1));
            } else {
                v.progressBar.setMax((int)Math.abs(b.amount));
                v.progressBar.setProgress((int)(spent-1));
            }
		} else {
			v.rightView1.setText(R.string.calculating);
			v.rightView2.setText(R.string.calculating);
			v.progressBar.setMax(1);
			v.progressBar.setSecondaryProgress(0);
			v.progressBar.setProgress(0);						
		}
		v.progressBar.setVisibility(View.VISIBLE);
	}

    static class Holder extends RecyclerView.ViewHolder {

		public TextView topView;
		public TextView centerView;
		public TextView bottomView;
		public TextView rightView1;
		public TextView rightView2;
		public TextView rightCenterView;
		public ProgressBar progressBar;
		
		Holder(BudgetListItemBinding b) {
			super(b.getRoot());
			topView = b.top;
			centerView = b.center;		
			bottomView = b.bottom;
			rightView1 = b.right1;
			rightView2 = b.right2;
			rightCenterView = b.rightCenter;
			progressBar = b.progress;
		}
		
	}

}
