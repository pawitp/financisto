/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 *
 * Contributors:
 *     Denis Solonenko - initial API and implementation
 *     Abdsandryk - adding bill filtering parameters
 ******************************************************************************/
package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.icons.IconPicker;
import ru.orangesoftware.financisto.icons.EntityIcon;

import ru.orangesoftware.financisto.databinding.AccountBinding;
import android.content.Intent;
import android.database.Cursor;

import java.util.ArrayList;
import java.util.List;
import android.os.Bundle;
import androidx.core.content.ContextCompat;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.TextView;
import android.widget.Toast;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.EntityEnumAdapter;
import ru.orangesoftware.financisto.adapter.MyEntityAdapter;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.AccountType;
import ru.orangesoftware.financisto.model.CardIssuer;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.ElectronicPaymentType;
import ru.orangesoftware.financisto.model.MyEntity;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.utils.EntityEnum;
import ru.orangesoftware.financisto.utils.TransactionUtils;
import ru.orangesoftware.financisto.utils.Utils;
import ru.orangesoftware.financisto.widget.AmountInput;

import static ru.orangesoftware.financisto.utils.EnumUtils.selectEnum;
import static ru.orangesoftware.financisto.utils.Utils.text;

public class AccountActivity extends AbstractActivity {

    private AccountBinding binding;

    public static final String ACCOUNT_ID_EXTRA = "accountId";

    private static final int NEW_CURRENCY_REQUEST = 1;

    private AmountInput amountInput;
    private EditText accountTitle;

    private List<Currency> currencies;
    private TextView currencyText;
    private View accountTypeNode;
    private View cardIssuerNode;
    private View electronicPaymentNode;
    private View issuerNode;
    private EditText issuerName;
    private EditText sortOrderText;
    private CheckBox isIncludedIntoTotals;
    private EditText noteText;

    private EntityEnumAdapter<AccountType> accountTypeAdapter;
    private EntityEnumAdapter<CardIssuer> cardIssuerAdapter;
    private EntityEnumAdapter<ElectronicPaymentType> electronicPaymentAdapter;
    private MyEntityAdapter<Currency> currencyAdapter;

