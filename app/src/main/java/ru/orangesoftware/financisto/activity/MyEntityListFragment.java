/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 * <p/>
 * Contributors:
 * Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.databinding.EntityListBinding;
import androidx.annotation.Nullable;
import androidx.annotation.NonNull;
import android.view.ViewGroup;
import android.view.LayoutInflater;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.ItemListAdapter;
import ru.orangesoftware.financisto.adapter.EntityListAdapter;
import ru.orangesoftware.financisto.filter.Criteria;
import ru.orangesoftware.financisto.model.MyEntity;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.widget.SearchFilterTextWatcherListener;

public abstract class MyEntityListFragment<T extends MyEntity> extends AbstractListFragment {

    private EntityListBinding binding;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        binding = EntityListBinding.bind(view);
        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private static final int NEW_ENTITY_REQUEST = 1;
    private static final int EDIT_ENTITY_REQUEST = 2;

    public static final int FILTER_DELAY_MILLIS = 500;

    private final Class<T> clazz;
    private final int emptyResId;

    private List<T> entities;
    private EditText searchFilter;
    protected volatile String titleFilter;

    public MyEntityListFragment(Class<T> clazz, int emptyResId) {
        super(R.layout.entity_list);
        this.clazz = clazz;
        this.emptyResId = emptyResId;
    }

    
    @Override
    protected void internalOnCreate(Bundle savedInstanceState) {
        super.internalOnCreate(savedInstanceState);
        loadEntities();
        binding.empty.setText(emptyResId);
        searchFilter = binding.searchFilter;
        CheckBox view = binding.toggleInactive;
        view.setOnCheckedChangeListener((buttonView, isChecked) -> recreateCursor());
        if (searchFilter != null) {
            searchFilter.addTextChangedListener(new SearchFilterTextWatcherListener(FILTER_DELAY_MILLIS) {
                @Override
                public void clearFilter(String oldFilter) {
                    titleFilter = null;
                }

                @Override
                public void applyFilter(String filter) {
                    if (!TextUtils.isEmpty(filter)) titleFilter = filter;
                    recreateCursor();
                }
            });
        }
    }

    protected void loadEntities() {
        CheckBox view = binding.toggleInactive;
        boolean showInactive = view.isChecked();
        this.entities = loadEntities(!showInactive);
    }

    private List<T> loadEntities(boolean onlyActive) {
        return db.getAllEntitiesList(clazz, false, onlyActive, titleFilter);
    }

    @Override
    protected void addItem() {
        Intent intent = new Intent(requireContext(), getEditActivityClass());
        startForResult(intent, NEW_ENTITY_REQUEST);
    }

    protected abstract Class<? extends MyEntityActivity> getEditActivityClass();

    @Override
    protected ItemListAdapter<?> createAdapter(Cursor cursor) {
        return new EntityListAdapter<T>(requireContext(), entities);
    }

    @Override
    protected Cursor createCursor() {
        return null;
    }

    @Override
    public void recreateCursor() {
        if (binding == null) {
            // the delayed search filter can fire after the view is gone
            return;
        }
        loadEntities();
        @SuppressWarnings("unchecked")
        EntityListAdapter<T> a = (EntityListAdapter<T>) adapter;
        a.setEntities(entities);
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK) {
            recreateCursor();
        }
    }

    @Override
    protected void deleteItem(View v, int position, final long id) {
        db.delete(clazz, id);
        recreateCursor();
    }

    @Override
    public void editItem(View v, int position, long id) {
        Intent intent = new Intent(requireContext(), getEditActivityClass());
        intent.putExtra(MyEntityActivity.ENTITY_ID_EXTRA, id);
        startForResult(intent, EDIT_ENTITY_REQUEST);
    }

    @Override
    protected void viewItem(View v, int position, long id) {
        T e = db.load(clazz, id);
        Intent intent = new Intent(requireContext(), BlotterActivity.class);
        Criteria blotterFilter = createBlotterCriteria(e);
        blotterFilter.toIntent(e.title, intent);
        startActivity(intent);
    }

    protected abstract Criteria createBlotterCriteria(T e);

}
