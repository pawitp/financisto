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

import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.widget.AmountInput;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.TextView;
import android.widget.Toast;
import ru.orangesoftware.financisto.view.ActionPopup;
import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.model.*;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.utils.*;

import java.io.*;
import java.util.*;

import static ru.orangesoftware.financisto.utils.Utils.isNotEmpty;

public class TransactionActivity extends AbstractTransactionActivity {

    public static final String CURRENT_BALANCE_EXTRA = "accountCurrentBalance";
    public static final String AMOUNT_EXTRA = "accountAmount";
    public static final String ACTIVITY_STATE = "ACTIVITY_STATE";

    private static final int SPLIT_REQUEST = 5001;

    private final Currency currencyAsAccount = new Currency();

    private long idSequence = 0;
    final LinkedHashMap<View, Transaction> viewToSplitMap = new LinkedHashMap<>();

    private TextView differenceText;
    private boolean isUpdateBalanceMode = false;
    private long currentBalance;
    private Utils u;

    private LinearLayout splitsLayout;
    private TextView unsplitAmountText;

    private ActionPopup unsplitActions;
    private long selectedOriginCurrencyId = -1;

    public TransactionActivity() {
    }

    protected int getLayoutId() {
        return R.layout.transaction_fixed;
    }

    @Override
    protected void internalOnCreate() {
        u = new Utils(this);
        Intent intent = getIntent();
        if (intent != null) {
            if (intent.hasExtra(CURRENT_BALANCE_EXTRA)) {
                currentBalance = intent.getLongExtra(CURRENT_BALANCE_EXTRA, 0);
                isUpdateBalanceMode = true;
            } else if (intent.hasExtra(AMOUNT_EXTRA)) {
                currentBalance = intent.getLongExtra(AMOUNT_EXTRA, 0);
            }
        }
        prepareUnsplitActions();
        currencyAsAccount.name = getString(R.string.original_currency_as_account);
    }

    private void prepareUnsplitActions() {
        unsplitActions = new ActionPopup(this);
        unsplitActions.add(R.drawable.ic_action_add, R.string.transaction);
        unsplitActions.add(R.drawable.ic_action_transfer, R.string.transfer);
        unsplitActions.add(R.drawable.ic_action_add_to_last, R.string.unsplit_adjust_last);
        unsplitActions.setOnActionClickListener(unsplitActionListener);
    }

    private final ActionPopup.OnActionClickListener unsplitActionListener = position -> {
        switch (position) {
            case 0:
                createSplit(false);
                break;
            case 1:
                createTransferSplit();
                break;
            case 2:
                unsplitAdjustLast();
                break;
        }
    };

    void unsplitAdjustLast() {
        long unsplitAmount = calculateUnsplitAmount();
        if (unsplitAmount != 0) {
            Transaction latestTransaction = null;
            for (Transaction t : viewToSplitMap.values()) {
                latestTransaction = t;
            }
            if (latestTransaction != null) {
                if (latestTransaction.isTransfer()) {
                    Account destination = db.getAccount(latestTransaction.toAccountId);
                    // Only same-currency transfers have an unambiguous matching credit.
                    if (!canEditTransferAmount(latestTransaction, destination)
                            || latestTransaction.fromAmount + unsplitAmount > 0) {
                        openSplitDetails(latestTransaction);
                        return;
                    }
                    latestTransaction.toAmount = -(latestTransaction.fromAmount + unsplitAmount);
                }
                SplitAdjuster.adjustSplit(latestTransaction, unsplitAmount);
                updateSplits();
            }
        }
    }

    private void updateSplits() {
        for (Map.Entry<View, Transaction> entry : viewToSplitMap.entrySet()) {
            View v = entry.getKey();
            Transaction split = entry.getValue();
            setSplitData(v, split);
        }
        updateUnsplitAmount();
    }

    @Override
    protected void fetchCategories() {
        categorySelector.fetchCategories(false);
    }

