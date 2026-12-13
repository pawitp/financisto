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

import ru.orangesoftware.financisto.icons.EntityIcon;

import android.util.LongSparseArray;

import ru.orangesoftware.financisto.db.DatabaseHelper.CategoryViewColumns;
import ru.orangesoftware.financisto.model.Category;
import android.content.Context;
import android.database.Cursor;
import android.view.View;
import android.widget.ResourceCursorAdapter;
import android.widget.TextView;

public class CategoryListAdapter extends ResourceCursorAdapter {
	
	private final LongSparseArray<EntityIcon> icons;

	public CategoryListAdapter(Context context, int layout, Cursor c, LongSparseArray<EntityIcon> icons) {
		super(context, layout, c, 0);
		this.icons = icons;
	}

	@Override
	public void bindView(View view, Context context, Cursor cursor) {
		int level = cursor.getInt(CategoryViewColumns.level.ordinal());
		String title = cursor.getString(CategoryViewColumns.title.ordinal());
		TextView labelView = view.findViewById(android.R.id.text1);
		EntityIcon icon = icons.get(cursor.getLong(CategoryViewColumns._id.ordinal()));
		labelView.setText(EntityIcon.label(context, icon, Category.getTitle(title, level)));
	}
	
}