    private IconPicker icons;
    private Account account = new Account();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = AccountBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());

        accountTitle = new EditText(this);
        accountTitle.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        accountTitle.setSingleLine();

        issuerName = new EditText(this);
        issuerName.setSingleLine();

        sortOrderText = new EditText(this);
        sortOrderText.setInputType(InputType.TYPE_CLASS_NUMBER);
        sortOrderText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        sortOrderText.setSingleLine();

        amountInput = AmountInput.build(this);
        amountInput.setOwner(this);

        LinearLayout layout = binding.layout;

        accountTypeAdapter = new EntityEnumAdapter<>(this, AccountType.values(), true);
        accountTypeNode = x.addListNodeIcon(layout, R.id.account_type, R.string.account_type, R.string.account_type);
        ImageView icon = accountTypeNode.findViewById(R.id.icon);
        icon.setColorFilter(ContextCompat.getColor(this, R.color.ui_icon));

        cardIssuerAdapter = new EntityEnumAdapter<>(this, CardIssuer.values(), true);
        cardIssuerNode = x.addListNodeIcon(layout, R.id.card_issuer, R.string.card_issuer, R.string.card_issuer);
        setVisibility(cardIssuerNode, View.GONE);

        electronicPaymentAdapter = new EntityEnumAdapter<>(this, ElectronicPaymentType.values(), true);
        electronicPaymentNode = x.addListNodeIcon(layout, R.id.electronic_payment_type, R.string.electronic_payment_type, R.string.electronic_payment_type);
        setVisibility(electronicPaymentNode, View.GONE);

        issuerNode = x.addEditNode(layout, R.string.issuer, issuerName);
        setVisibility(issuerNode, View.GONE);

        currencies = new ArrayList<>(db.getAllCurrenciesList("name"));
        currencyAdapter = TransactionUtils.createCurrencyAdapter(this, currencies);

        Intent intent = getIntent();
        if (intent != null) {
            long accountId = intent.getLongExtra(ACCOUNT_ID_EXTRA, -1);
            if (accountId != -1) {
                this.account = db.getAccount(accountId);
                if (this.account == null) {
                    this.account = new Account();
                }
            } else {
                selectAccountType(AccountType.valueOf(account.type));
            }
        }

        x.addEditNode(layout, R.string.title, accountTitle);
        icons = new IconPicker(layout, accountTitle, account.iconStyle, savedInstanceState,
                () -> EntityIcon.accountDefault(account.type));
        currencyText = x.addListNodePlus(layout, R.id.currency, R.id.currency_add, R.string.currency, R.string.select_currency);

        if (account.id == -1) {
            x.addEditNode(layout, R.string.opening_amount, amountInput);
            amountInput.setIncome();
        }

        noteText = new EditText(this);
        noteText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        noteText.setLines(2);
        x.addEditNode(layout, R.string.note, noteText);

        x.addEditNode(layout, R.string.sort_order, sortOrderText);
        isIncludedIntoTotals = x.addCheckboxNode(layout,
                R.id.is_included_into_totals, R.string.is_included_into_totals,
                R.string.is_included_into_totals_summary, true);

        if (account.id > 0) {
            editAccount();
        }

        Button bOK = binding.buttons.bOK;
        bOK.setOnClickListener(arg0 -> {
            if (account.currency == null) {
                Toast.makeText(AccountActivity.this, R.string.select_currency, Toast.LENGTH_SHORT).show();
                return;
            }
            if (Utils.isEmpty(accountTitle)) {
                accountTitle.setError(getString(R.string.title));
                return;
            }
            AccountType type = AccountType.valueOf(account.type);
            if (type.hasIssuer) {
                account.issuer = Utils.text(issuerName);
            }

            account.title = text(accountTitle);
            account.iconStyle = icons.choice();
            String sortOrder = text(sortOrderText);
            account.sortOrder = sortOrder == null ? 0 : Integer.parseInt(sortOrder);
            account.isIncludeIntoTotals = isIncludedIntoTotals.isChecked();
            account.note = text(noteText);

            long accountId = db.saveAccount(account);
            long amount = amountInput.getAmount();
            if (amount != 0) {
                Transaction t = new Transaction();
                t.fromAccountId = accountId;
                t.categoryId = 0;
                t.note = getResources().getText(R.string.opening_amount) + " (" + account.title + ")";
                t.fromAmount = amount;
                db.insertOrUpdate(t, null);
            }
            Intent intent1 = new Intent();
            intent1.putExtra(ACCOUNT_ID_EXTRA, accountId);
            setResult(RESULT_OK, intent1);
            finish();
        });

        Button bCancel = binding.buttons.bCancel;
        bCancel.setOnClickListener(arg0 -> {
            setResult(RESULT_CANCELED);
            finish();
        });

    }

    @Override
    protected void onClick(View v, int id) {
        if (id == R.id.is_included_into_totals) {
            isIncludedIntoTotals.performClick();
        } else if (id == R.id.account_type) {
            x.selectPosition(this, R.id.account_type, R.string.account_type, accountTypeAdapter, AccountType.valueOf(account.type).ordinal());
        } else if (id == R.id.card_issuer) {
            x.selectPosition(this, R.id.card_issuer, R.string.card_issuer, cardIssuerAdapter,
                    selectEnum(CardIssuer.class, account.cardIssuer, CardIssuer.DEFAULT).ordinal());
        } else if (id == R.id.electronic_payment_type) {
            ElectronicPaymentType provider = selectEnum(ElectronicPaymentType.class, account.cardIssuer, null);
            x.selectPosition(this, R.id.electronic_payment_type, R.string.electronic_payment_type, electronicPaymentAdapter,
                    provider == null ? -1 : provider.ordinal());
        } else if (id == R.id.currency) {
            x.selectItemId(this, R.id.currency, R.string.currency, currencyAdapter,
                    MyEntity.indexOf(currencies, account.currency != null ? account.currency.id : -1));
        } else if (id == R.id.currency_add) {
            addNewCurrency();
        }
    }

    private void reloadCurrencies() {
        List<Currency> loaded = db.getAllCurrenciesList("name");
        currencyAdapter.setNotifyOnChange(false);
        currencyAdapter.clear();
        currencyAdapter.addAll(loaded);
        currencyAdapter.notifyDataSetChanged();
    }

    private void addNewCurrency() {
        new CurrencySelector(this, db, currencyId -> {
            if (currencyId == 0) {
                Intent intent = new Intent(AccountActivity.this, CurrencyActivity.class);
                startForResult(intent, NEW_CURRENCY_REQUEST);
            } else {
                reloadCurrencies();
                selectCurrency(currencyId);
            }
        }).show();
    }

    @Override
    public void onSelectedId(int id, long selectedId) {
        if (id == R.id.currency) {
            selectCurrency(selectedId);
        }
    }

    @Override
    public void onSelectedPos(int id, int selectedPos) {
        if (id == R.id.account_type) {
            AccountType type = AccountType.values()[selectedPos];
            selectAccountType(type);
        } else if (id == R.id.card_issuer) {
            CardIssuer issuer = CardIssuer.values()[selectedPos];
            selectCardIssuer(issuer);
        } else if (id == R.id.electronic_payment_type) {
            ElectronicPaymentType paymentType = ElectronicPaymentType.values()[selectedPos];
            selectElectronicType(paymentType);
        }
    }

    private void selectAccountType(AccountType type) {
        ImageView icon = accountTypeNode.findViewById(R.id.icon);
        icon.setImageResource(type.iconId);
        TextView label = accountTypeNode.findViewById(R.id.label);
        label.setText(type.titleId);

        setVisibility(cardIssuerNode, type.isCard ? View.VISIBLE : View.GONE);
        setVisibility(issuerNode, type.hasIssuer ? View.VISIBLE : View.GONE);
        setVisibility(electronicPaymentNode, type.isElectronic ? View.VISIBLE : View.GONE);
        account.type = type.name();
        if (icons != null) icons.refresh();
        if (type.isCard) {
            selectCardIssuer(selectEnum(CardIssuer.class, account.cardIssuer, CardIssuer.DEFAULT));
        } else if (type.isElectronic) {
            ElectronicPaymentType provider = selectEnum(ElectronicPaymentType.class, account.cardIssuer, null);
            if (provider != null) {
                updateNode(electronicPaymentNode, provider);
            } else {
                account.cardIssuer = null;
                ImageView providerIcon = electronicPaymentNode.findViewById(R.id.icon);
                providerIcon.setImageResource(type.iconId);
                TextView providerLabel = electronicPaymentNode.findViewById(R.id.label);
                providerLabel.setText(R.string.electronic_payment_type);
            }
        } else {
            account.cardIssuer = null;
        }
    }

    private void selectCardIssuer(CardIssuer issuer) {
        updateNode(cardIssuerNode, issuer);
        account.cardIssuer = issuer.name();
    }

    private void selectElectronicType(ElectronicPaymentType paymentType) {
        updateNode(electronicPaymentNode, paymentType);
        account.cardIssuer = paymentType.name();
    }

    private void updateNode(View note, EntityEnum enumItem) {
        ImageView icon = note.findViewById(R.id.icon);
        icon.setImageResource(enumItem.getIconId());
        TextView label = note.findViewById(R.id.label);
        label.setText(enumItem.getTitleId());
    }

    private void selectCurrency(long currencyId) {
        Currency c = db.get(Currency.class, currencyId);
        if (c != null) {
            selectCurrency(c);
        }
    }

    private void selectCurrency(Currency c) {
        currencyText.setText(c.name);
        amountInput.setCurrency(c);
        account.currency = c;
    }

    private void editAccount() {
        selectAccountType(AccountType.valueOf(account.type));
        selectCurrency(account.currency);
        accountTitle.setText(account.title);
        issuerName.setText(account.issuer);
        sortOrderText.setText(String.valueOf(account.sortOrder));

        isIncludedIntoTotals.setChecked(account.isIncludeIntoTotals);
        noteText.setText(account.note);
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK) {
            switch (requestCode) {
                case NEW_CURRENCY_REQUEST:
                    reloadCurrencies();
                    long currencyId = data.getLongExtra(CurrencyActivity.CURRENCY_ID_EXTRA, -1);
                    if (currencyId != -1) {
                        selectCurrency(currencyId);
                    }
                    break;
            }
        }
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        icons.saveState(outState);
    }

}
