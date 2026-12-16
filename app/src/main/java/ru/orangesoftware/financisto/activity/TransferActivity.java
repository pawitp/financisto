package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.model.MyEntity;

import ru.orangesoftware.financisto.icons.EntityIcon;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ImageButton;
import android.widget.Toast;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.DatabaseHelper.AccountColumns;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Transaction;

import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

public class TransferActivity extends AbstractTransactionActivity {

    private EditorChoices destination;
    private ImageButton swap;

    private long selectedAccountFromId = -1;
    private long selectedAccountToId = -1;

    public TransferActivity() {
    }

    @Override
    protected void internalOnCreate() {
    }

    protected void fetchCategories() {
        categorySelector.fetchCategories(false);
        categorySelector.doNotShowSplitCategory();
    }

    protected int getLayoutId() {
        return R.layout.transaction_fixed;
    }

    @Override
    protected void createListNodes(LinearLayout layout) {
        // Keep both account columns stationary when the exchange rate appears.
        LinearLayout conversion = new LinearLayout(this);
        conversion.setOrientation(LinearLayout.VERTICAL);
        rateView.createTransferUI(conversion);
        LinearLayout pair = new LinearLayout(this);
        pair.setBaselineAligned(false);
        layout.addView(pair);
        accountChoices = new EditorChoices(pair, R.string.editor_from, R.id.account_from, 1, 4,
                a -> selectFromAccount(a.id));
        accountChoices.setLayoutParams(new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        accountChoices.populate(quickAccounts, usage.from, EntityIcon::account);
        swap = new ImageButton(this);
        swap.setId(R.id.editor_swap);
        swap.setImageResource(R.drawable.ic_swap_horiz);
        swap.setContentDescription(getString(R.string.editor_swap));
        swap.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        swap.setColorFilter(getColor(R.color.ui_accent));
        swap.setOnClickListener(v -> swapAccounts());
        int size = Math.round(48 * getResources().getDisplayMetrics().density);
        pair.addView(swap, size, size);
        destination = new EditorChoices(pair, R.string.editor_to, R.id.account_to, 1, 4,
                a -> selectToAccount(a.id));
        destination.setLayoutParams(new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        destination.populate(quickAccounts, usage.to, EntityIcon::account);
        updateSwap();
        layout.addView(conversion);
        categorySelector.createDummyNode();
    }

    @Override
    protected void editTransaction(Transaction transaction) {
        if (transaction.fromAccountId > 0) {
            selectAccount(transaction.fromAccountId, false);
        }
        rateView.setFromAmount(transaction.fromAmount);
        commonEditTransaction(transaction);
        if (transaction.toAccountId > 0) {
            selectToAccount(transaction.toAccountId);
            rateView.setToAmount(transaction.toAmount);
        }
    }

    private void updateSwap() {
        swap.setEnabled(selectedAccountFromId > 0 && selectedAccountToId > 0);
        swap.setAlpha(swap.isEnabled() ? 1f : .4f);
    }

    private void swapAccounts() {
        long from = selectedAccountFromId;
        long debit = rateView.getFromAmount();
        long credit = rateView.getToAmount();
        selectAccount(selectedAccountToId, false);
        selectToAccount(from);
        rateView.setFromAmount(-credit);
        rateView.setToAmount(-debit);
    }

    @Override
    protected boolean onOKClicked() {
        if (selectedAccountFromId == -1) {
            Toast.makeText(this, R.string.select_from_account, Toast.LENGTH_SHORT).show();
            return false;
        }
        if (selectedAccountToId == -1) {
            Toast.makeText(this, R.string.select_to_account, Toast.LENGTH_SHORT).show();
            return false;
        }
        if (selectedAccountFromId == selectedAccountToId) {
            Toast.makeText(this, R.string.select_to_account_differ_from_to_account, Toast.LENGTH_SHORT).show();
            return false;
        }
        if (rateView.checkConversion() && checkSelectedEntities()) {
            updateTransferFromUI();
            return true;
        }
        return false;
    }

    @Override
    protected Transaction readForm() {
        Transaction form = transaction.clone();
        updateTransactionFromUI(form);
        form.fromAccountId = Math.max(selectedAccountFromId, 0);
        form.toAccountId = Math.max(selectedAccountToId, 0);
        form.fromAmount = rateView.getFromAmount();
        form.toAmount = rateView.getToAmount();
        return form;
    }

    private void updateTransferFromUI() {
        updateTransactionFromUI(transaction);
        transaction.fromAccountId = selectedAccountFromId;
        transaction.toAccountId = selectedAccountToId;
        transaction.fromAmount = rateView.getFromAmount();
        transaction.toAmount = rateView.getToAmount();
    }

    @Override
    protected void onClick(View v, int id) {
        super.onClick(v, id);
        if (id == R.id.account_from) {
            x.selectItemId(this, R.id.account_from, R.string.account, accountAdapter,
                    MyEntity.indexOf(accounts, selectedAccountFromId));
        } else if (id == R.id.account_to) {
            x.selectItemId(this, R.id.account_to, R.string.account, accountAdapter,
                    MyEntity.indexOf(accounts, selectedAccountToId));
        }
    }

    @Override
    public void onSelectedId(int id, long selectedId) {
        super.onSelectedId(id, selectedId);
        if (id == R.id.account_from) {
            selectFromAccount(selectedId);
        } else if (id == R.id.account_to) {
            selectToAccount(selectedId);
        }
    }

    private void selectFromAccount(long selectedId) {
        selectAccount(selectedId, selectedAccountToId <= 0);
    }

    private void selectToAccount(long selectedId) {
        Account account = db.getAccount(selectedId);
        if (account != null) {
            destination.selectAccount(account);
            selectedAccountToId = selectedId;
            rateView.selectCurrencyTo(account.currency);
            updateSwap();
        }
    }

    @Override
    protected Account selectAccount(long accountId, boolean selectLast) {
        Account account = db.getAccount(accountId);
        if (account != null) {
            accountChoices.selectAccount(account);
            selectedAccountFromId = accountId;
            rateView.selectCurrencyFrom(account.currency);
            if (selectLast && isRememberLastAccount && quickAccounts.stream().anyMatch(a -> a.id == account.lastAccountId)) selectToAccount(account.lastAccountId);
            updateSwap();
        }
        return account;
    }
}
