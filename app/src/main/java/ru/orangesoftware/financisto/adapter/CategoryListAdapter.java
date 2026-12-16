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
import android.util.LongSparseArray;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;

import java.util.List;

import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.model.Category;

/** Categories to pick from, indented under their parents, each with its icon. */
public class CategoryListAdapter extends MyEntityAdapter<Category> {

	private final LongSparseArray<EntityIcon> icons;

	public CategoryListAdapter(Context context, int layout, List<Category> categories, LongSparseArray<EntityIcon> icons) {
		super(context, layout, android.R.id.text1, categories);
		this.icons = icons;
	}

	@NonNull
	@Override
	public View getView(int position, View convertView, @NonNull ViewGroup parent) {
		View row = super.getView(position, convertView, parent);
		Category category = getItem(position);
		TextView labelView = row.findViewById(android.R.id.text1);
		labelView.setText(EntityIcon.label(getContext(), icons.get(category.id), Category.getTitle(category.title, category.level)));
		return row;
	}

}
