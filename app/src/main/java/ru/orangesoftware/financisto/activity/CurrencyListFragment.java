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

import ru.orangesoftware.financisto.databinding.CurrencyListBinding;
import androidx.annotation.Nullable;
import androidx.annotation.NonNull;
import android.view.ViewGroup;
import android.view.LayoutInflater;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;

import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.ItemListAdapter;
import ru.orangesoftware.financisto.adapter.CurrencyListAdapter;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.utils.MenuItemInfo;

public class CurrencyListFragment extends AbstractListFragment {

    private CurrencyListBinding binding;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        binding = CurrencyListBinding.bind(view);
        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private static final int NEW_CURRENCY_REQUEST = 1;
    private static final int EDIT_CURRENCY_REQUEST = 2;
    private static final int MENU_MAKE_DEFAULT = MENU_ADD + 1;

    public CurrencyListFragment() {
        super(R.layout.currency_list);
    }

    @Override
    protected void internalOnCreate(Bundle savedInstanceState) {
        super.internalOnCreate(savedInstanceState);
        ImageButton bRates = binding.bRates;
        bRates.setOnClickListener(view -> {
            Intent intent = new Intent(requireContext(), ExchangeRatesListActivity.class);
            startActivity(intent);
        });
    }

    @Override
    protected List<MenuItemInfo> createContextMenus(long id) {
        List<MenuItemInfo> menus = super.createContextMenus(id);
        for (MenuItemInfo m : menus) {
            if (m.menuId == MENU_VIEW) {
                m.enabled = false;
                break;
            }
        }
        menus.add(new MenuItemInfo(MENU_MAKE_DEFAULT, R.string.currency_make_default));
        return menus;
    }

    @Override
    public boolean onPopupItemSelected(int itemId, View view, int position, long id) {
        if (super.onPopupItemSelected(itemId, view, position, id)) return true;
        switch (itemId) {
            case MENU_MAKE_DEFAULT: {
                makeCurrencyDefault(id);
                return true;
            }
        }
        return false;
    }

    private void makeCurrencyDefault(long id) {
        Currency c = db.get(Currency.class, id);
        c.isDefault = true;
        db.saveOrUpdate(c);
        recreateCursor();
    }

    @Override
    protected void addItem() {
        new CurrencySelector(requireContext(), db, currencyId -> {
            if (currencyId == 0) {
                Intent intent = new Intent(requireContext(), CurrencyActivity.class);
                startForResult(intent, NEW_CURRENCY_REQUEST);
            } else {
                recreateCursor();
            }
        }).show();
    }

    @Override
    protected ItemListAdapter<?> createAdapter(Cursor cursor) {
        return new CurrencyListAdapter(db, requireContext(), cursor);
    }

    @Override
    protected Cursor createCursor() {
        return db.getAllCurrencies("name");
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK) {
            recreateCursor();
        }
    }

    @Override
    protected void deleteItem(View v, int position, long id) {
        if (db.deleteCurrency(id) == 1) {
            recreateCursor();
        } else {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.delete)
                    .setIcon(android.R.drawable.ic_dialog_alert)
                    .setMessage(R.string.currency_delete_alert)
                    .setNeutralButton(R.string.ok, null).show();
        }
    }

    @Override
    public void editItem(View v, int position, long id) {
        Intent intent = new Intent(requireContext(), CurrencyActivity.class);
        intent.putExtra(CurrencyActivity.CURRENCY_ID_EXTRA, id);
        startForResult(intent, EDIT_CURRENCY_REQUEST);
    }

    @Override
    protected void viewItem(View v, int position, long id) {
        editItem(v, position, id);
    }

}