    @Override
    protected void createListNodes(LinearLayout layout) {
        rateView.createTransactionUI();
        if (!isUpdateBalanceMode && MyPreferences.isShowCurrency(this)) {
            rateView.enableCurrencyPicker(v -> onClick(v, R.id.original_currency));
        }
        accountChoices = new EditorChoices(layout, R.string.account, R.id.account, 2, 4,
                item -> selectAccount(item.id));
        accountChoices.populate(quickAccounts, usage.from, EntityIcon::account);
        createCategoryChoices(layout, !isUpdateBalanceMode);
        // difference
        if (isUpdateBalanceMode) {
            differenceText = x.addInfoNode(layout, -1, R.string.difference, "0");
            rateView.setFromAmount(currentBalance);
            rateView.setAmountFromChangeListener((oldAmount, newAmount) -> {
                long balanceDifference = newAmount - currentBalance;
                u.setAmountText(differenceText, rateView.getCurrencyFrom(), balanceDifference, true);
            });
            if (currentBalance > 0) {
                rateView.setIncome();
            } else {
                rateView.setExpense();
            }
        } else {
            if (currentBalance > 0) {
                rateView.setIncome();
            } else {
                rateView.setExpense();
            }
            createSplitsLayout(layout);
            rateView.setAmountFromChangeListener((oldAmount, newAmount) -> updateUnsplitAmount());
        }
    }

