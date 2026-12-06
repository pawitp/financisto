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

import android.content.Context;
import android.database.Cursor;
import android.view.ViewGroup;

import androidx.annotation.NonNull;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.DatabaseAdapter;

public abstract class AbstractGenericListAdapter extends CursorItemAdapter<GenericViewHolder> {

	public AbstractGenericListAdapter(DatabaseAdapter db, Context context, Cursor c) {
		super(context, c);
	}

	@Override
	protected GenericViewHolder createHolder(@NonNull ViewGroup parent, int viewType) {
		return new GenericViewHolder(inflater.inflate(R.layout.generic_list_item, parent, false));
	}

	@Override
	protected void bind(GenericViewHolder holder, Cursor cursor) {
		bindView(holder, context, cursor);
	}

	protected abstract void bindView(GenericViewHolder v, Context context, Cursor cursor);

}
