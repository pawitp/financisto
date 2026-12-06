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

import ru.orangesoftware.financisto.databinding.CurrencyBinding;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;

import java.text.DecimalFormatSymbols;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.SymbolFormat;
import ru.orangesoftware.financisto.utils.CurrencyCache;
import ru.orangesoftware.financisto.utils.MyPreferences;

import static ru.orangesoftware.financisto.utils.Utils.checkEditText;
import static ru.orangesoftware.financisto.utils.Utils.text;

public class CurrencyActivity extends BaseActivity {

    private CurrencyBinding binding;

    public static final String CURRENCY_ID_EXTRA = "currencyId";
    private static final DecimalFormatSymbols s = new DecimalFormatSymbols();

    private DatabaseAdapter db;

    private String[] decimalSeparatorsItems;
    private String[] groupSeparatorsItems;
    private SymbolFormat[] symbolFormats;

    private EditText name;
    private EditText title;
    private EditText symbol;
    private CheckBox isDefault;
    private Spinner decimals;
    private Spinner decimalSeparators;
    private Spinner groupSeparators;
    private Spinner symbolFormat;

    private int maxDecimals;

    private Currency currency = new Currency();

        @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = CurrencyBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());

        db = new DatabaseAdapter(this);
        db.open();

        name = binding.name;
        title = binding.title;
        symbol = binding.symbol;
        isDefault = binding.isDefault;
        decimals = binding.spinnerDecimals;
        decimalSeparators = binding.spinnerDecimalSeparators;
        groupSeparators = binding.spinnerGroupSeparators;
        groupSeparators.setSelection(1);
        symbolFormat = binding.spinnerSymbolFormat;
        symbolFormat.setSelection(0);

        maxDecimals = decimals.getCount() - 1;

        decimalSeparatorsItems = getResources().getStringArray(R.array.decimal_separators);
        groupSeparatorsItems = getResources().getStringArray(R.array.group_separators);
        symbolFormats = SymbolFormat.values();

        Button bOk = binding.buttons.bOK;
        bOk.setOnClickListener(view -> {
            if (checkEditText(title, "title", true, 100)
                    && checkEditText(name, "code", true, 3)
                    && checkEditText(symbol, "symbol", true, 3)) {
                currency.title = text(title);
                currency.name = text(name);
                currency.symbol = text(symbol);
                currency.isDefault = isDefault.isChecked();
                currency.decimals = maxDecimals - decimals.getSelectedItemPosition();
                currency.decimalSeparator = decimalSeparators.getSelectedItem().toString();
                currency.groupSeparator = groupSeparators.getSelectedItem().toString();
                currency.symbolFormat = symbolFormats[symbolFormat.getSelectedItemPosition()];
                long id = db.saveOrUpdate(currency);
                CurrencyCache.initialize(db);
                Intent data = new Intent();
                data.putExtra(CURRENCY_ID_EXTRA, id);
                setResult(RESULT_OK, data);
                finish();
            }
        });

        Button bCancel = binding.buttons.bCancel;
        bCancel.setOnClickListener(view -> {
            setResult(RESULT_CANCELED, null);
            finish();
        });

        Intent intent = getIntent();
        if (intent != null) {
            long id = intent.getLongExtra(CURRENCY_ID_EXTRA, -1);
            if (id != -1) {
                currency = db.load(Currency.class, id);
                editCurrency();
            } else {
                makeDefaultIfNecessary();
            }
        }
    }

    private void makeDefaultIfNecessary() {
        isDefault.setChecked(db.getAllCurrenciesList().isEmpty());
    }

    private void editCurrency() {
        Currency currency = this.currency;
        EditText name = binding.name;
        name.setText(currency.name);
        EditText title = binding.title;
        title.setText(currency.title);
        EditText symbol = binding.symbol;
        symbol.setText(currency.symbol);
        CheckBox isDefault = binding.isDefault;
        isDefault.setChecked(currency.isDefault);
        decimals.setSelection(maxDecimals - currency.decimals);
        decimalSeparators.setSelection(indexOf(decimalSeparatorsItems, currency.decimalSeparator, s.getDecimalSeparator()));
        groupSeparators.setSelection(indexOf(groupSeparatorsItems, currency.groupSeparator, s.getGroupingSeparator()));
        symbolFormat.setSelection(currency.symbolFormat.ordinal());
    }

    private int indexOf(String[] a, String v, char c) {
        int count = a.length;
        int d = -1;
        for (int i = 0; i < count; i++) {
            String s = a[i];
            if (v != null && s.charAt(1) == v.charAt(1)) {
                return i;
            }
            if (s.charAt(1) == c) {
                d = i;
            }
        }
        return d;
    }

    @Override
    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }

}
