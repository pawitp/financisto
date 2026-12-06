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

import ru.orangesoftware.financisto.databinding.TemplatesBinding;
import androidx.annotation.Nullable;
import androidx.annotation.NonNull;
import android.view.ViewGroup;
import android.view.LayoutInflater;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.ContextMenu;
import android.view.ContextMenu.ContextMenuInfo;
import android.view.View;
import android.widget.*;
import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.ItemListAdapter;
import ru.orangesoftware.financisto.adapter.TemplateListAdapter;
import ru.orangesoftware.financisto.filter.Criteria;
import ru.orangesoftware.financisto.widget.SearchFilterTextWatcherListener;

import static ru.orangesoftware.financisto.activity.MyEntityListFragment.FILTER_DELAY_MILLIS;
import static ru.orangesoftware.financisto.blotter.BlotterFilter.CATEGORY_NAME;
import static ru.orangesoftware.financisto.blotter.BlotterFilter.TEMPLATE_NAME;
import static ru.orangesoftware.financisto.filter.WhereFilter.Operation.LIKE;

public class SelectTemplateFragment extends TemplatesListFragment {

    private TemplatesBinding binding;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        binding = TemplatesBinding.bind(view);
        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    public static final String TEMPATE_ID = "template_id";
    public static final String MULTIPLIER = "multiplier";
    public static final String EDIT_AFTER_CREATION = "edit_after_creation";

    private TextView multiplierText;
    private EditText searchFilter;
    private int multiplier = 1;

    public SelectTemplateFragment() {
        super(R.layout.templates);
    }

    @Override
    protected void internalOnCreate(Bundle savedInstanceState) {
        internalOnCreateTemplates();

        Button b = binding.bEditTemplates;
        b.setOnClickListener(arg0 -> {
            setResult(RESULT_CANCELED);
            finish();
            Intent intent = new Intent(requireContext(), TemplatesListActivity.class);
            startActivity(intent);
        });
        b = binding.bCancel;
        b.setOnClickListener(arg0 -> {
            setResult(RESULT_CANCELED);
            finish();
        });
        multiplierText = binding.multiplier;
        ImageButton ib = binding.bPlus;
        ib.setOnClickListener(arg0 -> incrementMultiplier());
        ib = binding.bMinus;
        ib.setOnClickListener(arg0 -> decrementMultiplier());
        
        searchFilter = binding.searchFilter;
        searchFilter.addTextChangedListener(new SearchFilterTextWatcherListener(FILTER_DELAY_MILLIS) {
            @Override
            public void clearFilter(String oldFilter) {
                blotterFilter.remove(TEMPLATE_NAME);
            }

            @Override
            public void applyFilter(String filter) {
                if (!TextUtils.isEmpty(filter)) {
                    filter = "%" + filter.replace(" ", "%") + "%";
                    blotterFilter.put(Criteria.or(
                            new Criteria(TEMPLATE_NAME, LIKE, filter),
                            new Criteria(CATEGORY_NAME, LIKE, filter)));
                }
                recreateCursor();
            }
        });
    }

    @Override
    protected Cursor createCursor() {
        return super.createCursor();
    }

    protected void incrementMultiplier() {
        ++multiplier;
        multiplierText.setText("x" + multiplier);
    }

    protected void decrementMultiplier() {
        --multiplier;
        if (multiplier < 1) {
            multiplier = 1;
        }
        multiplierText.setText("x" + multiplier);
    }

    @Override
    public void registerForContextMenu(View view) {
    }

    @Override
    protected ItemListAdapter<?> createAdapter(Cursor cursor) {
        return new TemplateListAdapter(requireContext(), db, cursor);
    }

    @Override
    protected void onItemClick(View v, int position, long id) {
        returnResult(id, false);
    }

    @Override
    protected void viewItem(View v, int position, long id) {
        returnResult(id, false);
    }

    @Override
    public void editItem(View v, int position, long id) {
    }

    @Override
    public void onCreateContextMenu(ContextMenu menu, View v,
                                    ContextMenuInfo menuInfo) {
        // do nothing
    }

    void returnResult(long id, boolean edit) {
        Intent intent = new Intent();
        intent.putExtra(TEMPATE_ID, id);
        intent.putExtra(MULTIPLIER, multiplier);
        if (edit) intent.putExtra(EDIT_AFTER_CREATION, true);
        setResult(RESULT_OK, intent);
        finish();
    }

}