    private void createSplitsLayout(LinearLayout layout) {
        splitsLayout = new LinearLayout(this);
        splitsLayout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(splitsLayout, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    @Override
    protected void addOrRemoveSplits() {
        if (splitsLayout == null) {
            return;
        }
        boolean split = categorySelector.isSplitCategorySelected();
        splitsLayout.setVisibility(split ? View.VISIBLE : View.GONE);
        if (split) {
            if (splitsLayout.getChildCount() == 0) {
                View v = x.addNodeUnsplit(splitsLayout);
                unsplitAmountText = v.findViewById(R.id.data);
            }
            updateUnsplitAmount();
        }
    }

    private void updateUnsplitAmount() {
        if (unsplitAmountText != null) {
            long amountDifference = calculateUnsplitAmount();
            u.setAmountText(unsplitAmountText, rateView.getCurrencyFrom(), amountDifference, false);
        }
    }

    private long calculateUnsplitAmount() {
        long splitAmount = calculateSplitAmount();
        return rateView.getFromAmount() - splitAmount;
    }

    private long calculateSplitAmount() {
        long amount = 0;
        for (Transaction split : viewToSplitMap.values()) {
            amount += split.fromAmount;
        }
        return amount;
    }

    protected void switchIncomeExpenseButton(Category category) {
        if (!isUpdateBalanceMode && category.id > 0) {
            if (category.isIncome()) {
                rateView.setIncome();
            } else {
                rateView.setExpense();
            }
        }
    }

    @Override
    protected boolean onOKClicked() {
        if (checkSelectedAccount() && rateView.checkConversion() && checkUnsplitAmount() && checkTransferSplits() && checkSelectedEntities()) {
            updateTransactionFromUI();
            return true;
        }
        return false;
    }

    private boolean checkSelectedAccount() {
        return checkSelectedId(getSelectedAccountId(), R.string.select_account);
    }

    private boolean checkTransferSplits() {
        if (categorySelector.isSplitCategorySelected() && isDifferentCurrency()
                && viewToSplitMap.values().stream().anyMatch(Transaction::isTransfer)) {
            Toast.makeText(this, R.string.split_transfer_not_supported_yet, Toast.LENGTH_LONG).show();
            return false;
        }
        if (categorySelector.isSplitCategorySelected()
                && Transaction.hasTransferSplitToAccount(viewToSplitMap.values(), getSelectedAccountId())) {
            Toast.makeText(this, R.string.select_to_account_differ_from_to_account, Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    private boolean checkUnsplitAmount() {
        if (categorySelector.isSplitCategorySelected()) {
            long unsplitAmount = calculateUnsplitAmount();
            if (unsplitAmount != 0) {
                Toast.makeText(this, R.string.unsplit_amount_greater_than_zero, Toast.LENGTH_LONG).show();
                return false;
            }
        }
        return true;
    }

    @Override
    protected void editTransaction(Transaction transaction) {
        selectAccount(transaction.fromAccountId, false);
        commonEditTransaction(transaction);
        selectCurrency(transaction);
        fetchSplits();
    }

    private void selectCurrency(Transaction transaction) {
        if (transaction.originalCurrencyId > 0) {
            selectOriginalCurrency(transaction.originalCurrencyId);
            rateView.setFromAmount(transaction.originalFromAmount);
            rateView.setToAmount(transaction.fromAmount);
        } else {
            if (transaction.fromAmount != 0 || isUpdateBalanceMode) {
                rateView.setFromAmount(transaction.fromAmount);
            }
        }
    }

    private void fetchSplits() {
        List<Transaction> splits = db.getSplitsForTransaction(transaction.id);
        for (Transaction split : splits) {
            split.categoryAttributes = db.getAllAttributesForTransaction(split.id);
            // split amounts are converted to the account currency only if the parent has an original currency
            if (transaction.originalCurrencyId > 0) {
                split.fromAmount = split.originalFromAmount;
            }
            addOrEditSplit(split);
        }
    }

    private void updateTransactionFromUI() {
        updateTransactionFromUI(transaction);
        transaction.fromAccountId = selectedAccount.id;
        long amount = rateView.getFromAmount();
        if (isUpdateBalanceMode) {
            amount -= currentBalance;
        }
        transaction.fromAmount = amount;
        updateTransactionOriginalAmount();
        if (categorySelector.isSplitCategorySelected()) {
            transaction.splits = new LinkedList<>(viewToSplitMap.values());
        } else {
            transaction.splits = null;
        }
    }

    @Override
    protected void restoreDirection(boolean income) {
        if (isUpdateBalanceMode) return;
        if (income) rateView.setIncome();
        else rateView.setExpense();
    }

    @Override
    protected Transaction readForm() {
        Transaction form = transaction.clone();
        updateTransactionFromUI(form);
        form.fromAccountId = Math.max(getSelectedAccountId(), 0);
        // Update-balance mode shows the new balance; keep what is shown.
        if (selectedOriginCurrencyId > 0 && (selectedAccount == null || isDifferentCurrency())) {
            form.originalCurrencyId = selectedOriginCurrencyId;
            form.originalFromAmount = rateView.getFromAmount();
            form.fromAmount = rateView.getToAmount();
        } else {
            form.originalCurrencyId = 0;
            form.originalFromAmount = 0;
            form.fromAmount = rateView.getFromAmount();
        }
        return form;
    }

    private void updateTransactionOriginalAmount() {
        if (isDifferentCurrency()) {
            transaction.originalCurrencyId = selectedOriginCurrencyId;
            transaction.originalFromAmount = rateView.getFromAmount();
            transaction.fromAmount = rateView.getToAmount();
        } else {
            transaction.originalCurrencyId = 0;
            transaction.originalFromAmount = 0;
        }
    }

    private boolean isDifferentCurrency() {
        return selectedOriginCurrencyId > 0 && selectedOriginCurrencyId != selectedAccount.currency.id;
    }

    @Override
    protected Account selectAccount(long accountId, boolean selectLast) {
        Account a = super.selectAccount(accountId, selectLast);
        if (a != null) {
            if ((!isUpdateBalanceMode || a.lastCategoryId != Category.SPLIT_CATEGORY_ID)
                    && selectLast && isRememberLastCategory && isBlankNewTransaction()
                    && categorySelector.getSelectedCategoryId() == Category.NO_CATEGORY_ID) {
                categorySelector.selectCategory(a.lastCategoryId);
            }
        }
        if (selectedOriginCurrencyId > 0) {
            selectOriginalCurrency(selectedOriginCurrencyId);
        } else if (a != null) {
            selectAccountCurrency();
        }
        updateSplits();
        return a;
    }

    @Override
    protected void onClick(View v, int id) {
        super.onClick(v, id);
        if (id == R.id.unsplit_action) {
            unsplitActions.show(v);
        } else if (id == R.id.add_split) {
            createSplit(false);
        } else if (id == R.id.add_split_transfer) {
            createTransferSplit();
        } else if (id == R.id.delete_split) {
            View parentView = (View) v.getParent();
            deleteSplit(parentView);
        } else if (id == R.id.original_currency) {
            List<Currency> currencies = db.getAllCurrenciesList();
            currencies.add(0, currencyAsAccount);
            ListAdapter adapter = TransactionUtils.createCurrencyAdapter(this, currencies);
            int selectedPos = MyEntity.indexOf(currencies, selectedOriginCurrencyId);
            x.selectItemId(this, R.id.currency, R.string.currency, adapter, selectedPos);
        }
        Transaction split = viewToSplitMap.get(v);
        if (split != null) openSplitDetails(split);
    }

    private void openSplitDetails(Transaction split) {
        split.fromAccountId = getSelectedAccountId();
        split.unsplitAmount = split.fromAmount + calculateUnsplitAmount();
        editSplit(split, split.isTransfer() ? SplitTransferActivity.class : SplitTransactionActivity.class, false);
    }

    @Override
    public void onSelectedId(int id, long selectedId) {
        super.onSelectedId(id, selectedId);
        if (id == R.id.currency) {
            selectOriginalCurrency(selectedId);
            updateSplits();
        }
    }

    private void selectOriginalCurrency(long selectedId) {
        boolean wasConverted = rateView.isDifferentCurrencies();
        selectedOriginCurrencyId = selectedId;
        if (selectedId == -1) {
            if (selectedAccount != null) {
                if (wasConverted && rateView.getToAmount() != 0 && selectedAccount.currency.id == rateView.getCurrencyToId()) {
                    rateView.setFromAmount(rateView.getToAmount());
                }
            }
            selectAccountCurrency();
        } else {
            long toAmount = rateView.getToAmount();
            Currency currency = CurrencyCache.getCurrency(db, selectedId);
            rateView.selectCurrencyFrom(currency);
            if (selectedAccount != null) {
                if (selectedId == selectedAccount.currency.id) {
                    if (wasConverted && toAmount != 0 && selectedId == rateView.getCurrencyToId()) {
                        rateView.setFromAmount(toAmount);
                    }
                    selectAccountCurrency();
                    return;
                }
                rateView.selectCurrencyTo(selectedAccount.currency);
            }
        }
    }

    private void selectAccountCurrency() {
        selectedOriginCurrencyId = -1;
        rateView.selectSameCurrency(selectedAccount != null ? selectedAccount.currency : Currency.EMPTY);
    }

    private void createTransferSplit() {
        // The transfer row names its source account, so one must be chosen first.
        if (!checkSelectedAccount()) {
            return;
        }
        if (selectedOriginCurrencyId > 0) {
            Toast.makeText(this, R.string.split_transfer_not_supported_yet, Toast.LENGTH_LONG).show();
        } else {
            createSplit(true);
        }
    }

    private void createSplit(boolean asTransfer) {
        Transaction split = new Transaction();
        split.id = --idSequence;
        split.fromAccountId = getSelectedAccountId();
        split.fromAmount = split.unsplitAmount = calculateUnsplitAmount();
        split.originalCurrencyId = selectedOriginCurrencyId;
        editSplit(split, asTransfer ? SplitTransferActivity.class : SplitTransactionActivity.class, true);
    }

    private void editSplit(Transaction split, Class splitActivityClass, boolean isNew) {
        Intent intent = new Intent(this, splitActivityClass);
        split.toIntentAsSplit(intent);
        intent.putExtra(AbstractSplitActivity.NEW_SPLIT_EXTRA, isNew);
        startForResult(intent, SPLIT_REQUEST);
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        if (requestCode == SPLIT_REQUEST) {
            if (resultCode == RESULT_OK) {
                Transaction split = Transaction.fromIntentAsSplit(data);
                if (split.categoryId > 0 && categorySelector.iconFor(split.categoryId, null) == null) {
                    categorySelector.refreshCategories();
                }
                addOrEditSplit(split);
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        Log.d("Financisto", "onSaveInstanceState");
        try {
            if (categorySelector.isSplitCategorySelected()) {
                Log.d("Financisto", "Saving splits...");
                ActivityState state = new ActivityState();
                state.categoryId = categorySelector.getSelectedCategoryId();
                state.idSequence = idSequence;
                state.splits = new ArrayList<>(viewToSplitMap.values());
                try (ByteArrayOutputStream s = new ByteArrayOutputStream()) {
                    ObjectOutputStream out = new ObjectOutputStream(s);
                    out.writeObject(state);
                    outState.putByteArray(ACTIVITY_STATE, s.toByteArray());
                }
            }
        } catch (IOException e) {
            Log.e("Financisto", "Unable to save state", e);
        }
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        Log.d("Financisto", "onRestoreInstanceState");
        byte[] bytes = savedInstanceState.getByteArray(ACTIVITY_STATE);
        if (bytes != null) {
            try {
                try (ByteArrayInputStream s = new ByteArrayInputStream(bytes)) {
                    ObjectInputStream in = new ObjectInputStream(s);
                    ActivityState state = (ActivityState) in.readObject();
                    if (state.categoryId == Category.SPLIT_CATEGORY_ID) {
                        Log.d("Financisto", "Restoring splits...");
                        viewToSplitMap.clear();
                        splitsLayout.removeAllViews();
                        idSequence = state.idSequence;
                        categorySelector.selectCategory(state.categoryId);
                        if (splitsLayout.getChildCount() == 0) addOrRemoveSplits();
                        for (Transaction split : state.splits) {
                            addOrEditSplit(split);
                        }
                    }
                }
            } catch (Exception e) {
                Log.e("Financisto", "Unable to restore state", e);
            }
        }
    }

    private void addOrEditSplit(Transaction split) {
        View v = findView(split);
        if (v == null) {
            v = x.addSplitNodeMinus(splitsLayout, R.id.edit_aplit, R.id.delete_split, R.string.split, "");
        }
        setSplitData(v, split);
        viewToSplitMap.put(v, split);
        updateUnsplitAmount();
    }

    private View findView(Transaction split) {
        for (Map.Entry<View, Transaction> entry : viewToSplitMap.entrySet()) {
            Transaction s = entry.getValue();
            if (s.id == split.id) {
                return entry.getKey();
            }
        }
        return null;
    }

    private void setSplitData(View v, Transaction split) {
        TextView label = v.findViewById(R.id.label);
        TextView data = v.findViewById(R.id.data);
        LinearLayout container = v.findViewById(R.id.split_amount);
        if (split.isTransfer()) {
            Account destination = db.getAccount(split.toAccountId);
            if (!canEditTransferAmount(split, destination)) {
                container.setVisibility(View.GONE);
                data.setVisibility(View.VISIBLE);
                setSplitDataTransfer(split, label, data, destination);
                return;
            }
            label.setText(getString(R.string.editor_transfer_to, destination.title));
            EntityIcon.bind(label, EntityIcon.account(destination));
        } else {
            label.setText(createSplitTransactionTitle(split));
            EntityIcon.bind(label, categorySelector.iconFor(split.categoryId, null));
        }
        container.setVisibility(View.VISIBLE);
        data.setVisibility(View.GONE);
        // Each row reuses the same view IDs. Restore amounts from the split model only.
        container.setSaveFromParentEnabled(false);
        AmountInput input = (AmountInput) container.getChildAt(0);
        if (input == null) {
            input = AmountInput.build(this);
            input.findViewById(R.id.calculator).setVisibility(View.GONE);
            input.findViewById(R.id.signSwitcher).setBackgroundResource(R.drawable.editor_control);
            container.addView(input, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        }
        input.findViewById(R.id.signSwitcher).setVisibility(split.isTransfer() ? View.GONE : View.VISIBLE);
        input.setOnAmountChangedListener(null);
        if (split.isTransfer()) {
            input.setExpense();
            input.disableIncomeExpenseButton();
        }
        input.setCurrency(getCurrency());
        input.setAmount(split.fromAmount);
        input.setOnAmountChangedListener((oldAmount, amount) -> {
            split.fromAmount = amount;
            if (split.isTransfer()) split.toAmount = -amount;
            updateUnsplitAmount();
        });
    }

    private String createSplitTransactionTitle(Transaction split) {
        StringBuilder sb = new StringBuilder();
        Category category = db.getCategoryWithParent(split.categoryId);
        sb.append(category.title);
        if (isNotEmpty(split.note)) {
            sb.append(" (").append(split.note).append(")");
        }
        return sb.toString();
    }

    private boolean canEditTransferAmount(Transaction split, Account destination) {
        // Preserve imported or converted amounts that need independent editing.
        return selectedAccount != null && !isDifferentCurrency()
                && destination.currency.id == selectedAccount.currency.id
                && split.fromAmount <= 0 && split.toAmount == -split.fromAmount;
    }

    private void setSplitDataTransfer(Transaction split, TextView label, TextView data, Account toAccount) {
        Account fromAccount = selectedAccount != null ? selectedAccount : db.getAccount(split.fromAccountId);
        EntityIcon.bindTransfer(label, EntityIcon.account(fromAccount), fromAccount.title,
                EntityIcon.account(toAccount), toAccount.title);
        u.setTransferAmountText(data, fromAccount.currency, split.fromAmount, toAccount.currency, split.toAmount);
    }

    private void deleteSplit(View v) {
        Transaction split = viewToSplitMap.remove(v);
        if (split != null) {
            removeSplitView(v);
            updateUnsplitAmount();
        }
    }

    private void removeSplitView(View v) {
        splitsLayout.removeView(v);
        View dividerView = (View) v.getTag();
        if (dividerView != null) {
            splitsLayout.removeView(dividerView);
        }
    }

    private Currency getCurrency() {
        if (selectedOriginCurrencyId > 0) {
            return CurrencyCache.getCurrency(db, selectedOriginCurrencyId);
        }
        if (selectedAccount != null) {
            return selectedAccount.currency;
        }
        return Currency.EMPTY;
    }

    private static class ActivityState implements Serializable {
        public long categoryId;
        public long idSequence;
        public List<Transaction> splits;
    }


}
