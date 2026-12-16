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
import android.view.View;
import ru.orangesoftware.financisto.adapter.TransactionsListAdapter;
import ru.orangesoftware.financisto.blotter.BlotterTotalCalculation;
import ru.orangesoftware.financisto.blotter.TotalCalculation;
import ru.orangesoftware.financisto.filter.WhereFilter;

public class SplitsBlotterFragment extends BlotterFragment {

	@Override
	protected void internalOnCreate(Bundle savedInstanceState) {
		super.internalOnCreate(savedInstanceState);
		bFilter.setVisibility(View.GONE);
	}
	
	@Override
	protected Cursor createCursor() {
        return db.getBlotterForAccountWithSplits(blotterFilter);
	}

	@Override
	protected ItemListAdapter<?> createAdapter(Cursor cursor) {
		return new TransactionsListAdapter(requireContext(), db, cursor);
	}

    @Override
    protected TotalCalculation createTotalCalculation() {
        return new BlotterTotalCalculation(WhereFilter.copyOf(blotterFilter));
    }

}
