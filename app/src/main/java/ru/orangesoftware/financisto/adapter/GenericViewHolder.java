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

import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import ru.orangesoftware.financisto.R;

/** Views of generic_list_item. */
public class GenericViewHolder extends RecyclerView.ViewHolder {

	public final TextView lineView;
	public final TextView labelView;
	public final TextView numberView;
	public final TextView amountView;
	public final ImageView iconView;

	public GenericViewHolder(View view) {
		super(view);
		lineView = view.findViewById(R.id.line1);
		labelView = view.findViewById(R.id.label);
		numberView = view.findViewById(R.id.number);
		amountView = view.findViewById(R.id.date);
		iconView = view.findViewById(R.id.icon);
	}

}
